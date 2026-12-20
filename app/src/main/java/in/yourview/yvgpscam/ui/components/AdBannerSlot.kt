package `in`.yourview.yvgpscam.ui.components

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald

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
 * Anchored adaptive banner container docked in its own dedicated layout row so it never
 * overlaps app buttons, shutter controls, FABs, or navigation bars.
 *
 * Includes a sleek end-docked collapse/expand arrow button that lets the user temporarily
 * minimize the banner into a slim bar showing live verified ad impression counts.
 * While minimized, the AdView is paused (never rendered off-screen or at 0px alpha) to
 * comply strictly with Google AdMob Invalid Traffic policies.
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
    val isCollapsed by AppAdManager.isBannerCollapsed.collectAsStateWithLifecycle()
    val adStats by AppAdManager.stats.collectAsStateWithLifecycle()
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
    val arrowTint = if (darkSurface) Color.White else MaterialTheme.colorScheme.onSurface

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (includeNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .background(containerBg)
            .testTag("ad_banner_slot_$placementId")
    ) {
        val availableWidthDp = maxWidth.value.toInt().coerceAtLeast(280)
        // Reserve 48.dp strictly for the collapse/expand arrow button so it never overlays the ad creative
        val adAreaWidthDp = (availableWidthDp - 48).coerceAtLeast(220)
        val adaptiveSize = remember(hostContext, adAreaWidthDp, isInspectionMode) {
            if (isInspectionMode) {
                null
            } else {
                runCatching {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(hostContext, adAreaWidthDp)
                }.getOrNull()
            }
        }
        val measuredHeightDp = remember(adaptiveSize, hostContext, density, adAreaWidthDp) {
            val px = runCatching { adaptiveSize?.getHeightInPixels(hostContext) ?: 0 }.getOrDefault(0)
            if (px > 0) {
                with(density) { px.toDp() }.coerceIn(50.dp, 90.dp)
            } else {
                resolveFallbackBannerHeightDp(adAreaWidthDp)
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.8.dp, color = dividerColor)
            AnimatedContent(
                targetState = isCollapsed,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "adBannerCollapse"
            ) { collapsed ->
                if (collapsed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable { AppAdManager.toggleBannerCollapsed() }
                            .padding(start = 12.dp, end = 4.dp)
                            .testTag("ad_banner_collapsed_bar_$placementId"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = (if (useTestAds) TelemetryEmerald else ShutterGold).copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (useTestAds) "TEST AD" else "AD",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (useTestAds) TelemetryEmerald else ShutterGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Banner minimized · Impr ${adStats.totalImpressions}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = subtleTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { AppAdManager.toggleBannerCollapsed() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ad_banner_toggle_arrow_$placementId")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Show banner ad",
                                tint = arrowTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(measuredHeightDp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(measuredHeightDp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isInspectionMode && adaptiveSize != null && isAdsSdkReady) {
                                key(placementId, adAreaWidthDp, activeBannerUnitId) {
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

                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(measuredHeightDp),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = { AppAdManager.toggleBannerCollapsed() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("ad_banner_toggle_arrow_$placementId")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Hide banner ad",
                                    tint = arrowTint.copy(alpha = 0.8f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
