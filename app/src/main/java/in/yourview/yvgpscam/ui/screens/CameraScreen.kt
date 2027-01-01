package `in`.yourview.yvgpscam.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.MediaActionSound
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import `in`.yourview.yvgpscam.R
import `in`.yourview.yvgpscam.camera.CameraVideoCapabilityHelper
import `in`.yourview.yvgpscam.data.model.GpsSignalState
import `in`.yourview.yvgpscam.data.model.ScreenTapAction
import `in`.yourview.yvgpscam.data.model.StampOrientationMode
import `in`.yourview.yvgpscam.data.model.StampPosition
import `in`.yourview.yvgpscam.data.model.VolumeButtonAction
import `in`.yourview.yvgpscam.ui.components.AdBannerSlot
import `in`.yourview.yvgpscam.ui.components.CameraQuickToolsDrawer
import `in`.yourview.yvgpscam.ui.components.DetectedQrActionBanner
import `in`.yourview.yvgpscam.ui.components.DigitalHorizonLevelOverlay
import `in`.yourview.yvgpscam.ui.components.ModernDeckPodButton
import `in`.yourview.yvgpscam.ui.components.ModernFloatingCapsule
import `in`.yourview.yvgpscam.ui.components.ModernGlassCircleButton
import `in`.yourview.yvgpscam.ui.components.ModernMiniTogglePill
import `in`.yourview.yvgpscam.ui.components.StampPreviewCard
import `in`.yourview.yvgpscam.ui.components.SystemBarsImmersiveEffect
import `in`.yourview.yvgpscam.ui.components.launchPostCaptureAction
import `in`.yourview.yvgpscam.ui.theme.AlertCoral
import `in`.yourview.yvgpscam.ui.theme.FocusReticleGreen
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import `in`.yourview.yvgpscam.ui.theme.ObsidianBorder
import `in`.yourview.yvgpscam.ui.theme.ObsidianSurface
import `in`.yourview.yvgpscam.ui.theme.ObsidianSurfaceHigh
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.SignalAmber
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald
import `in`.yourview.yvgpscam.ui.viewmodel.CameraAspectRatio
import `in`.yourview.yvgpscam.ui.viewmodel.CameraCaptureMode
import `in`.yourview.yvgpscam.ui.viewmodel.CameraConnectivitySyncMode
import `in`.yourview.yvgpscam.ui.viewmodel.CameraSyncIndicatorState
import `in`.yourview.yvgpscam.ui.viewmodel.CameraViewModel
import `in`.yourview.yvgpscam.util.QrCodeHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private data class FocusReticleState(
    val point: Offset,
    val isFocused: Boolean?,
    val sequenceId: Int
)

private data class CameraResponsiveMetrics(
    val topBarHeight: Dp,
    val topBarHorizontalPadding: Dp,
    val topTouchSize: Dp,
    val topButtonSize: Dp,
    val topIconSize: Dp,
    val topCapsuleHPadding: Dp,
    val topCapsuleVPadding: Dp,
    val topCapsuleSpacing: Dp,
    val statusFontSize: TextUnit,
    val statusIconSize: Dp,
    val statusHPadding: Dp,
    val statusVPadding: Dp,
    val zoomItemMinWidth: Dp,
    val zoomItemMinHeight: Dp,
    val zoomCircleSize: Dp,
    val zoomFontSize: TextUnit,
    val miniPillHPadding: Dp,
    val miniPillVPadding: Dp,
    val miniPillIconSize: Dp,
    val miniPillFontSize: TextUnit,
    val miniPillMinHeight: Dp,
    val modeMinHeight: Dp,
    val modeHPadding: Dp,
    val modeVPadding: Dp,
    val modeIconSize: Dp,
    val modeFontSize: TextUnit,
    val podCircleSize: Dp,
    val podIconSize: Dp,
    val podLabelFontSize: TextUnit,
    val podSpacing: Dp,
    val shutterOuterSize: Dp,
    val shutterInnerSize: Dp,
    val shutterIconSize: Dp,
    val deckSpacing: Dp,
    val deckBottomPadding: Dp,
    val fallbackDeckHeight: Dp
)

private fun computeCameraResponsiveMetrics(maxWidth: Dp, maxHeight: Dp): CameraResponsiveMetrics {
    val compactWidth = maxWidth < 360.dp
    val mediumWidth = maxWidth < 412.dp
    val shortHeight = maxHeight < 560.dp
    val compactHeight = maxHeight < 660.dp
    return when {
        shortHeight -> CameraResponsiveMetrics(
            topBarHeight = 44.dp,
            topBarHorizontalPadding = 8.dp,
            topTouchSize = 38.dp,
            topButtonSize = 34.dp,
            topIconSize = 17.dp,
            topCapsuleHPadding = 2.dp,
            topCapsuleVPadding = 2.dp,
            topCapsuleSpacing = 0.dp,
            statusFontSize = 8.5.sp,
            statusIconSize = 11.dp,
            statusHPadding = 7.dp,
            statusVPadding = 3.5.dp,
            zoomItemMinWidth = 34.dp,
            zoomItemMinHeight = 30.dp,
            zoomCircleSize = 24.dp,
            zoomFontSize = 9.sp,
            miniPillHPadding = 7.dp,
            miniPillVPadding = 4.dp,
            miniPillIconSize = 12.dp,
            miniPillFontSize = 9.5.sp,
            miniPillMinHeight = 28.dp,
            modeMinHeight = 30.dp,
            modeHPadding = 7.dp,
            modeVPadding = 4.dp,
            modeIconSize = 11.dp,
            modeFontSize = 9.sp,
            podCircleSize = 34.dp,
            podIconSize = 16.dp,
            podLabelFontSize = 8.5.sp,
            podSpacing = 2.dp,
            shutterOuterSize = 56.dp,
            shutterInnerSize = 50.dp,
            shutterIconSize = 20.dp,
            deckSpacing = 4.dp,
            deckBottomPadding = 4.dp,
            fallbackDeckHeight = 160.dp
        )
        compactWidth -> CameraResponsiveMetrics(
            topBarHeight = 48.dp,
            topBarHorizontalPadding = 6.dp,
            topTouchSize = 38.dp,
            topButtonSize = 34.dp,
            topIconSize = 17.dp,
            topCapsuleHPadding = 2.dp,
            topCapsuleVPadding = 2.dp,
            topCapsuleSpacing = 0.dp,
            statusFontSize = 8.5.sp,
            statusIconSize = 11.dp,
            statusHPadding = 7.dp,
            statusVPadding = 4.dp,
            zoomItemMinWidth = 34.dp,
            zoomItemMinHeight = 32.dp,
            zoomCircleSize = 26.dp,
            zoomFontSize = 9.sp,
            miniPillHPadding = 7.dp,
            miniPillVPadding = 4.5.dp,
            miniPillIconSize = 12.dp,
            miniPillFontSize = 9.5.sp,
            miniPillMinHeight = 30.dp,
            modeMinHeight = 34.dp,
            modeHPadding = 7.dp,
            modeVPadding = 5.dp,
            modeIconSize = 11.dp,
            modeFontSize = 9.sp,
            podCircleSize = 38.dp,
            podIconSize = 18.dp,
            podLabelFontSize = 9.sp,
            podSpacing = 3.dp,
            shutterOuterSize = 64.dp,
            shutterInnerSize = 58.dp,
            shutterIconSize = 22.dp,
            deckSpacing = 6.dp,
            deckBottomPadding = 6.dp,
            fallbackDeckHeight = 190.dp
        )
        mediumWidth -> CameraResponsiveMetrics(
            topBarHeight = 54.dp,
            topBarHorizontalPadding = 8.dp,
            topTouchSize = 44.dp,
            topButtonSize = 38.dp,
            topIconSize = 19.dp,
            topCapsuleHPadding = 3.dp,
            topCapsuleVPadding = 2.5.dp,
            topCapsuleSpacing = 1.dp,
            statusFontSize = 9.sp,
            statusIconSize = 12.dp,
            statusHPadding = 8.dp,
            statusVPadding = 4.5.dp,
            zoomItemMinWidth = 38.dp,
            zoomItemMinHeight = 36.dp,
            zoomCircleSize = 28.dp,
            zoomFontSize = 9.5.sp,
            miniPillHPadding = 9.dp,
            miniPillVPadding = 5.dp,
            miniPillIconSize = 13.dp,
            miniPillFontSize = 10.sp,
            miniPillMinHeight = 32.dp,
            modeMinHeight = 38.dp,
            modeHPadding = 8.dp,
            modeVPadding = 5.5.dp,
            modeIconSize = 11.5.dp,
            modeFontSize = 9.5.sp,
            podCircleSize = 42.dp,
            podIconSize = 19.dp,
            podLabelFontSize = 9.5.sp,
            podSpacing = 4.dp,
            shutterOuterSize = if (compactHeight) 68.dp else 72.dp,
            shutterInnerSize = if (compactHeight) 62.dp else 66.dp,
            shutterIconSize = 24.dp,
            deckSpacing = if (compactHeight) 6.dp else 8.dp,
            deckBottomPadding = 6.dp,
            fallbackDeckHeight = 252.dp
        )
        else -> CameraResponsiveMetrics(
            topBarHeight = 60.dp,
            topBarHorizontalPadding = 10.dp,
            topTouchSize = 48.dp,
            topButtonSize = 42.dp,
            topIconSize = 20.dp,
            topCapsuleHPadding = 4.dp,
            topCapsuleVPadding = 3.dp,
            topCapsuleSpacing = 2.dp,
            statusFontSize = 9.5.sp,
            statusIconSize = 13.dp,
            statusHPadding = 10.dp,
            statusVPadding = 5.dp,
            zoomItemMinWidth = 42.dp,
            zoomItemMinHeight = 38.dp,
            zoomCircleSize = 30.dp,
            zoomFontSize = 10.sp,
            miniPillHPadding = 10.dp,
            miniPillVPadding = 6.dp,
            miniPillIconSize = 14.dp,
            miniPillFontSize = 10.5.sp,
            miniPillMinHeight = 34.dp,
            modeMinHeight = 40.dp,
            modeHPadding = 9.dp,
            modeVPadding = 6.dp,
            modeIconSize = 12.dp,
            modeFontSize = 10.sp,
            podCircleSize = 46.dp,
            podIconSize = 21.dp,
            podLabelFontSize = 10.sp,
            podSpacing = 4.dp,
            shutterOuterSize = if (compactHeight) 72.dp else 78.dp,
            shutterInnerSize = if (compactHeight) 66.dp else 72.dp,
            shutterIconSize = 25.dp,
            deckSpacing = if (compactHeight) 6.dp else 8.dp,
            deckBottomPadding = 8.dp,
            fallbackDeckHeight = 272.dp
        )
    }
}

enum class DeviceCaptureOrientation(
    val label: String,
    val angleDegrees: Float,
    val surfaceRotation: Int
) {
    PORTRAIT("PORTRAIT", 0f, Surface.ROTATION_0),
    LANDSCAPE_RIGHT("LANDSCAPE", -90f, Surface.ROTATION_270),
    PORTRAIT_UPSIDE_DOWN("PORTRAIT", 180f, Surface.ROTATION_180),
    LANDSCAPE_LEFT("LANDSCAPE", 90f, Surface.ROTATION_90);

    val isLandscape: Boolean
        get() = this == LANDSCAPE_LEFT || this == LANDSCAPE_RIGHT
}

