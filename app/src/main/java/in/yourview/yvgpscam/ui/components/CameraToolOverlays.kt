package `in`.yourview.yvgpscam.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.yourview.yvgpscam.R
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.ui.theme.FocusReticleGreen
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald
import `in`.yourview.yvgpscam.ui.viewmodel.CameraHudState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Modernised expandable Quick Tools deck:
 * Ratio | Grid | Timer | Full View
 * Torch | Mirror | Voice | Level
 * Burst | Map Style | Offline | Add Text
 * Exposure EV Slider (when supported)
 * Stamp Pos | Stamp Photo | Drive Sync
 */
@Composable
fun CameraQuickToolsDrawer(
    hudState: CameraHudState,
    config: StampConfig,
    isTorchEnabled: Boolean = false,
    isBurstMode: Boolean = false,
    isAutoCaptureMode: Boolean = false,
    exposureIndex: Int = 0,
    minExposureIndex: Int = 0,
    maxExposureIndex: Int = 0,
    exposureStepEv: Float = 0.33f,
    onCycleRatio: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleFullView: () -> Unit,
    onToggleTorch: () -> Unit = {},
    onToggleMirror: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleAutoCapture: () -> Unit = {},
    onToggleBurstMode: () -> Unit = {},
    onCycleMapStyle: () -> Unit = {},
    onToggleOfflineMapMode: () -> Unit = {},
    onChangeExposureIndex: (Int) -> Unit = {},
    onCycleStampPosition: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onImportPhoto: () -> Unit,
    onOpenDriveSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xF00E131B),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
                ),
                shape = RoundedCornerShape(24.dp)
            )
            .testTag("camera_quick_tools_drawer")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 360.dp
            val isMedium = maxWidth < 410.dp
            val tileCircleSize = when {
                isCompact -> 36.dp
                isMedium -> 40.dp
                else -> 44.dp
            }
            val tileIconSize = when {
                isCompact -> 17.dp
                isMedium -> 19.dp
                else -> 20.dp
            }
            val tileLabelSize = when {
                isCompact -> 9.sp
                isMedium -> 9.5.sp
                else -> 10.sp
            }
            val drawerSpacing = if (isCompact) 8.dp else 12.dp
            val drawerPaddingH = if (isCompact) 8.dp else 12.dp
            val drawerPaddingV = if (isCompact) 10.dp else 14.dp
            val pillMinHeight = if (isCompact) 42.dp else 46.dp
            val pillFontSize = if (isCompact) 11.sp else 12.sp
            val pillHPadding = if (isCompact) 8.dp else 12.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = drawerPaddingH, vertical = drawerPaddingV),
                verticalArrangement = Arrangement.spacedBy(drawerSpacing)
            ) {
                // Row 1: Ratio | Grid | Timer | Full View
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickToolTile(
                        icon = Icons.Rounded.AspectRatio,
                        label = "Ratio ${hudState.aspectRatio.label}",
                        contentDescription = "Aspect Ratio ${hudState.aspectRatio.label}",
                        active = hudState.aspectRatio.label != "3:4",
                        onClick = onCycleRatio,
                        testTag = "quick_tool_ratio",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.Grid4x4,
                        label = stringResource(R.string.camera_tool_grid),
                        active = hudState.showGrid,
                        onClick = onToggleGrid,
                        testTag = "quick_tool_grid",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.Timer,
                        label = if (config.timerDelaySeconds > 0) {
                            "${stringResource(R.string.camera_tool_timer)} ${config.timerDelaySeconds}s"
                        } else {
                            stringResource(R.string.camera_tool_timer)
                        },
                        active = config.timerDelaySeconds > 0,
                        onClick = onCycleTimer,
                        testTag = "quick_tool_timer",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = if (hudState.isFullScreenCamera) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        label = stringResource(R.string.camera_tool_full_view),
                        active = hudState.isFullScreenCamera,
                        onClick = onToggleFullView,
                        testTag = "quick_tool_full_view",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 2: Auto Capture | Burst | Torch | Level
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickToolTile(
                        icon = Icons.Rounded.MotionPhotosAuto,
                        label = if (isAutoCaptureMode) "Auto ${hudState.autoCaptureIntervalSeconds}s" else stringResource(R.string.camera_tool_auto_cap),
                        contentDescription = if (isAutoCaptureMode) "Auto Capture every ${hudState.autoCaptureIntervalSeconds} seconds" else "Auto Capture",
                        active = isAutoCaptureMode,
                        activeColor = TelemetryEmerald,
                        onClick = onToggleAutoCapture,
                        testTag = "quick_tool_auto_capture",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.BurstMode,
                        label = if (isBurstMode) "3x ${stringResource(R.string.camera_tool_burst)}" else stringResource(R.string.camera_tool_burst),
                        active = isBurstMode,
                        onClick = onToggleBurstMode,
                        testTag = "quick_tool_burst",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = if (isTorchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        label = if (isTorchEnabled) "${stringResource(R.string.camera_tool_torch)} ON" else stringResource(R.string.camera_tool_torch),
                        active = isTorchEnabled,
                        onClick = onToggleTorch,
                        testTag = "quick_tool_torch",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.ScreenRotation,
                        label = stringResource(R.string.camera_tool_level),
                        active = config.showDigitalLevel,
                        onClick = onToggleLevel,
                        testTag = "quick_tool_level",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 3: Mirror | Voice | Map Style | Offline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickToolTile(
                        icon = Icons.Rounded.Flip,
                        label = stringResource(R.string.camera_tool_mirror),
                        active = config.mirrorFrontCamera,
                        onClick = onToggleMirror,
                        testTag = "quick_tool_mirror",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = if (config.recordVideoWithVoice) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        label = stringResource(R.string.camera_tool_voice),
                        active = config.recordVideoWithVoice,
                        onClick = onToggleVoice,
                        testTag = "quick_tool_voice",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.Layers,
                        label = config.mapStyle.displayName,
                        active = config.mapStyle.name != "STANDARD",
                        onClick = onCycleMapStyle,
                        testTag = "quick_tool_map_style",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                    QuickToolTile(
                        icon = Icons.Rounded.OfflinePin,
                        label = if (config.offlineOnlyMapMode) "${stringResource(R.string.camera_tool_offline)} ON" else stringResource(R.string.camera_tool_offline),
                        active = config.offlineOnlyMapMode,
                        activeColor = TelemetryEmerald,
                        onClick = onToggleOfflineMapMode,
                        testTag = "quick_tool_offline_map",
                        circleSize = tileCircleSize,
                        iconSize = tileIconSize,
                        labelFontSize = tileLabelSize,
                        modifier = Modifier.weight(1f)
                    )
                }

            // Exposure Compensation Bar (shown when camera hardware exposes EV range)
            if (maxExposureIndex > minExposureIndex) {
                val evValue = exposureIndex * exposureStepEv
                val evLabel = String.format(Locale.US, "%+.1f EV", evValue)
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .testTag("quick_tool_exposure_slider_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Exposure,
                            contentDescription = "Exposure compensation",
                            tint = ShutterGold,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = evLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (exposureIndex == 0) Color.White else ShutterGold,
                            modifier = Modifier.width(56.dp)
                        )
                        Slider(
                            value = exposureIndex.toFloat(),
                            onValueChange = { onChangeExposureIndex(it.roundToInt()) },
                            valueRange = minExposureIndex.toFloat()..maxExposureIndex.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = ShutterGold,
                                activeTrackColor = ShutterGold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                        )
                        if (exposureIndex != 0) {
                            Text(
                                text = "Reset",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = TelemetryEmerald,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onChangeExposureIndex(0) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

                // Bottom Balanced 2x2 Pill Action Grid (responsive sizing, zero truncation/overlap)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DrawerPillButton(
                            icon = Icons.Rounded.AddLocationAlt,
                            label = "Position: ${config.stampPosition.shortLabel}",
                            contentDescription = "Stamp Position: ${config.stampPosition.displayName}",
                            accent = Color.White,
                            onClick = onCycleStampPosition,
                            testTag = "camera_stamp_position_button",
                            minHeight = pillMinHeight,
                            fontSize = pillFontSize,
                            horizontalPadding = pillHPadding,
                            modifier = Modifier.weight(1f)
                        )
                        DrawerPillButton(
                            icon = Icons.Rounded.EditNote,
                            label = if (config.customNote.isNotBlank()) {
                                stringResource(R.string.camera_pill_note_added)
                            } else {
                                stringResource(R.string.camera_pill_add_text)
                            },
                            accent = if (config.customNote.isNotBlank()) ShutterGold else Color.White,
                            onClick = onOpenNoteDialog,
                            testTag = "quick_tool_note",
                            minHeight = pillMinHeight,
                            fontSize = pillFontSize,
                            horizontalPadding = pillHPadding,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DrawerPillButton(
                            icon = Icons.Rounded.Collections,
                            label = stringResource(R.string.camera_pill_stamp_photo),
                            accent = ShutterGold,
                            onClick = onImportPhoto,
                            testTag = "quick_tool_import",
                            minHeight = pillMinHeight,
                            fontSize = pillFontSize,
                            horizontalPadding = pillHPadding,
                            modifier = Modifier.weight(1f)
                        )
                        DrawerPillButton(
                            icon = Icons.Rounded.CloudUpload,
                            label = stringResource(R.string.camera_pill_google_drive),
                            accent = TelemetryEmerald,
                            onClick = onOpenDriveSync,
                            testTag = "quick_tool_drive",
                            minHeight = pillMinHeight,
                            fontSize = pillFontSize,
                            horizontalPadding = pillHPadding,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerPillButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    contentDescription: String = label,
    minHeight: Dp = 46.dp,
    fontSize: TextUnit = 12.sp,
    horizontalPadding: Dp = 12.dp
) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = CircleShape,
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .border(0.9.dp, accent.copy(alpha = 0.34f), CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickToolTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    contentDescription: String = label,
    activeColor: Color = ShutterGold,
    circleSize: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    labelFontSize: TextUnit = 10.sp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "quickTileScale"
    )
    val podColor by animateColorAsState(
        targetValue = if (active) activeColor else Color.White.copy(alpha = 0.09f),
        animationSpec = tween(140),
        label = "quickTileBg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(podColor)
                .border(
                    width = 1.dp,
                    color = if (active) activeColor else Color.White.copy(alpha = 0.16f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) Color(0xFF141619) else Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
        Text(
            text = label,
            fontSize = labelFontSize,
            color = if (active) activeColor else Color.White.copy(alpha = 0.9f),
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Digital Horizon Level indicator overlay drawn at the center of the camera preview.
 */
@Composable
fun DigitalHorizonLevelOverlay(
    pitchDeg: Float,
    rollDeg: Float,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val smoothRoll by animateFloatAsState(
        targetValue = rollDeg.coerceIn(-45f, 45f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "horizonSmoothRoll"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = pitchDeg.coerceIn(-90f, 90f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 460f),
        label = "horizonSmoothPitch"
    )
    val isLevel = abs(rollDeg) <= 1.2f
    var wasLevel by remember { mutableStateOf(false) }
    LaunchedEffect(rollDeg) {
        if (!wasLevel && abs(rollDeg) <= 1.2f) {
            wasLevel = true
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (wasLevel && abs(rollDeg) > 2.5f) {
            wasLevel = false
        }
    }
    val lineColor by animateColorAsState(
        targetValue = if (isLevel) FocusReticleGreen else ShutterGold,
        animationSpec = tween(160),
        label = "horizonColor"
    )

    Column(
        modifier = modifier.testTag("camera_digital_horizon_level"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(modifier = Modifier.size(width = 168.dp, height = 42.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rad = Math.toRadians(smoothRoll.toDouble())
            val halfSpan = 48.dp.toPx()
            val dx = (cos(rad) * halfSpan).toFloat()
            val dy = (sin(rad) * halfSpan).toFloat()

            // Fixed outer reference horizon ticks
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(cx - halfSpan - 16.dp.toPx(), cy),
                end = Offset(cx - halfSpan - 5.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(cx + halfSpan + 5.dp.toPx(), cy),
                end = Offset(cx + halfSpan + 16.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Soft glow halo when locked dead-level
            if (isLevel) {
                drawLine(
                    color = FocusReticleGreen.copy(alpha = 0.30f),
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy),
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Live smoothed tilt line
            drawLine(
                color = lineColor,
                start = Offset(cx - dx, cy - dy),
                end = Offset(cx + dx, cy + dy),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = lineColor,
                radius = 3.6.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
        Surface(
            color = if (isLevel) Color(0xCC0A2E23) else Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(8.dp),
            modifier = if (isLevel) {
                Modifier.border(0.8.dp, FocusReticleGreen.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            } else {
                Modifier
            }
        ) {
            Text(
                text = if (isLevel) {
                    "LEVEL 0° · P ${smoothPitch.roundToInt()}°"
                } else {
                    "LVL ${smoothRoll.roundToInt()}° · P ${smoothPitch.roundToInt()}°"
                },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = lineColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

fun parseMapQrCoordinates(qrText: String): Pair<Double, Double>? {
    val trimmed = qrText.trim()
    if (trimmed.startsWith("geo:", ignoreCase = true)) {
        val rawCoords = trimmed.substringAfter(":").substringBefore("?")
        val parts = rawCoords.split(",")
        if (parts.size >= 2) {
            val lat = parts[0].trim().toDoubleOrNull()
            val lon = parts[1].trim().toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                return lat to lon
            }
        }
    }
    if (trimmed.contains("maps.google.", ignoreCase = true) || trimmed.contains("google.com/maps", ignoreCase = true)) {
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val qParam = uri.getQueryParameter("q") ?: uri.getQueryParameter("query")
        if (!qParam.isNullOrBlank()) {
            val parts = qParam.split(",")
            if (parts.size >= 2) {
                val lat = parts[0].trim().toDoubleOrNull()
                val lon = parts[1].trim().toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    return lat to lon
                }
            }
        }
    }
    return null
}

/**
 * Clickable QR detection pill shown at the top of the viewfinder when ZXing decodes a live QR code.
 */
@Composable
fun DetectedQrActionBanner(
    qrText: String,
    context: Context,
    onDismiss: () -> Unit,
    onOpenGeoLocation: ((Double, Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val mapCoords = remember(qrText) { parseMapQrCoordinates(qrText) }
    val isWebUrl = qrText.startsWith("http://", ignoreCase = true) ||
        qrText.startsWith("https://", ignoreCase = true)

    Surface(
        color = Color(0xEB111822),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .border(1.dp, ShutterGold.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
            .clickable {
                if (mapCoords != null && onOpenGeoLocation != null) {
                    onOpenGeoLocation(mapCoords.first, mapCoords.second)
                } else if (isWebUrl) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qrText)))
                    }.onFailure {
                        copyQrToClipboard(context, qrText)
                    }
                } else {
                    copyQrToClipboard(context, qrText)
                }
            }
            .testTag("camera_detected_qr_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = "Detected QR code",
                tint = ShutterGold,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = when {
                        mapCoords != null && onOpenGeoLocation != null -> "Location QR • Tap for In-App Map"
                        isWebUrl -> "QR Link Detected • Tap to Open"
                        else -> "QR Text Detected • Tap to Copy"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ShutterGold
                )
                Text(
                    text = qrText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (isWebUrl || mapCoords != null) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.ContentCopy,
                contentDescription = null,
                tint = TelemetryEmerald,
                modifier = Modifier.size(16.dp)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss QR banner", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
}

private fun copyQrToClipboard(context: Context, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cb?.setPrimaryClip(ClipData.newPlainText("Scanned QR", text))
    Toast.makeText(context, "QR copied: $text", Toast.LENGTH_SHORT).show()
}

suspend fun launchPostCaptureAction(
    context: Context,
    entity: CapturedPhotoEntity,
    emailRecipient: String,
    preferEmail: Boolean
) {
    val shareUri = `in`.yourview.yvgpscam.util.PhotoShareHelper.prepareShareableUri(context, entity)
    val intent = `in`.yourview.yvgpscam.util.PhotoShareHelper.buildSingleShareIntent(
        photo = entity,
        shareUri = shareUri,
        preferEmail = preferEmail,
        emailRecipient = emailRecipient,
        includeCaption = true
    )
    val chooserTitle = if (preferEmail) "Email Captured Photo" else "Share Geotagged Photo"
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
