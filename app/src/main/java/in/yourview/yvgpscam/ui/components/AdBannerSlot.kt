package `in`.yourview.yvgpscam.ui.components

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlin.math.floor

object AdSlotConfig {
    const val AD_SLOT_ENABLED = true
    const val ADMOB_APP_ID = AppAdManager.ADMOB_APP_ID
    const val BANNER_AD_UNIT_ID = AppAdManager.BANNER_AD_UNIT_ID
    const val INTERSTITIAL_AD_UNIT_ID = AppAdManager.INTERSTITIAL_AD_UNIT_ID
}

internal fun resolveFallbackBannerHeightDp(widthDp: Int): Dp = when {
    widthDp >= 728 -> 90.dp
    widthDp >= 468 -> 60.dp
    else -> 50.dp
}

private fun isRetryableBannerError(errorCode: Int): Boolean = when (errorCode) {
    AdRequest.ERROR_CODE_INTERNAL_ERROR,
    AdRequest.ERROR_CODE_NETWORK_ERROR,
    AdRequest.ERROR_CODE_NO_FILL -> true
    else -> false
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
    val activeBannerUnitId = AppAdManager.activeBannerAdUnitId()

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
        val rawWidthDp = floor(maxWidth.value.toDouble()).toInt()
        val hasValidWidth = rawWidthDp >= 200
        // Round down to 8dp buckets so minor rounding/insets jitter never destroys a loading AdView
        // and the requested AdSize width never exceeds the measured container width.
        val widthBucketDp = (rawWidthDp / 8) * 8
        val adaptiveSize = remember(hostContext, widthBucketDp, hasValidWidth, isInspectionMode) {
            if (isInspectionMode || !hasValidWidth) {
                null
            } else {
                runCatching {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(hostContext, widthBucketDp)
                }.onFailure { err ->
                    Log.e("AdBannerSlot", "Failed to compute adaptive size for $widthBucketDp dp", err)
                }.getOrNull()
            }
        }
        val measuredHeightDp = remember(adaptiveSize, hostContext, density, widthBucketDp) {
            val px = runCatching { adaptiveSize?.getHeightInPixels(hostContext) ?: 0 }.getOrDefault(0)
            if (px > 0) {
                with(density) { ceil(px.toDouble()).toInt().toDp() }.coerceAtLeast(50.dp)
            } else {
                resolveFallbackBannerHeightDp(widthBucketDp)
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.8.dp, color = dividerColor)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = measuredHeightDp),
                contentAlignment = Alignment.Center
            ) {
                if (!isInspectionMode && adaptiveSize != null && isAdsSdkReady) {
                    key(placementId, widthBucketDp, activeBannerUnitId) {
                        var adViewRef by remember { mutableStateOf<AdView?>(null) }
                        val isDisposed = remember { AtomicBoolean(false) }
                        val retryHandler = remember { Handler(Looper.getMainLooper()) }

                        DisposableEffect(lifecycleOwner) {
                            isDisposed.set(false)
                            val observer = LifecycleEventObserver { _, event ->
                                when (event) {
                                    Lifecycle.Event.ON_RESUME -> runCatching { adViewRef?.resume() }
                                    Lifecycle.Event.ON_PAUSE -> runCatching { adViewRef?.pause() }
                                    else -> Unit
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose {
                                isDisposed.set(true)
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
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT
                                        )
                                        setAdSize(adaptiveSize)
                                        adUnitId = activeBannerUnitId
                                        adListener = object : AdListener() {
                                            override fun onAdLoaded() {
                                                Log.d("AdBannerSlot", "Banner loaded ($placementId, $widthBucketDp dp)")
                                                AppAdManager.recordBannerLoaded()
                                            }

                                            override fun onAdImpression() {
                                                AppAdManager.recordBannerImpression()
                                            }

                                            override fun onAdFailedToLoad(error: LoadAdError) {
                                                val detail = "code=${error.code} (${error.domain}): ${error.message}"
                                                AppAdManager.recordBannerFailure(detail)
                                                Log.w(
                                                    "AdBannerSlot",
                                                    "Banner ($placementId, $activeBannerUnitId, ${widthBucketDp}dp) failed $detail"
                                                )
                                                if (
                                                    !isDisposed.get() &&
                                                    isRetryableBannerError(error.code) &&
                                                    retryAttempts < 2
                                                ) {
                                                    retryAttempts += 1
                                                    val delayMs = retryAttempts * 30_000L
                                                    retryHandler.postDelayed({
                                                        if (!isDisposed.get() && adViewRef === this@apply) {
                                                            runCatching {
                                                                loadAd(AdRequest.Builder().build())
                                                            }.onFailure { retryErr ->
                                                                Log.e("AdBannerSlot", "Banner retry failed ($placementId)", retryErr)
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
                                }.getOrElse { err ->
                                    Log.e("AdBannerSlot", "Failed to create AdView ($placementId, $activeBannerUnitId)", err)
                                    AppAdManager.recordBannerFailure(err.message ?: err.javaClass.simpleName)
                                    android.view.View(viewContext)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight()
                        )
                    }
                } else if (isInspectionMode) {
                    Text(
                        text = "AdMob Banner",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = subtleTextColor
                    )
                }
            }
        }
    }
}
