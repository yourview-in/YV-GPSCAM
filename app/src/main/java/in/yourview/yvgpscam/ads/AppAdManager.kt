package `in`.yourview.yvgpscam.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Centralized Google AdMob coordinator for YVGPSCAM.
 *
 * Implements Google Mobile Ads SDK Banner + Interstitial guides with AdMob policy compliance:
 * - Adaptive Banner ads remain persistently docked on every page without overlapping controls.
 * - Standard Interstitial ads preload in the background and appear only at calm, natural screen
 *   transitions (never on cold launch, app exit, or during camera capture/recording) with a
 *   60s cold-start grace, 4-minute cooldown, and multi-transition pacing.
 */
object AppAdManager {
    const val ADMOB_APP_ID = "ca-app-pub-3553150965996503~9893820703"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3553150965996503/6417610129"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3553150965996503/4912956760"
    const val SKIPPABLE_FULLSCREEN_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID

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
    @Volatile private var isLoadingFullscreen: Boolean = false
    @Volatile private var isShowingFullscreen: Boolean = false
    private val _sdkReady = MutableStateFlow(false)
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()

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
        appStartElapsedMs = startTimeMs
        lastFullscreenShownMs = 0L
        transitionCountSinceLastAd = 0
        cachedInterstitial = null
        isLoadingFullscreen = false
        isShowingFullscreen = false
    }

    /**
     * Evaluates whether a calm, low-frequency interstitial ad should show now.
     * Increments the completed transition counter and returns true only when:
     * 1. Cold-start grace window has elapsed.
     * 2. Cooldown since the previous interstitial ad has elapsed.
     * 3. At least [MIN_TRANSITIONS_BEFORE_AD] secondary-screen actions/transitions occurred.
     */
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

    fun preloadFullscreenAd(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val appContext = context.applicationContext
            mainHandler.post { preloadFullscreenAd(appContext) }
            return
        }
        if (isLoadingFullscreen || cachedInterstitial != null) {
            return
        }
        isLoadingFullscreen = true
        val appContext = context.applicationContext
        val request = AdRequest.Builder().build()

        val started = runCatching {
            InterstitialAd.load(
                appContext,
                INTERSTITIAL_AD_UNIT_ID,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isLoadingFullscreen = false
                        cachedInterstitial = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingFullscreen = false
                        cachedInterstitial = null
                    }
                }
            )
        }.isSuccess

        if (!started) {
            isLoadingFullscreen = false
        }
    }

    /**
     * Records a calm completed navigation transition (such as exiting Reports, Map, Photo Detail,
     * Settings, Locations, Templates, or switching tabs) and shows a cached Interstitial ad
     * only if reduced-frequency cooldowns and transition thresholds are satisfied.
     *
     * Never blocks or intercepts camera shutter, video recording, or onboarding.
     */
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

        val interstitial = cachedInterstitial
        if (interstitial != null) {
            cachedInterstitial = null
            isShowingFullscreen = true
            markFullscreenShown(nowMs)
            interstitial.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    isShowingFullscreen = true
                }

                override fun onAdDismissedFullScreenContent() {
                    isShowingFullscreen = false
                    preloadFullscreenAd(appContext)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    isShowingFullscreen = false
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

        preloadFullscreenAd(appContext)
        return false
    }
}
