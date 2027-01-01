package `in`.yourview.yvgpscam.ads

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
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
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class BannerLoadState {
    IDLE,
    LOADING,
    LOADED,
    RETRYING,
    OFFLINE
}

data class AdSessionStats(
    val bannerLoads: Int = 0,
    val bannerImpressions: Int = 0,
    val bannerFailures: Int = 0,
    val interstitialLoads: Int = 0,
    val interstitialImpressions: Int = 0,
    val interstitialFailures: Int = 0,
    val nativeLoads: Int = 0,
    val nativeImpressions: Int = 0,
    val nativeFailures: Int = 0,
    val appOpenLoads: Int = 0,
    val appOpenImpressions: Int = 0,
    val appOpenFailures: Int = 0,
    val lastBannerError: String? = null,
    val lastNativeError: String? = null
) {
    val totalImpressions: Int
        get() = bannerImpressions + interstitialImpressions + nativeImpressions + appOpenImpressions
}

/**
 * Centralized Google AdMob coordinator for YVGPSCAM (Play Store production build).
 *
 * Key architecture highlights:
 * - Production AdMob IDs exclusively:
 *   - Banner Ad - GPS: ca-app-pub-3553150965996503/6417610129 (Google optimised refresh)
 *   - Interstitial Ad - GPS: ca-app-pub-3553150965996503/4912956760
 * - Shared warm Banner AdView pool: eliminates blank gaps and WebView recreation jank
 *   when switching between Camera, Gallery, Templates, Offline Maps, Drive, and Settings.
 * - Full-width auto-adapting anchored adaptive banner with automatic AdSize.BANNER fallback
 *   if a custom width hits NO_FILL / INVALID_REQUEST.
 * - Connectivity-aware recovery: resets backoff and immediately reloads banners and
 *   interstitials the moment internet returns or switches transport.
 * - Calm app-side interstitial pacing (60s cold-start grace, 4-minute cooldown, 3 transitions)
 *   for Google Play Better Ads compliance while AdMob unit frequency capping is disabled.
 */
object AppAdManager {
    private const val TAG = "AppAdManager"
    private const val BANNER_TAG = "AdBannerSlot"

    // Production AdMob IDs (Play Store release)
    const val ADMOB_APP_ID = "ca-app-pub-3553150965996503~9893820703"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3553150965996503/6417610129"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3553150965996503/4912956760"
    const val NATIVE_AD_UNIT_ID = "ca-app-pub-3553150965996503/7836157055"
    const val APP_OPEN_AD_UNIT_ID = "ca-app-pub-3553150965996503/2631097683"
    const val SKIPPABLE_FULLSCREEN_AD_UNIT_ID = INTERSTITIAL_AD_UNIT_ID

    // Increased app-side pacing constants (still guarded against interrupting capture)
    const val COLD_START_GRACE_MS = 20_000L
    const val MIN_FULLSCREEN_AD_INTERVAL_MS = 60_000L // 60 seconds minimum between interstitials
    const val MIN_TRANSITIONS_BEFORE_AD = 2

    // App Open ad pacing constants
    const val APP_OPEN_COOLDOWN_MS = 60_000L
    const val APP_OPEN_MIN_BACKGROUND_MS = 4_000L
    private const val APP_OPEN_EXPIRY_MS = 4L * 60L * 60L * 1000L
    private const val MAX_APP_OPEN_AUTO_RETRIES = 4

    private const val WIDTH_REBUILD_THRESHOLD_DP = 8
    private const val MAX_INTERSTITIAL_AUTO_RETRIES = 6
    private const val MAX_BANNER_AUTO_RETRIES = 6
    private const val FALLBACK_STANDARD_BANNER_ATTEMPT = 2
    private const val INTERSTITIAL_EXPIRY_MS = 55L * 60L * 1000L
    private const val INTERSTITIAL_LOAD_TIMEOUT_MS = 35_000L
    private const val INTERSTITIAL_SHOW_TIMEOUT_MS = 90_000L

    private val initialized = AtomicBoolean(false)
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var appStartElapsedMs: Long = 0L
    private var lastFullscreenShownMs: Long = 0L
    private var transitionCountSinceLastAd: Int = 0
    private var lastAppOpenShownMs: Long = 0L
    private var lastBackgroundedElapsedMs: Long = 0L

    // Interstitial state
    @Volatile private var cachedInterstitial: InterstitialAd? = null
    @Volatile private var cachedInterstitialUnitId: String? = null
    @Volatile private var cachedInterstitialLoadedAtMs: Long = 0L
    @Volatile private var isLoadingFullscreen: Boolean = false
    @Volatile private var loadingFullscreenStartedMs: Long = 0L
    @Volatile private var isShowingFullscreen: Boolean = false
    @Volatile private var showingFullscreenStartedMs: Long = 0L
    @Volatile private var interstitialRetryAttempts: Int = 0
    private var pendingInterstitialRetry: Runnable? = null

