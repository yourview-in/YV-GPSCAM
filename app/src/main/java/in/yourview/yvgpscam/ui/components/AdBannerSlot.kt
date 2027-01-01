package `in`.yourview.yvgpscam.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.yourview.yvgpscam.ads.AppAdManager
import `in`.yourview.yvgpscam.ads.BannerLoadState
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor

object AdSlotConfig {
    const val AD_SLOT_ENABLED = true
    const val ADMOB_APP_ID = AppAdManager.ADMOB_APP_ID
    const val BANNER_AD_UNIT_ID = AppAdManager.BANNER_AD_UNIT_ID
    const val INTERSTITIAL_AD_UNIT_ID = AppAdManager.INTERSTITIAL_AD_UNIT_ID
    const val NATIVE_AD_UNIT_ID = AppAdManager.NATIVE_AD_UNIT_ID
    const val APP_OPEN_AD_UNIT_ID = AppAdManager.APP_OPEN_AD_UNIT_ID
}

/**
 * Allows overlaying screens (such as WelcomeScreen) to own the warm shared banner AdView
 * without hidden screens underneath (such as CameraScreen) stealing it during frame 0.
 */
val LocalBannerSlotActive = compositionLocalOf { true }

internal fun resolveFallbackBannerHeightDp(widthDp: Int): Dp = when {
    widthDp >= 728 -> 90.dp
    widthDp >= 468 -> 60.dp
    else -> 50.dp
}

/**
 * Full-width auto-adapting anchored adaptive banner slot backed by AppAdManager's
 * warm shared AdView pool.
 *
 * - Occupies its own dedicated layout row so it never overlaps buttons, shutter controls, or nav bars.
 * - Adapts seamlessly to the full available width on phones, foldables, and tablets.
 * - Smoothly reuses the live loaded banner across screen transitions to eliminate blank flashes
 *   and Chromium WebView recreation jank.
 * - Shows a calm, honest non-interactive placeholder while loading or waiting for connectivity
 *   so the space never looks like a broken empty void.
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
    val hostActivity = remember(context) { context.findActivity() }
    val density = LocalDensity.current
    val isInspectionMode = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isAdsSdkReady by AppAdManager.sdkReady.collectAsStateWithLifecycle()
    val bannerState by AppAdManager.bannerState.collectAsStateWithLifecycle()
    val bannerHeightPx by AppAdManager.bannerHeightPx.collectAsStateWithLifecycle()
    val isSlotActive = LocalBannerSlotActive.current

    val ownerToken = remember(placementId) { "${placementId}_${UUID.randomUUID()}" }
    var hostFrameRef by remember(ownerToken) { mutableStateOf<FrameLayout?>(null) }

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
        Color.White.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    }
    val indicatorColor = when (bannerState) {
        BannerLoadState.OFFLINE -> Color(0xFFF5B800).copy(alpha = 0.75f)
        BannerLoadState.RETRYING -> Color(0xFF38BDF8).copy(alpha = 0.65f)
        else -> subtleTextColor.copy(alpha = 0.5f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (includeNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .background(containerBg)
            .animateContentSize()
            .testTag("ad_banner_slot_$placementId")
    ) {
        val fullWidthDp = floor(maxWidth.value.toDouble()).toInt()
        val hasValidWidth = fullWidthDp >= 200
        val effectiveWidthDp = fullWidthDp.coerceAtLeast(200)

        val targetHeightDp = remember(bannerState, bannerHeightPx, density, effectiveWidthDp) {
            if (bannerState == BannerLoadState.LOADED && bannerHeightPx > 0) {
                with(density) { ceil(bannerHeightPx.toDouble()).toInt().toDp() }.coerceAtLeast(50.dp)
            } else {
                val fallback = resolveFallbackBannerHeightDp(effectiveWidthDp)
                if (bannerHeightPx > 0 && bannerState == BannerLoadState.LOADING) {
                    with(density) { ceil(bannerHeightPx.toDouble()).toInt().toDp() }.coerceAtLeast(fallback)
                } else {
                    50.dp
                }
            }
        }

        // Attach/re-adapt only when this slot is active and SDK/activity/width/frame changes
        LaunchedEffect(isSlotActive, isAdsSdkReady, hostActivity, hasValidWidth, effectiveWidthDp, hostFrameRef, ownerToken) {
            val host = hostFrameRef
            if (isSlotActive && !isInspectionMode && isAdsSdkReady && hostActivity != null && hasValidWidth && host != null) {
                AppAdManager.attachBannerToContainer(
                    container = host,
                    ownerToken = ownerToken,
                    activity = hostActivity,
                    requestedWidthDp = effectiveWidthDp
                )
            }
        }

        DisposableEffect(lifecycleOwner, ownerToken) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> AppAdManager.resumeActiveBanner()
                    Lifecycle.Event.ON_PAUSE -> AppAdManager.pauseActiveBanner()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                AppAdManager.detachBannerOwner(ownerToken, hostFrameRef)
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.8.dp, color = dividerColor)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = targetHeightDp),
                contentAlignment = Alignment.Center
            ) {
                if (!isInspectionMode && bannerState != BannerLoadState.LOADED) {
                    val statusText = when (bannerState) {
                        BannerLoadState.OFFLINE -> "Waiting for internet connection"
                        BannerLoadState.RETRYING -> "Reconnecting ad space…"
                        BannerLoadState.LOADING, BannerLoadState.IDLE -> "Loading banner…"
                        BannerLoadState.LOADED -> ""
                    }
                    if (statusText.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(indicatorColor)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = statusText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = subtleTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (isInspectionMode) {
                    Text(
                        text = "AdMob Banner",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = subtleTextColor
                    )
                }

                if (isSlotActive && !isInspectionMode && isAdsSdkReady && hostActivity != null && hasValidWidth) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                )
                                hostFrameRef = this
                            }
                        },
                        update = { frame ->
                            if (hostFrameRef !== frame) {
                                hostFrameRef = frame
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                    )
                }
            }
        }
    }
}
