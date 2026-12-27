package `in`.yourview.yvgpscam.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class AdSessionStats(
    val bannerLoads: Int = 0,
    val bannerImpressions: Int = 0,
    val bannerFailures: Int = 0,
    val interstitialLoads: Int = 0,
    val interstitialImpressions: Int = 0,
    val interstitialFailures: Int = 0,
    val lastBannerError: String? = null
) {
    val totalImpressions: Int
        get() = bannerImpressions + interstitialImpressions
}

/**
 * Centralized Google AdMob coordinator for YVGPSCAM (Play Store production build).
 *
 * Implements Google Mobile Ads SDK Banner + Interstitial integration with:
 * - Production AdMob IDs exclusively:
 *   - Banner Ad - GPS: ca-app-pub-3553150965996503/6417610129 (Google optimised refresh)
 *   - Interstitial Ad - GPS: ca-app-pub-3553150965996503/4912956760
 * - Live verified impression/load counters driven strictly by AdMob SDK callbacks
 *   (`onAdLoaded` / `onAdImpression`).
 * - Dedicated docked full-width banners below controls on every screen (never overlapping UI).
 * - Calm app-side interstitial pacing (60s cold-start grace, 4-minute cooldown, 3 transitions)
 *   for Google Play Better Ads compliance while AdMob unit frequency capping is disabled.
 */
object AppAdManager {
    // Production AdMob IDs (Play Store release)
    const val ADMOB_APP_ID = "ca-app-pub-3553150965996503~9893820703"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3553150965996503/6417610129"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3553150965996503/4912956760"
    const val SKIPPABLE_FULLSCREEN_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID

    // Reduced-frequency app-side pacing constants (Google Play Better Ads compliance)
    const val COLD_START_GRACE_MS = 60_000L
    const val MIN_FULLSCREEN_AD_INTERVAL_MS = 240_000L // 4 minutes minimum between interstitials
    const val MIN_TRANSITIONS_BEFORE_AD = 3

    private val initialized = AtomicBoolean(false)
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var appStartElapsedMs: Long = 0L
    private var lastFullscreenShownMs: Long = 0L
    private var transitionCountSinceLastAd: Int = 0

    @Volatile private var cachedInterstitial: InterstitialAd? = null
    @Volatile private var cachedInterstitialUnitId: String? = null
    @Volatile private var isLoadingFullscreen: Boolean = false
    @Volatile private var isShowingFullscreen: Boolean = false

    private val _sdkReady = MutableStateFlow(false)
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()

    private val _stats = MutableStateFlow(AdSessionStats())
    val stats: StateFlow<AdSessionStats> = _stats.asStateFlow()

    fun activeBannerAdUnitId(): String = BANNER_AD_UNIT_ID

    fun activeInterstitialAdUnitId(): String = INTERSTITIAL_AD_UNIT_ID

    fun recordBannerLoaded() {
        _stats.update { it.copy(bannerLoads = it.bannerLoads + 1, lastBannerError = null) }
    }

    fun recordBannerImpression() {
        _stats.update { it.copy(bannerImpressions = it.bannerImpressions + 1) }
    }

    fun recordBannerFailure(reason: String? = null) {
        _stats.update { it.copy(bannerFailures = it.bannerFailures + 1, lastBannerError = reason) }
    }