    // App Open state
    @Volatile private var cachedAppOpenAd: AppOpenAd? = null
    @Volatile private var cachedAppOpenLoadedAtMs: Long = 0L
    @Volatile private var isLoadingAppOpen: Boolean = false
    @Volatile private var appOpenRetryAttempts: Int = 0
    private var pendingAppOpenRetry: Runnable? = null

    // Connectivity state
    @Volatile private var isNetworkAvailable: Boolean = true

    // Warm shared banner state (always mutated/accessed on main thread)
    private var hostActivityRef: WeakReference<Activity>? = null
    private var bannerHostActivityRef: WeakReference<Activity>? = null
    private var sharedBannerView: AdView? = null
    private var sharedBannerWidthDp: Int = 0
    private var sharedBannerUsesFallbackSize: Boolean = false
    private var sharedBannerHeightPx: Int = 0
    private var sharedBannerLoaded: Boolean = false
    private var sharedBannerLoading: Boolean = false
    private var bannerRetryAttempts: Int = 0
    private var activeBannerOwnerToken: String? = null
    private var pendingBannerRetry: Runnable? = null

    private val _sdkReady = MutableStateFlow(false)
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()

    private val _bannerState = MutableStateFlow(BannerLoadState.IDLE)
    val bannerState: StateFlow<BannerLoadState> = _bannerState.asStateFlow()

    private val _bannerHeightPx = MutableStateFlow(0)
    val bannerHeightPx: StateFlow<Int> = _bannerHeightPx.asStateFlow()

    private val _stats = MutableStateFlow(AdSessionStats())
    val stats: StateFlow<AdSessionStats> = _stats.asStateFlow()

    fun activeBannerAdUnitId(): String = BANNER_AD_UNIT_ID

    fun activeInterstitialAdUnitId(): String = INTERSTITIAL_AD_UNIT_ID

    fun activeNativeAdUnitId(): String = NATIVE_AD_UNIT_ID

    fun activeAppOpenAdUnitId(): String = APP_OPEN_AD_UNIT_ID

    fun canRequestAds(): Boolean = isNetworkAvailable

    fun setHostActivity(activity: Activity) {
        hostActivityRef = WeakReference(activity)
    }

    fun recordBannerLoaded() {
        _stats.update { it.copy(bannerLoads = it.bannerLoads + 1, lastBannerError = null) }
    }

    fun recordBannerImpression() {
        _stats.update { it.copy(bannerImpressions = it.bannerImpressions + 1) }
    }

    fun recordBannerFailure(reason: String? = null) {
        _stats.update { it.copy(bannerFailures = it.bannerFailures + 1, lastBannerError = reason) }
    }

    fun recordNativeLoaded() {
        _stats.update { it.copy(nativeLoads = it.nativeLoads + 1, lastNativeError = null) }
    }

    fun recordNativeImpression() {
        _stats.update { it.copy(nativeImpressions = it.nativeImpressions + 1) }
    }

    fun recordNativeFailure(reason: String? = null) {
        _stats.update { it.copy(nativeFailures = it.nativeFailures + 1, lastNativeError = reason) }
    }

