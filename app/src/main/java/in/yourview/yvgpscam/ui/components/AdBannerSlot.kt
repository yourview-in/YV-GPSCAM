package `in`.yourview.yvgpscam.ui.components

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import `in`.yourview.yvgpscam.ads.AppAdManager
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily

object AdSlotConfig {
    const val AD_SLOT_ENABLED = true
    const val ADMOB_APP_ID = AppAdManager.ADMOB_APP_ID
    const val BANNER_AD_UNIT_ID = AppAdManager.BANNER_AD_UNIT_ID
    const val INTERSTITIAL_AD_UNIT_ID = AppAdManager.INTERSTITIAL_AD_UNIT_ID
    const val TEST_BANNER_AD_UNIT_ID = AppAdManager.TEST_BANNER_AD_UNIT_ID
    const val TEST_INTERSTITIAL_AD_UNIT_ID = AppAdManager.TEST_INTERSTITIAL_AD_UNIT_ID
}

internal fun resolveFallbackBannerHeightDp(widthDp: Int): Dp = when {
    widthDp >= 728 -> 90.dp
    widthDp >= 468 -> 60.dp
    else -> 50.dp
}

/**
 * Full-width anchored adaptive banner container docked in its own dedicated layout row
 * so it never overlaps app buttons, shutter controls, FABs, or navigation bars.
 */
@Composable
fun AdBannerSlot(
    placementId: String,
    modifier: Modifier = Modifier,
    includeNavigationBarsPadding: Boolean = false,
    darkSurface: Boolean = false
) {
    if (!AdSlotConfig.AD_SLOT_ENABLED) {
        return
    }

    val context = LocalContext.current
    val hostContext = remember(context) { context.findActivity() ?: context }
    val density = LocalDensity.current
    val isInspectionMode = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAdsSdkReady by AppAdManager.sdkReady.collectAsStateWithLifecycle()
    val useTestAds by AppAdManager.useTestAds.collectAsStateWithLifecycle()
    val activeBannerUnitId = AppAdManager.activeBannerAdUnitId(useTestAds)

    val containerBg = if (darkSurface) {
        Color(0xFF0A0D12)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val dividerColor = if (darkSurface) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }
    val subtleTextColor = if (darkSurface) {
        Color.White.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (includeNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .background(containerBg)
            .testTag("ad_banner_slot_$placementId")
    ) {
        val availableWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adaptiveSize = remember(hostContext, availableWidthDp, isInspectionMode) {
            if (isInspectionMode) {
                null
            } else {
                runCatching {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(hostContext, availableWidthDp)
                }.getOrNull()
            }
        }
        val measuredHeightDp = remember(adaptiveSize, hostContext, density, availableWidthDp) {
            val px = runCatching { adaptiveSize?.getHeightInPixels(hostContext) ?: 0 }.getOrDefault(0)
            if (px > 0) {
                with(density) { px.toDp() }.coerceIn(50.dp, 90.dp)
            } else {
                resolveFallbackBannerHeightDp(availableWidthDp)
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.8.dp, color = dividerColor)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(measuredHeightDp),
                contentAlignment = Alignment.Center
            ) {
                if (!isInspectionMode && adaptiveSize != null && isAdsSdkReady) {
                    key(placementId, availableWidthDp, activeBannerUnitId) {
                        var adViewRef by remember { mutableStateOf<AdView?>(null) }
                        var disposed by remember { mutableStateOf(false) }
                        val retryHandler = remember { Handler(Looper.getMainLooper()) }

                        DisposableEffect(lifecycleOwner) {
                            disposed = false
                            val observer = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_RESUME -> runCatching { adViewRef?.resume() }
                                    Lifecycle.Event.ON_PAUSE -> runCatching { adViewRef?.pause() }
                                    else -> Unit
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose {
                                disposed = true
                                retryHandler.removeCallbacksAndMessages(null)
                                lifecycleOwner.lifecycle.removeObserver(observer)
                                runCatching { adViewRef?.pause() }
                                runCatching { adViewRef?.destroy() }
                                adViewRef = null
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                val viewContext = ctx.findActivity() ?: hostContext
                                runCatching {
                                    var retryAttempts = 0
                                    AdView(viewContext).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT
                                        )
                                        setAdSize(adaptiveSize)
                                        adUnitId = activeBannerUnitId
                                        adListener = object : AdListener() {
                                            override fun onAdLoaded() {
                                                AppAdManager.recordBannerLoaded()
                                            }

                                            override fun onAdImpression() {
                                                AppAdManager.recordBannerImpression()
                                            }

                                            override fun onAdFailedToLoad(error: LoadAdError) {
                                                AppAdManager.recordBannerFailure()
                                                Log.w(
                                                    "AdBannerSlot",
                                                    "Banner ($placementId, $activeBannerUnitId) load failed code=${error.code}: ${error.message}"
                                                )
                                                if (!disposed && retryAttempts < 3) {
                                                    retryAttempts += 1
                                                    val delayMs = retryAttempts * 15_000L
                                                    retryHandler.postDelayed({
                                                        if (!disposed && adViewRef === this@apply) {
                                                            runCatching {
                                                                loadAd(AdRequest.Builder().build())
                                                            }
                                                        }
                                                    }, delayMs)
                                                }
                                            }
                                        }
                                        loadAd(AdRequest.Builder().build())
                                    }.also { created ->
                                        adViewRef = created
                                    }
                                }.getOrElse {
                                    android.view.View(viewContext)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (isInspectionMode) {
                    Text(
                        text = if (useTestAds) "AdMob Test Banner" else "AdMob Banner",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = subtleTextColor
                    )
                }
            }
        }
    }
}
