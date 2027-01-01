package `in`.yourview.yvgpscam.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import `in`.yourview.yvgpscam.R
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampFont
import `in`.yourview.yvgpscam.data.model.StampLayoutTemplate
import `in`.yourview.yvgpscam.data.model.StampPosition
import `in`.yourview.yvgpscam.data.model.StampTemplate
import `in`.yourview.yvgpscam.util.QrCodeHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class PhotoStampRenderer(private val context: Context) {

    private val typefaceCache = ConcurrentHashMap<Int, Typeface>()
    private val boldTypefaceCache = ConcurrentHashMap<Typeface, Typeface>()
    private val timeOnlyFormat = ThreadLocal.withInitial { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    private val dateFullFormat = ThreadLocal.withInitial { SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()) }
    private val travelDateFormat = ThreadLocal.withInitial { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    private val scratchMatrix = ThreadLocal.withInitial { android.graphics.Matrix() }
    private val scratchBitmapPaint = ThreadLocal.withInitial {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    fun stampBitmap(
        source: Bitmap,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?,
        capturedAtMillis: Long = System.currentTimeMillis(),
        isFrontCamera: Boolean = false,
        deviceOrientationDegrees: Int = 0,
        mutateInPlace: Boolean = false
    ): Bitmap {
        val output = if (mutateInPlace && source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
                ?: Bitmap.createBitmap(
                    source.width.coerceAtLeast(1),
                    source.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                ).also { Canvas(it).drawBitmap(source, 0f, 0f, null) }
        }
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()
        val shortEdge = min(w, h)
        val outerMargin = shortEdge * 0.028f

        val layout = prepareStampCardLayout(
            frameWidth = w,
            frameHeight = h,
            telemetry = telemetry,
            config = config,
            miniMapBitmap = miniMapBitmap,
            capturedAtMillis = capturedAtMillis
        )

        val cardLeft = when (config.stampPosition) {
            StampPosition.TOP_LEFT, StampPosition.BOTTOM_LEFT -> outerMargin
            StampPosition.TOP_RIGHT, StampPosition.BOTTOM_RIGHT -> (w - outerMargin - layout.cardWidth).coerceAtLeast(outerMargin)
            StampPosition.TOP_CENTER, StampPosition.BOTTOM_CENTER -> ((w - layout.cardWidth) / 2f).coerceAtLeast(outerMargin)
        }

        val cardTop = when (config.stampPosition) {
            StampPosition.TOP_LEFT, StampPosition.TOP_CENTER, StampPosition.TOP_RIGHT -> outerMargin
            StampPosition.BOTTOM_LEFT, StampPosition.BOTTOM_CENTER, StampPosition.BOTTOM_RIGHT ->
                (h - outerMargin - layout.cardHeight).coerceAtLeast(outerMargin)
        }

        drawStampCardOnCanvas(
            canvas = canvas,
            cardLeft = cardLeft,
            cardTop = cardTop,
            layout = layout,
            telemetry = telemetry,
            config = config,
            isFrontCamera = isFrontCamera
        )

        return output
    }

    /**
     * Renders the stamp card onto a tightly sized transparent ARGB_8888 bitmap
     * suitable for Media3 video overlay compositing.
     */
    fun renderStampCardOnly(
        frameWidth: Int,
        frameHeight: Int,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?,
        capturedAtMillis: Long = System.currentTimeMillis(),
        isFrontCamera: Boolean = false
    ): Bitmap {
        val safeW = frameWidth.coerceAtLeast(480).toFloat()
        val safeH = frameHeight.coerceAtLeast(480).toFloat()
        val layout = prepareStampCardLayout(
            frameWidth = safeW,
            frameHeight = safeH,
            telemetry = telemetry,
            config = config,
            miniMapBitmap = miniMapBitmap,
            capturedAtMillis = capturedAtMillis
        )
        val outW = kotlin.math.ceil(layout.cardWidth.toDouble()).toInt().coerceAtLeast(16)
        val outH = kotlin.math.ceil(layout.cardHeight.toDouble()).toInt().coerceAtLeast(16)
        val cardBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        cardBitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(cardBitmap)
        drawStampCardOnCanvas(
            canvas = canvas,
            cardLeft = 0f,
            cardTop = 0f,
            layout = layout,
            telemetry = telemetry,
            config = config,
            isFrontCamera = isFrontCamera
        )
        return cardBitmap
    }

    private fun prepareStampCardLayout(
        frameWidth: Float,
        frameHeight: Float,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?,
        capturedAtMillis: Long
    ): PreparedStampCardLayout {
        val shortEdge = min(frameWidth, frameHeight)
        val baseScale = (shortEdge / 1080f).coerceAtLeast(0.45f) * config.stampSize.scaleFactor
        val outerMargin = shortEdge * 0.028f

        val typefacePrimary = loadTypeface(config.stampFont)
        val typefaceBold = boldTypefaceCache.getOrPut(typefacePrimary) {
            Typeface.create(typefacePrimary, Typeface.BOLD)
        }
        val typefaceMono = loadFontCached(R.font.jetbrains_mono) ?: Typeface.MONOSPACE

        val accentInt = config.accentColor.argbInt
        val isLight = config.template == StampTemplate.CLASSIC_WHITE ||
            config.layoutTemplate == StampLayoutTemplate.CLASSIC ||
            config.layoutTemplate == StampLayoutTemplate.POSTCARD_TRAVEL
        val alphaInt = (config.stampOpacity.coerceIn(0.35f, 1.0f) * 255f).roundToInt().coerceIn(110, 255)
        val foregroundAlphaInt = (config.stampOpacity.coerceIn(0.35f, 1.0f).coerceAtLeast(0.65f) * 255f)
            .roundToInt().coerceIn(140, 255)
        val logoAlphaInt = (config.logoOpacity.coerceIn(0.25f, 1.0f) * 255f).roundToInt().coerceIn(64, 255)

        val cardBgColor = when {
            config.layoutTemplate == StampLayoutTemplate.POSTCARD_TRAVEL -> Color.argb(alphaInt, 250, 246, 238)
            isLight -> Color.argb(alphaInt, 246, 249, 251)
            config.layoutTemplate == StampLayoutTemplate.CONSTRUCTION_LOG -> Color.argb((alphaInt * 0.92f).roundToInt().coerceAtLeast(120), 16, 19, 24)
            config.layoutTemplate == StampLayoutTemplate.FIELD_GRID -> Color.argb((alphaInt * 0.90f).roundToInt().coerceAtLeast(115), 10, 18, 25)
            config.layoutTemplate == StampLayoutTemplate.WEATHER_STATION -> Color.argb((alphaInt * 0.90f).roundToInt().coerceAtLeast(115), 12, 24, 38)
            config.layoutTemplate == StampLayoutTemplate.SPLIT_GLASS || config.template == StampTemplate.GLASS_FROST ->
                Color.argb((alphaInt * 0.80f).roundToInt().coerceAtLeast(100), 20, 35, 48)
            config.layoutTemplate == StampLayoutTemplate.MINIMAL_BANNER || config.template == StampTemplate.MINIMAL_BAR ->
                Color.argb((alphaInt * 0.82f).roundToInt().coerceAtLeast(100), 7, 11, 15)
            config.template == StampTemplate.GOLD_PRESTIGE -> Color.argb((alphaInt * 0.92f).roundToInt().coerceAtLeast(120), 11, 13, 17)
            config.template == StampTemplate.CORNER_BADGE -> Color.argb(alphaInt, 13, 20, 26)
            else -> Color.argb((alphaInt * 0.86f).roundToInt().coerceAtLeast(110), 11, 14, 18)
        }
        val titleTextColor = if (isLight) {
            Color.argb(foregroundAlphaInt, 14, 23, 28)
        } else {
            Color.argb(foregroundAlphaInt, 247, 250, 252)
        }
        val bodyTextColor = if (isLight) {
            Color.argb(foregroundAlphaInt, 55, 72, 86)
        } else {
            Color.argb(foregroundAlphaInt, 208, 220, 229)
        }

        val maxCardWidth = when {
            config.template == StampTemplate.CORNER_BADGE -> (frameWidth - outerMargin * 2f) * 0.78f
            config.template == StampTemplate.MINIMAL_BAR ||
                config.layoutTemplate == StampLayoutTemplate.MINIMAL_BANNER ->
                frameWidth - outerMargin * 2f
            else -> min(frameWidth - outerMargin * 2f, shortEdge * 0.98f * config.stampSize.scaleFactor.coerceAtMost(1.04f))
        }

        val cardPadding = 20f * baseScale
        val cornerRadius = 22f * baseScale

        val useQrPanel = config.layoutTemplate == StampLayoutTemplate.SCAN_LOCATION
        val useCompassPanel = config.layoutTemplate == StampLayoutTemplate.NAVIGATIONAL_COMPASS

        val qrBitmap = if (useQrPanel) {
            val url = QrCodeHelper.buildLocationQrUrl(telemetry.latitude, telemetry.longitude)
            QrCodeHelper.generateQrBitmap(url, 220)
        } else null

        val activeMiniMap = when {
            useQrPanel -> null
            config.layoutTemplate == StampLayoutTemplate.MINIMAL_BANNER -> null
            config.showMiniMap && config.template != StampTemplate.MINIMAL_BAR -> miniMapBitmap
            else -> null
        }

        val leftModuleWidth = when {
            useQrPanel -> 182f * baseScale
            useCompassPanel -> 182f * baseScale
            activeMiniMap != null -> when {
                config.template == StampTemplate.CORNER_BADGE -> 140f * baseScale
                else -> 178f * baseScale
            }.coerceAtMost(maxCardWidth * 0.24f)
            else -> 0f
        }
        val leftModuleGap = if (leftModuleWidth > 0f) 18f * baseScale else 0f

        val brandColWidth = 0f
        val brandGap = 0f

        val headlineFontSize = 31f * baseScale
        val bodyFontSize = 21f * baseScale
        val metaFontSize = 20f * baseScale
        val lineSpacing = 7f * baseScale

        val textLines = mutableListOf<StampTextLine>()

        if (config.layoutTemplate == StampLayoutTemplate.REPORTING) {
            val statusPart = "[${config.reportingLabel.ifBlank { "Check In" }.uppercase(Locale.US)}]"
            val fullStatus = if (config.showNumbering) "$statusPart  #${config.photoSequenceNumber}" else statusPart
            textLines.add(
                StampTextLine(
                    text = fullStatus,
                    size = bodyFontSize,
                    color = Color.rgb(16, 224, 154),
                    typeface = typefaceBold
                )
            )
        } else if (config.layoutTemplate == StampLayoutTemplate.DATETIME) {
            if (config.showDateTime) {
                val dateObj = Date(capturedAtMillis)
                val timeOnly = timeOnlyFormat.get()?.format(dateObj) ?: ""
                val dateOnly = dateFullFormat.get()?.format(dateObj) ?: ""
                textLines.add(
                    StampTextLine(
                        text = "$timeOnly  |  $dateOnly",
                        size = headlineFontSize * 1.06f,
                        color = Color.rgb(245, 197, 24),
                        typeface = typefaceBold
                    )
                )
            }
            val extras = buildList {
                if (config.showTimeZone) add(telemetry.formatTimeZoneOffset(capturedAtMillis))
                if (config.showNumbering) add("#${config.photoSequenceNumber}")
            }
            if (extras.isNotEmpty()) {
                textLines.add(
                    StampTextLine(
                        text = extras.joinToString(" • "),
                        size = bodyFontSize,
                        color = bodyTextColor,
                        typeface = typefacePrimary
                    )
                )
            }
        } else if (config.layoutTemplate == StampLayoutTemplate.NAVIGATIONAL_COMPASS) {
            val safeAzimuth = telemetry.compassAzimuth.takeIf { it.isFinite() } ?: 0f
            textLines.add(
                StampTextLine(
                    text = "Facing ${telemetry.compassCardinal} (${safeAzimuth.roundToInt()}°)",
                    size = headlineFontSize * 0.94f,
                    color = Color.rgb(245, 197, 24),
                    typeface = typefaceBold
                )
            )
        } else if (config.layoutTemplate == StampLayoutTemplate.FIELD_GRID) {
            val gridTag = if (config.showNumbering) "[FIELD SURVEY GRID]  #${config.photoSequenceNumber}" else "[FIELD SURVEY GRID]"
            textLines.add(
                StampTextLine(
                    text = gridTag,
                    size = bodyFontSize,
                    color = Color.rgb(16, 224, 154),
                    typeface = typefaceBold
                )
            )
        } else if (config.layoutTemplate == StampLayoutTemplate.CONSTRUCTION_LOG) {
            val logTag = if (config.showNumbering) "[SITE INSPECTION LOG #${config.photoSequenceNumber}]" else "[SITE INSPECTION LOG]"
            textLines.add(
                StampTextLine(
                    text = logTag,
                    size = bodyFontSize,
                    color = Color.rgb(255, 176, 32),
                    typeface = typefaceBold
                )
            )
        } else if (config.layoutTemplate == StampLayoutTemplate.WEATHER_STATION) {
            val climateParts = buildList {
                if (config.showWeather) add(telemetry.formatTemperature(config.unitSystem))
                if (config.showAltitude) add("${telemetry.formatAltitude(config.unitSystem)} ASL")
            }
            if (climateParts.isNotEmpty()) {
                textLines.add(
                    StampTextLine(
                        text = "CLIMATE ${climateParts.joinToString("  •  ")}",
                        size = bodyFontSize * 1.05f,
                        color = Color.rgb(56, 189, 248),
                        typeface = typefaceBold
                    )
                )
            }
        } else if (config.layoutTemplate == StampLayoutTemplate.POSTCARD_TRAVEL) {
            val travelDate = travelDateFormat.get()?.format(Date(capturedAtMillis)) ?: ""
            textLines.add(
                StampTextLine(
                    text = "FIELD POSTCARD • $travelDate",
                    size = bodyFontSize,
                    color = Color.rgb(154, 103, 0),
                    typeface = typefaceBold
                )
            )
        }

        val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) {
            " ${telemetry.countryFlagEmoji}"
        } else ""

        if (config.showShortAddress) {
            textLines.add(
                StampTextLine(
                    text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                    size = headlineFontSize,
                    color = titleTextColor,
                    typeface = typefaceBold
                )
            )
        } else if (flagSuffix.isNotBlank()) {
            textLines.add(
                StampTextLine(
                    text = flagSuffix.trim(),
                    size = bodyFontSize,
                    color = titleTextColor,
                    typeface = typefaceBold
                )
            )
        }

        if (config.showAddress && telemetry.addressLine.isNotBlank() && config.template != StampTemplate.CORNER_BADGE) {
            textLines.add(
                StampTextLine(
                    text = telemetry.addressLine,
                    size = bodyFontSize,
                    color = bodyTextColor,
                    typeface = typefacePrimary,
                    maxLines = 2
                )
            )
        }

        val plusPart = if (config.showPlusCode && telemetry.plusCode != null) "Plus Code : ${telemetry.plusCode}" else ""
        val coordPart = if (config.showCoordinates) telemetry.formatCoordinates(config.coordinateFormat) else ""
        val combinedCoord = listOf(plusPart, coordPart).filter { it.isNotBlank() }.joinToString("  •  ")
        if (combinedCoord.isNotBlank()) {
            textLines.add(
                StampTextLine(
                    text = combinedCoord,
                    size = bodyFontSize,
                    color = bodyTextColor,
                    typeface = typefacePrimary
                )
            )
        }

        if (config.layoutTemplate != StampLayoutTemplate.DATETIME) {
            val timeParts = buildList {
                if (config.showDateTime) add(telemetry.formatTimestamp(config.dateTimeFormat, capturedAtMillis))
                if (config.showTimeZone) add(telemetry.formatTimeZoneOffset(capturedAtMillis))
                if (config.showNumbering && config.layoutTemplate != StampLayoutTemplate.REPORTING) {
                    add("#${config.photoSequenceNumber}")
                }
            }
            if (timeParts.isNotEmpty()) {
                textLines.add(
                    StampTextLine(
                        text = timeParts.joinToString(" • "),
                        size = bodyFontSize,
                        color = bodyTextColor,
                        typeface = typefacePrimary
                    )
                )
            }
        }

        if (config.showPersonName && config.personName.isNotBlank()) {
            textLines.add(
                StampTextLine(
                    text = "Person : ${config.personName.trim()}",
                    size = bodyFontSize,
                    color = bodyTextColor,
                    typeface = typefacePrimary
                )
            )
        }

        if (config.showNote && config.customNote.isNotBlank()) {
            textLines.add(
                StampTextLine(
                    text = "Note : ${config.customNote.trim()}",
                    size = bodyFontSize,
                    color = titleTextColor,
                    typeface = typefacePrimary
                )
            )
        }

        if (config.showHashtags && config.hashtags.isNotBlank()) {
            textLines.add(
                StampTextLine(
                    text = config.hashtags.trim(),
                    size = bodyFontSize * 0.92f,
                    color = accentInt,
                    typeface = typefaceBold
                )
            )
        }

        val metricsList = mutableListOf<Pair<String, Int>>()
        val safeAzimuthMetric = telemetry.compassAzimuth.takeIf { it.isFinite() } ?: 0f
        if (config.showCompassAndSpeed) {
            val windOrSpeed = (telemetry.weatherWindKmh ?: telemetry.speedKmh)?.takeIf { it.isFinite() }
            val speedStr = telemetry.formatSpeedValue(windOrSpeed, config.unitSystem)
                ?: "${safeAzimuthMetric.roundToInt()}° ${telemetry.compassCardinal}"
            metricsList.add(speedStr to Color.rgb(56, 189, 248))
            if (windOrSpeed != null) {
                metricsList.add("${safeAzimuthMetric.roundToInt()}° ${telemetry.compassCardinal}" to Color.rgb(79, 195, 247))
            }
        }
        if (config.showWeather && telemetry.weatherHumidityPercent != null) {
            metricsList.add("${telemetry.weatherHumidityPercent}%" to Color.rgb(96, 165, 250))
        }
        if (config.showAltitude) {
            metricsList.add(telemetry.formatAltitude(config.unitSystem) to Color.rgb(245, 197, 24))
        }
        if (config.showMagneticField) {
            val magStr = telemetry.magneticFieldMicroTesla?.let { String.format(Locale.US, "%.0f µT", it) } ?: "-- µT"
            metricsList.add(magStr to Color.rgb(255, 90, 95))
        }
        if (config.showPressure) {
            metricsList.add(telemetry.formatPressure(config.unitSystem) to Color.rgb(167, 139, 250))
        }
        if (config.showAccuracy) {
            metricsList.add(telemetry.formatAccuracy(config.unitSystem) to Color.rgb(16, 224, 154))
        }

        val cardWidth = when (config.template) {
            StampTemplate.MINIMAL_BAR -> frameWidth - outerMargin * 2f
            else -> maxCardWidth
        }

        val centerTextMaxW = (cardWidth - cardPadding * 2f - leftModuleWidth - leftModuleGap - brandColWidth - brandGap).coerceAtLeast(140f)
        val logoBadgeSize = 36f * baseScale
        val inlineHeaderReserveW = (logoBadgeSize + 124f * baseScale).coerceAtMost(centerTextMaxW * 0.44f)

        val wrappedRows = mutableListOf<Pair<String, StampTextLine>>()
        val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        for ((idx, line) in textLines.withIndex()) {
            measurePaint.textSize = line.size
            measurePaint.typeface = line.typeface
            val paint = measurePaint
            val rowMaxW = if (idx == 0) (centerTextMaxW - inlineHeaderReserveW).coerceAtLeast(110f) else centerTextMaxW
            if (line.maxLines <= 1) {
                val ellipsized = TextUtils.ellipsize(line.text, paint, rowMaxW, TextUtils.TruncateAt.END).toString()
                wrappedRows.add(ellipsized to line)
            } else {
                val words = line.text.split(" ")
                val line1 = StringBuilder()
                val line2 = StringBuilder()
                var onSecond = false
                for (word in words) {
                    if (!onSecond) {
                        val candidate = if (line1.isEmpty()) word else "$line1 $word"
                        if (paint.measureText(candidate) <= rowMaxW || line1.isEmpty()) {
                            line1.clear().append(candidate)
                        } else {
                            onSecond = true
                            line2.append(word)
                        }
                    } else {
                        if (line2.isEmpty()) line2.append(word) else line2.append(' ').append(word)
                    }
                }
                wrappedRows.add(TextUtils.ellipsize(line1.toString(), paint, rowMaxW, TextUtils.TruncateAt.END).toString() to line)
                if (line2.isNotEmpty()) {
                    wrappedRows.add(TextUtils.ellipsize(line2.toString(), paint, centerTextMaxW, TextUtils.TruncateAt.END).toString() to line)
                }
            }
        }

        val textHeight = wrappedRows.sumOf { (_, line) -> (line.size * 1.24f + lineSpacing).toDouble() }.toFloat()
        val brandHeight = logoBadgeSize + 12f * baseScale
        val metricsRowHeight = if (metricsList.isNotEmpty()) metaFontSize * 1.6f + 8f * baseScale else 0f
        val minContentHeight = 172f * baseScale
        val contentHeight = maxOf(minContentHeight, maxOf(textHeight, brandHeight) + metricsRowHeight)
        val cardHeight = (contentHeight + cardPadding * 2f).coerceAtMost(frameHeight * 0.42f)

        return PreparedStampCardLayout(
            baseScale = baseScale,
            isLight = isLight,
            accentInt = accentInt,
            foregroundAlphaInt = foregroundAlphaInt,
            logoAlphaInt = logoAlphaInt,
            cardBgColor = cardBgColor,
            titleTextColor = titleTextColor,
            cardWidth = cardWidth,
            cardHeight = cardHeight,
            cardPadding = cardPadding,
            cornerRadius = cornerRadius,
            useQrPanel = useQrPanel,
            useCompassPanel = useCompassPanel,
            qrBitmap = qrBitmap,
            activeMiniMap = activeMiniMap,
            leftModuleWidth = leftModuleWidth,
            leftModuleGap = leftModuleGap,
            brandColWidth = brandColWidth,
            logoBadgeSize = logoBadgeSize,
            metaFontSize = metaFontSize,
            metricsRowHeight = metricsRowHeight,
            lineSpacing = lineSpacing,
            typefaceBold = typefaceBold,
            typefaceMono = typefaceMono,
            wrappedRows = wrappedRows,
            metricsList = metricsList
        )
    }

    private fun drawStampCardOnCanvas(
        canvas: Canvas,
        cardLeft: Float,
        cardTop: Float,
        layout: PreparedStampCardLayout,
        telemetry: GpsTelemetry,
        config: StampConfig,
        isFrontCamera: Boolean
    ) {
        val baseScale = layout.baseScale
        val cardPadding = layout.cardPadding
        val cardRect = RectF(cardLeft, cardTop, cardLeft + layout.cardWidth, cardTop + layout.cardHeight)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = layout.cardBgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, layout.cornerRadius, layout.cornerRadius, bgPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                config.layoutTemplate == StampLayoutTemplate.CONSTRUCTION_LOG -> Color.argb(190, 255, 176, 32)
                config.layoutTemplate == StampLayoutTemplate.POSTCARD_TRAVEL -> Color.argb(210, 212, 160, 52)
                config.layoutTemplate == StampLayoutTemplate.FIELD_GRID -> Color.argb(145, 16, 224, 154)
                config.layoutTemplate == StampLayoutTemplate.WEATHER_STATION || config.template == StampTemplate.GLASS_FROST ->
                    Color.argb(145, 56, 189, 248)
                config.template == StampTemplate.GOLD_PRESTIGE -> Color.argb(185, 245, 197, 24)
                layout.isLight -> Color.argb(80, 14, 23, 28)
                else -> Color.argb(46, 255, 255, 255)
            }
            style = Paint.Style.STROKE
            strokeWidth = (1.6f * baseScale).coerceAtLeast(1f)
        }
        canvas.drawRoundRect(cardRect, layout.cornerRadius, layout.cornerRadius, strokePaint)

        val contentLeft = cardRect.left + cardPadding

        // Left module: QR Code, Compass Dial, or Mini-Map
        if (layout.useQrPanel && layout.qrBitmap != null && !layout.qrBitmap.isRecycled) {
            val qrSize = min(layout.leftModuleWidth, cardRect.height() - cardPadding * 2f - 22f * baseScale)
            val qrRect = RectF(contentLeft, cardRect.top + cardPadding, contentLeft + qrSize, cardRect.top + cardPadding + qrSize)
            drawRoundedBitmap(canvas, layout.qrBitmap, qrRect, 12f * baseScale, 255)
            val qrCapPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(245, 197, 24)
                textSize = 14f * baseScale
                typeface = layout.typefaceMono
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("SCAN LOCATION", qrRect.centerX(), qrRect.bottom + 18f * baseScale, qrCapPaint)
            // Do NOT recycle layout.qrBitmap: it is owned by QrCodeHelper's shared LruCache.
        } else if (layout.useCompassPanel) {
            val dialRadius = min(layout.leftModuleWidth, cardRect.height() - cardPadding * 2f) * 0.44f
            val dialCenterX = contentLeft + layout.leftModuleWidth / 2f
            val dialCenterY = cardRect.centerY()
            drawCompassDial(
                canvas = canvas,
                centerX = dialCenterX,
                centerY = dialCenterY,
                radius = dialRadius,
                azimuthDegrees = telemetry.compassAzimuth,
                baseScale = baseScale
            )
        } else if (layout.activeMiniMap != null && !layout.activeMiniMap.isRecycled) {
            val mapRect = RectF(
                contentLeft,
                cardRect.top + cardPadding,
                contentLeft + layout.leftModuleWidth,
                cardRect.bottom - cardPadding
            )
            drawRoundedBitmap(
                canvas,
                layout.activeMiniMap,
                mapRect,
                14f * baseScale,
                layout.foregroundAlphaInt.coerceAtLeast(220)
            )
            val mapBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(90, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = (1.5f * baseScale).coerceAtLeast(1f)
            }
            canvas.drawRoundRect(mapRect, 14f * baseScale, 14f * baseScale, mapBorder)
        }

        val actualInfoLeft = contentLeft + layout.leftModuleWidth + layout.leftModuleGap
        var cursorY = cardRect.top + cardPadding

        val metricsReserve = if (layout.metricsList.isNotEmpty()) layout.metricsRowHeight + 4f * baseScale else 0f
        val maxTextBottom = cardRect.bottom - cardPadding - metricsReserve
        val lineDrawPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        for ((renderedText, line) in layout.wrappedRows) {
            if (cursorY + line.size > maxTextBottom) break
            lineDrawPaint.color = line.color
            lineDrawPaint.textSize = line.size
            lineDrawPaint.typeface = line.typeface
            cursorY += line.size
            canvas.drawText(renderedText, actualInfoLeft, cursorY, lineDrawPaint)
            cursorY += layout.lineSpacing + line.size * 0.2f
        }

        // Auto-adjusted Inline Brand Badge (logo + YVGPSCAM) tucked cleanly in top-right header row
        val logoSize = layout.logoBadgeSize
        val brandLabel = StampConfig.FIXED_BRAND_NAME
        val safeTemp = telemetry.weatherTempCelsius?.takeIf { it.isFinite() }
        val safeAcc = telemetry.accuracyMeters?.takeIf { it.isFinite() }
        val rightSubText: String? = when {
            config.showCameraIndicator -> if (isFrontCamera) "FRONT" else "REAR"
            config.showWeather && safeTemp != null -> "${safeTemp.roundToInt()}°C"
            config.showAccuracy && safeAcc != null -> "±${safeAcc.roundToInt()}m"
            else -> null
        }

        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = layout.titleTextColor
            textSize = 17f * baseScale
            typeface = layout.typefaceBold
            textAlign = Paint.Align.RIGHT
        }
        val accPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (config.showWeather && telemetry.weatherTempCelsius != null) {
                Color.rgb(245, 197, 24)
            } else if (telemetry.hasFix) {
                Color.rgb(16, 224, 154)
            } else {
                Color.rgb(245, 197, 24)
            }
            textSize = 14f * baseScale
            typeface = layout.typefaceMono
            textAlign = Paint.Align.RIGHT
        }

        val labelRightX = cardRect.right - cardPadding
        val textW = if (rightSubText != null) {
            maxOf(brandPaint.measureText(brandLabel), accPaint.measureText(rightSubText))
        } else {
            brandPaint.measureText(brandLabel)
        }
        val badgeTop = cardRect.top + cardPadding + 1f * baseScale
        val logoLeft = (labelRightX - textW - 8f * baseScale - logoSize).coerceAtLeast(actualInfoLeft)
        val logoRect = RectF(logoLeft, badgeTop, logoLeft + logoSize, badgeTop + logoSize)

        val logoBmp = LogoBitmapProvider.getSharedStampLogoBitmap(
            context = context,
            targetSizePx = logoSize.roundToInt().coerceAtLeast(36)
        )
        if (!logoBmp.isRecycled) {
            drawRoundedBitmap(canvas, logoBmp, logoRect, 8f * baseScale, layout.logoAlphaInt)
            // Do NOT recycle logoBmp: it is owned by LogoBitmapProvider's shared cache.
        }
        if (rightSubText != null) {
            canvas.drawText(brandLabel, labelRightX, badgeTop + logoSize * 0.44f, brandPaint)
            canvas.drawText(rightSubText, labelRightX, badgeTop + logoSize * 0.94f, accPaint)
        } else {
            canvas.drawText(brandLabel, labelRightX, badgeTop + logoSize * 0.66f, brandPaint)
        }

        if (layout.metricsList.isNotEmpty()) {
            val metricsY = cardRect.bottom - cardPadding - 4f * baseScale
            var metricCursorX = actualInfoLeft
            val metricTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layout.titleTextColor
                textSize = layout.metaFontSize
                typeface = layout.typefaceMono
            }
            val dotRadius = 5.5f * baseScale
            val availableRight = cardRect.right - cardPadding
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            for ((label, dotColor) in layout.metricsList) {
                val textW = metricTextPaint.measureText(label)
                val itemTotalW = dotRadius * 2f + 8f * baseScale + textW + 22f * baseScale
                if (metricCursorX + textW + dotRadius * 2f > availableRight) break

                dotPaint.color = Color.argb(layout.foregroundAlphaInt, Color.red(dotColor), Color.green(dotColor), Color.blue(dotColor))
                canvas.drawCircle(
                    metricCursorX + dotRadius,
                    metricsY - layout.metaFontSize * 0.34f,
                    dotRadius,
                    dotPaint
                )
                canvas.drawText(label, metricCursorX + dotRadius * 2f + 8f * baseScale, metricsY, metricTextPaint)
                metricCursorX += itemTotalW
            }
        }
    }

    private data class PreparedStampCardLayout(
        val baseScale: Float,
        val isLight: Boolean,
        val accentInt: Int,
        val foregroundAlphaInt: Int,
        val logoAlphaInt: Int,
        val cardBgColor: Int,
        val titleTextColor: Int,
        val cardWidth: Float,
        val cardHeight: Float,
        val cardPadding: Float,
        val cornerRadius: Float,
        val useQrPanel: Boolean,
        val useCompassPanel: Boolean,
        val qrBitmap: Bitmap?,
        val activeMiniMap: Bitmap?,
        val leftModuleWidth: Float,
        val leftModuleGap: Float,
        val brandColWidth: Float,
        val logoBadgeSize: Float,
        val metaFontSize: Float,
        val metricsRowHeight: Float,
        val lineSpacing: Float,
        val typefaceBold: Typeface,
        val typefaceMono: Typeface,
        val wrappedRows: List<Pair<String, StampTextLine>>,
        val metricsList: List<Pair<String, Int>>
    )

    private fun drawCompassDial(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        radius: Float,
        azimuthDegrees: Float,
        baseScale: Float
    ) {
        val dialFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 30, 38)
            style = Paint.Style.FILL
        }
        val dialRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 197, 24)
            style = Paint.Style.STROKE
            strokeWidth = 3f * baseScale
        }
        canvas.drawCircle(centerX, centerY, radius, dialFill)
        canvas.drawCircle(centerX, centerY, radius, dialRing)

        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            strokeWidth = 2f * baseScale
            strokeCap = Paint.Cap.ROUND
        }
        for (deg in 0 until 360 step 45) {
            val rad = Math.toRadians((deg - 90).toDouble())
            val inner = radius * if (deg % 90 == 0) 0.72f else 0.84f
            tickPaint.color = if (deg == 0) Color.rgb(255, 90, 95) else Color.argb(180, 255, 255, 255)
            canvas.drawLine(
                centerX + (inner * cos(rad)).toFloat(),
                centerY + (inner * sin(rad)).toFloat(),
                centerX + (radius * cos(rad)).toFloat(),
                centerY + (radius * sin(rad)).toFloat(),
                tickPaint
            )
        }

        val needleRad = Math.toRadians((azimuthDegrees - 90f).toDouble())
        val tipX = centerX + (radius * 0.68f * cos(needleRad)).toFloat()
        val tipY = centerY + (radius * 0.68f * sin(needleRad)).toFloat()
        val tailX = centerX - (radius * 0.32f * cos(needleRad)).toFloat()
        val tailY = centerY - (radius * 0.32f * sin(needleRad)).toFloat()
        val wingRad = needleRad + Math.PI / 2
        val wing = radius * 0.14f

        val needlePath = Path().apply {
            moveTo(tipX, tipY)
            lineTo(centerX + (wing * cos(wingRad)).toFloat(), centerY + (wing * sin(wingRad)).toFloat())
            lineTo(tailX, tailY)
            lineTo(centerX - (wing * cos(wingRad)).toFloat(), centerY - (wing * sin(wingRad)).toFloat())
            close()
        }
        val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(245, 197, 24)
            style = Paint.Style.FILL
        }
        canvas.drawPath(needlePath, needlePaint)
        canvas.drawCircle(centerX, centerY, 5f * baseScale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    }

    private fun drawRoundedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        rect: RectF,
        radius: Float,
        alphaInt: Int = 255
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(rect.width() / bw, rect.height() / bh)
        val dx = rect.centerX() - (bw * scale) / 2f
        val dy = rect.centerY() - (bh * scale) / 2f
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val matrix = scratchMatrix.get() ?: android.graphics.Matrix()
        matrix.reset()
        matrix.setScale(scale, scale)
        matrix.postTranslate(dx, dy)
        shader.setLocalMatrix(matrix)
        val paint = scratchBitmapPaint.get() ?: Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = shader
        paint.alpha = alphaInt.coerceIn(0, 255)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
    }

    private fun loadTypeface(font: StampFont): Typeface {
        val resId = when (font) {
            StampFont.SPACE_GROTESK -> R.font.space_grotesk
            StampFont.JETBRAINS_MONO -> R.font.jetbrains_mono
            StampFont.PLUS_JAKARTA_SANS -> R.font.plus_jakarta_sans
        }
        return loadFontCached(resId) ?: Typeface.SANS_SERIF
    }

    private fun loadFontCached(resId: Int): Typeface? {
        typefaceCache[resId]?.let { return it }
        return ResourcesCompat.getFont(context, resId)?.also { loaded ->
            typefaceCache.putIfAbsent(resId, loaded)
        }
    }

    private data class StampTextLine(
        val text: String,
        val size: Float,
        val color: Int,
        val typeface: Typeface,
        val maxLines: Int = 1
    )
}
