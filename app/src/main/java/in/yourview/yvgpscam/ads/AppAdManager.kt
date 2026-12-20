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
    val bannerCollapseToggles: Int = 0
) {
    val totalImpressions: Int
        get() = bannerImpressions + interstitialImpressions
}

/**
 * Centralized Google AdMob coordinator for YVGPSCAM.
 *
 * Implements Google Mobile Ads SDK Banner + Interstitial integration with:
 * - Official Google AdMob Test IDs (toggleable in Settings) so test ads fill reliably on
 *   emulators and real phones before Play Store publication, plus preserved production IDs.
 * - Live verified impression/load counters driven strictly by AdMob SDK callbacks
 *   (`onAdLoaded` / `onAdImpression`) so only real AdMob-compliant impressions are counted.
 * - Docked collapsible banners with a temporary collapse arrow (never permanently stopping ads).
 * - Interstitial ads on natural screen transitions with calm pacing (60s cold-start grace,
 *   4-minute cooldown, 3 transitions) plus an instant "Show Test Interstitial" trigger in Settings.
 */
object AppAdManager {
    // Production AdMob IDs (preserved for Play Store release)
    const val ADMOB_APP_ID = "ca-app-pub-3553150965996503~9893820703"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3553150965996503/6417610129"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3553150965996503/4912956760"
    const val SKIPPABLE_FULLSCREEN_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID

    // Official Google AdMob Test IDs (Android)
    const val TEST_ADMOB_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

    // Reduced-frequency pacing constants (calmer than typical map/utility apps)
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

    private val _useTestAds = MutableStateFlow(true)
    val useTestAds: StateFlow<Boolean> = _useTestAds.asStateFlow()

    private val _isBannerCollapsed = MutableStateFlow(false)
    val isBannerCollapsed: StateFlow<Boolean> = _isBannerCollapsed.asStateFlow()

    private val _stats = MutableStateFlow(AdSessionStats())
    val stats: StateFlow<AdSessionStats> = _stats.asStateFlow()

    fun activeBannerAdUnitId(testMode: Boolean = _useTestAds.value): String =
        if (testMode) TEST_BANNER_AD_UNIT_ID else BANNER_AD_UNIT_ID

    fun activeInterstitialAdUnitId(testMode: Boolean = _useTestAds.value): String =
        if (testMode) TEST_INTERSTITIAL_AD_UNIT_ID else INTERSTITIAL_AD_UNIT_ID

    fun setUseTestAds(enabled: Boolean, context: Context? = null) {
        val changed = _useTestAds.value != enabled
        _useTestAds.value = enabled
        if (changed) {
            cachedInterstitial = null
            cachedInterstitialUnitId = null
            isLoadingFullscreen = false
            context?.applicationContext?.let { preloadFullscreenAd(it) }
        }
    }

    fun toggleBannerCollapsed() {
        val next = !_isBannerCollapsed.value
        _isBannerCollapsed.value = next
        _stats.update { it.copy(bannerCollapseToggles = it.bannerCollapseToggles + 1) }
    }

    fun recordBannerLoaded() {
        _stats.update { it.copy(bannerLoads = it.bannerLoads + 1) }
    }

    fun recordBannerImpression() {
        _stats.update { it.copy(bannerImpressions = it.bannerImpressions + 1) }
    }

    fun recordBannerFailure() {
        _stats.update { it.copy(bannerFailures = it.bannerFailures + 1) }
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
        _useTestAds.value = true
        _isBannerCollapsed.value = false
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
                preloadFullscreenAd(appContext)
            }
        }
        val shown = runCatching {
            interstitial.show(activity)
        }.isSuccess
        if (!shown) {
            isShowingFullscreen = false
        }
        return shown
    }

    /**
     * Immediately displays a preloaded interstitial ad (or loads and presents one) for
     * explicit testing from Settings -> Ads & Diagnostics.
     */
    fun showInterstitialNowForPreview(
        activity: Activity?,
        onStatus: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onStatus("Activity unavailable for interstitial preview.")
            return
        }
        val appContext = activity.applicationContext
        initialize(appContext)
        val cached = cachedInterstitial
        val targetUnitId = activeInterstitialAdUnitId()
        if (cached != null && cachedInterstitialUnitId == targetUnitId) {
            val ok = presentInterstitial(activity, cached, SystemClock.elapsedRealtime())
            onStatus(if (ok) "Showing interstitial ad." else "Unable to show interstitial right now.")
            return
        }
        onStatus("Loading interstitial ad…")
        preloadFullscreenAd(appContext) { ready ->
            if (ready) {
                val loaded = cachedInterstitial
                if (loaded != null && !activity.isFinishing && !activity.isDestroyed) {
                    presentInterstitial(activity, loaded, SystemClock.elapsedRealtime())
                }
            } else {
                onStatus("Interstitial unavailable right now. Check connection and try again.")
            }
        }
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
