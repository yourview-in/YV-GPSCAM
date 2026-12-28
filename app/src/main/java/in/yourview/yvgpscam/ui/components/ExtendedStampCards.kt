package `in`.yourview.yvgpscam.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yourview.yvgpscam.data.model.CoordinateFormat
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampFont
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import `in`.yourview.yvgpscam.ui.theme.PlusJakartaSansFontFamily
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.SignalAmber
import `in`.yourview.yvgpscam.ui.theme.SignalCyan
import `in`.yourview.yvgpscam.ui.theme.SpaceGroteskFontFamily
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun resolveStampFont(font: StampFont): FontFamily = when (font) {
    StampFont.SPACE_GROTESK -> SpaceGroteskFontFamily
    StampFont.JETBRAINS_MONO -> JetBrainsMonoFontFamily
    StampFont.PLUS_JAKARTA_SANS -> PlusJakartaSansFontFamily
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldGridStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    miniMapBitmap: Bitmap?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onMiniMapClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .widthIn(max = 430.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A1219).copy(alpha = alpha * 0.90f))
            .border(1.dp, TelemetryEmerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GridView,
                        contentDescription = null,
                        tint = TelemetryEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "FIELD SURVEY GRID",
                        color = TelemetryEmerald,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (8.8f * scale).sp
                    )
                }
                if (config.showNumbering) {
                    Text(
                        text = "#${config.photoSequenceNumber}",
                        color = ShutterGold,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (9.2f * scale).sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMiniMap && miniMapBitmap != null && !miniMapBitmap.isRecycled) {
                    val rememberedMiniMap = remember(miniMapBitmap) { miniMapBitmap.asImageBitmap() }
                    Image(
                        bitmap = rememberedMiniMap,
                        contentDescription = "Field grid mini-map",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width((66f * scale).dp)
                            .fillMaxHeight()
                            .heightIn(min = (76f * scale).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, TelemetryEmerald.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .then(if (onMiniMapClick != null) Modifier.clickable(onClick = onMiniMapClick) else Modifier)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (config.showShortAddress) {
                        Text(
                            text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                            color = Color.White,
                            fontFamily = font,
                            fontWeight = FontWeight.Bold,
                            fontSize = (11.5f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                        Text(
                            text = telemetry.addressLine,
                            color = Color(0xFFD0DCE5),
                            fontFamily = font,
                            fontSize = (8.6f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (config.showCoordinates) {
                            GridTelemetryCell(
                                label = "LAT / LONG",
                                value = telemetry.formatCoordinates(config.coordinateFormat),
                                accent = TelemetryEmerald,
                                scale = scale,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (config.showDateTime) {
                            GridTelemetryCell(
                                label = "DAY & DATE",
                                value = telemetry.formatTimestamp(config.dateTimeFormat),
                                accent = ShutterGold,
                                scale = scale,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (config.showAltitude || config.showAccuracy || config.showCompassAndSpeed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (config.showAltitude || config.showAccuracy) {
                                val elevAcc = buildList {
                                    if (config.showAltitude) add(telemetry.formatAltitude(config.unitSystem))
                                    if (config.showAccuracy) add(telemetry.formatAccuracy(config.unitSystem))
                                }.joinToString(" • ")
                                GridTelemetryCell(
                                    label = "ELEV / ACC",
                                    value = elevAcc,
                                    accent = SignalCyan,
                                    scale = scale,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (config.showCompassAndSpeed) {
                                GridTelemetryCell(
                                    label = "HEADING",
                                    value = "${telemetry.compassAzimuth.roundToInt()}° ${telemetry.compassCardinal}",
                                    accent = Color(0xFFF0F6FA),
                                    scale = scale,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                BrandWatermarkColumn(
                    config = config,
                    telemetry = telemetry,
                    titleColor = Color.White,
                    primaryFont = font,
                    scale = scale * 0.88f,
                    logoAlpha = config.logoOpacity,
                    isFrontCamera = isFrontCamera
                )
            }

            ExtraStampFooterLines(telemetry, config, Color.White, scale)
        }
    }
}

@Composable
private fun GridTelemetryCell(
    label: String,
    value: String,
    accent: Color,
    scale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = (6.8f * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = value,
            color = Color.White,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = (7.8f * scale).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConstructionLogStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    miniMapBitmap: Bitmap?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onMiniMapClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .widthIn(max = 430.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF101318).copy(alpha = alpha * 0.92f))
            .border(1.2.dp, SignalAmber.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // High-visibility site inspection top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(SignalAmber, ShutterGold)
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Construction,
                        contentDescription = null,
                        tint = Color(0xFF141619),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "SITE INSPECTION LOG",
                        color = Color(0xFF141619),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (9.2f * scale).sp
                    )
                }
                Text(
                    text = buildString {
                        if (config.showNumbering) append("LOG #${config.photoSequenceNumber} • ")
                        append(StampConfig.FIXED_BRAND_NAME)
                    },
                    color = Color(0xFF141619),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (8.5f * scale).sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (config.showMiniMap && miniMapBitmap != null && !miniMapBitmap.isRecycled) {
                        val rememberedMiniMap = remember(miniMapBitmap) { miniMapBitmap.asImageBitmap() }
                        Image(
                            bitmap = rememberedMiniMap,
                            contentDescription = "Site inspection mini-map",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width((68f * scale).dp)
                                .fillMaxHeight()
                                .heightIn(min = (78f * scale).dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, SignalAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .then(if (onMiniMapClick != null) Modifier.clickable(onClick = onMiniMapClick) else Modifier)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (config.showShortAddress) {
                            Text(
                                text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                                color = Color.White,
                                fontFamily = font,
                                fontWeight = FontWeight.Bold,
                                fontSize = (12f * scale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                            Text(
                                text = telemetry.addressLine,
                                color = Color(0xFFD0DCE5),
                                fontFamily = font,
                                fontSize = (8.9f * scale).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val plusStr = if (config.showPlusCode && telemetry.plusCode != null) "Plus Code : ${telemetry.plusCode}" else ""
                        val coordStr = if (config.showCoordinates) telemetry.formatCoordinates(config.coordinateFormat) else ""
                        val combined = listOf(plusStr, coordStr).filter { it.isNotBlank() }.joinToString(" • ")
                        if (combined.isNotBlank()) {
                            Text(
                                text = combined,
                                color = SignalAmber,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (8.8f * scale).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val timeParts = buildList {
                            if (config.showDateTime) add(telemetry.formatTimestamp(config.dateTimeFormat))
                            if (config.showTimeZone) add(telemetry.formatTimeZoneOffset())
                        }
                        if (timeParts.isNotEmpty()) {
                            Text(
                                text = timeParts.joinToString(" • "),
                                color = Color(0xFFB8C7D4),
                                fontSize = (8.6f * scale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ExtraStampFooterLines(telemetry, config, Color.White, scale)
                    }

                    BrandWatermarkColumn(
                        config = config,
                        telemetry = telemetry,
                        titleColor = Color.White,
                        primaryFont = font,
                        scale = scale * 0.88f,
                        logoAlpha = config.logoOpacity,
                        isFrontCamera = isFrontCamera
                    )
                }

                val metricItems = buildTelemetryMetricItems(telemetry, config)
                if (metricItems.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        metricItems.forEach { (icon, tint, label) ->
                            MetricChipItem(icon, tint, label, Color.White, scale)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MinimalBannerStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 540.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF070B0F).copy(alpha = alpha * 0.78f))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            YvGpsCamLogoBadge(config = config, size = (30f * scale).dp, alpha = config.logoOpacity)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                val topRowParts = buildList {
                    if (config.showShortAddress) add("${telemetry.displayHeadlineAddress}$flagSuffix")
                    if (config.showNumbering) add("#${config.photoSequenceNumber}")
                }
                if (topRowParts.isNotEmpty()) {
                    Text(
                        text = topRowParts.joinToString(" • "),
                        color = Color.White,
                        fontFamily = font,
                        fontWeight = FontWeight.Bold,
                        fontSize = (11f * scale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                    Text(
                        text = telemetry.addressLine,
                        color = Color(0xFFD0DCE5),
                        fontFamily = font,
                        fontSize = (8.4f * scale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (config.showCoordinates) {
                    Text(
                        text = telemetry.formatCoordinates(config.coordinateFormat),
                        color = TelemetryEmerald,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (8.4f * scale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val dateRowParts = buildList {
                    if (config.showDateTime) add(telemetry.formatTimestamp(config.dateTimeFormat))
                    if (config.showTimeZone) add(telemetry.formatTimeZoneOffset())
                }
                if (dateRowParts.isNotEmpty()) {
                    Text(
                        text = dateRowParts.joinToString(" • "),
                        color = Color(0xFFD0DCE5),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (8.2f * scale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ExtraStampFooterLines(telemetry, config, Color.White, scale)
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = StampConfig.FIXED_BRAND_NAME,
                    color = ShutterGold,
                    fontFamily = font,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (8.5f * scale).sp
                )
                if (config.showCameraIndicator) {
                    Text(
                        text = if (isFrontCamera) "Front" else "Rear",
                        color = TelemetryEmerald,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (8f * scale).sp
                    )
                } else if (config.showCompassAndSpeed) {
                    Text(
                        text = "${telemetry.compassAzimuth.roundToInt()}° ${telemetry.compassCardinal}",
                        color = TelemetryEmerald,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (8f * scale).sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeatherStationStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    miniMapBitmap: Bitmap?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onMiniMapClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .widthIn(max = 430.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF0E1D2B).copy(alpha = alpha * 0.92f),
                        Color(0xFF0A141E).copy(alpha = alpha * 0.92f)
                    )
                )
            )
            .border(1.dp, SignalCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Hero Weather & Elevation Badge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SignalCyan.copy(alpha = 0.14f))
                        .border(0.8.dp, SignalCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = null,
                        tint = ShutterGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${telemetry.weatherTempCelsius?.roundToInt() ?: "--"}°C",
                        color = Color.White,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (15f * scale).sp
                    )
                    Text(
                        text = "${telemetry.altitudeMeters?.roundToInt() ?: "--"} m ASL",
                        color = SignalCyan,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (7.8f * scale).sp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (config.showShortAddress) {
                        Text(
                            text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                            color = Color.White,
                            fontFamily = font,
                            fontWeight = FontWeight.Bold,
                            fontSize = (11.8f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                        Text(
                            text = telemetry.addressLine,
                            color = Color(0xFFD0DCE5),
                            fontSize = (8.8f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showCoordinates) {
                        Text(
                            text = telemetry.formatCoordinates(config.coordinateFormat),
                            color = TelemetryEmerald,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (8.8f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val timeParts = buildList {
                        if (config.showDateTime) add(telemetry.formatTimestamp(config.dateTimeFormat))
                        if (config.showTimeZone) add(telemetry.formatTimeZoneOffset())
                        if (config.showNumbering) add("#${config.photoSequenceNumber}")
                    }
                    if (timeParts.isNotEmpty()) {
                        Text(
                            text = timeParts.joinToString(" • "),
                            color = Color(0xFFB8C7D4),
                            fontSize = (8.5f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ExtraStampFooterLines(telemetry, config, Color.White, scale)
                }

                if (config.showMiniMap && miniMapBitmap != null && !miniMapBitmap.isRecycled) {
                    val rememberedMiniMap = remember(miniMapBitmap) { miniMapBitmap.asImageBitmap() }
                    Image(
                        bitmap = rememberedMiniMap,
                        contentDescription = "Weather mini-map",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size((48f * scale).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .then(if (onMiniMapClick != null) Modifier.clickable(onClick = onMiniMapClick) else Modifier)
                    )
                }

                BrandWatermarkColumn(
                    config = config,
                    telemetry = telemetry,
                    titleColor = Color.White,
                    primaryFont = font,
                    scale = scale * 0.88f,
                    logoAlpha = config.logoOpacity,
                    isFrontCamera = isFrontCamera
                )
            }

            val weatherMetrics = buildTelemetryMetricItems(telemetry, config)
            if (weatherMetrics.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    weatherMetrics.forEach { (icon, tint, label) ->
                        MetricChipItem(icon, tint, label, Color.White, scale)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitGlassStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    miniMapBitmap: Bitmap?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onMiniMapClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .widthIn(max = 430.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF14212E).copy(alpha = alpha * 0.80f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(9.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left column: Headline Address + Full Address + Date
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (config.showShortAddress) {
                        Text(
                            text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                            color = Color.White,
                            fontFamily = font,
                            fontWeight = FontWeight.Bold,
                            fontSize = (12f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                        Text(
                            text = telemetry.addressLine,
                            color = Color(0xFFD6E4F0),
                            fontFamily = font,
                            fontSize = (8.8f * scale).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val timeParts = buildList {
                        if (config.showDateTime) add(telemetry.formatTimestamp(config.dateTimeFormat))
                        if (config.showTimeZone) add(telemetry.formatTimeZoneOffset())
                        if (config.showNumbering) add("#${config.photoSequenceNumber}")
                    }
                    if (timeParts.isNotEmpty()) {
                        Text(
                            text = timeParts.joinToString(" • "),
                            color = ShutterGold,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (8.3f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ExtraStampFooterLines(telemetry, config, Color.White, scale)
                }

                // Vertical frosted glass divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.22f))
                )

                // Right column: Coordinates + Plus Code + Mini-map/Crest
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (config.showCoordinates) {
                        Text(
                            text = telemetry.formatCoordinates(config.coordinateFormat),
                            color = SignalCyan,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (8.4f * scale).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showPlusCode && telemetry.plusCode != null) {
                        Text(
                            text = "Plus: ${telemetry.plusCode}",
                            color = TelemetryEmerald,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (8.2f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (config.showMiniMap && miniMapBitmap != null && !miniMapBitmap.isRecycled) {
                            val rememberedMiniMap = remember(miniMapBitmap) { miniMapBitmap.asImageBitmap() }
                            Image(
                                bitmap = rememberedMiniMap,
                                contentDescription = "Split glass mini-map",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size((36f * scale).dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(7.dp))
                                    .then(if (onMiniMapClick != null) Modifier.clickable(onClick = onMiniMapClick) else Modifier)
                            )
                        }
                        BrandWatermarkColumn(
                            config = config,
                            telemetry = telemetry,
                            titleColor = Color.White,
                            primaryFont = font,
                            scale = scale * 0.82f,
                            logoAlpha = config.logoOpacity,
                            isFrontCamera = isFrontCamera
                        )
                    }
                }
            }

            val metricItems = buildTelemetryMetricItems(telemetry, config)
            if (metricItems.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    metricItems.forEach { (icon, tint, label) ->
                        MetricChipItem(icon, tint, label, Color.White, scale)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PostcardTravelStampCard(
    telemetry: GpsTelemetry,
    config: StampConfig,
    miniMapBitmap: Bitmap?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier,
    onMiniMapClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val scale = config.stampSize.scaleFactor
    val alpha = config.stampOpacity.coerceIn(0.45f, 1f)
    val font = resolveStampFont(config.stampFont)
    val now = telemetry.lastUpdatedMillis
    val travelDate = remember(now) { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(now)) }
    val flagSuffix = if (config.showCountryFlag && telemetry.countryFlagEmoji.isNotBlank()) " ${telemetry.countryFlagEmoji}" else ""

    Box(
        modifier = modifier
            .widthIn(max = 430.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFFAF6EE).copy(alpha = alpha))
            .border(1.4.dp, Color(0xFFD4A034), RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(9.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FlightTakeoff,
                        contentDescription = null,
                        tint = Color(0xFF9A6700),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (config.showDateTime) "FIELD POSTCARD • $travelDate" else "FIELD POSTCARD",
                        color = Color(0xFF9A6700),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (8.8f * scale).sp
                    )
                }
                if (config.showNumbering) {
                    Text(
                        text = "#${config.photoSequenceNumber}",
                        color = Color(0xFF1E293B),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (9f * scale).sp
                    )
                }
            }

            HorizontalDivider(color = Color(0xFFD4A034).copy(alpha = 0.4f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (config.showMiniMap && miniMapBitmap != null && !miniMapBitmap.isRecycled) {
                    val rememberedMiniMap = remember(miniMapBitmap) { miniMapBitmap.asImageBitmap() }
                    Image(
                        bitmap = rememberedMiniMap,
                        contentDescription = "Postcard mini-map",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width((68f * scale).dp)
                            .fillMaxHeight()
                            .heightIn(min = (74f * scale).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFFD4A034).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .then(if (onMiniMapClick != null) Modifier.clickable(onClick = onMiniMapClick) else Modifier)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (config.showShortAddress) {
                        Text(
                            text = "${telemetry.displayHeadlineAddress}$flagSuffix",
                            color = Color(0xFF0F172A),
                            fontFamily = font,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = (13f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showAddress && telemetry.addressLine.isNotBlank()) {
                        Text(
                            text = telemetry.addressLine,
                            color = Color(0xFF475569),
                            fontFamily = font,
                            fontSize = (8.9f * scale).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val plusStr = if (config.showPlusCode && telemetry.plusCode != null) "Plus Code : ${telemetry.plusCode}" else ""
                    val coordStr = if (config.showCoordinates) telemetry.formatCoordinates(config.coordinateFormat) else ""
                    val combined = listOf(plusStr, coordStr).filter { it.isNotBlank() }.joinToString(" • ")
                    if (combined.isNotBlank()) {
                        Text(
                            text = combined,
                            color = Color(0xFF0A7B56),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = (8.7f * scale).sp,
                            maxLines = if (config.coordinateFormat == CoordinateFormat.DMS) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (config.showDateTime) {
                        val dateParts = buildList {
                            add(telemetry.formatTimestamp(config.dateTimeFormat, now))
                            if (config.showTimeZone) add(telemetry.formatTimeZoneOffset(now))
                        }
                        Text(
                            text = dateParts.joinToString(" • "),
                            color = Color(0xFF64748B),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (8.3f * scale).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (config.showTimeZone) {
                        Text(
                            text = telemetry.formatTimeZoneOffset(now),
                            color = Color(0xFF64748B),
                            fontSize = (8.3f * scale).sp
                        )
                    }
                    ExtraStampFooterLines(telemetry, config, Color(0xFF0F172A), scale)
                }

                BrandWatermarkColumn(
                    config = config,
                    telemetry = telemetry,
                    titleColor = Color(0xFF0F172A),
                    primaryFont = font,
                    scale = scale * 0.88f,
                    logoAlpha = config.logoOpacity,
                    isFrontCamera = isFrontCamera
                )
            }

            val metricItems = buildTelemetryMetricItems(telemetry, config)
            if (metricItems.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    metricItems.forEach { (icon, tint, label) ->
                        MetricChipItem(icon, tint, label, Color(0xFF1E293B), scale)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraStampFooterLines(
    telemetry: GpsTelemetry,
    config: StampConfig,
    primaryTextColor: Color,
    scale: Float
) {
    if (config.showPersonName && config.personName.isNotBlank()) {
        Text(
            text = "Person : ${config.personName.trim()}",
            color = primaryTextColor.copy(alpha = 0.88f),
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (8.5f * scale).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (config.showNote && config.customNote.isNotBlank()) {
        Text(
            text = "Note : ${config.customNote.trim()}",
            color = primaryTextColor,
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (8.5f * scale).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