    fun initialize(context: Context, nowMs: Long = SystemClock.elapsedRealtime()) {
        if (appStartElapsedMs == 0L) {
            appStartElapsedMs = nowMs
        }
        if (!initialized.compareAndSet(false, true)) {
            return
        }
        val appContext = context.applicationContext
        initScope.launch {
            runCatching {
                File(appContext.cacheDir, "WebView/Default/HTTP Cache/Code Cache/js").mkdirs()
                File(appContext.cacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm").mkdirs()
            }
            val started = runCatching {
                MobileAds.initialize(appContext) {
                    _sdkReady.value = true
                    mainHandler.post {
                        preloadFullscreenAd(appContext)
                    }
                }
            }.onFailure { err ->
                Log.e("AppAdManager", "MobileAds.initialize failed", err)
            }.isSuccess
            if (!started) {
                _sdkReady.value = true
            } else {
                delay(4000L)
                if (!_sdkReady.value) {
                    _sdkReady.value = true
                }
            }
        }
    }

    internal fun resetStateForTests(startTimeMs: Long = 0L) {
        initialized.set(false)
        _sdkReady.value = false
        _stats.value = AdSessionStats()
        appStartElapsedMs = startTimeMs
        lastFullscreenShownMs = 0L
        transitionCountSinceLastAd = 0
        cachedInterstitial = null
        cachedInterstitialUnitId = null
        isLoadingFullscreen = false
        isShowingFullscreen = false
    }

    internal fun evaluateLowFrequencyTrigger(
        nowMs: Long = SystemClock.elapsedRealtime(),
        countTransition: Boolean = true
    ): Boolean {
        if (appStartElapsedMs == 0L) {
            appStartElapsedMs = nowMs
        }
        if (isShowingFullscreen) {
            return false
        }
        if (countTransition) {
            transitionCountSinceLastAd += 1
        }
        val sinceLaunch = nowMs - appStartElapsedMs
        if (sinceLaunch < COLD_START_GRACE_MS) {
            return false
        }
        if (lastFullscreenShownMs > 0L && (nowMs - lastFullscreenShownMs) < MIN_FULLSCREEN_AD_INTERVAL_MS) {
            return false
        }
        return transitionCountSinceLastAd >= MIN_TRANSITIONS_BEFORE_AD
    }

    internal fun markFullscreenShown(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastFullscreenShownMs = nowMs
        transitionCountSinceLastAd = 0
    }

    fun preloadFullscreenAd(context: Context, onReady: ((Boolean) -> Unit)? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val appContext = context.applicationContext
            mainHandler.post { preloadFullscreenAd(appContext, onReady) }
            return
        }
        val targetUnitId = activeInterstitialAdUnitId()
        if (cachedInterstitial != null && cachedInterstitialUnitId == targetUnitId) {
            onReady?.invoke(true)
            return
        }
        if (isLoadingFullscreen) {
            onReady?.invoke(false)
            return
        }
        isLoadingFullscreen = true
        val appContext = context.applicationContext
        val request = AdRequest.Builder().build()

        val started = runCatching {
            InterstitialAd.load(
                appContext,
                targetUnitId,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isLoadingFullscreen = false
                        cachedInterstitial = ad
                        cachedInterstitialUnitId = targetUnitId
                        _stats.update { it.copy(interstitialLoads = it.interstitialLoads + 1) }
                        onReady?.invoke(true)
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingFullscreen = false
                        cachedInterstitial = null
                        cachedInterstitialUnitId = null
                        _stats.update { it.copy(interstitialFailures = it.interstitialFailures + 1) }
                        Log.w(
                            "AppAdManager",
                            "Interstitial ($targetUnitId) load failed code=${error.code}: ${error.message}"
                        )
                        onReady?.invoke(false)
                    }
                }
            )
        }.onFailure { err ->
            Log.e("AppAdManager", "InterstitialAd.load threw for $targetUnitId", err)
        }.isSuccess

        if (!started) {
            isLoadingFullscreen = false
            onReady?.invoke(false)
        }
    }

    private fun presentInterstitial(
        activity: Activity,
        interstitial: InterstitialAd,
        nowMs: Long
    ): Boolean {
        val appContext = activity.applicationContext
        cachedInterstitial = null
        cachedInterstitialUnitId = null
        isShowingFullscreen = true
        markFullscreenShown(nowMs)
        interstitial.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullscreen = true
            }

            override fun onAdImpression() {
                _stats.update { it.copy(interstitialImpressions = it.interstitialImpressions + 1) }
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullscreen = false
                preloadFullscreenAd(appContext)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                isShowingFullscreen = false
                _stats.update { it.copy(interstitialFailures = it.interstitialFailures + 1) }
                Log.w("AppAdManager", "Interstitial show failed code=${adError.code}: ${adError.message}")
                preloadFullscreenAd(appContext)
            }
        }
        val shown = runCatching {
            interstitial.show(activity)
        }.onFailure { err ->
            Log.e("AppAdManager", "interstitial.show threw", err)
        }.isSuccess
        if (!shown) {
            isShowingFullscreen = false
            _stats.update { it.copy(interstitialFailures = it.interstitialFailures + 1) }
            preloadFullscreenAd(appContext)
        }
        return shown
    }

    fun recordTransitionAndMaybeShow(
        activity: Activity?,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            return false
        }
        val appContext = activity.applicationContext
        initialize(appContext, nowMs)

        val eligible = evaluateLowFrequencyTrigger(nowMs = nowMs, countTransition = true)
        if (!eligible) {
            preloadFullscreenAd(appContext)
            return false
        }

        val targetUnitId = activeInterstitialAdUnitId()
        val interstitial = cachedInterstitial
        if (interstitial != null && cachedInterstitialUnitId == targetUnitId) {
            return presentInterstitial(activity, interstitial, nowMs)
        }

        preloadFullscreenAd(appContext)
        return false
    }
}