internal fun resolveDeviceCaptureOrientation(
    sensorDegrees: Int,
    current: DeviceCaptureOrientation
): DeviceCaptureOrientation {
    if (sensorDegrees == OrientationEventListener.ORIENTATION_UNKNOWN || sensorDegrees < 0) {
        return current
    }
    val normalized = ((sensorDegrees % 360) + 360) % 360
    return when {
        normalized >= 330 || normalized <= 30 -> DeviceCaptureOrientation.PORTRAIT
        normalized in 60..120 -> DeviceCaptureOrientation.LANDSCAPE_RIGHT
        normalized in 150..210 -> DeviceCaptureOrientation.PORTRAIT_UPSIDE_DOWN
        normalized in 240..300 -> DeviceCaptureOrientation.LANDSCAPE_LEFT
        else -> current
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    hasPendingUpdate: Boolean = false,
    onOpenGallery: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenLocations: () -> Unit,
    onOpenFileName: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenImageOnMap: () -> Unit = {},
    onOpenInAppMapCoords: (Double, Double) -> Unit = { _, _ -> },
    onOpenPdfReport: () -> Unit = {},
    onOpenCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isDeviceLocationEnabled by viewModel.isDeviceLocationEnabled.collectAsStateWithLifecycle()
    val stampConfig by viewModel.stampConfig.collectAsStateWithLifecycle()
    val hudState by viewModel.hudState.collectAsStateWithLifecycle()
    val miniMapBitmap by viewModel.miniMapBitmap.collectAsStateWithLifecycle()
    val latestPhoto by viewModel.latestPhoto.collectAsStateWithLifecycle()
    val offlineSyncState by viewModel.offlineSyncUiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionsUpdated(hasLocationPermission)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (!granted) {
            viewModel.updateStampConfig { it.copy(recordVideoWithVoice = false) }
            Toast.makeText(
                context,
                "Microphone permission required for video voice audio",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val photoImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.stampImportedPhoto(uri)
        }
    }

    var showNoteDialog by remember { mutableStateOf(false) }
    var noteDraft by remember(stampConfig.customNote) { mutableStateOf(stampConfig.customNote) }
    var shutterFlash by remember { mutableStateOf(false) }
    var focusReticle by remember { mutableStateOf<FocusReticleState?>(null) }
    var focusSequence by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var activeRawVideoFile by remember { mutableStateOf<File?>(null) }
    var activeVideoFrontCamera by remember { mutableStateOf(false) }
    var isVideoPaused by remember { mutableStateOf(false) }
    var isVideoBoundWithCamera by remember { mutableStateOf(false) }
    var isVideoCaptureSupportedForLens by remember { mutableStateOf(true) }
    var boundVideoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var boundImageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraRetryTrigger by remember { mutableIntStateOf(0) }
    var pendingStartQuickVideo by remember { mutableStateOf(false) }
    var pendingQuickVideoFromLongPress by remember { mutableStateOf(false) }
    var quickVideoReturnMode by remember { mutableStateOf<CameraCaptureMode?>(null) }
    var isTorchEnabled by remember { mutableStateOf(false) }
    var isBurstMode by remember { mutableStateOf(false) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var autoCaptureJob by remember { mutableStateOf<Job?>(null) }
    var autoCaptureProgress by remember { mutableFloatStateOf(0f) }
    var previewFrameWidthPx by remember { mutableIntStateOf(0) }
    var previewFrameHeightPx by remember { mutableIntStateOf(0) }
    var livePreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var showZoomSlider by remember { mutableStateOf(false) }
    var isPinchingZoom by remember { mutableStateOf(false) }
    var zoomSliderInteractionTick by remember { mutableIntStateOf(0) }
    var flipIconRotationTarget by remember { mutableFloatStateOf(0f) }
    val flipIconRotation by animateFloatAsState(
        targetValue = flipIconRotationTarget,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "cameraFlipSpin"
    )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            viewModel.onPermissionsUpdated(true)
        }
    }

    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    fun applyZoomImmediate(target: Float, revealSlider: Boolean = false) {
        if (!target.isFinite()) return
        val live = viewModel.hudState.value
        val clamped = target.coerceIn(live.minZoomRatio, live.maxZoomRatio)
        viewModel.setZoomRatio(clamped)
        runCatching { activeCamera?.cameraControl?.setZoomRatio(clamped) }
        if (revealSlider) {
            showZoomSlider = true
            zoomSliderInteractionTick += 1
        }
    }

    fun triggerCameraFlip() {
        if (hudState.isRecordingVideo) {
            viewModel.setStatusMessage("Stop video recording before switching camera")
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        flipIconRotationTarget += 180f
        viewModel.toggleLensFacing()
    }

    LaunchedEffect(showZoomSlider, isPinchingZoom, zoomSliderInteractionTick) {
        if (showZoomSlider && !isPinchingZoom) {
            delay(2800)
            showZoomSlider = false
        }
    }

    // Observe hardware zoom bounds continuously so 0.5x/0.6x ultrawide & high telephoto ranges update immediately
    DisposableEffect(activeCamera, lifecycleOwner) {
        val cam = activeCamera
        val zoomLiveData = cam?.cameraInfo?.zoomState
        val observer = Observer<ZoomState> { zState ->
            viewModel.updateZoomBounds(zState.minZoomRatio, zState.maxZoomRatio)
        }
        zoomLiveData?.observe(lifecycleOwner, observer)
        onDispose {
            zoomLiveData?.removeObserver(observer)
        }
    }

    DisposableEffect(lifecycleOwner, hasLocationPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val prevCamGranted = hasCameraPermission
                hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                hasLocationPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                hasAudioPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                viewModel.onPermissionsUpdated(hasLocationPermission)
                if (hasCameraPermission && (!prevCamGranted || activeCamera == null)) {
                    cameraRetryTrigger += 1
                } else {
                    // Re-apply locked zoom ratio so returning from Share Sheet / Gallery never resets framing
                    val desiredZoom = viewModel.hudState.value.zoomRatio
                    runCatching { activeCamera?.cameraControl?.setZoomRatio(desiredZoom) }
                }
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                if (autoCaptureJob?.isActive == true) {
                    autoCaptureJob?.cancel()
                    autoCaptureJob = null
                    autoCaptureProgress = 0f
                    viewModel.setAutoCaptureState(isActive = false, count = 0, countdownSec = 0)
                }
                activeRecording?.let { rec ->
                    rec.stop()
                    activeRecording = null
                    isVideoPaused = false
                    viewModel.setRecordingState(isRecording = false, elapsedSeconds = 0)
                }
                isTorchEnabled = false
                viewModel.onLifecyclePause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(shutterFlash) {
        if (shutterFlash) {
            delay(90)
            shutterFlash = false
        }
    }

    LaunchedEffect(focusReticle?.sequenceId) {
        val currentSeq = focusReticle?.sequenceId ?: return@LaunchedEffect
        delay(1600)
        if (focusReticle?.sequenceId == currentSeq) {
            focusReticle = null
        }
    }

    LaunchedEffect(hudState.lensFacing) {
        focusReticle = null
        if (hudState.lensFacing == CameraSelector.LENS_FACING_FRONT) {
            isTorchEnabled = false
        }
        exposureIndex = 0
    }

    LaunchedEffect(hudState.statusMessage) {
        if (hudState.statusMessage != null) {
            delay(2400)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(hudState.isRecordingVideo, isVideoPaused) {
        if (!hudState.isRecordingVideo) return@LaunchedEffect
        var elapsed = hudState.recordingElapsedSeconds
        while (true) {
            viewModel.setRecordingState(isRecording = true, elapsedSeconds = elapsed)
            delay(1000)
            if (!isVideoPaused) {
                elapsed += 1
            }
        }
    }

    val resolutionSelector = remember(hudState.aspectRatio) {
        val strategy = when (hudState.aspectRatio) {
            CameraAspectRatio.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            CameraAspectRatio.FULL, CameraAspectRatio.RATIO_4_3, CameraAspectRatio.RATIO_1_1 ->
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(strategy)
            .build()
    }

    val imageCapture = remember(hudState.aspectRatio, resolutionSelector) {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(resolutionSelector)
            .build()
    }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val qrAnalysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var shutterSound by remember { mutableStateOf<MediaActionSound?>(null) }
    var lastQrScanMs by remember { mutableLongStateOf(0L) }
    val qrBufferHolder = remember { arrayOfNulls<ByteArray>(1) }

    LaunchedEffect(Unit) {
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) } }.getOrNull()
        }
        shutterSound = loaded
    }

    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }

    DisposableEffect(Unit) {
        onDispose {
            autoCaptureJob?.cancel()
            activeRecording?.stop()
            runCatching { shutterSound?.release() }
            cameraExecutor.shutdown()
            qrAnalysisExecutor.shutdown()
        }
    }

    LaunchedEffect(hudState.captureMode) {
        if (hudState.captureMode != CameraCaptureMode.AUTO_CAPTURE && autoCaptureJob?.isActive == true) {
            autoCaptureJob?.cancel()
            autoCaptureJob = null
            autoCaptureProgress = 0f
            viewModel.setAutoCaptureState(isActive = false, count = 0, countdownSec = 0)
        }
    }

    LaunchedEffect(activeCamera, isTorchEnabled, hudState.lensFacing) {
        runCatching {
            activeCamera?.cameraControl?.enableTorch(
                isTorchEnabled && hudState.lensFacing == CameraSelector.LENS_FACING_BACK
            )
        }
    }

    LaunchedEffect(activeCamera, exposureIndex) {
        runCatching {
            activeCamera?.cameraControl?.setExposureCompensationIndex(exposureIndex)
        }
    }

    val configuration = LocalConfiguration.current
    var deviceOrientation by remember {
        mutableStateOf(
            if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                DeviceCaptureOrientation.LANDSCAPE_LEFT
            } else {
                DeviceCaptureOrientation.PORTRAIT
            }
        )
    }

    DisposableEffect(context) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                val next = resolveDeviceCaptureOrientation(orientation, deviceOrientation)
                if (next != deviceOrientation) {
                    deviceOrientation = next
                }
            }
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        onDispose { orientationListener.disable() }
    }

    val effectiveStampOrientationAngle = remember(deviceOrientation, stampConfig.stampOrientation) {
        when (stampConfig.stampOrientation) {
            StampOrientationMode.AUTOMATIC -> deviceOrientation.angleDegrees
            StampOrientationMode.PORTRAIT -> 0f
            StampOrientationMode.LANDSCAPE -> 90f
        }
    }
    val effectiveStampOrientationDegrees = remember(effectiveStampOrientationAngle) {
        effectiveStampOrientationAngle.roundToInt()
    }

    LaunchedEffect(hudState.flashMode, imageCapture, boundImageCapture) {
        runCatching { imageCapture.flashMode = hudState.flashMode }
        runCatching { boundImageCapture?.flashMode = hudState.flashMode }
    }

    LaunchedEffect(deviceOrientation, imageCapture, boundImageCapture, boundVideoCapture) {
        runCatching { imageCapture.targetRotation = deviceOrientation.surfaceRotation }
        runCatching { boundImageCapture?.targetRotation = deviceOrientation.surfaceRotation }
        runCatching { boundVideoCapture?.targetRotation = deviceOrientation.surfaceRotation }
    }

    LaunchedEffect(activeCamera) {
        val cam = activeCamera ?: return@LaunchedEffect
        val live = viewModel.hudState.value
        runCatching { cam.cameraControl.setZoomRatio(live.zoomRatio.coerceIn(live.minZoomRatio, live.maxZoomRatio)) }
    }

    // Collect post-capture Auto-Share / Email / Share Mode actions
    LaunchedEffect(Unit) {
        viewModel.postCaptureEvent.collectLatest { entity ->
            val cfg = viewModel.stampConfig.value
            launchPostCaptureAction(
                context = context,
                entity = entity,
                emailRecipient = cfg.defaultReportEmail,
                preferEmail = cfg.emailAfterCapture && !cfg.autoShareAfterCapture
            )
        }
    }

    fun fireSingleImageCapture(shareNow: Boolean, front: Boolean) {
        shutterFlash = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (stampConfig.shutterSoundEnabled) {
            runCatching { shutterSound?.play(MediaActionSound.SHUTTER_CLICK) }
        }
        val targetCapture = boundImageCapture ?: imageCapture
        val zoomBeforeCapture = viewModel.hudState.value.zoomRatio
        val capturedPreviewRatio = if (previewFrameWidthPx > 0 && previewFrameHeightPx > 0) {
            previewFrameWidthPx.toFloat() / previewFrameHeightPx.toFloat()
        } else {
            null
        }
        val mainExecutor = ContextCompat.getMainExecutor(context)
        fun restoreLockedZoomAfterCapture() {
            mainExecutor.execute {
                val currentHud = viewModel.hudState.value
                val targetZoom = zoomBeforeCapture.coerceIn(currentHud.minZoomRatio, currentHud.maxZoomRatio)
                runCatching { activeCamera?.cameraControl?.setZoomRatio(targetZoom) }
            }
        }
        runCatching {
            targetCapture.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        restoreLockedZoomAfterCapture()
                        val bytes = try {
                            val plane = image.planes.firstOrNull()
                            if (plane != null) {
                                val buffer = plane.buffer
                                ByteArray(buffer.remaining()).also { buffer.get(it) }
                            } else {
                                ByteArray(0)
                            }
                        } catch (err: Throwable) {
                            Log.e("CameraScreen", "Failed reading captured image buffer", err)
                            ByteArray(0)
                        } finally {
                            runCatching { image.close() }
                        }
                        if (bytes.isEmpty()) {
                            viewModel.setStatusMessage("Capture failed — please try again")
                            return
                        }
                        viewModel.saveCapturedPhoto(
                            jpegBytes = bytes,
                            isFrontCamera = front,
                            deviceOrientationDegrees = effectiveStampOrientationDegrees,
                            triggerShareImmediately = shareNow,
                            previewAspectRatio = capturedPreviewRatio
                        )
                    }

                    override fun onError(exception: ImageCaptureException) {
                        restoreLockedZoomAfterCapture()
                        Log.e("CameraScreen", "ImageCapture error: ${exception.imageCaptureError}", exception)
                        viewModel.setStatusMessage(exception.message ?: "Capture failed")
                    }
                }
            )
        }.onFailure { err ->
            Log.e("CameraScreen", "takePicture threw unexpectedly", err)
            viewModel.setStatusMessage("Camera busy — please retry")
        }
    }

    fun stopAutoCaptureLoop(notify: Boolean = true) {
        val shotsTaken = viewModel.hudState.value.autoCaptureCount
        autoCaptureJob?.cancel()
        autoCaptureJob = null
        autoCaptureProgress = 0f
        viewModel.setAutoCaptureState(isActive = false, count = 0, countdownSec = 0)
        if (notify && shotsTaken > 0) {
            viewModel.setStatusMessage("Auto Capture stopped ($shotsTaken saved)")
        }
    }

    fun toggleAutoCaptureLoop() {
        if (autoCaptureJob?.isActive == true) {
            stopAutoCaptureLoop(notify = true)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        autoCaptureJob = scope.launch {
            var count = 0
            while (isActive) {
                count += 1
                val liveHud = viewModel.hudState.value
                val intervalSec = liveHud.autoCaptureIntervalSeconds
                val front = liveHud.lensFacing == CameraSelector.LENS_FACING_FRONT
                viewModel.setAutoCaptureState(isActive = true, count = count, countdownSec = intervalSec)
                fireSingleImageCapture(shareNow = false, front = front)
                val stepMs = 100L
                val totalSteps = (intervalSec * 1000L / stepMs).toInt().coerceAtLeast(1)
                for (step in 1..totalSteps) {
                    autoCaptureProgress = step.toFloat() / totalSteps.toFloat()
                    val remaining = (((totalSteps - step) * stepMs + 999L) / 1000L).toInt()
                    viewModel.setAutoCaptureState(isActive = true, count = count, countdownSec = remaining)
                    delay(stepMs)
                }
                autoCaptureProgress = 0f
            }
        }
    }

    fun executePhotoShutterNow(burstOverride: Boolean = false) {
        val useBurst = (burstOverride || isBurstMode) && hudState.captureMode != CameraCaptureMode.VIDEO
        val shotCount = if (useBurst) 3 else 1
        val shareNow = hudState.captureMode == CameraCaptureMode.SHARE_PHOTO && !useBurst
        val front = hudState.lensFacing == CameraSelector.LENS_FACING_FRONT

        scope.launch {
            for (shotIdx in 1..shotCount) {
                if (useBurst) {
                    viewModel.setStatusMessage("Burst $shotIdx/$shotCount")
                }
                fireSingleImageCapture(shareNow = shareNow, front = front)
                if (shotIdx < shotCount) delay(360L)
            }
        }
    }

    fun stopVideoRecording() {
        val currentRec = activeRecording
        val canceledPendingSwitch = currentRec == null && pendingStartQuickVideo
        pendingStartQuickVideo = false
        pendingQuickVideoFromLongPress = false
        val restoreMode = quickVideoReturnMode
        if (currentRec != null) {
            quickVideoReturnMode = null
            currentRec.stop()
            activeRecording = null
            isVideoPaused = false
            viewModel.setRecordingState(
                isRecording = false,
                elapsedSeconds = 0,
                isQuickHold = false,
                isQuickLocked = false
            )
            if (restoreMode != null && viewModel.hudState.value.captureMode == CameraCaptureMode.VIDEO) {
                viewModel.setCaptureMode(restoreMode)
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (viewModel.hudState.value.isRecordingVideo) {
            quickVideoReturnMode = null
            isVideoPaused = false
            viewModel.setRecordingState(
                isRecording = false,
                elapsedSeconds = 0,
                isQuickHold = false,
                isQuickLocked = false
            )
            if (restoreMode != null && viewModel.hudState.value.captureMode == CameraCaptureMode.VIDEO) {
                viewModel.setCaptureMode(restoreMode)
            }
        } else if (canceledPendingSwitch) {
            quickVideoReturnMode = null
            if (restoreMode != null && viewModel.hudState.value.captureMode == CameraCaptureMode.VIDEO) {
                viewModel.setCaptureMode(restoreMode)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(fromLongPress: Boolean) {
        if (!hasCameraPermission || activeRecording != null) return

        if (!isVideoCaptureSupportedForLens) {
            pendingStartQuickVideo = false
            pendingQuickVideoFromLongPress = false
            viewModel.setStatusMessage("Video recording is unavailable on this camera")
            return
        }

        // Switch to Video mode cleanly & start right after VideoCapture binds
        if (!isVideoBoundWithCamera && hudState.captureMode != CameraCaptureMode.VIDEO) {
            if (fromLongPress) {
                quickVideoReturnMode = hudState.captureMode
            }
            pendingStartQuickVideo = true
            pendingQuickVideoFromLongPress = fromLongPress
            viewModel.setCaptureMode(CameraCaptureMode.VIDEO)
            viewModel.setStatusMessage("Switching to video capture…")
            return
        }

        val activeVideoCapture = boundVideoCapture
        if (activeVideoCapture == null || !isVideoBoundWithCamera) {
            pendingStartQuickVideo = false
            pendingQuickVideoFromLongPress = false
            viewModel.setStatusMessage("Video capture is not ready on this camera")
            return
        }

        val fileTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val tempVideoFile = File(context.cacheDir, "raw_vid_$fileTimestamp.mp4")
        if (tempVideoFile.exists()) tempVideoFile.delete()
        val outputOptions = FileOutputOptions.Builder(tempVideoFile).build()

        val pending = activeVideoCapture.output.prepareRecording(context, outputOptions).apply {
            if (stampConfig.recordVideoWithVoice && hasAudioPermission) {
                withAudioEnabled()
            }
        }

        val isFront = hudState.lensFacing == CameraSelector.LENS_FACING_FRONT
        activeRawVideoFile = tempVideoFile
        activeVideoFrontCamera = isFront
        isVideoPaused = false
        viewModel.setRecordingState(
            isRecording = true,
            elapsedSeconds = 0,
            isQuickHold = fromLongPress,
            isQuickLocked = false
        )
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)

        val startedRec = runCatching {
            pending.start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    val finishedFile = activeRawVideoFile ?: tempVideoFile
                    val usedFront = activeVideoFrontCamera
                    activeRecording = null
                    activeRawVideoFile = null
                    isVideoPaused = false
                    if (!event.hasError() && finishedFile.exists()) {
                        viewModel.saveRecordedVideo(finishedFile, isFrontCamera = usedFront)
                    } else {
                        runCatching { finishedFile.delete() }
                        viewModel.setRecordingState(
                            isRecording = false,
                            elapsedSeconds = 0,
                            isQuickHold = false,
                            isQuickLocked = false
                        )
                        val restoreMode = quickVideoReturnMode
                        quickVideoReturnMode = null
                        if (restoreMode != null && viewModel.hudState.value.captureMode == CameraCaptureMode.VIDEO) {
                            viewModel.setCaptureMode(restoreMode)
                        }
                        val msg = if (fromLongPress && event.error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA) {
                            "Hold longer to record video"
                        } else {
                            "Video recording stopped (${event.error})"
                        }
                        viewModel.setStatusMessage(msg)
                    }
                }
            }
        }.getOrElse { err ->
            runCatching { tempVideoFile.delete() }
            activeRawVideoFile = null
            viewModel.setRecordingState(
                isRecording = false,
                elapsedSeconds = 0,
                isQuickHold = false,
                isQuickLocked = false
            )
            if (fromLongPress && hudState.captureMode != CameraCaptureMode.VIDEO && isVideoCaptureSupportedForLens) {
                pendingStartQuickVideo = true
                pendingQuickVideoFromLongPress = true
                viewModel.setCaptureMode(CameraCaptureMode.VIDEO)
            } else {
                viewModel.setStatusMessage(err.message ?: "Unable to start video recording")
            }
            null
        }
        activeRecording = startedRec
    }

    LaunchedEffect(isVideoBoundWithCamera, pendingStartQuickVideo) {
        if (pendingStartQuickVideo && isVideoBoundWithCamera && activeRecording == null) {
            val useQuickHold = pendingQuickVideoFromLongPress
            pendingStartQuickVideo = false
            pendingQuickVideoFromLongPress = false
            startVideoRecording(fromLongPress = useQuickHold)
        }
    }

    fun triggerPrimaryShutter() {
        if (!hasCameraPermission || hudState.isCapturing || hudState.countdownRemaining > 0) return
        if (hudState.isRecordingVideo) {
            stopVideoRecording()
            return
        }
        if (hudState.captureMode == CameraCaptureMode.VIDEO) {
            startVideoRecording(fromLongPress = false)
            return
        }
        if (hudState.captureMode == CameraCaptureMode.AUTO_CAPTURE) {
            toggleAutoCaptureLoop()
            return
        }
        val delaySec = stampConfig.timerDelaySeconds
        if (delaySec <= 0) {
            executePhotoShutterNow(burstOverride = false)
        } else {
            scope.launch {
                for (rem in delaySec downTo 1) {
                    viewModel.setCountdownRemaining(rem)
                    delay(1000)
                }
                viewModel.setCountdownRemaining(0)
                executePhotoShutterNow(burstOverride = false)
            }
        }
    }

    // Hardware Volume Button Capture Listener
    LaunchedEffect(Unit) {
        viewModel.volumeEvents.collectLatest { action ->
            if (action == VolumeButtonAction.PHOTO_CAPTURE) {
                triggerPrimaryShutter()
            }
        }
    }

    val isFullScreenCamera = hudState.isFullScreenCamera && hasCameraPermission
    BackHandler(enabled = hudState.isAutoCapturing || hudState.showToolsDrawer) {
        when {
            hudState.isAutoCapturing -> stopAutoCaptureLoop(notify = true)
            hudState.showToolsDrawer -> viewModel.closeToolsDrawer()
        }
    }

    val isAutoMode = hudState.captureMode == CameraCaptureMode.AUTO_CAPTURE
    val exposureState = activeCamera?.cameraInfo?.exposureState
    val evRange = exposureState?.exposureCompensationRange
    val minEvIdx = evRange?.lower ?: 0
    val maxEvIdx = evRange?.upper ?: 0
    val evStep = exposureState?.exposureCompensationStep?.toFloat() ?: 0.33f

    // Modernised Floating Glass Top Toolbar
    var topToolbarHeightPx by remember { mutableIntStateOf(0) }
    var bottomDeckHeightPx by remember { mutableIntStateOf(0) }

    val topIconToolbar: @Composable (CameraResponsiveMetrics) -> Unit = { metrics ->
        val flashIcon = when (hudState.flashMode) {
            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
            else -> Icons.Rounded.FlashOff
        }
        val activeToolsCount = remember(
            hudState.showGrid,
            stampConfig.timerDelaySeconds,
            isTorchEnabled,
            isBurstMode,
            isAutoMode,
            stampConfig.showDigitalLevel,
            exposureIndex
        ) {
            listOf(
                hudState.showGrid,
                stampConfig.timerDelaySeconds > 0,
                isTorchEnabled,
                isBurstMode,
                isAutoMode,
                stampConfig.showDigitalLevel,
                exposureIndex != 0
            ).count { it }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { topToolbarHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xEB0A0D13),
                            Color(0xC00D1119),
                            if (isFullScreenCamera) Color.Transparent else Color(0xCC0D1119)
                        )
                    )
                )
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
                    .height(metrics.topBarHeight)
                    .padding(horizontal = metrics.topBarHorizontalPadding)
                    .testTag("camera_quick_settings_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Pro Tools Pill
                ModernGlassCircleButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Toggle camera tools",
                    active = hudState.showToolsDrawer,
                    touchSize = metrics.topTouchSize,
                    buttonSize = metrics.topButtonSize,
                    iconSize = metrics.topIconSize,
                    badgeDot = !hudState.showToolsDrawer && activeToolsCount > 0,
                    badgeDotColor = ShutterGold,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleToolsDrawer()
                    },
                    testTag = "camera_tools_drawer_toggle"
                )

                // 2. Center Grouped Glass Capsule: Flash | Auto Capture | Map | File Name
                ModernFloatingCapsule(
                    horizontalPadding = metrics.topCapsuleHPadding,
                    verticalPadding = metrics.topCapsuleVPadding,
                    itemSpacing = metrics.topCapsuleSpacing,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 4.dp)
                        .horizontalScroll(rememberScrollState())
                ) {
                    ModernGlassCircleButton(
                        icon = flashIcon,
                        contentDescription = stringResource(R.string.toggle_flash),
                        active = hudState.flashMode != ImageCapture.FLASH_MODE_OFF,
                        touchSize = metrics.topTouchSize,
                        buttonSize = metrics.topButtonSize,
                        iconSize = metrics.topIconSize,
                        standaloneGlass = false,
                        badgeText = when (hudState.flashMode) {
                            ImageCapture.FLASH_MODE_ON -> "ON"
                            ImageCapture.FLASH_MODE_AUTO -> "A"
                            else -> null
                        },
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleFlashMode()
                        },
                        testTag = "flash_toggle_button"
                    )

                    ModernGlassCircleButton(
                        icon = Icons.Rounded.MotionPhotosAuto,
                        contentDescription = "Toggle Auto Capture mode",
                        active = isAutoMode,
                        activeColor = TelemetryEmerald,
                        touchSize = metrics.topTouchSize,
                        buttonSize = metrics.topButtonSize,
                        iconSize = metrics.topIconSize,
                        standaloneGlass = false,
                        badgeText = if (isAutoMode) "${hudState.autoCaptureIntervalSeconds}s" else null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleAutoCaptureMode()
                            viewModel.setStatusMessage(
                                if (!isAutoMode) {
                                    "Auto Capture (${hudState.autoCaptureIntervalSeconds}s interval)"
                                } else {
                                    "Single Photo Mode"
                                }
                            )
                        },
                        testTag = "camera_auto_capture_toggle_button"
                    )

                    ModernGlassCircleButton(
                        icon = Icons.Rounded.TravelExplore,
                        contentDescription = "Open interactive in-app map",
                        active = false,
                        touchSize = metrics.topTouchSize,
                        buttonSize = metrics.topButtonSize,
                        iconSize = metrics.topIconSize,
                        standaloneGlass = false,
                        badgeDot = telemetry.hasFix,
                        badgeDotColor = TelemetryEmerald,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenImageOnMap()
                        },
                        testTag = "camera_image_on_map_button"
                    )

                    ModernGlassCircleButton(
                        icon = Icons.Rounded.DriveFileRenameOutline,
                        contentDescription = stringResource(R.string.camera_file_name),
                        active = stampConfig.customFileNameEnabled,
                        touchSize = metrics.topTouchSize,
                        buttonSize = metrics.topButtonSize,
                        iconSize = metrics.topIconSize,
                        standaloneGlass = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenFileName()
                        },
                        testTag = "camera_file_name_top_button"
                    )
                }

                // 3. Settings Pill (shows emerald badge when update available)
                ModernGlassCircleButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Open camera and app settings",
                    active = false,
                    touchSize = metrics.topTouchSize,
                    buttonSize = metrics.topButtonSize,
                    iconSize = metrics.topIconSize,
                    badgeDot = hasPendingUpdate,
                    badgeDotColor = TelemetryEmerald,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettings()
                    },
                    testTag = "camera_settings_button"
                )
            }
        }
    }

    val floatingToolsOverlay: @Composable (Dp, Dp) -> Unit = { topBarHeightDp, bottomDeckHeightDp ->
        AnimatedVisibility(
            visible = hudState.showToolsDrawer,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topBarHeightDp, bottom = bottomDeckHeightDp)
            ) {
                val maxDrawerHeight = (maxHeight - 8.dp).coerceAtLeast(180.dp)
                val scrimInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null
                        ) { viewModel.closeToolsDrawer() }
                )
                AnimatedVisibility(
                    visible = hudState.showToolsDrawer,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    CameraQuickToolsDrawer(
                        hudState = hudState,
                        config = stampConfig,
                        isTorchEnabled = isTorchEnabled,
                        isBurstMode = isBurstMode,
                        isAutoCaptureMode = isAutoMode,
                        exposureIndex = exposureIndex,
                        minExposureIndex = minEvIdx,
                        maxExposureIndex = maxEvIdx,
                        exposureStepEv = evStep,
                        onCycleRatio = { viewModel.cycleAspectRatio() },
                        onToggleGrid = { viewModel.toggleGrid() },
                        onCycleTimer = { viewModel.cycleTimerDelay() },
                        onToggleFullView = {
                            viewModel.toggleFullScreenCamera()
                            viewModel.closeToolsDrawer()
                        },
                        onToggleTorch = {
                            if (hudState.lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                viewModel.setStatusMessage("Torch is only available on the rear camera")
                            } else {
                                isTorchEnabled = !isTorchEnabled
                            }
                        },
                        onToggleMirror = {
                            viewModel.updateStampConfig { it.copy(mirrorFrontCamera = !it.mirrorFrontCamera) }
                        },
                        onToggleVoice = {
                            val nextVoice = !stampConfig.recordVideoWithVoice
                            viewModel.updateStampConfig { it.copy(recordVideoWithVoice = nextVoice) }
                            if (nextVoice && !hasAudioPermission) {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onToggleLevel = {
                            viewModel.updateStampConfig { it.copy(showDigitalLevel = !it.showDigitalLevel) }
                        },
                        onToggleAutoCapture = {
                            viewModel.toggleAutoCaptureMode()
                            viewModel.closeToolsDrawer()
                        },
                        onToggleBurstMode = {
                            isBurstMode = !isBurstMode
                            viewModel.setStatusMessage(if (isBurstMode) "3-Shot Burst Enabled" else "Single Capture Mode")
                        },
                        onCycleMapStyle = { viewModel.cycleMapStyle() },
                        onToggleOfflineMapMode = {
                            viewModel.updateStampConfig { it.copy(offlineOnlyMapMode = !it.offlineOnlyMapMode) }
                        },
                        onChangeExposureIndex = { idx -> exposureIndex = idx },
                        onCycleStampPosition = { viewModel.cycleStampPosition() },
                        onOpenNoteDialog = {
                            viewModel.closeToolsDrawer()
                            showNoteDialog = true
                        },
                        onImportPhoto = {
                            viewModel.closeToolsDrawer()
                            photoImportLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onOpenDriveSync = {
                            viewModel.closeToolsDrawer()
                            onOpenCloudSync()
                        },
                        modifier = Modifier.heightIn(max = maxDrawerHeight)
                    )
                }
            }
        }
    }

    val livePreviewContent = remember(context) {
        movableContentOf { previewModifier: Modifier ->
            val previewView = remember {
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            LaunchedEffect(
                hudState.lensFacing,
                hudState.captureMode,
                stampConfig.qrDetectionEnabled,
                stampConfig.videoQuality,
                imageCapture,
                resolutionSelector,
                cameraRetryTrigger
            ) {
                cameraErrorMessage = null
                val cameraProviderFuture = runCatching {
                    ProcessCameraProvider.getInstance(context.applicationContext)
                }.onFailure { err ->
                    Log.e("CameraScreen", "CameraProvider lookup failed synchronously", err)
                    activeCamera = null
                    boundImageCapture = null
                    cameraErrorMessage = "Camera failed to start. Please tap Retry."
                }.getOrNull() ?: return@LaunchedEffect
                cameraProviderFuture.addListener({
                    if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                        return@addListener
                    }
                    runCatching {
                        val provider = cameraProviderFuture.get()
                        val requestedSelector = CameraSelector.Builder()
                            .requireLensFacing(hudState.lensFacing)
                            .build()
                        val selectorCandidates = buildList {
                            if (runCatching { provider.hasCamera(requestedSelector) }.getOrDefault(false)) {
                                add(requestedSelector)
                            }
                            if (runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) &&
                                requestedSelector != CameraSelector.DEFAULT_BACK_CAMERA
                            ) {
                                add(CameraSelector.DEFAULT_BACK_CAMERA)
                            }
                            if (runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) &&
                                requestedSelector != CameraSelector.DEFAULT_FRONT_CAMERA
                            ) {
                                add(CameraSelector.DEFAULT_FRONT_CAMERA)
                            }
                            provider.availableCameraInfos.firstOrNull()?.cameraSelector?.let { first ->
                                if (first !in this) add(first)
                            }
                            if (isEmpty()) add(requestedSelector)
                        }
                        val selector = selectorCandidates.first()
                        if (selector != requestedSelector) {
                            viewModel.setStatusMessage(
                                if (selector == CameraSelector.DEFAULT_BACK_CAMERA) {
                                    "Selected camera unavailable — using rear camera"
                                } else {
                                    "Selected camera unavailable — using available camera"
                                }
                            )
                        }

                        // Only probe video encoder profiles in VIDEO mode so PHOTO opens instantly
                        // and avoids vendor CamcorderProfile exceptions on older Android versions.
                        val isVideoMode = hudState.captureMode == CameraCaptureMode.VIDEO
                        val supportedQualities = if (isVideoMode) {
                            val targetCameraInfo = runCatching { provider.getCameraInfo(selector) }.getOrNull()
                            if (targetCameraInfo != null) {
                                runCatching { CameraVideoCapabilityHelper.getSupportedQualities(targetCameraInfo) }
                                    .getOrDefault(emptyList())
                            } else {
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                        val hasVideoCapabilities = !isVideoMode || supportedQualities.isNotEmpty()
                        val effectiveVideoCapture = if (isVideoMode && supportedQualities.isNotEmpty()) {
                            runCatching {
                                val qualitySelector = CameraVideoCapabilityHelper.buildQualitySelector(
                                    desired = stampConfig.videoQuality,
                                    supportedQualities = supportedQualities
                                )
                                val recorder = Recorder.Builder()
                                    .setQualitySelector(qualitySelector)
                                    .build()
                                VideoCapture.Builder(recorder)
                                    .setDynamicRange(DynamicRange.SDR)
                                    .setTargetRotation(deviceOrientation.surfaceRotation)
                                    .build()
                            }.onFailure { err ->
                                Log.w("CameraScreen", "VideoCapture setup failed on this device", err)
                            }.getOrNull()
                        } else {
                            null
                        }

                        isVideoCaptureSupportedForLens = hasVideoCapabilities
                        boundVideoCapture = effectiveVideoCapture
                        if (!hasVideoCapabilities) {
                            pendingStartQuickVideo = false
                            pendingQuickVideoFromLongPress = false
                        }

                        fun bindLegacyFallback(targetSelector: CameraSelector): Pair<Camera, ImageCapture>? {
                            return runCatching {
                                provider.unbindAll()
                                imageAnalysis.clearAnalyzer()
                                val legacyPreview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val legacyImageCapture = ImageCapture.Builder().build().also {
                                    runCatching { it.flashMode = hudState.flashMode }
                                    runCatching { it.targetRotation = deviceOrientation.surfaceRotation }
                                }
                                val bound = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    targetSelector,
                                    legacyPreview,
                                    legacyImageCapture
                                )
                                bound to legacyImageCapture
                            }.onFailure { err ->
                                Log.w("CameraScreen", "Legacy camera bind fallback failed", err)
                            }.getOrNull()
                        }

                        val preview = Preview.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .build()
                            .also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                        provider.unbindAll()

                        fun bindWithOptionalViewPort(
                            targetSelector: CameraSelector,
                            vararg useCases: UseCase
                        ): Camera? {
                            val vp = if (previewView.width > 0 && previewView.height > 0) {
                                runCatching { previewView.viewPort }.getOrNull()
                            } else {
                                null
                            }
                            if (vp != null) {
                                val grouped = runCatching {
                                    val group = UseCaseGroup.Builder()
                                        .setViewPort(vp)
                                        .apply { useCases.forEach { addUseCase(it) } }
                                        .build()
                                    provider.bindToLifecycle(lifecycleOwner, targetSelector, group)
                                }.onFailure { err ->
                                    Log.w("CameraScreen", "UseCaseGroup ViewPort bind failed; falling back to plain bind", err)
                                }.getOrNull()
                                if (grouped != null) return grouped
                            }
                            return provider.bindToLifecycle(lifecycleOwner, targetSelector, *useCases)
                        }

                        var finalCam: Camera? = null
                        var finalImageCapture: ImageCapture = imageCapture

                        if (isVideoMode) {
                            imageAnalysis.clearAnalyzer()
                            if (effectiveVideoCapture != null) {
                                finalCam = runCatching {
                                    isVideoBoundWithCamera = true
                                    bindWithOptionalViewPort(selector, preview, effectiveVideoCapture)
                                }.onFailure { err ->
                                    Log.w("CameraScreen", "Video bind failed; falling back to photo", err)
                                }.getOrNull()
                            }
                            if (finalCam == null) {
                                isVideoBoundWithCamera = false
                                finalCam = runCatching {
                                    provider.unbindAll()
                                    bindWithOptionalViewPort(selector, preview, imageCapture)
                                }.getOrNull()
                            }
                        } else if (stampConfig.qrDetectionEnabled) {
                            imageAnalysis.setAnalyzer(qrAnalysisExecutor) { proxy ->
                                try {
                                    val now = System.currentTimeMillis()
                                    if (now - lastQrScanMs >= 700L) {
                                        lastQrScanMs = now
                                        val plane = proxy.planes.firstOrNull()
                                        if (plane != null) {
                                            val buf = plane.buffer
                                            val needed = buf.remaining()
                                            val existing = qrBufferHolder[0]
                                            val bytes = if (existing != null && existing.size == needed) {
                                                existing
                                            } else {
                                                ByteArray(needed).also { qrBufferHolder[0] = it }
                                            }
                                            buf.get(bytes)
                                            val decoded = QrCodeHelper.decodeQrFromYPlane(
                                                yBytes = bytes,
                                                width = proxy.width,
                                                height = proxy.height
                                            )
                                            if (decoded != null) {
                                                viewModel.updateDetectedQrCode(decoded)
                                            }
                                        }
                                    }
                                } finally {
                                    proxy.close()
                                }
                            }
                            isVideoBoundWithCamera = false
                            finalCam = runCatching {
                                bindWithOptionalViewPort(selector, preview, imageCapture, imageAnalysis)
                            }.onFailure { err ->
                                Log.w("CameraScreen", "QR analysis bind failed; dropping analyzer", err)
                            }.getOrNull()

                            if (finalCam == null) {
                                imageAnalysis.clearAnalyzer()
                                finalCam = runCatching {
                                    provider.unbindAll()
                                    bindWithOptionalViewPort(selector, preview, imageCapture)
                                }.getOrNull()
                            }
                        } else {
                            imageAnalysis.clearAnalyzer()
                            isVideoBoundWithCamera = false
                            finalCam = runCatching {
                                bindWithOptionalViewPort(selector, preview, imageCapture)
                            }.onFailure { err ->
                                Log.w("CameraScreen", "Primary camera bind failed; trying legacy fallback", err)
                            }.getOrNull()
                        }

                        // Tier 3 & 4: Legacy Android compatibility bind without ResolutionSelector
                        // across every available camera selector.
                        if (finalCam == null) {
                            isVideoBoundWithCamera = false
                            boundVideoCapture = null
                            for (candidate in selectorCandidates) {
                                val legacyResult = bindLegacyFallback(candidate)
                                if (legacyResult != null) {
                                    finalCam = legacyResult.first
                                    finalImageCapture = legacyResult.second
                                    break
                                }
                            }
                        }

                        if (finalCam == null) {
                            activeCamera = null
                            boundImageCapture = null
                            cameraErrorMessage = "Unable to open camera on this device. Close other camera apps and tap Retry."
                            Log.e("CameraScreen", "All CameraX bind tiers failed on API ${android.os.Build.VERSION.SDK_INT}")
                        } else {
                            activeCamera = finalCam
                            boundImageCapture = finalImageCapture
                            cameraErrorMessage = null
                            runCatching {
                                val zState = finalCam.cameraInfo.zoomState.value
                                if (zState != null) {
                                    viewModel.updateZoomBounds(zState.minZoomRatio, zState.maxZoomRatio)
                                }
                                val live = viewModel.hudState.value
                                val restored = live.zoomRatio.coerceIn(live.minZoomRatio, live.maxZoomRatio)
                                finalCam.cameraControl.setZoomRatio(restored)
                            }
                        }
                    }.onFailure { err ->
                        Log.e("CameraScreen", "ProcessCameraProvider init failed on API ${android.os.Build.VERSION.SDK_INT}", err)
                        activeCamera = null
                        boundImageCapture = null
                        cameraErrorMessage = "Camera failed to start. Please tap Retry."
                    }
                }, ContextCompat.getMainExecutor(context))
            }

            AndroidView(
                factory = {
                    livePreviewView = previewView
                    previewView
                },
                update = { view ->
                    livePreviewView = view
                },
                modifier = previewModifier.onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        previewFrameWidthPx = size.width
                        previewFrameHeightPx = size.height
                    }
                }
            )
        }
    }

    val currentTapAction by rememberUpdatedState(stampConfig.screenTapAction)
    val viewfinderGestureModifier = Modifier.pointerInput(hasCameraPermission, activeCamera) {
        if (!hasCameraPermission) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var wasMultiTouch = false
            var movedSignificantly = false
            val downPos = down.position
            var lastSinglePos = downPos
            val touchSlopPx = viewConfiguration.touchSlop

            while (true) {
                val event = awaitPointerEvent()
                val pressedChanges = event.changes.filter { it.pressed }
                if (pressedChanges.isEmpty()) break

                if (pressedChanges.size >= 2) {
                    wasMultiTouch = true
                    isPinchingZoom = true
                    val zoomFactor = event.calculateZoom()
                    if (zoomFactor.isFinite() && abs(zoomFactor - 1f) > 0.002f) {
                        val currentZoom = viewModel.hudState.value.zoomRatio
                        applyZoomImmediate(currentZoom * zoomFactor, revealSlider = true)
                    }
                    event.changes.forEach { it.consume() }
                } else {
                    val only = pressedChanges.first()
                    lastSinglePos = only.position
                    if ((only.position - downPos).getDistance() > touchSlopPx) {
                        movedSignificantly = true
                    }
                }
            }

            if (isPinchingZoom) {
                isPinchingZoom = false
                zoomSliderInteractionTick += 1
            }

            if (!wasMultiTouch && !movedSignificantly) {
                when (currentTapAction) {
                    ScreenTapAction.CAPTURE -> triggerPrimaryShutter()
                    ScreenTapAction.FOCUS -> {
                        val pv = livePreviewView
                        if (pv != null && pv.width > 0 && pv.height > 0) {
                            focusSequence += 1
                            val seq = focusSequence
                            focusReticle = FocusReticleState(
                                point = lastSinglePos,
                                isFocused = null,
                                sequenceId = seq
                            )
                            val point = pv.meteringPointFactory.createPoint(lastSinglePos.x, lastSinglePos.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(4, TimeUnit.SECONDS)
                                .build()
                            val future = activeCamera?.cameraControl?.startFocusAndMetering(action)
                            future?.addListener(
                                {
                                    val focused = runCatching { future.get().isFocusSuccessful }
                                        .getOrDefault(true)
                                    if (focusReticle?.sequenceId == seq) {
                                        focusReticle = focusReticle?.copy(isFocused = focused)
                                    }
                                },
                                ContextCompat.getMainExecutor(context)
                            )
                        }
                    }
                    ScreenTapAction.OFF -> Unit
                }
            }
        }
    }

    val zoomOptions = remember(hudState.minZoomRatio, hudState.maxZoomRatio) {
        buildList {
            if (hudState.minZoomRatio < 0.95f) {
                val wideStep = (kotlin.math.round(hudState.minZoomRatio * 10f) / 10f)
                    .coerceAtLeast(hudState.minZoomRatio)
                add(wideStep)
            }
            add(1f)
            if (hudState.maxZoomRatio >= 2f) add(2f)
            if (hudState.maxZoomRatio >= 3f && size < 4) add(3f)
            if (hudState.maxZoomRatio >= 5f && size < 4) add(5f)
        }
    }

    val viewfinderOverlays: @Composable (Boolean, CameraResponsiveMetrics, Dp, Dp) -> Unit =
        { fullScreenOverlay, metrics, topSafeInset, bottomSafeInset ->
            Box(modifier = Modifier.fillMaxSize()) {
                val topInsetPad = if (fullScreenOverlay) topSafeInset + 6.dp else 8.dp
                val bottomControlsReserve = if (fullScreenOverlay) bottomSafeInset + 6.dp else 6.dp
                val isFrontCam = hudState.lensFacing == CameraSelector.LENS_FACING_FRONT

                if (hudState.showGrid) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val lineColor = Color.White.copy(alpha = 0.16f)
                        drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = 0.9.dp.toPx())
                        drawLine(lineColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = 0.9.dp.toPx())
                        drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = 0.9.dp.toPx())
                        drawLine(lineColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = 0.9.dp.toPx())
                    }
                }

                if (stampConfig.showDigitalLevel) {
                    ScopedDigitalHorizonLevel(
                        viewModel = viewModel,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    val activeReticle = focusReticle
                    if (activeReticle != null) {
                        TapFocusReticleOverlay(
                            reticle = activeReticle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CenterFocusBracketsGuide(modifier = Modifier.align(Alignment.Center))
                    }
                }

                // Countdown Overlay (3s / 10s Timer)
                if (hudState.countdownRemaining > 0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(92.dp)
                            .border(2.dp, ShutterGold, CircleShape)
                            .testTag("camera_timer_countdown_badge")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = hudState.countdownRemaining.toString(),
                                fontSize = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ShutterGold
                            )
                        }
                    }
                }

                // Shutter Flash
                AnimatedVisibility(
                    visible = shutterFlash,
                    enter = fadeIn(animationSpec = tween(45)),
                    exit = fadeOut(animationSpec = tween(110)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.52f))
                    )
                }

                // Non-overlapping HUD stack constrained safely between top toolbar and bottom deck
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInsetPad, bottom = bottomControlsReserve),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 1. Top Status Bar Row (Left orientation/REC/AUTO pill | Right Offline/Sync + GPS pill)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f, fill = false)) {
                                if (hudState.isAutoCapturing) {
                                    Surface(
                                        color = Color(0xD90A2E23),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .border(1.dp, TelemetryEmerald, CircleShape)
                                            .clip(CircleShape)
                                            .clickable { stopAutoCaptureLoop(notify = true) }
                                            .testTag("camera_auto_capture_status_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(
                                                horizontal = metrics.statusHPadding,
                                                vertical = metrics.statusVPadding
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MotionPhotosAuto,
                                                contentDescription = "Auto Capture active",
                                                tint = TelemetryEmerald,
                                                modifier = Modifier.size(metrics.statusIconSize)
                                            )
                                            Text(
                                                text = "AUTO #${hudState.autoCaptureCount} • ${hudState.autoCaptureCountdownSec}s • STOP",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = metrics.statusFontSize,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else if (hudState.isRecordingVideo) {
                                    val mins = hudState.recordingElapsedSeconds / 60
                                    val secs = hudState.recordingElapsedSeconds % 60
                                    Surface(
                                        color = Color(0xFFD92D20),
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("video_recording_timer_pill")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(
                                                horizontal = metrics.statusHPadding,
                                                vertical = metrics.statusVPadding
                                            )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                            Text(
                                                text = String.format(Locale.US, "REC %02d:%02d", mins, secs),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = metrics.statusFontSize,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                } else {
                                    ViewfinderOrientationStatusPill(
                                        orientation = deviceOrientation,
                                        fontSize = metrics.statusFontSize,
                                        iconSize = metrics.statusIconSize,
                                        horizontalPadding = metrics.statusHPadding,
                                        verticalPadding = metrics.statusVPadding
                                    )
                                }
                            }

                            Spacer(Modifier.width(6.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                CameraOfflineSyncStatusIcon(
                                    state = offlineSyncState,
                                    iconSize = metrics.statusIconSize,
                                    fontSize = metrics.statusFontSize,
                                    verticalPadding = metrics.statusVPadding,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (offlineSyncState.mode) {
                                            CameraConnectivitySyncMode.OFFLINE_MODE -> {
                                                val cachedMsg = if (offlineSyncState.pendingCount > 0) {
                                                    "Offline Mode · ${offlineSyncState.pendingCount} geotag update(s) cached for sync"
                                                } else {
                                                    "Offline Mode · Using cached map tiles & local GPS"
                                                }
                                                viewModel.setStatusMessage(cachedMsg)
                                            }
                                            CameraConnectivitySyncMode.SYNC_PENDING -> {
                                                viewModel.requestPendingMetadataSync()
                                                viewModel.setStatusMessage(
                                                    if (offlineSyncState.pendingCount > 0) {
                                                        "Sync Pending · Re-syncing ${offlineSyncState.pendingCount} cached location update(s)..."
                                                    } else {
                                                        "Sync Pending · Re-syncing location metadata..."
                                                    }
                                                )
                                            }
                                            CameraConnectivitySyncMode.ONLINE_SYNCED -> {
                                                viewModel.requestPendingMetadataSync()
                                                viewModel.setStatusMessage("Online · Location telemetry & geotags synced")
                                            }
                                        }
                                    }
                                )

                                CompactGpsStatusPill(
                                    signalState = telemetry.signalState,
                                    accuracyMeters = telemetry.accuracyMeters,
                                    satellitesUsed = telemetry.satellitesUsed,
                                    satellitesVisible = telemetry.satellitesVisible,
                                    offlineOnly = stampConfig.offlineOnlyMapMode,
                                    isDeviceLocationEnabled = isDeviceLocationEnabled,
                                    hasLocationPermission = hasLocationPermission,
                                    fontSize = metrics.statusFontSize,
                                    iconSize = metrics.statusIconSize,
                                    horizontalPadding = metrics.statusHPadding,
                                    verticalPadding = metrics.statusVPadding,
                                    onTapAction = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when {
                                            !hasLocationPermission -> {
                                                permissionLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                                    )
                                                )
                                            }
                                            !isDeviceLocationEnabled -> {
                                                runCatching {
                                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                                }
                                            }
                                            else -> {
                                                viewModel.refreshDeviceLocation(true)
                                                viewModel.setStatusMessage("Refreshing device GPS fix...")
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // Detected Live QR Code Banner cleanly below top status row
                        val qrText = hudState.detectedQrText
                        if (qrText != null && stampConfig.qrDetectionEnabled) {
                            DetectedQrActionBanner(
                                qrText = qrText,
                                context = context,
                                onDismiss = { viewModel.updateDetectedQrCode(null) },
                                onOpenGeoLocation = { lat, lon ->
                                    viewModel.updateDetectedQrCode(null)
                                    onOpenInAppMapCoords(lat, lon)
                                },
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    // 2. Flexible Middle Region for Stamp Card (zero collision with top status pills or zoom strip)
                    val isTopStamp = stampConfig.stampPosition == StampPosition.TOP_LEFT ||
                        stampConfig.stampPosition == StampPosition.TOP_CENTER ||
                        stampConfig.stampPosition == StampPosition.TOP_RIGHT

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        val stampAlign = when (stampConfig.stampPosition) {
                            StampPosition.TOP_LEFT -> Alignment.TopStart
                            StampPosition.TOP_CENTER -> Alignment.TopCenter
                            StampPosition.TOP_RIGHT -> Alignment.TopEnd
                            StampPosition.BOTTOM_LEFT -> Alignment.BottomStart
                            StampPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                            StampPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                        }
                        val stampHorizontalAlign = when (stampConfig.stampPosition) {
                            StampPosition.TOP_LEFT, StampPosition.BOTTOM_LEFT -> Alignment.Start
                            StampPosition.TOP_CENTER, StampPosition.BOTTOM_CENTER -> Alignment.CenterHorizontally
                            StampPosition.TOP_RIGHT, StampPosition.BOTTOM_RIGHT -> Alignment.End
                        }
                        val isStampHidden = hudState.isStampOverlayHidden
                        val hiddenHintText = stringResource(R.string.camera_template_hidden_hint)
                        val toggleStampOverlay = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val willHide = !hudState.isStampOverlayHidden
                            viewModel.toggleStampOverlayHidden()
                            if (willHide) {
                                viewModel.setStatusMessage(hiddenHintText)
                            }
                        }

                        Column(
                            horizontalAlignment = stampHorizontalAlign,
                            modifier = Modifier.align(stampAlign)
                        ) {
                            if (!isTopStamp) {
                                StampOverlayToggleArrow(
                                    isHidden = isStampHidden,
                                    isTopStamp = false,
                                    onClick = toggleStampOverlay
                                )
                            }

                            AnimatedVisibility(
                                visible = !isStampHidden,
                                enter = expandVertically(
                                    expandFrom = if (isTopStamp) Alignment.Top else Alignment.Bottom
                                ) + fadeIn(),
                                exit = shrinkVertically(
                                    shrinkTowards = if (isTopStamp) Alignment.Top else Alignment.Bottom
                                ) + fadeOut()
                            ) {
                                StampPreviewCard(
                                    telemetry = telemetry,
                                    config = stampConfig,
                                    miniMapBitmap = miniMapBitmap,
                                    isFrontCamera = isFrontCam,
                                    onMiniMapClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenImageOnMap()
                                    },
                                    onClick = { viewModel.cycleStampTemplate() },
                                    modifier = Modifier.testTag("camera_stamp_preview_card")
                                )
                            }

                            if (isTopStamp) {
                                StampOverlayToggleArrow(
                                    isHidden = isStampHidden,
                                    isTopStamp = true,
                                    onClick = toggleStampOverlay
                                )
                            }
                        }
                    }

                    // 3. Bottom Floating Controls Strip (Auto Interval + Responsive Scrollable Zoom/Torch/Burst/Pause)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Auto-Capture Interval Selector Strip when AUTO mode is active
                        AnimatedVisibility(visible = hudState.captureMode == CameraCaptureMode.AUTO_CAPTURE) {
                            ModernFloatingCapsule(
                                containerColor = Color(0xBA0E1621),
                                borderColor = TelemetryEmerald.copy(alpha = 0.55f),
                                horizontalPadding = metrics.topCapsuleHPadding,
                                verticalPadding = metrics.topCapsuleVPadding,
                                itemSpacing = metrics.topCapsuleSpacing,
                                modifier = Modifier.testTag("auto_capture_interval_bar")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MotionPhotosAuto,
                                    contentDescription = "Auto capture interval",
                                    tint = TelemetryEmerald,
                                    modifier = Modifier
                                        .padding(start = 5.dp, end = 3.dp)
                                        .size(metrics.miniPillIconSize)
                                )
                                listOf(3, 5, 10).forEach { sec ->
                                    val selected = hudState.autoCaptureIntervalSeconds == sec
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .defaultMinSize(
                                                minWidth = metrics.zoomItemMinWidth,
                                                minHeight = metrics.zoomItemMinHeight
                                            )
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.setAutoCaptureInterval(sec)
                                            }
                                            .testTag("auto_interval_${sec}s")
                                    ) {
                                        Surface(
                                            color = if (selected) TelemetryEmerald else Color.Transparent,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "${sec}s",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = metrics.zoomFontSize,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (selected) Color(0xFF0A1410) else Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Live magnification readout badge while actively pinching
                        AnimatedVisibility(
                            visible = isPinchingZoom,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Surface(
                                color = Color(0xCC0D131C),
                                shape = CircleShape,
                                modifier = Modifier
                                    .border(1.dp, ShutterGold.copy(alpha = 0.7f), CircleShape)
                                    .testTag("camera_pinch_zoom_badge")
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1fx", hudState.zoomRatio),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ShutterGold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }

                        // Compact One-Handed Zoom Slider (revealed on pinch or tapping active zoom preset)
                        AnimatedVisibility(
                            visible = showZoomSlider && hudState.maxZoomRatio > hudState.minZoomRatio + 0.05f,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            ModernFloatingCapsule(
                                containerColor = Color(0xCC0E141D),
                                borderColor = Color.White.copy(alpha = 0.18f),
                                horizontalPadding = 6.dp,
                                verticalPadding = 2.dp,
                                itemSpacing = 4.dp,
                                modifier = Modifier
                                    .widthIn(max = 320.dp)
                                    .fillMaxWidth(0.9f)
                                    .testTag("camera_zoom_slider_bar")
                            ) {
                                IconButton(
                                    onClick = {
                                        val step = if (hudState.zoomRatio <= 2f) 0.2f else 0.5f
                                        applyZoomImmediate(hudState.zoomRatio - step, revealSlider = true)
                                    },
                                    modifier = Modifier.testTag("camera_zoom_out_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "Zoom out",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Slider(
                                    value = hudState.zoomRatio.coerceIn(hudState.minZoomRatio, hudState.maxZoomRatio),
                                    onValueChange = { next ->
                                        applyZoomImmediate(next, revealSlider = true)
                                    },
                                    valueRange = hudState.minZoomRatio..hudState.maxZoomRatio,
                                    colors = SliderDefaults.colors(
                                        thumbColor = ShutterGold,
                                        activeTrackColor = ShutterGold,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("camera_zoom_slider")
                                )
                                IconButton(
                                    onClick = {
                                        val step = if (hudState.zoomRatio < 2f) 0.2f else 0.5f
                                        applyZoomImmediate(hudState.zoomRatio + step, revealSlider = true)
                                    },
                                    modifier = Modifier.testTag("camera_zoom_in_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Zoom in",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Floating Zoom + Quick Pro Toggle Strip (scrollable on narrow screens so buttons never collide)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ZoomSelectorPill(
                                zoomOptions = zoomOptions,
                                currentZoom = hudState.zoomRatio,
                                onSelectZoom = { chosen ->
                                    val tappedAlreadySelected = abs(hudState.zoomRatio - chosen) < 0.2f
                                    if (tappedAlreadySelected && hudState.maxZoomRatio > hudState.minZoomRatio + 0.05f) {
                                        showZoomSlider = !showZoomSlider
                                        zoomSliderInteractionTick += 1
                                    } else {
                                        applyZoomImmediate(chosen, revealSlider = false)
                                    }
                                },
                                itemMinWidth = metrics.zoomItemMinWidth,
                                itemMinHeight = metrics.zoomItemMinHeight,
                                circleSize = metrics.zoomCircleSize,
                                fontSize = metrics.zoomFontSize
                            )

                            if (hudState.isRecordingVideo) {
                                ModernMiniTogglePill(
                                    icon = if (isVideoPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = if (isVideoPaused) "Resume" else "Pause",
                                    active = isVideoPaused,
                                    horizontalPadding = metrics.miniPillHPadding,
                                    verticalPadding = metrics.miniPillVPadding,
                                    iconSize = metrics.miniPillIconSize,
                                    fontSize = metrics.miniPillFontSize,
                                    minHeight = metrics.miniPillMinHeight,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isVideoPaused) {
                                            activeRecording?.resume()
                                            isVideoPaused = false
                                        } else {
                                            activeRecording?.pause()
                                            isVideoPaused = true
                                        }
                                    },
                                    testTag = "video_pause_resume_button"
                                )
                            }

                            if (hudState.lensFacing == CameraSelector.LENS_FACING_BACK) {
                                ModernMiniTogglePill(
                                    icon = Icons.Rounded.FlashlightOn,
                                    label = if (isTorchEnabled) "Torch ON" else "Torch",
                                    active = isTorchEnabled,
                                    horizontalPadding = metrics.miniPillHPadding,
                                    verticalPadding = metrics.miniPillVPadding,
                                    iconSize = metrics.miniPillIconSize,
                                    fontSize = metrics.miniPillFontSize,
                                    minHeight = metrics.miniPillMinHeight,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isTorchEnabled = !isTorchEnabled
                                    },
                                    testTag = "camera_quick_torch_pill"
                                )
                            }

                            if (hudState.captureMode != CameraCaptureMode.VIDEO && !hudState.isRecordingVideo) {
                                ModernMiniTogglePill(
                                    icon = Icons.Rounded.BurstMode,
                                    label = if (isBurstMode) "3x Burst" else "Burst",
                                    active = isBurstMode,
                                    horizontalPadding = metrics.miniPillHPadding,
                                    verticalPadding = metrics.miniPillVPadding,
                                    iconSize = metrics.miniPillIconSize,
                                    fontSize = metrics.miniPillFontSize,
                                    minHeight = metrics.miniPillMinHeight,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isBurstMode = !isBurstMode
                                    },
                                    testTag = "camera_quick_burst_pill"
                                )
                            }
                        }
                    }
                }
            }
        }

    // Modernised Bottom Pro Camera Deck
    val bottomCameraDeck: @Composable (CameraResponsiveMetrics) -> Unit = { metrics ->
        val visibleModes = remember(stampConfig.showReportsModeOnCamera) {
            buildList {
                add(CameraCaptureMode.SHARE_PHOTO)
                add(CameraCaptureMode.PHOTO)
                add(CameraCaptureMode.AUTO_CAPTURE)
                add(CameraCaptureMode.VIDEO)
                if (stampConfig.showReportsModeOnCamera) {
                    add(CameraCaptureMode.REPORTS)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { bottomDeckHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (isFullScreenCamera) Color(0xCE0C1017) else Color(0xF50E131B),
                            if (isFullScreenCamera) Color(0xDF07090D) else Color(0xFF07090D)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(bottom = metrics.deckBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(metrics.deckSpacing)
        ) {
            // Subtle modern hairline glow divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.22f),
                                TelemetryEmerald.copy(alpha = 0.35f),
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
            )

            val quickVideoHintActive = hudState.isRecordingVideo && hudState.isQuickVideoHold
            AnimatedVisibility(visible = quickVideoHintActive || hudState.statusMessage != null) {
                if (quickVideoHintActive) {
                    Surface(
                        color = Color(0xE6260B0C),
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.72f), CircleShape)
                            .testTag("camera_quick_video_hint_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = if (hudState.isQuickVideoLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = if (hudState.isQuickVideoLocked) Color(0xFFFF5252) else ShutterGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (hudState.isQuickVideoLocked) {
                                    "Video locked · Tap Stop to finish"
                                } else {
                                    "Recording video · Release to save · Slide left to lock"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .border(1.dp, ShutterGold.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Text(
                            text = hudState.statusMessage.orEmpty(),
                            color = ShutterGold,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Sleek Stadium Mode Rail with horizontal scroll safety on narrow screens
            ModernFloatingCapsule(
                containerColor = Color.White.copy(alpha = 0.07f),
                borderColor = Color.White.copy(alpha = 0.14f),
                horizontalPadding = metrics.topCapsuleHPadding,
                verticalPadding = metrics.topCapsuleVPadding,
                itemSpacing = metrics.topCapsuleSpacing,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                visibleModes.forEach { mode ->
                    val isSelected = hudState.captureMode == mode
                    val activeAccent = if (mode == CameraCaptureMode.AUTO_CAPTURE) TelemetryEmerald else ShutterGold
                    val pillBg by animateColorAsState(
                        targetValue = if (isSelected) activeAccent else Color.Transparent,
                        label = "modePillBg"
                    )
                    val modeIcon = when (mode) {
                        CameraCaptureMode.SHARE_PHOTO -> Icons.Rounded.IosShare
                        CameraCaptureMode.PHOTO -> Icons.Rounded.PhotoCamera
                        CameraCaptureMode.AUTO_CAPTURE -> Icons.Rounded.MotionPhotosAuto
                        CameraCaptureMode.VIDEO -> Icons.Rounded.Videocam
                        CameraCaptureMode.REPORTS -> Icons.Rounded.Description
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minHeight = metrics.modeMinHeight)
                            .clip(CircleShape)
                            .clickable(enabled = !hudState.isRecordingVideo) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (mode == CameraCaptureMode.REPORTS) {
                                    onOpenPdfReport()
                                } else {
                                    viewModel.setCaptureMode(mode)
                                }
                            }
                            .testTag("camera_mode_${mode.name.lowercase()}")
                    ) {
                        Surface(
                            color = pillBg,
                            shape = CircleShape
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(
                                    horizontal = metrics.modeHPadding,
                                    vertical = metrics.modeVPadding
                                )
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color(0xFF101419) else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(metrics.modeIconSize)
                                )
                                Text(
                                    text = mode.label,
                                    fontSize = metrics.modeFontSize,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF101419) else Color.White.copy(alpha = 0.85f),
                                    letterSpacing = 0.2.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Responsive 5-Item Bottom Action Row: Gallery | Locations | Dual-Ring Shutter | Switch Camera | Template
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // 1. Gallery (circular glass photo pod -> Gallery)
                val thumbInteraction = remember { MutableInteractionSource() }
                val thumbPressed by thumbInteraction.collectIsPressedAsState()
                val thumbScale by animateFloatAsState(
                    targetValue = if (thumbPressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
                    label = "thumbPodScale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(metrics.podSpacing),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 44.dp)
                        .scale(thumbScale)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = thumbInteraction,
                            indication = null
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenGallery()
                        }
                        .padding(vertical = 3.dp, horizontal = 2.dp)
                        .testTag("camera_gallery_thumb_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(metrics.podCircleSize)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(
                                1.5.dp,
                                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.82f), TelemetryEmerald.copy(alpha = 0.7f))),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumbPhoto = latestPhoto
                        if (thumbPhoto != null) {
                            val thumbReq = remember(thumbPhoto.mediaUri) {
                                ImageRequest.Builder(context)
                                    .data(thumbPhoto.mediaUri)
                                    .size(160)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = thumbReq,
                                contentDescription = "Open latest capture gallery",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Collections,
                                contentDescription = "Open photo gallery",
                                tint = Color.White,
                                modifier = Modifier.size(metrics.podIconSize)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.camera_collection),
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = metrics.podLabelFontSize,
                        lineHeight = (metrics.podLabelFontSize.value + 1.5f).sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 2. Locations (circular glass pod, highlights emerald when pinned)
                ModernDeckPodButton(
                    icon = Icons.Rounded.LocationOn,
                    label = stringResource(R.string.camera_locations),
                    active = stampConfig.useManualLocation,
                    activeColor = TelemetryEmerald,
                    podCircleSize = metrics.podCircleSize,
                    iconSize = metrics.podIconSize,
                    labelFontSize = metrics.podLabelFontSize,
                    podSpacing = metrics.podSpacing,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenLocations()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("camera_locations_button")
                )

                // 3. Signature Multi-Ring Pro Shutter (Tap = Photo, Long-Press = Video)
                ProShutterButton(
                    hasCameraPermission = hasCameraPermission,
                    captureMode = hudState.captureMode,
                    isCapturing = hudState.isCapturing,
                    isRecordingVideo = hudState.isRecordingVideo,
                    isQuickVideoLocked = hudState.isQuickVideoLocked,
                    isAutoCapturing = hudState.isAutoCapturing,
                    isBurstMode = isBurstMode,
                    countdownRemaining = hudState.countdownRemaining,
                    autoCaptureProgress = autoCaptureProgress,
                    outerSize = metrics.shutterOuterSize,
                    innerSize = metrics.shutterInnerSize,
                    iconSize = metrics.shutterIconSize,
                    onTapShutter = { triggerPrimaryShutter() },
                    onStartLongPressVideo = { startVideoRecording(fromLongPress = true) },
                    onStopLongPressVideo = { stopVideoRecording() },
                    onLockQuickVideo = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.lockQuickVideoRecording()
                    }
                )

                // 4. Camera Switch (Switch Rear/Front with smooth 180° spin)
                ModernDeckPodButton(
                    icon = Icons.Rounded.FlipCameraAndroid,
                    label = stringResource(R.string.camera_flip),
                    contentDescription = stringResource(R.string.switch_camera),
                    active = hudState.lensFacing == CameraSelector.LENS_FACING_FRONT,
                    activeColor = ShutterGold,
                    podCircleSize = metrics.podCircleSize,
                    iconSize = metrics.podIconSize,
                    labelFontSize = metrics.podLabelFontSize,
                    podSpacing = metrics.podSpacing,
                    iconRotationDegrees = flipIconRotation,
                    onClick = { triggerCameraFlip() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("switch_camera_button")
                )

                // 5. Template (tap to open picker, long-press to quick-cycle layout)
                ModernDeckPodButton(
                    icon = Icons.Rounded.AutoAwesomeMosaic,
                    label = stringResource(R.string.camera_template),
                    active = false,
                    podCircleSize = metrics.podCircleSize,
                    iconSize = metrics.podIconSize,
                    labelFontSize = metrics.podLabelFontSize,
                    podSpacing = metrics.podSpacing,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenTemplates()
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.cycleStampTemplate()
                        viewModel.setStatusMessage("Switched Stamp Template")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("camera_open_templates_btn")
                )
            }

            AdBannerSlot(
                placementId = "camera",
                darkSurface = true
            )
        }
    }

    // Root Scaffolded Camera Layout with Dynamic Responsive Sizing & Measured Toolbar/Deck Bounds
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val density = LocalDensity.current
        val metrics = remember(maxWidth, maxHeight) {
            computeCameraResponsiveMetrics(maxWidth, maxHeight)
        }
        val topToolbarHeightDp = if (topToolbarHeightPx > 0) {
            with(density) { topToolbarHeightPx.toDp() }
        } else {
            metrics.topBarHeight
        }
        val bottomDeckHeightDp = if (bottomDeckHeightPx > 0) {
            with(density) { bottomDeckHeightPx.toDp() }
        } else {
            metrics.fallbackDeckHeight
        }

        if (isFullScreenCamera) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(viewfinderGestureModifier)
            ) {
                livePreviewContent(Modifier.fillMaxSize())
                viewfinderOverlays(true, metrics, topToolbarHeightDp, bottomDeckHeightDp)
            }
            Box(modifier = Modifier.align(Alignment.TopCenter)) {
                topIconToolbar(metrics)
            }
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                bottomCameraDeck(metrics)
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                topIconToolbar(metrics)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (!hasCameraPermission) {
                        PermissionOnboardingCard(
                            onRequestPermissions = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.CAMERA,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onOpenSettings = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                runCatching {
                                    context.startActivity(intent)
                                }.onFailure {
                                    Toast.makeText(context, "Unable to open App Settings", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onImportPhoto = {
                                photoImportLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(viewfinderGestureModifier),
                            contentAlignment = Alignment.Center
                        ) {
                            val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 0.75f
                            val targetRatio = hudState.aspectRatio.ratioValue
                            val previewFrameModifier = when {
                                targetRatio <= 0f -> Modifier.fillMaxSize()
                                containerRatio > targetRatio -> Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(targetRatio, matchHeightConstraintsFirst = true)
                                else -> Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(targetRatio, matchHeightConstraintsFirst = false)
                            }
                            Box(modifier = previewFrameModifier) {
                                livePreviewContent(Modifier.fillMaxSize())
                            }
                            viewfinderOverlays(false, metrics, 0.dp, 0.dp)
                            val errMsg = cameraErrorMessage
                            if (errMsg != null) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.82f),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(24.dp)
                                        .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoCamera,
                                            contentDescription = null,
                                            tint = ShutterGold,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = errMsg,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White,
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { cameraRetryTrigger += 1 },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ShutterGold,
                                                contentColor = Color(0xFF141619)
                                            ),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("camera_retry_button")
                                        ) {
                                            Text("Retry Camera", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                bottomCameraDeck(metrics)
            }
        }

        floatingToolsOverlay(topToolbarHeightDp, bottomDeckHeightDp)
    }

    // Quick Note Dialog (Brand label stays permanently locked to YVGPSCAM)
    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Stamp Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = ShutterGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ShutterGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .testTag("camera_locked_brand_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Fixed brand",
                                tint = ShutterGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Brand Watermark: ${`in`.yourview.yvgpscam.data.model.StampConfig.FIXED_BRAND_NAME} (Fixed)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ShutterGold
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it.take(80) },
                        label = { Text("Stamp Note") },
                        placeholder = { Text("e.g., Site survey complete") },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateStampConfig {
                            it.copy(
                                customBrandLabel = `in`.yourview.yvgpscam.data.model.StampConfig.FIXED_BRAND_NAME,
                                customNote = noteDraft.trim()
                            )
                        }
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShutterGold,
                        contentColor = Color(0xFF141619)
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StampOverlayToggleArrow(
    isHidden: Boolean,
    isTopStamp: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val arrowIcon = when {
        isTopStamp && isHidden -> Icons.Rounded.KeyboardArrowDown
        isTopStamp -> Icons.Rounded.KeyboardArrowUp
        isHidden -> Icons.Rounded.KeyboardArrowUp
        else -> Icons.Rounded.KeyboardArrowDown
    }
    val actionDesc = stringResource(
        if (isHidden) R.string.camera_show_template else R.string.camera_hide_template
    )
    val templateLabel = stringResource(R.string.camera_template)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("camera_toggle_stamp_visibility_button")
    ) {
        Surface(
            color = if (isHidden) Color(0xCC0D141F) else Color(0x9E0D141F),
            shape = CircleShape,
            modifier = Modifier.border(
                width = 0.9.dp,
                color = if (isHidden) ShutterGold.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.28f),
                shape = CircleShape
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(
                    horizontal = if (isHidden) 10.dp else 9.dp,
                    vertical = 3.dp
                )
            ) {
                Icon(
                    imageVector = arrowIcon,
                    contentDescription = actionDesc,
                    tint = if (isHidden) ShutterGold else Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(16.dp)
                )
                if (isHidden) {
                    Text(
                        text = templateLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ShutterGold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomSelectorPill(
    zoomOptions: List<Float>,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit,
    itemMinWidth: Dp = 42.dp,
    itemMinHeight: Dp = 38.dp,
    circleSize: Dp = 30.dp,
    fontSize: TextUnit = 10.sp
) {
    ModernFloatingCapsule(
        containerColor = Color(0xA60E141D),
        borderColor = Color.White.copy(alpha = 0.16f),
        horizontalPadding = 3.dp,
        verticalPadding = 2.dp,
        itemSpacing = 1.dp,
        modifier = Modifier.testTag("camera_zoom_selector_pill")
    ) {
        val closestIndex = remember(zoomOptions, currentZoom) {
            zoomOptions.indices.minByOrNull { abs(currentZoom - zoomOptions[it]) } ?: 0
        }
        zoomOptions.forEachIndexed { idx, zoomVal ->
            val selected = idx == closestIndex
            val label = if (selected && abs(currentZoom - zoomVal) >= 0.08f) {
                String.format(Locale.US, "%.1fx", currentZoom)
            } else {
                when {
                    zoomVal < 1f -> String.format(Locale.US, "%.1f", zoomVal)
                    zoomVal == 1f -> "1x"
                    else -> "${zoomVal.toInt()}x"
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = itemMinWidth, minHeight = itemMinHeight)
                    .clip(CircleShape)
                    .clickable { onSelectZoom(zoomVal) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = circleSize, minHeight = circleSize)
                        .clip(CircleShape)
                        .background(if (selected) ShutterGold else Color.Transparent)
                        .padding(horizontal = if (label.length > 3) 4.dp else 0.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color(0xFF141619) else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterFocusBracketsGuide(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .size(112.dp)
            .testTag("camera_center_focus_brackets")
    ) {
        val len = 24.dp.toPx()
        val stroke = 2.6.dp.toPx()
        val color = FocusReticleGreen.copy(alpha = 0.9f)
        drawLine(color, Offset(0f, 0f), Offset(len, 0f), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(0f, 0f), Offset(0f, len), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(size.width, 0f), Offset(size.width - len, 0f), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(size.width, 0f), Offset(size.width, len), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(0f, size.height), Offset(len, size.height), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(0f, size.height), Offset(0f, size.height - len), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(size.width, size.height), Offset(size.width - len, size.height), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(color, Offset(size.width, size.height), Offset(size.width, size.height - len), strokeWidth = stroke, cap = StrokeCap.Square)
    }
}

@Composable
private fun TapFocusReticleOverlay(
    reticle: FocusReticleState,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember(reticle.sequenceId) { Animatable(1.28f) }
    LaunchedEffect(reticle.sequenceId) {
        scaleAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f)
        )
    }

    val targetColor = when (reticle.isFocused) {
        true -> FocusReticleGreen
        false -> Color.White
        null -> ShutterGold
    }
    val reticleColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(160),
        label = "focusReticleColor"
    )
    val statusLabel = when (reticle.isFocused) {
        true -> "AF LOCK"
        false -> "METERED"
        null -> "FOCUS"
    }

    BoxWithConstraints(modifier = modifier.testTag("camera_focus_reticle")) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val badgeW = with(density) { 64.dp.toPx() }
        val badgeH = with(density) { 20.dp.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = scaleAnim.value
            val halfBox = 44.dp.toPx() * scale
            val bracketLen = 18.dp.toPx() * scale
            val strokePx = 2.6.dp.toPx()
            val cx = reticle.point.x
            val cy = reticle.point.y

            val corners = listOf(
                Pair(Offset(cx - halfBox, cy - halfBox), Pair(Offset(1f, 0f), Offset(0f, 1f))),
                Pair(Offset(cx + halfBox, cy - halfBox), Pair(Offset(-1f, 0f), Offset(0f, 1f))),
                Pair(Offset(cx - halfBox, cy + halfBox), Pair(Offset(1f, 0f), Offset(0f, -1f))),
                Pair(Offset(cx + halfBox, cy + halfBox), Pair(Offset(-1f, 0f), Offset(0f, -1f)))
            )
            corners.forEach { (corner, dirs) ->
                val (dirX, dirY) = dirs
                drawLine(reticleColor, corner, Offset(corner.x + dirX.x * bracketLen, corner.y), strokeWidth = strokePx, cap = StrokeCap.Square)
                drawLine(reticleColor, corner, Offset(corner.x, corner.y + dirY.y * bracketLen), strokeWidth = strokePx, cap = StrokeCap.Square)
            }
            if (reticle.isFocused == true) {
                drawCircle(
                    color = reticleColor.copy(alpha = 0.85f),
                    radius = 3.2.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }

        val desiredX = reticle.point.x - badgeW / 2f
        val belowY = with(density) { reticle.point.y + 50.dp.toPx() }
        val aboveY = with(density) { reticle.point.y - 50.dp.toPx() - badgeH }
        val labelOffsetX = desiredX.coerceIn(8f, (maxW - badgeW - 8f).coerceAtLeast(8f)).roundToInt()
        val labelOffsetY = (if (belowY + badgeH + 8f <= maxH) belowY else aboveY)
            .coerceIn(8f, (maxH - badgeH - 8f).coerceAtLeast(8f))
            .roundToInt()

        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .offset { IntOffset(labelOffsetX, labelOffsetY) }
                .border(0.75.dp, reticleColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
        ) {
            Text(
                text = statusLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = reticleColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CompactGpsStatusPill(
    signalState: GpsSignalState,
    accuracyMeters: Float?,
    satellitesUsed: Int,
    satellitesVisible: Int,
    offlineOnly: Boolean,
    isDeviceLocationEnabled: Boolean,
    hasLocationPermission: Boolean,
    onTapAction: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.5.sp,
    iconSize: Dp = 13.dp,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 5.dp
) {
    val satSuffix = when {
        satellitesUsed > 0 -> " • ${satellitesUsed}sat"
        satellitesVisible > 0 -> " • $satellitesVisible vis"
        else -> ""
    }
    val (gpsIcon, gpsColor, gpsLabel) = when {
        !hasLocationPermission -> Triple(Icons.Rounded.GpsOff, MaterialTheme.colorScheme.error, "TAP GPS")
        !isDeviceLocationEnabled -> Triple(Icons.Rounded.GpsOff, ShutterGold, "GPS OFF")
        signalState == GpsSignalState.LOCKED -> Triple(Icons.Rounded.MyLocation, TelemetryEmerald, "±${accuracyMeters?.roundToInt() ?: 0}m$satSuffix")
        signalState == GpsSignalState.COARSE -> Triple(Icons.Rounded.LocationSearching, ShutterGold, "±${accuracyMeters?.roundToInt() ?: 0}m$satSuffix")
        else -> Triple(Icons.Rounded.LocationSearching, ShutterGold, if (satellitesVisible > 0) "SYNC $satellitesUsed/$satellitesVisible" else "GPS SYNC")
    }

    Surface(
        color = Color(0xAA0C1119),
        shape = CircleShape,
        modifier = modifier
            .border(1.dp, gpsColor.copy(alpha = 0.65f), CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onTapAction)
            .testTag("camera_gps_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding)
        ) {
            Icon(gpsIcon, contentDescription = "GPS status", tint = gpsColor, modifier = Modifier.size(iconSize))
            Text(
                text = gpsLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = gpsColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (offlineOnly) {
                Icon(Icons.Rounded.OfflinePin, contentDescription = "Offline map mode", tint = ShutterGold, modifier = Modifier.size(iconSize - 1.dp))
            }
        }
    }
}

@Composable
internal fun CameraOfflineSyncStatusIcon(
    state: CameraSyncIndicatorState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 13.dp,
    fontSize: TextUnit = 9.sp,
    verticalPadding: Dp = 5.dp
) {
    val targetTint = when (state.mode) {
        CameraConnectivitySyncMode.OFFLINE_MODE -> AlertCoral
        CameraConnectivitySyncMode.SYNC_PENDING -> SignalAmber
        CameraConnectivitySyncMode.ONLINE_SYNCED -> TelemetryEmerald.copy(alpha = 0.88f)
    }
    val animatedTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "cameraOfflineSyncTint"
    )
    val statusIcon = when (state.mode) {
        CameraConnectivitySyncMode.OFFLINE_MODE -> Icons.Rounded.CloudOff
        CameraConnectivitySyncMode.SYNC_PENDING -> Icons.Rounded.CloudSync
        CameraConnectivitySyncMode.ONLINE_SYNCED -> Icons.Rounded.CloudDone
    }
    val statusDescription = when (state.mode) {
        CameraConnectivitySyncMode.OFFLINE_MODE -> stringResource(R.string.camera_status_offline_mode)
        CameraConnectivitySyncMode.SYNC_PENDING -> stringResource(R.string.camera_status_sync_pending)
        CameraConnectivitySyncMode.ONLINE_SYNCED -> stringResource(R.string.camera_status_online_synced)
    }

    Surface(
        color = Color(0xAA0C1119),
        shape = CircleShape,
        modifier = modifier
            .border(
                width = 1.dp,
                color = animatedTint.copy(alpha = 0.72f),
                shape = CircleShape
            )
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("camera_offline_sync_status_icon")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(
                horizontal = if (state.pendingCount > 0 && state.mode != CameraConnectivitySyncMode.ONLINE_SYNCED) 7.dp else 6.dp,
                vertical = verticalPadding
            )
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = statusDescription,
                tint = animatedTint,
                modifier = Modifier.size(iconSize)
            )
            if (state.pendingCount > 0 && state.mode != CameraConnectivitySyncMode.ONLINE_SYNCED) {
                Text(
                    text = state.pendingCount.coerceAtMost(99).toString(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = animatedTint,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ViewfinderOrientationStatusPill(
    orientation: DeviceCaptureOrientation,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.5.sp,
    iconSize: Dp = 13.dp,
    horizontalPadding: Dp = 9.dp,
    verticalPadding: Dp = 5.dp
) {
    val isLandscape = orientation.isLandscape
    val accent = if (isLandscape) ShutterGold else Color.White
    val borderColor = if (isLandscape) ShutterGold.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.24f)
    val animatedAngle by animateFloatAsState(
        targetValue = orientation.angleDegrees,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
        label = "viewfinderOrientationAngle"
    )

    Surface(
        color = Color(0xAA0C1119),
        shape = CircleShape,
        modifier = modifier
            .border(1.dp, borderColor, CircleShape)
            .testTag("viewfinder_orientation_status")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding)
        ) {
            Icon(
                imageVector = Icons.Rounded.ScreenRotation,
                contentDescription = "Auto-rotate active",
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize - 1.dp)
            )
            Icon(
                imageVector = Icons.Rounded.StayCurrentPortrait,
                contentDescription = if (isLandscape) "Phone held in landscape orientation" else "Phone held in portrait orientation",
                tint = accent,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer { rotationZ = animatedAngle }
            )
            Text(
                text = orientation.label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionOnboardingCard(
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportPhoto: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .padding(16.dp)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_brand_yv_logo),
                contentDescription = "YVGPSCAM Brand Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .padding(6.dp)
            )
            Text(
                text = stringResource(R.string.permission_title_camera),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.permission_desc_camera),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRequestPermissions,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ShutterGold, contentColor = Color(0xFF141619)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("grant_permissions_button")
            ) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.grant_permissions), fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onImportPhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stamp Photo")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Settings")
                }
            }
        }
    }
}

@Composable
internal fun ProShutterButton(
    hasCameraPermission: Boolean,
    captureMode: CameraCaptureMode,
    isCapturing: Boolean,
    isRecordingVideo: Boolean,
    isQuickVideoLocked: Boolean,
    isAutoCapturing: Boolean,
    isBurstMode: Boolean,
    countdownRemaining: Int,
    autoCaptureProgress: Float,
    outerSize: Dp,
    innerSize: Dp,
    iconSize: Dp,
    onTapShutter: () -> Unit,
    onStartLongPressVideo: () -> Unit,
    onStopLongPressVideo: () -> Unit,
    onLockQuickVideo: () -> Unit
) {
    val density = LocalDensity.current
    var isShutterPressed by remember { mutableStateOf(false) }

    val latestHasPermission by rememberUpdatedState(hasCameraPermission)
    val latestMode by rememberUpdatedState(captureMode)
    val latestIsCapturing by rememberUpdatedState(isCapturing)
    val latestIsRecording by rememberUpdatedState(isRecordingVideo)
    val latestIsLocked by rememberUpdatedState(isQuickVideoLocked)
    val latestIsAutoCapturing by rememberUpdatedState(isAutoCapturing)
    val latestCountdown by rememberUpdatedState(countdownRemaining)
    val latestOnTap by rememberUpdatedState(onTapShutter)
    val latestOnStartLongVideo by rememberUpdatedState(onStartLongPressVideo)
    val latestOnStopLongVideo by rememberUpdatedState(onStopLongPressVideo)
    val latestOnLockVideo by rememberUpdatedState(onLockQuickVideo)

    val isVideoActive = captureMode == CameraCaptureMode.VIDEO || isRecordingVideo
    val isAutoMode = captureMode == CameraCaptureMode.AUTO_CAPTURE
    val shutterScale by animateFloatAsState(
        targetValue = if (isShutterPressed || isCapturing || isRecordingVideo || isAutoCapturing) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "shutterScale"
    )
    val outerBrush = when {
        !hasCameraPermission -> Brush.linearGradient(listOf(ObsidianBorder, ObsidianBorder))
        isVideoActive -> Brush.sweepGradient(listOf(Color(0xFFFF453A), Color(0xFFFF9E80), Color(0xFFFF453A)))
        isAutoMode -> Brush.sweepGradient(listOf(TelemetryEmerald, Color(0xFF69F0AE), ShutterGold, TelemetryEmerald))
        else -> Brush.sweepGradient(listOf(ShutterGold, Color(0xFFFFE57F), TelemetryEmerald, ShutterGold))
    }
    val innerBrush = when {
        !hasCameraPermission -> Brush.verticalGradient(listOf(ObsidianSurfaceHigh, ObsidianSurfaceHigh))
        isVideoActive -> Brush.verticalGradient(listOf(Color(0xFFFF5252), Color(0xFFD50000)))
        isAutoMode && isAutoCapturing -> Brush.verticalGradient(listOf(Color(0xFF00E676), TelemetryEmerald))
        isAutoMode -> Brush.verticalGradient(listOf(TelemetryEmerald, Color(0xFF0A8F62)))
        else -> Brush.verticalGradient(listOf(Color(0xFFFFD54F), ShutterGold))
    }
    val semanticsDesc = when {
        isRecordingVideo -> "Stop video recording"
        isAutoCapturing -> "Stop Auto Capture"
        isAutoMode -> "Start Auto Capture, hold for video"
        captureMode == CameraCaptureMode.VIDEO -> "Start video recording"
        isBurstMode -> "Capture 3-shot burst photo, hold to record video"
        else -> "Capture photo, press and hold to record video"
    }

    val shutterCorner by animateDpAsState(
        targetValue = if (isRecordingVideo || isAutoCapturing) 16.dp else innerSize / 2f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "shutterCornerMorph"
    )

    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .size(outerSize)
            .graphicsLayer {
                scaleX = shutterScale
                scaleY = shutterScale
            },
        contentAlignment = Alignment.Center
    ) {
        if (isAutoCapturing && autoCaptureProgress > 0f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    color = TelemetryEmerald,
                    startAngle = -90f,
                    sweepAngle = autoCaptureProgress * 360f,
                    useCenter = false,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(3.dp, outerBrush, CircleShape)
                .padding(5.dp)
                .clip(RoundedCornerShape(shutterCorner))
                .background(innerBrush)
                .semantics(mergeDescendants = true) {
                    contentDescription = semanticsDesc
                    if (hasCameraPermission && !isCapturing) {
                        onClick(label = semanticsDesc) {
                            latestOnTap()
                            true
                        }
                        if (captureMode != CameraCaptureMode.VIDEO && !isRecordingVideo && !isAutoCapturing) {
                            onLongClick(label = "Hold to capture video") {
                                latestOnStartLongVideo()
                                true
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    val lockSlideThresholdPx = with(density) { 56.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestHasPermission || latestIsCapturing) {
                            return@awaitEachGesture
                        }
                        isShutterPressed = true
                        try {
                            var releasedUp: PointerInputChange? = null
                            var wasCanceled = false
                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                val up = waitForUpOrCancellation()
                                if (up != null) {
                                    releasedUp = up
                                } else {
                                    wasCanceled = true
                                }
                            }
                            val upChange = releasedUp
                            if (upChange != null) {
                                upChange.consume()
                                latestOnTap()
                            } else if (!wasCanceled) {
                                val canQuickVideo = latestMode != CameraCaptureMode.VIDEO &&
                                    !latestIsRecording &&
                                    !latestIsAutoCapturing &&
                                    latestCountdown == 0
                                if (canQuickVideo) {
                                    latestOnStartLongVideo()
                                    var lockedDuringGesture = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val tracked = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (tracked == null || !tracked.pressed) {
                                            break
                                        }
                                        if (!lockedDuringGesture) {
                                            val deltaX = tracked.position.x - down.position.x
                                            val deltaY = tracked.position.y - down.position.y
                                            if (deltaX < -lockSlideThresholdPx || deltaY < -lockSlideThresholdPx) {
                                                lockedDuringGesture = true
                                                latestOnLockVideo()
                                            }
                                        }
                                    }
                                    if (!lockedDuringGesture && !latestIsLocked) {
                                        latestOnStopLongVideo()
                                    }
                                } else {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val tracked = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (tracked == null || !tracked.pressed) break
                                    }
                                }
                            }
                        } finally {
                            isShutterPressed = false
                        }
                    }
                }
                .testTag("capture_shutter_button"),
            contentAlignment = Alignment.Center
        ) {
            when {
                isCapturing -> {
                    CircularProgressIndicator(
                        color = Color(0xFF141619),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(iconSize)
                    )
                }
                isRecordingVideo || isAutoCapturing -> {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = if (isAutoCapturing) "Stop Auto Capture" else "Stop recording",
                        tint = Color.White,
                        modifier = Modifier.size(iconSize)
                    )
                }
                isAutoMode -> {
                    Icon(
                        imageVector = Icons.Rounded.MotionPhotosAuto,
                        contentDescription = "Start Auto Capture",
                        tint = Color(0xFF0A1410),
                        modifier = Modifier.size(iconSize)
                    )
                }
                isBurstMode && !isVideoActive -> {
                    Icon(
                        imageVector = Icons.Rounded.BurstMode,
                        contentDescription = "3-Shot Burst Shutter",
                        tint = Color(0xFF141619),
                        modifier = Modifier.size(iconSize)
                    )
                }
                captureMode == CameraCaptureMode.VIDEO -> {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Start Video Recording",
                        tint = Color.White,
                        modifier = Modifier.size(iconSize)
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(iconSize - 2.dp)
                            .border(1.8.dp, Color(0x45141619), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopedDigitalHorizonLevel(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val horizonTilt by viewModel.horizonTiltDegrees.collectAsStateWithLifecycle()
    DigitalHorizonLevelOverlay(
        pitchDeg = horizonTilt.first,
        rollDeg = horizonTilt.second,
        modifier = modifier
    )
}