    fun initialize(context: Context, nowMs: Long = SystemClock.elapsedRealtime()) {
        if (appStartElapsedMs == 0L) {
            appStartElapsedMs = nowMs
        }
        if (context is Activity) {
            setHostActivity(context)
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
                        if (isNetworkAvailable) {
                            preloadFullscreenAd(appContext)
                            preloadAppOpenAd(appContext)
                            warmSharedBannerIfPossible()
                        }
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "MobileAds.initialize failed", err)
            }.isSuccess
            if (!started) {
                _sdkReady.value = true
            } else {
                delay(4000L)
                if (!_sdkReady.value) {
                    _sdkReady.value = true
                    mainHandler.post {
                        if (isNetworkAvailable) {
                            preloadFullscreenAd(appContext)
                            preloadAppOpenAd(appContext)
                            warmSharedBannerIfPossible()
                        }
                    }
                }
            }
        }
    }

    /**
     * Called by MainActivity whenever NetworkConnectivityObserver transitions to online
     * or switches transport (e.g., Cellular -> Wi-Fi). Resets backoff timers and wakes up
     * both interstitial and banner ad loaders immediately.
     */
    fun onNetworkConnected(context: Context, activity: Activity? = null) {
        isNetworkAvailable = true
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            setHostActivity(activity)
        }
        val appContext = context.applicationContext
        mainHandler.post {
            interstitialRetryAttempts = 0
            cancelPendingInterstitialRetry()
            appOpenRetryAttempts = 0
            cancelPendingAppOpenRetry()
            bannerRetryAttempts = 0
            cancelPendingBannerRetry()

            if (!_sdkReady.value) {
                initialize(appContext)
                return@post
            }

            if (cachedInterstitial == null && !isLoadingFullscreen) {
                preloadFullscreenAd(appContext)
            }

            if (cachedAppOpenAd == null && !isLoadingAppOpen) {
                preloadAppOpenAd(appContext)
            }

            val existing = sharedBannerView
            if (existing != null && !sharedBannerLoaded && !sharedBannerLoading) {
                Log.d(BANNER_TAG, "Network restored; retrying shared banner immediately")
                triggerBannerLoad(existing)
            } else if (existing == null) {
                warmSharedBannerIfPossible()
            }
        }
    }

    fun onNetworkOffline() {
        isNetworkAvailable = false
        mainHandler.post {
            cancelPendingBannerRetry()
            cancelPendingInterstitialRetry()
            cancelPendingAppOpenRetry()
            if (!sharedBannerLoaded) {
                _bannerState.value = BannerLoadState.OFFLINE
            }
        }
    }

    fun attachBannerToContainer(
        container: FrameLayout,
        ownerToken: String,
        activity: Activity,
        requestedWidthDp: Int
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                attachBannerToContainer(container, ownerToken, activity, requestedWidthDp)
            }
            return
        }
        if (activity.isFinishing || activity.isDestroyed) return
        setHostActivity(activity)
        val safeWidthDp = requestedWidthDp.coerceAtLeast(200)
        activeBannerOwnerToken = ownerToken

        val existing = sharedBannerView
        val hostedByDifferentActivity = bannerHostActivityRef?.get() !== activity
        val widthChangedSignificantly = existing != null && abs(sharedBannerWidthDp - safeWidthDp) > WIDTH_REBUILD_THRESHOLD_DP
        val shouldRebuild = existing == null || hostedByDifferentActivity || widthChangedSignificantly

        val adView = if (shouldRebuild) {
            val useFallback = if (widthChangedSignificantly) false else sharedBannerUsesFallbackSize
            destroySharedBannerLocked()
            createSharedBanner(activity, safeWidthDp, useFallback)
        } else {
            existing
        }

        if (adView == null) {
            return
        }

        // Safely detach from any previous screen's container during animated NavHost transitions
        val wasAttachedElsewhere = adView.parent !== container
        (adView.parent as? ViewGroup)?.let { prevParent ->
            if (prevParent !== container) {
                prevParent.removeView(adView)
            }
        }
        if (wasAttachedElsewhere) {
            container.removeAllViews()
            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            container.addView(adView, params)
            runCatching { adView.resume() }
            adView.requestLayout()
        }

        if (!sharedBannerLoaded && !sharedBannerLoading) {
            if (isNetworkAvailable) {
                triggerBannerLoad(adView)
            } else {
                _bannerState.value = BannerLoadState.OFFLINE
            }
        }
    }

    fun detachBannerOwner(ownerToken: String, container: FrameLayout?) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { detachBannerOwner(ownerToken, container) }
            return
        }
        runCatching {
            val adView = sharedBannerView
            if (container != null && adView != null && adView.parent === container) {
                container.removeView(adView)
            } else {
                container?.removeAllViews()
            }
        }
        // Never pause or clear owner if another screen already claimed the shared banner
        if (activeBannerOwnerToken == ownerToken) {
            activeBannerOwnerToken = null
        }
    }

    fun pauseActiveBanner() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { pauseActiveBanner() }
            return
        }
        cancelPendingBannerRetry()
        runCatching { sharedBannerView?.pause() }
    }

    fun resumeActiveBanner() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { resumeActiveBanner() }
            return
        }
        val adView = sharedBannerView ?: return
        runCatching { adView.resume() }
        if (!sharedBannerLoaded && !sharedBannerLoading && isNetworkAvailable && activeBannerOwnerToken != null) {
            triggerBannerLoad(adView)
        }
    }

    fun retryBannerNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { retryBannerNow() }
            return
        }
        val adView = sharedBannerView
        if (adView != null) {
            bannerRetryAttempts = 0
            cancelPendingBannerRetry()
            if (isNetworkAvailable) {
                triggerBannerLoad(adView)
            }
        } else {
            warmSharedBannerIfPossible()
        }
    }

    fun releaseBannerForActivity(activity: Activity) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { releaseBannerForActivity(activity) }
            return
        }
        if (hostActivityRef?.get() === activity) {
            hostActivityRef = null
        }
        if (bannerHostActivityRef?.get() === activity) {
            destroySharedBannerLocked()
        }
    }

    private fun warmSharedBannerIfPossible() {
        val activity = hostActivityRef?.get() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val existingBanner = sharedBannerView
        if (existingBanner != null) {
            if (!sharedBannerLoaded && !sharedBannerLoading && isNetworkAvailable) {
                triggerBannerLoad(existingBanner)
            }
            return
        }
        val dm = activity.resources.displayMetrics
        val approxWidthDp = if (dm.density > 0f) {
            (dm.widthPixels / dm.density).toInt().coerceAtLeast(320)
        } else {
            360
        }
        val adView = createSharedBanner(activity, approxWidthDp, useStandardFallback = false) ?: return
        if (isNetworkAvailable) {
            triggerBannerLoad(adView)
        }
    }

    private fun resolveBannerAdSize(
        activity: Activity,
        widthDp: Int,
        useStandardFallback: Boolean
    ): AdSize {
        if (useStandardFallback) {
            return AdSize.BANNER
        }
        return runCatching {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp)
        }.onFailure { err ->
            Log.e(BANNER_TAG, "Adaptive size failed for ${widthDp}dp, falling back to BANNER", err)
        }.getOrDefault(AdSize.BANNER)
    }

    private fun createSharedBanner(
        activity: Activity,
        widthDp: Int,
        useStandardFallback: Boolean
    ): AdView? {
        val adSize = resolveBannerAdSize(activity, widthDp, useStandardFallback)
        val unitId = activeBannerAdUnitId()

        return runCatching {
            AdView(activity).apply {
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setAdSize(adSize)
                adUnitId = unitId
                adListener = buildSharedBannerListener(this, adSize, unitId, widthDp, useStandardFallback)
            }.also { created ->
                sharedBannerView = created
                bannerHostActivityRef = WeakReference(activity)
                sharedBannerWidthDp = widthDp
                sharedBannerUsesFallbackSize = useStandardFallback
                sharedBannerLoaded = false
                sharedBannerLoading = false
                val px = runCatching { adSize.getHeightInPixels(activity) }.getOrDefault(0)
                if (px > 0) {
                    sharedBannerHeightPx = px
                    _bannerHeightPx.value = px
                }
            }
        }.onFailure { err ->
            Log.e(BANNER_TAG, "Failed to create shared AdView ($unitId, ${widthDp}dp)", err)
            recordBannerFailure(err.message ?: err.javaClass.simpleName)
            _bannerState.value = BannerLoadState.RETRYING
        }.getOrNull()
    }

    private fun buildSharedBannerListener(
        targetView: AdView,
        adSize: AdSize,
        unitId: String,
        widthDp: Int,
        usingFallbackSize: Boolean
    ): AdListener = object : AdListener() {
        override fun onAdLoaded() {
            if (sharedBannerView !== targetView) return
            sharedBannerLoading = false
            sharedBannerLoaded = true
            bannerRetryAttempts = 0
            cancelPendingBannerRetry()
            _bannerState.value = BannerLoadState.LOADED
            val hostCtx = bannerHostActivityRef?.get() ?: targetView.context
            val px = runCatching {
                targetView.adSize?.getHeightInPixels(hostCtx) ?: adSize.getHeightInPixels(hostCtx)
            }.getOrDefault(0)
            if (px > 0) {
                sharedBannerHeightPx = px
                _bannerHeightPx.value = px
            }
            targetView.requestLayout()
            recordBannerLoaded()
            Log.d(BANNER_TAG, "Banner loaded (${if (usingFallbackSize) "BANNER" else "${widthDp}dp adaptive"})")
        }

        override fun onAdImpression() {
            recordBannerImpression()
        }

        override fun onAdFailedToLoad(error: LoadAdError) {
            if (sharedBannerView !== targetView) return
            sharedBannerLoading = false
            sharedBannerLoaded = false
            val detail = "code=${error.code} (${error.domain}): ${error.message}"
            recordBannerFailure(detail)
            Log.w(BANNER_TAG, "Banner ($unitId, ${if (usingFallbackSize) "BANNER" else "${widthDp}dp adaptive"}) failed $detail")

            if (!isNetworkAvailable) {
                _bannerState.value = BannerLoadState.OFFLINE
                return
            }

            if (isRetryableBannerError(error.code) && bannerRetryAttempts < MAX_BANNER_AUTO_RETRIES) {
                val attempt = bannerRetryAttempts
                bannerRetryAttempts += 1
                _bannerState.value = BannerLoadState.RETRYING

                // On persistent NO_FILL / INVALID_REQUEST on adaptive width, pivot to standard 320x50 BANNER
                val shouldPivotToStandardBanner = !usingFallbackSize &&
                    attempt >= FALLBACK_STANDARD_BANNER_ATTEMPT &&
                    (error.code == AdRequest.ERROR_CODE_NO_FILL || error.code == AdRequest.ERROR_CODE_INVALID_REQUEST)

                val delayMs = resolveBannerRetryDelayMs(error.code, attempt)
                cancelPendingBannerRetry()
                val runnable = Runnable {
                    val host = bannerHostActivityRef?.get()
                    if (host == null || host.isFinishing || host.isDestroyed || !isNetworkAvailable) {
                        return@Runnable
                    }
                    if (shouldPivotToStandardBanner && sharedBannerView === targetView) {
                        Log.d(BANNER_TAG, "Pivoting to standard AdSize.BANNER for wider AdMob fill")
                        val prevParent = targetView.parent as? ViewGroup
                        destroySharedBannerLocked()
                        val fallbackView = createSharedBanner(host, widthDp, useStandardFallback = true)
                        if (fallbackView != null) {
                            if (prevParent != null) {
                                prevParent.removeAllViews()
                                prevParent.addView(
                                    fallbackView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        Gravity.CENTER
                                    )
                                )
                            }
                            triggerBannerLoad(fallbackView)
                        }
                    } else if (sharedBannerView === targetView) {
                        triggerBannerLoad(targetView)
                    }
                }
                pendingBannerRetry = runnable
                mainHandler.postDelayed(runnable, delayMs)
            } else {
                _bannerState.value = BannerLoadState.RETRYING
            }
        }
    }

    private fun triggerBannerLoad(adView: AdView) {
        if (sharedBannerView !== adView || sharedBannerLoading) return
        if (!isNetworkAvailable) {
            _bannerState.value = BannerLoadState.OFFLINE
            return
        }
        sharedBannerLoading = true
        if (!sharedBannerLoaded) {
            _bannerState.value = BannerLoadState.LOADING
        }
        runCatching {
            adView.loadAd(AdRequest.Builder().build())
        }.onFailure { err ->
            sharedBannerLoading = false
            Log.e(BANNER_TAG, "adView.loadAd threw", err)
            recordBannerFailure(err.message ?: err.javaClass.simpleName)
            _bannerState.value = BannerLoadState.RETRYING
        }
    }

    private fun isRetryableBannerError(errorCode: Int): Boolean = when (errorCode) {
        AdRequest.ERROR_CODE_INTERNAL_ERROR,
        AdRequest.ERROR_CODE_NETWORK_ERROR,
        AdRequest.ERROR_CODE_NO_FILL,
        AdRequest.ERROR_CODE_INVALID_REQUEST -> true
        else -> false
    }

    private fun resolveBannerRetryDelayMs(errorCode: Int, attempt: Int): Long {
        val schedule = when (errorCode) {
            AdRequest.ERROR_CODE_NETWORK_ERROR -> longArrayOf(8_000L, 15_000L, 30_000L, 45_000L, 60_000L, 90_000L)
            AdRequest.ERROR_CODE_INTERNAL_ERROR -> longArrayOf(12_000L, 25_000L, 45_000L, 60_000L, 90_000L, 90_000L)
            AdRequest.ERROR_CODE_INVALID_REQUEST -> longArrayOf(4_000L, 15_000L, 30_000L, 60_000L, 90_000L, 90_000L)
            else -> longArrayOf(15_000L, 25_000L, 35_000L, 45_000L, 60_000L, 90_000L)
        }
        return schedule[attempt.coerceIn(0, schedule.lastIndex)]
    }

    private fun cancelPendingBannerRetry() {
        pendingBannerRetry?.let { mainHandler.removeCallbacks(it) }
        pendingBannerRetry = null
    }

    private fun cancelPendingInterstitialRetry() {
        pendingInterstitialRetry?.let { mainHandler.removeCallbacks(it) }
        pendingInterstitialRetry = null
    }

    private fun cancelPendingAppOpenRetry() {
        pendingAppOpenRetry?.let { mainHandler.removeCallbacks(it) }
        pendingAppOpenRetry = null
    }

    private fun destroySharedBannerLocked() {
        cancelPendingBannerRetry()
        val old = sharedBannerView
        sharedBannerView = null
        bannerHostActivityRef = null
        sharedBannerWidthDp = 0
        sharedBannerUsesFallbackSize = false
        sharedBannerLoaded = false
        sharedBannerLoading = false
        activeBannerOwnerToken = null
        if (old != null) {
            runCatching { (old.parent as? ViewGroup)?.removeView(old) }
            runCatching { old.pause() }
            runCatching { old.destroy() }
        }
    }

    internal fun resetStateForTests(startTimeMs: Long = 0L) {
        initialized.set(false)
        _sdkReady.value = false
        _stats.value = AdSessionStats()
        _bannerState.value = BannerLoadState.IDLE
        _bannerHeightPx.value = 0
        appStartElapsedMs = startTimeMs
        lastFullscreenShownMs = 0L
        transitionCountSinceLastAd = 0
        lastAppOpenShownMs = 0L
        lastBackgroundedElapsedMs = 0L
        cachedInterstitial = null
        cachedInterstitialUnitId = null
        cachedInterstitialLoadedAtMs = 0L
        cachedAppOpenAd = null
        cachedAppOpenLoadedAtMs = 0L
        isLoadingFullscreen = false
        isLoadingAppOpen = false
        loadingFullscreenStartedMs = 0L
        isShowingFullscreen = false
        showingFullscreenStartedMs = 0L
        interstitialRetryAttempts = 0
        appOpenRetryAttempts = 0
        bannerRetryAttempts = 0
        isNetworkAvailable = true
        cancelPendingBannerRetry()
        cancelPendingInterstitialRetry()
        cancelPendingAppOpenRetry()
        hostActivityRef = null
        destroySharedBannerLocked()
    }

    internal fun evaluateLowFrequencyTrigger(
        nowMs: Long = SystemClock.elapsedRealtime(),
        countTransition: Boolean = true
    ): Boolean {
        if (appStartElapsedMs == 0L) {
            appStartElapsedMs = nowMs
        }
        if (isShowingFullscreen) {
            val showingForMs = nowMs - showingFullscreenStartedMs
            if (showingFullscreenStartedMs > 0L && showingForMs > INTERSTITIAL_SHOW_TIMEOUT_MS) {
                Log.w(TAG, "Resetting stale isShowingFullscreen flag after ${showingForMs}ms")
                isShowingFullscreen = false
                showingFullscreenStartedMs = 0L
            } else {
                return false
            }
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

    private fun isCachedInterstitialFresh(targetUnitId: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        cachedInterstitial ?: return false
        if (cachedInterstitialUnitId != targetUnitId) return false
        if (cachedInterstitialLoadedAtMs <= 0L) return true
        val ageMs = nowMs - cachedInterstitialLoadedAtMs
        return ageMs in 0L until INTERSTITIAL_EXPIRY_MS
    }

    fun preloadFullscreenAd(context: Context, onReady: ((Boolean) -> Unit)? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val appContext = context.applicationContext
            mainHandler.post { preloadFullscreenAd(appContext, onReady) }
            return
        }
        val nowMs = SystemClock.elapsedRealtime()
        val targetUnitId = activeInterstitialAdUnitId()
        if (isCachedInterstitialFresh(targetUnitId, nowMs)) {
            onReady?.invoke(true)
            return
        }
        if (cachedInterstitial != null) {
            Log.d(TAG, "Discarding expired or mismatched cached interstitial; reloading fresh ad")
            cachedInterstitial = null
            cachedInterstitialUnitId = null
            cachedInterstitialLoadedAtMs = 0L
        }
        if (isLoadingFullscreen) {
            if (loadingFullscreenStartedMs > 0L && (nowMs - loadingFullscreenStartedMs) > INTERSTITIAL_LOAD_TIMEOUT_MS) {
                Log.w(TAG, "Interstitial load timed out; clearing stuck loading flag and retrying")
                isLoadingFullscreen = false
                loadingFullscreenStartedMs = 0L
            } else {
                onReady?.invoke(false)
                return
            }
        }
        if (!isNetworkAvailable) {
            onReady?.invoke(false)
            return
        }
        isLoadingFullscreen = true
        loadingFullscreenStartedMs = nowMs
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
                        loadingFullscreenStartedMs = 0L
                        interstitialRetryAttempts = 0
                        cancelPendingInterstitialRetry()
                        cachedInterstitial = ad
                        cachedInterstitialUnitId = targetUnitId
                        cachedInterstitialLoadedAtMs = SystemClock.elapsedRealtime()
                        _stats.update { it.copy(interstitialLoads = it.interstitialLoads + 1) }
                        Log.d(TAG, "Interstitial loaded cleanly ($targetUnitId)")
                        onReady?.invoke(true)
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingFullscreen = false
                        loadingFullscreenStartedMs = 0L
                        cachedInterstitial = null
                        cachedInterstitialUnitId = null
                        cachedInterstitialLoadedAtMs = 0L
                        _stats.update { it.copy(interstitialFailures = it.interstitialFailures + 1) }
                        Log.w(
                            TAG,
                            "Interstitial ($targetUnitId) load failed code=${error.code}: ${error.message}"
                        )
                        scheduleInterstitialRetryIfEligible(appContext, error.code)
                        onReady?.invoke(false)
                    }
                }
            )
        }.onFailure { err ->
            Log.e(TAG, "InterstitialAd.load threw for $targetUnitId", err)
        }.isSuccess

        if (!started) {
            isLoadingFullscreen = false
            loadingFullscreenStartedMs = 0L
            onReady?.invoke(false)
        }
    }

    private fun scheduleInterstitialRetryIfEligible(appContext: Context, errorCode: Int) {
        if (!isNetworkAvailable || interstitialRetryAttempts >= MAX_INTERSTITIAL_AUTO_RETRIES) return
        val retryable = errorCode == AdRequest.ERROR_CODE_NETWORK_ERROR ||
            errorCode == AdRequest.ERROR_CODE_INTERNAL_ERROR ||
            errorCode == AdRequest.ERROR_CODE_NO_FILL ||
            errorCode == AdRequest.ERROR_CODE_INVALID_REQUEST
        if (!retryable) return
        val schedule = longArrayOf(15_000L, 25_000L, 40_000L, 60_000L, 90_000L, 120_000L)
        val delayMs = schedule[interstitialRetryAttempts.coerceIn(0, schedule.lastIndex)]
        interstitialRetryAttempts += 1
        cancelPendingInterstitialRetry()
        val runnable = Runnable {
            if (isNetworkAvailable && cachedInterstitial == null && !isLoadingFullscreen) {
                preloadFullscreenAd(appContext)
            }
        }
        pendingInterstitialRetry = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun presentInterstitial(
        activity: Activity,
        interstitial: InterstitialAd,
        nowMs: Long
    ): Boolean {
        val appContext = activity.applicationContext
        val previousShownMs = lastFullscreenShownMs
        val previousTransitionCount = transitionCountSinceLastAd
        cachedInterstitial = null
        cachedInterstitialUnitId = null
        cachedInterstitialLoadedAtMs = 0L
        isShowingFullscreen = true
        showingFullscreenStartedMs = nowMs
        markFullscreenShown(nowMs)
        interstitial.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullscreen = true
                showingFullscreenStartedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Interstitial shown")
            }

            override fun onAdImpression() {
                _stats.update { it.copy(interstitialImpressions = it.interstitialImpressions + 1) }
                Log.d(TAG, "Interstitial impression recorded")
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullscreen = false
                showingFullscreenStartedMs = 0L
                interstitialRetryAttempts = 0
                preloadFullscreenAd(appContext)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                isShowingFullscreen = false
                showingFullscreenStartedMs = 0L
                // Do not burn the 4-minute cooldown when the ad failed to present
                lastFullscreenShownMs = previousShownMs
                transitionCountSinceLastAd = previousTransitionCount
                _stats.update { it.copy(interstitialFailures = it.interstitialFailures + 1) }
                Log.w(TAG, "Interstitial show failed code=${adError.code}: ${adError.message}")
                preloadFullscreenAd(appContext)
            }
        }
        val shown = runCatching {
            interstitial.show(activity)
        }.onFailure { err ->
            Log.e(TAG, "interstitial.show threw", err)
        }.isSuccess
        if (!shown) {
            isShowingFullscreen = false
            showingFullscreenStartedMs = 0L
            lastFullscreenShownMs = previousShownMs
            transitionCountSinceLastAd = previousTransitionCount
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
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val weakAct = WeakReference(activity)
            mainHandler.post {
                weakAct.get()?.let { recordTransitionAndMaybeShow(it, nowMs) }
            }
            return false
        }
        setHostActivity(activity)
        val appContext = activity.applicationContext
        initialize(appContext, nowMs)

        val eligible = evaluateLowFrequencyTrigger(nowMs = nowMs, countTransition = true)
        if (!eligible) {
            if (cachedInterstitial == null && !isLoadingFullscreen && isNetworkAvailable) {
                preloadFullscreenAd(appContext)
            }
            return false
        }

        val targetUnitId = activeInterstitialAdUnitId()
        val interstitial = cachedInterstitial
        if (interstitial != null && isCachedInterstitialFresh(targetUnitId, nowMs)) {
            return presentInterstitial(activity, interstitial, nowMs)
        }

        // User is eligible and ready: reset retry backoff so we immediately fetch a fresh ad
        interstitialRetryAttempts = 0
        cancelPendingInterstitialRetry()
        preloadFullscreenAd(appContext)
        return false
    }

    fun onAppBackgrounded(nowMs: Long = SystemClock.elapsedRealtime()) {
        if (!isShowingFullscreen) {
            lastBackgroundedElapsedMs = nowMs
        }
    }

    internal fun evaluateAppOpenTrigger(
        nowMs: Long = SystemClock.elapsedRealtime(),
        bypassBackgroundDuration: Boolean = false
    ): Boolean {
        if (isShowingFullscreen) return false
        if (lastAppOpenShownMs > 0L && (nowMs - lastAppOpenShownMs) < APP_OPEN_COOLDOWN_MS) {
            return false
        }
        if (!bypassBackgroundDuration) {
            if (lastBackgroundedElapsedMs <= 0L) return false
            if ((nowMs - lastBackgroundedElapsedMs) < APP_OPEN_MIN_BACKGROUND_MS) return false
        }
        return true
    }

    internal fun markAppOpenShown(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastAppOpenShownMs = nowMs
        lastFullscreenShownMs = nowMs
        lastBackgroundedElapsedMs = 0L
    }

    private fun isCachedAppOpenFresh(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        cachedAppOpenAd ?: return false
        if (cachedAppOpenLoadedAtMs <= 0L) return true
        val ageMs = nowMs - cachedAppOpenLoadedAtMs
        return ageMs in 0L until APP_OPEN_EXPIRY_MS
    }

    fun preloadAppOpenAd(context: Context, onReady: ((Boolean) -> Unit)? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val appContext = context.applicationContext
            mainHandler.post { preloadAppOpenAd(appContext, onReady) }
            return
        }
        val nowMs = SystemClock.elapsedRealtime()
        if (isCachedAppOpenFresh(nowMs)) {
            onReady?.invoke(true)
            return
        }
        if (cachedAppOpenAd != null) {
            cachedAppOpenAd = null
            cachedAppOpenLoadedAtMs = 0L
        }
        if (isLoadingAppOpen || !isNetworkAvailable) {
            onReady?.invoke(false)
            return
        }
        isLoadingAppOpen = true
        val appContext = context.applicationContext
        val unitId = activeAppOpenAdUnitId()

        val started = runCatching {
            AppOpenAd.load(
                appContext,
                unitId,
                AdRequest.Builder().build(),
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        isLoadingAppOpen = false
                        appOpenRetryAttempts = 0
                        cancelPendingAppOpenRetry()
                        cachedAppOpenAd = ad
                        cachedAppOpenLoadedAtMs = SystemClock.elapsedRealtime()
                        _stats.update { it.copy(appOpenLoads = it.appOpenLoads + 1) }
                        Log.d(TAG, "App Open ad loaded ($unitId)")
                        onReady?.invoke(true)
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingAppOpen = false
                        cachedAppOpenAd = null
                        cachedAppOpenLoadedAtMs = 0L
                        _stats.update { it.copy(appOpenFailures = it.appOpenFailures + 1) }
                        Log.w(TAG, "App Open ($unitId) failed code=${error.code}: ${error.message}")
                        scheduleAppOpenRetryIfEligible(appContext, error.code)
                        onReady?.invoke(false)
                    }
                }
            )
        }.onFailure { err ->
            Log.e(TAG, "AppOpenAd.load threw for $unitId", err)
        }.isSuccess

        if (!started) {
            isLoadingAppOpen = false
            onReady?.invoke(false)
        }
    }

    private fun scheduleAppOpenRetryIfEligible(appContext: Context, errorCode: Int) {
        if (!isNetworkAvailable || appOpenRetryAttempts >= MAX_APP_OPEN_AUTO_RETRIES) return
        val retryable = errorCode == AdRequest.ERROR_CODE_NETWORK_ERROR ||
            errorCode == AdRequest.ERROR_CODE_INTERNAL_ERROR ||
            errorCode == AdRequest.ERROR_CODE_NO_FILL ||
            errorCode == AdRequest.ERROR_CODE_INVALID_REQUEST
        if (!retryable) return
        val schedule = longArrayOf(20_000L, 45_000L, 90_000L, 120_000L)
        val delayMs = schedule[appOpenRetryAttempts.coerceIn(0, schedule.lastIndex)]
        appOpenRetryAttempts += 1
        cancelPendingAppOpenRetry()
        val runnable = Runnable {
            if (isNetworkAvailable && cachedAppOpenAd == null && !isLoadingAppOpen) {
                preloadAppOpenAd(appContext)
            }
        }
        pendingAppOpenRetry = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun maybeShowAppOpenAd(
        activity: Activity?,
        bypassBackgroundDuration: Boolean = false,
        nowMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            return false
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            val weakAct = WeakReference(activity)
            mainHandler.post {
                weakAct.get()?.let { maybeShowAppOpenAd(it, bypassBackgroundDuration, nowMs) }
            }
            return false
        }
        setHostActivity(activity)
        val appContext = activity.applicationContext
        initialize(appContext, nowMs)

        if (!evaluateAppOpenTrigger(nowMs = nowMs, bypassBackgroundDuration = bypassBackgroundDuration)) {
            if (cachedAppOpenAd == null && !isLoadingAppOpen && isNetworkAvailable) {
                preloadAppOpenAd(appContext)
            }
            return false
        }

        val ad = cachedAppOpenAd
        if (ad == null || !isCachedAppOpenFresh(nowMs)) {
            preloadAppOpenAd(appContext)
            return false
        }

        val previousShownMs = lastAppOpenShownMs
        cachedAppOpenAd = null
        cachedAppOpenLoadedAtMs = 0L
        isShowingFullscreen = true
        showingFullscreenStartedMs = nowMs
        markAppOpenShown(nowMs)

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullscreen = true
                showingFullscreenStartedMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "App Open ad shown")
            }

            override fun onAdImpression() {
                _stats.update { it.copy(appOpenImpressions = it.appOpenImpressions + 1) }
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullscreen = false
                showingFullscreenStartedMs = 0L
                appOpenRetryAttempts = 0
                preloadAppOpenAd(appContext)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                isShowingFullscreen = false
                showingFullscreenStartedMs = 0L
                lastAppOpenShownMs = previousShownMs
                _stats.update { it.copy(appOpenFailures = it.appOpenFailures + 1) }
                Log.w(TAG, "App Open show failed code=${adError.code}: ${adError.message}")
                preloadAppOpenAd(appContext)
            }
        }

        val shown = runCatching { ad.show(activity) }.onFailure { err ->
            Log.e(TAG, "AppOpenAd.show threw", err)
        }.isSuccess
        if (!shown) {
            isShowingFullscreen = false
            showingFullscreenStartedMs = 0L
            lastAppOpenShownMs = previousShownMs
            _stats.update { it.copy(appOpenFailures = it.appOpenFailures + 1) }
            preloadAppOpenAd(appContext)
        }
        return shown
    }
}
