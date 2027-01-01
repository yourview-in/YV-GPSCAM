package `in`.yourview.yvgpscam.ui.components

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import `in`.yourview.yvgpscam.ads.AppAdManager
import `in`.yourview.yvgpscam.ui.theme.ShutterGold

/**
 * Play-compliant Material 3 inline Native Ad card backed by AdMob [NativeAdView].
 *
 * - Always displays a clear "AD" attribution badge and distinct CTA button.
 * - Uses [AppAdManager.NATIVE_AD_UNIT_ID] and reports load/impression/failure telemetry.
 * - Collapses cleanly when offline, loading, or unfilled so there is never an empty void.
 * - Releases the underlying [NativeAd] reliably on dispose to prevent leaks.
 */
@Composable
fun NativeAdCard(
    placementId: String,
    modifier: Modifier = Modifier
) {
    if (!AdSlotConfig.AD_SLOT_ENABLED) {
        return
    }
    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val isAdsSdkReady by AppAdManager.sdkReady.collectAsStateWithLifecycle()

    var loadedNativeAd by remember(placementId) { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(placementId, isAdsSdkReady, isInspectionMode) {
        if (isInspectionMode || !isAdsSdkReady || !AppAdManager.canRequestAds()) {
            onDispose {
                loadedNativeAd?.destroy()
                loadedNativeAd = null
            }
        } else {
            var disposed = false
            val unitId = AppAdManager.activeNativeAdUnitId()
            val loader = runCatching {
                AdLoader.Builder(context, unitId)
                    .forNativeAd { ad ->
                        if (disposed) {
                            ad.destroy()
                            return@forNativeAd
                        }
                        val previous = loadedNativeAd
                        loadedNativeAd = ad
                        previous?.destroy()
                        AppAdManager.recordNativeLoaded()
                    }
                    .withAdListener(object : AdListener() {
                        override fun onAdImpression() {
                            AppAdManager.recordNativeImpression()
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            AppAdManager.recordNativeFailure(
                                "code=${error.code} (${error.domain}): ${error.message}"
                            )
                        }
                    })
                    .withNativeAdOptions(
                        NativeAdOptions.Builder()
                            .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                            .build()
                    )
                    .build()
            }.getOrNull()

            runCatching {
                loader?.loadAd(AdRequest.Builder().build())
            }

            onDispose {
                disposed = true
                loadedNativeAd?.destroy()
                loadedNativeAd = null
            }
        }
    }

    val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val outlineColor = MaterialTheme.colorScheme.outline.toArgb()
    val accentGold = ShutterGold.toArgb()

    AnimatedVisibility(
        visible = loadedNativeAd != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("native_ad_card_$placementId")
    ) {
        val activeAd = loadedNativeAd ?: return@AnimatedVisibility
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            AndroidView(
                factory = { ctx ->
                    buildCompactNativeAdView(
                        context = ctx,
                        surfaceColor = surfaceColor,
                        onSurfaceColor = onSurfaceColor,
                        secondaryTextColor = secondaryTextColor,
                        outlineColor = outlineColor,
                        accentGold = accentGold
                    )
                },
                update = { adView ->
                    bindNativeAdToView(adView, activeAd)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            )
        }
    }
}

private fun dp(context: Context, value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

private fun buildCompactNativeAdView(
    context: Context,
    surfaceColor: Int,
    onSurfaceColor: Int,
    secondaryTextColor: Int,
    outlineColor: Int,
    accentGold: Int
): NativeAdView {
    val adView = NativeAdView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        background = GradientDrawable().apply {
            setColor(surfaceColor)
            cornerRadius = dp(context, 16f).toFloat()
            setStroke(dp(context, 1f).coerceAtLeast(1), outlineColor)
        }
    }

    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = dp(context, 12f)
        setPadding(pad, pad, pad, pad)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    // Top row: Icon + Badge + Headline / Advertiser
    val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    val iconView = ImageView(context).apply {
        id = View.generateViewId()
        scaleType = ImageView.ScaleType.CENTER_CROP
        layoutParams = LinearLayout.LayoutParams(dp(context, 42f), dp(context, 42f)).apply {
            marginEnd = dp(context, 10f)
        }
    }

    val titleColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    val badgeAndTitleRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val adBadge = TextView(context).apply {
        text = "AD"
        setTextColor(AndroidColor.rgb(20, 22, 25))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(context, 5f), dp(context, 1f), dp(context, 5f), dp(context, 1f))
        background = GradientDrawable().apply {
            setColor(accentGold)
            cornerRadius = dp(context, 4f).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = dp(context, 6f)
        }
    }

    val headlineView = TextView(context).apply {
        id = View.generateViewId()
        setTextColor(onSurfaceColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    badgeAndTitleRow.addView(adBadge)
    badgeAndTitleRow.addView(headlineView)

    val advertiserView = TextView(context).apply {
        id = View.generateViewId()
        setTextColor(secondaryTextColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    titleColumn.addView(badgeAndTitleRow)
    titleColumn.addView(advertiserView)

    headerRow.addView(iconView)
    headerRow.addView(titleColumn)

    val bodyView = TextView(context).apply {
        id = View.generateViewId()
        setTextColor(secondaryTextColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(context, 8f)
        }
    }

    val ctaButton = Button(context).apply {
        id = View.generateViewId()
        isAllCaps = false
        setTextColor(AndroidColor.rgb(20, 22, 25))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        minHeight = dp(context, 40f)
        minimumHeight = dp(context, 40f)
        background = GradientDrawable().apply {
            setColor(accentGold)
            cornerRadius = dp(context, 10f).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(context, 40f)
        ).apply {
            topMargin = dp(context, 10f)
        }
    }

    root.addView(headerRow)
    root.addView(bodyView)
    root.addView(ctaButton)
    adView.addView(root)

    adView.iconView = iconView
    adView.headlineView = headlineView
    adView.advertiserView = advertiserView
    adView.bodyView = bodyView
    adView.callToActionView = ctaButton

    return adView
}

private fun bindNativeAdToView(adView: NativeAdView, nativeAd: NativeAd) {
    (adView.headlineView as? TextView)?.text = nativeAd.headline.orEmpty()

    val iconDrawable = nativeAd.icon?.drawable
    val iconView = adView.iconView as? ImageView
    if (iconDrawable != null && iconView != null) {
        iconView.setImageDrawable(iconDrawable)
        iconView.visibility = View.VISIBLE
    } else {
        iconView?.visibility = View.GONE
    }

    val advertiserView = adView.advertiserView as? TextView
    val advertiser = nativeAd.advertiser
    if (!advertiser.isNullOrBlank() && advertiserView != null) {
        advertiserView.text = advertiser
        advertiserView.visibility = View.VISIBLE
    } else {
        advertiserView?.visibility = View.GONE
    }

    val bodyView = adView.bodyView as? TextView
    val body = nativeAd.body
    if (!body.isNullOrBlank() && bodyView != null) {
        bodyView.text = body
        bodyView.visibility = View.VISIBLE
    } else {
        bodyView?.visibility = View.GONE
    }

    val ctaButton = adView.callToActionView as? Button
    val cta = nativeAd.callToAction
    if (!cta.isNullOrBlank() && ctaButton != null) {
        ctaButton.text = cta
        ctaButton.visibility = View.VISIBLE
    } else {
        ctaButton?.visibility = View.GONE
    }

    adView.setNativeAd(nativeAd)
}
