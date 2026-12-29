package `in`.yourview.yvgpscam.ui.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import `in`.yourview.yvgpscam.camera.MediaStoreSaver
import `in`.yourview.yvgpscam.data.cloud.LocationMetadataSyncStore
import `in`.yourview.yvgpscam.data.cloud.NetworkConnectivityObserver
import `in`.yourview.yvgpscam.data.local.PhotoRepository
import `in`.yourview.yvgpscam.data.local.StampPreferencesRepository
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.data.model.GpsSignalState
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.ManualLocationItem
import `in`.yourview.yvgpscam.data.model.MapStyle
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampLayoutTemplate
import `in`.yourview.yvgpscam.data.model.StampPosition
import `in`.yourview.yvgpscam.data.model.StampTemplate
import `in`.yourview.yvgpscam.data.model.VolumeButtonAction
import `in`.yourview.yvgpscam.map.MiniMapTileRenderer
import `in`.yourview.yvgpscam.map.OfflineMapRepository
import `in`.yourview.yvgpscam.sensors.LocationTelemetryManager
import `in`.yourview.yvgpscam.sensors.LocationUpdatesListener
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import kotlin.math.abs

enum class CameraAspectRatio(val label: String, val ratioValue: Float) {
    FULL("Full", 0f),
    RATIO_4_3("3:4", 3f / 4f),
    RATIO_16_9("16:9", 9f / 16f),
    RATIO_1_1("1:1", 1f)
}

enum class CameraCaptureMode(val label: String) {
    SHARE_PHOTO("SHARE"),
    PHOTO("PHOTO"),
    AUTO_CAPTURE("AUTO"),
    VIDEO("VIDEO"),
    REPORTS("REPORTS")
}

data class CameraHudState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val aspectRatio: CameraAspectRatio = CameraAspectRatio.FULL,
    val captureMode: CameraCaptureMode = CameraCaptureMode.PHOTO,
    val showGrid: Boolean = true,
    val showToolsDrawer: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val isQuickVideoHold: Boolean = false,
    val isQuickVideoLocked: Boolean = false,
    val recordingElapsedSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val autoCaptureIntervalSeconds: Int = 3,
    val isAutoCapturing: Boolean = false,
    val autoCaptureCount: Int = 0,
    val autoCaptureCountdownSec: Int = 0,
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 6f,
    val isCapturing: Boolean = false,
    val isFullScreenCamera: Boolean = true,
    val isStampOverlayHidden: Boolean = false,
    val detectedQrText: String? = null,
    val statusMessage: String? = null
)

enum class CameraConnectivitySyncMode {
    ONLINE_SYNCED,
    SYNC_PENDING,
    OFFLINE_MODE
}

data class CameraSyncIndicatorState(
    val mode: CameraConnectivitySyncMode = CameraConnectivitySyncMode.ONLINE_SYNCED,
    val pendingCount: Int = 0,
    val isOnline: Boolean = true,
    val isOfflineOnlyMapMode: Boolean = false,
    val isSyncing: Boolean = false
)

class CameraViewModel(
    private val locationManager: LocationTelemetryManager,
    private val stampPrefs: StampPreferencesRepository,
    private val photoRepository: PhotoRepository,
    private val miniMapRenderer: MiniMapTileRenderer,
    private val mediaStoreSaver: MediaStoreSaver,
    private val connectivityObserver: NetworkConnectivityObserver? = null,
    private val locationSyncStore: LocationMetadataSyncStore? = null
) : ViewModel() {

    val liveGpsTelemetry: StateFlow<GpsTelemetry> = locationManager.telemetry

    val isDeviceLocationEnabled: StateFlow<Boolean> = locationManager.isDeviceLocationEnabled

    val horizonTiltDegrees: StateFlow<Pair<Float, Float>> = locationManager.horizonTiltDegrees

    val stampConfig: StateFlow<StampConfig> = stampPrefs.stampConfig.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StampConfig()
    )

    val telemetry: StateFlow<GpsTelemetry> = combine(
        locationManager.telemetry,
        stampConfig
    ) { live, cfg ->
        val manual = cfg.selectedManualLocation()
        if (manual != null) {
            live.copy(
                latitude = manual.latitude,
                longitude = manual.longitude,
                addressLine = manual.fullAddress,
                cityState = manual.shortName,
                country = "",
                signalState = GpsSignalState.LOCKED,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        } else {
            live
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = locationManager.telemetry.value
    )

    val latestPhoto: StateFlow<CapturedPhotoEntity?> = photoRepository.allPhotos
        .map { it.firstOrNull() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _hudState = MutableStateFlow(CameraHudState())
    val hudState: StateFlow<CameraHudState> = _hudState.asStateFlow()

    private val _miniMapBitmap = MutableStateFlow<Bitmap?>(null)
    val miniMapBitmap: StateFlow<Bitmap?> = _miniMapBitmap.asStateFlow()

    private val _volumeEvents = MutableSharedFlow<VolumeButtonAction>(extraBufferCapacity = 4)
    val volumeEvents: SharedFlow<VolumeButtonAction> = _volumeEvents.asSharedFlow()

    private val _postCaptureEvent = MutableSharedFlow<CapturedPhotoEntity>(extraBufferCapacity = 4)
    val postCaptureEvent: SharedFlow<CapturedPhotoEntity> = _postCaptureEvent.asSharedFlow()

    private val _miniMapRefreshCount = MutableStateFlow(0L)
    val miniMapRefreshCount: StateFlow<Long> = _miniMapRefreshCount.asStateFlow()

    private val _miniMapThresholdEvents = MutableStateFlow(0L)

    private val _fallbackOnlineState = MutableStateFlow(true)
    private val isOnlineFlow: StateFlow<Boolean> = connectivityObserver?.isOnline ?: _fallbackOnlineState.asStateFlow()
    private val pendingCountFlow: StateFlow<Int> = locationSyncStore?.pendingCountFlow ?: MutableStateFlow(0).asStateFlow()
    private val isSyncingFlow: StateFlow<Boolean> = locationSyncStore?.isSyncingFlow ?: MutableStateFlow(false).asStateFlow()

    val offlineSyncUiState: StateFlow<CameraSyncIndicatorState> = combine(
        isOnlineFlow,
        stampConfig,
        pendingCountFlow,
        isSyncingFlow
    ) { online, cfg, pendingCount, isSyncing ->
        val mode = when {
            !online || cfg.offlineOnlyMapMode -> CameraConnectivitySyncMode.OFFLINE_MODE
            pendingCount > 0 || isSyncing -> CameraConnectivitySyncMode.SYNC_PENDING
            else -> CameraConnectivitySyncMode.ONLINE_SYNCED
        }
        CameraSyncIndicatorState(
            mode = mode,
            pendingCount = pendingCount,
            isOnline = online,
            isOfflineOnlyMapMode = cfg.offlineOnlyMapMode,
            isSyncing = isSyncing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CameraSyncIndicatorState(
            mode = if (isOnlineFlow.value) CameraConnectivitySyncMode.ONLINE_SYNCED else CameraConnectivitySyncMode.OFFLINE_MODE,
            pendingCount = pendingCountFlow.value,
            isOnline = isOnlineFlow.value,
            isSyncing = isSyncingFlow.value
        )
    )

    private var lastRenderedLat: Double? = null
    private var lastRenderedLon: Double? = null
    private var lastRenderedStyleKey: String? = null
    private var lastPrewarmedTileKey: String? = null

    private val miniMapLocationUpdatesListener = LocationUpdatesListener(
        minDisplacementMeters = LocationUpdatesListener.DEFAULT_MIN_DISPLACEMENT_METERS
    ) { _, _, _ ->
        _miniMapThresholdEvents.update { it + 1L }
    }

    init {
        locationManager.addLocationUpdatesListener(miniMapLocationUpdatesListener)

        viewModelScope.launch {
            data class MiniMapTrigger(
                val lat: Double?,
                val lon: Double?,
                val mapStyle: MapStyle,
                val offlineOnly: Boolean,
                val accentColorInt: Int,
                val isLightCard: Boolean,
                val styleKey: String,
                val thresholdTick: Long
            )

            combine(telemetry, stampConfig, _miniMapThresholdEvents) { tel, cfg, tick ->
                MiniMapTrigger(
                    lat = tel.latitude,
                    lon = tel.longitude,
                    mapStyle = cfg.mapStyle,
                    offlineOnly = cfg.offlineOnlyMapMode,
                    accentColorInt = cfg.accentColor.argbInt,
                    isLightCard = cfg.template == StampTemplate.CLASSIC_WHITE ||
                        cfg.layoutTemplate == StampLayoutTemplate.CLASSIC,
                    styleKey = "${cfg.mapStyle}_${cfg.offlineOnlyMapMode}_${cfg.accentColor}_${cfg.template}_${cfg.layoutTemplate}",
                    thresholdTick = tick
                )
            }
                .distinctUntilChanged()
                .collectLatest { trigger ->
                    val movedBeyondThreshold = hasMovedBeyondMiniMapThreshold(
                        lastLat = lastRenderedLat,
                        lastLon = lastRenderedLon,
                        newLat = trigger.lat,
                        newLon = trigger.lon
                    )
                    if (_miniMapBitmap.value == null || movedBeyondThreshold || trigger.styleKey != lastRenderedStyleKey) {
                        lastRenderedLat = trigger.lat
                        lastRenderedLon = trigger.lon
                        lastRenderedStyleKey = trigger.styleKey
                        val bmp = miniMapRenderer.renderMiniMapBitmap(
                            latitude = trigger.lat,
                            longitude = trigger.lon,
                            zoom = 15,
                            outputSizePx = 280,
                            mapStyle = trigger.mapStyle,
                            offlineOnly = trigger.offlineOnly,
                            accentColorInt = trigger.accentColorInt,
                            isLightCard = trigger.isLightCard
                        )
                        _miniMapBitmap.value = bmp
                        _miniMapRefreshCount.update { it + 1L }

                        val lat = trigger.lat
                        val lon = trigger.lon
                        if (lat != null && lon != null && !trigger.offlineOnly && isOnlineFlow.value) {
                            val tileX = OfflineMapRepository.lonToTileX(lon, 15)
                            val tileY = OfflineMapRepository.latToTileY(lat, 15)
                            val tileKey = "${trigger.mapStyle}_15_${tileX}_$tileY"
                            if (tileKey != lastPrewarmedTileKey) {
                                lastPrewarmedTileKey = tileKey
                                viewModelScope.launch {
                                    miniMapRenderer.prewarmVisitedAreaCache(
                                        latitude = lat,
                                        longitude = lon,
                                        zoom = 15,
                                        mapStyle = trigger.mapStyle
                                    )
                                }
                            }
                        }
                    }
                }
        }
    }

    override fun onCleared() {
        locationManager.removeLocationUpdatesListener(miniMapLocationUpdatesListener)
        super.onCleared()
    }

    private fun hasMovedBeyondMiniMapThreshold(
        lastLat: Double?,
        lastLon: Double?,
        newLat: Double?,
        newLon: Double?
    ): Boolean {
        if (newLat == null || newLon == null) return false
        if (lastLat == null || lastLon == null) return true
        val distanceMeters = LocationUpdatesListener.computeDistanceMeters(
            startLat = lastLat,
            startLon = lastLon,
            endLat = newLat,
            endLon = newLon
        )
        return distanceMeters > LocationUpdatesListener.DEFAULT_MIN_DISPLACEMENT_METERS
    }

    fun onPermissionsUpdated(hasLocationPermission: Boolean) {
        locationManager.startLocationUpdates(hasLocationPermission)
        locationManager.startCompass()
    }

    fun refreshDeviceLocation(hasLocationPermission: Boolean = true) {
        locationManager.refreshLocationNow(hasLocationPermission)
    }

    fun onNetworkConnectivityChanged(isOnline: Boolean, hasLocationPermission: Boolean = true) {
        _fallbackOnlineState.value = isOnline
        if (isOnline) {
            locationManager.onNetworkRestored(hasLocationPermission)
            lastRenderedStyleKey = null
            _miniMapThresholdEvents.update { it + 1L }
        }
    }

    fun requestPendingMetadataSync() {
        locationManager.requestMetadataSyncWhenConnected(replaceExisting = true)
    }

    fun onLifecyclePause() {
        locationManager.stopCompass()
    }

    private var lastBackZoomRatio: Float = 1f
    private var lastFrontZoomRatio: Float = 1f

    fun toggleLensFacing() {
        _hudState.update {
            val switchingToFront = it.lensFacing == CameraSelector.LENS_FACING_BACK
            if (switchingToFront) {
                lastBackZoomRatio = it.zoomRatio
            } else {
                lastFrontZoomRatio = it.zoomRatio
            }
            val nextLens = if (switchingToFront) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            val restoredZoom = if (switchingToFront) lastFrontZoomRatio else lastBackZoomRatio
            it.copy(
                lensFacing = nextLens,
                zoomRatio = restoredZoom.coerceIn(0.4f, 20f)
            )
        }
    }

    fun toggleStampOverlayHidden() {
        _hudState.update { it.copy(isStampOverlayHidden = !it.isStampOverlayHidden) }
    }

    fun cycleFlashMode() {
        _hudState.update {
            val next = when (it.flashMode) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                else -> ImageCapture.FLASH_MODE_OFF
            }
            it.copy(flashMode = next)
        }
    }

    fun cycleAspectRatio() {
        _hudState.update {
            val values = CameraAspectRatio.entries
            val next = values[(values.indexOf(it.aspectRatio) + 1) % values.size]
            it.copy(aspectRatio = next)
        }
    }

    fun setCaptureMode(mode: CameraCaptureMode) {
        _hudState.update {
            if (mode != CameraCaptureMode.AUTO_CAPTURE) {
                it.copy(
                    captureMode = mode,
                    isAutoCapturing = false,
                    autoCaptureCountdownSec = 0
                )
            } else {
                it.copy(captureMode = mode)
            }
        }
    }

    fun toggleAutoCaptureMode() {
        _hudState.update {
            if (it.captureMode == CameraCaptureMode.AUTO_CAPTURE) {
                it.copy(
                    captureMode = CameraCaptureMode.PHOTO,
                    isAutoCapturing = false,
                    autoCaptureCount = 0,
                    autoCaptureCountdownSec = 0
                )
            } else {
                it.copy(captureMode = CameraCaptureMode.AUTO_CAPTURE)
            }
        }
    }

    fun cycleAutoCaptureInterval() {
        _hudState.update {
            val next = when (it.autoCaptureIntervalSeconds) {
                3 -> 5
                5 -> 10
                else -> 3
            }
            it.copy(autoCaptureIntervalSeconds = next)
        }
    }

    fun setAutoCaptureInterval(seconds: Int) {
        val valid = if (seconds in listOf(3, 5, 10)) seconds else 3
        _hudState.update { it.copy(autoCaptureIntervalSeconds = valid) }
    }

    fun setAutoCaptureState(isActive: Boolean, count: Int = 0, countdownSec: Int = 0) {
        _hudState.update {
            it.copy(
                isAutoCapturing = isActive,
                autoCaptureCount = count,
                autoCaptureCountdownSec = countdownSec.coerceAtLeast(0)
            )
        }
    }

    fun toggleGrid() {
        _hudState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleToolsDrawer() {
        _hudState.update { it.copy(showToolsDrawer = !it.showToolsDrawer) }
    }

    fun closeToolsDrawer() {
        _hudState.update { it.copy(showToolsDrawer = false) }
    }

    fun setCountdownRemaining(seconds: Int) {
        _hudState.update { it.copy(countdownRemaining = seconds.coerceAtLeast(0)) }
    }

    fun setRecordingState(
        isRecording: Boolean,
        elapsedSeconds: Int = 0,
        isQuickHold: Boolean? = null,
        isQuickLocked: Boolean? = null
    ) {
        _hudState.update {
            it.copy(
                isRecordingVideo = isRecording,
                recordingElapsedSeconds = elapsedSeconds,
                isQuickVideoHold = if (!isRecording) false else (isQuickHold ?: it.isQuickVideoHold),
                isQuickVideoLocked = if (!isRecording) false else (isQuickLocked ?: it.isQuickVideoLocked)
            )
        }
    }

    fun lockQuickVideoRecording() {
        _hudState.update {
            if (it.isRecordingVideo && it.isQuickVideoHold) {
                it.copy(isQuickVideoLocked = true)
            } else {
                it
            }
        }
    }

    fun updateDetectedQrCode(text: String?) {
        _hudState.update { it.copy(detectedQrText = text) }
    }

    fun toggleFullScreenCamera() {
        _hudState.update { it.copy(isFullScreenCamera = !it.isFullScreenCamera) }
    }

    fun setFullScreenCamera(enabled: Boolean) {
        _hudState.update { it.copy(isFullScreenCamera = enabled) }
    }

    fun setZoomRatio(ratio: Float) {
        if (!ratio.isFinite()) return
        _hudState.update {
            val clamped = ratio.coerceIn(it.minZoomRatio, it.maxZoomRatio)
            if (it.lensFacing == CameraSelector.LENS_FACING_BACK) {
                lastBackZoomRatio = clamped
            } else {
                lastFrontZoomRatio = clamped
            }
            it.copy(zoomRatio = clamped)
        }
    }

    fun adjustZoomByDelta(delta: Float) {
        val current = _hudState.value.zoomRatio
        setZoomRatio(current + delta)
    }

    fun onHardwareVolumePressed(isUp: Boolean): Boolean {
        val action = stampConfig.value.volumeButtonAction
        if (action == VolumeButtonAction.OFF) return false
        if (action == VolumeButtonAction.ZOOM) {
            val current = _hudState.value.zoomRatio
            val step = when {
                current < 2f -> 0.25f
                current < 5f -> 0.5f
                else -> 1f
            }
            adjustZoomByDelta(if (isUp) step else -step)
        } else {
            _volumeEvents.tryEmit(action)
        }
        return true
    }

    fun updateZoomBounds(minZoom: Float, maxZoom: Float) {
        val safeMin = if (minZoom.isFinite()) minZoom.coerceIn(0.4f, 1f) else 1f
        val safeMax = if (maxZoom.isFinite()) maxZoom.coerceIn(1f, 20f) else 1f
        _hudState.update {
            val clamped = it.zoomRatio.coerceIn(safeMin, safeMax)
            if (it.lensFacing == CameraSelector.LENS_FACING_BACK) {
                lastBackZoomRatio = clamped
            } else {
                lastFrontZoomRatio = clamped
            }
            it.copy(
                minZoomRatio = safeMin,
                maxZoomRatio = safeMax,
                zoomRatio = clamped
            )
        }
    }

    fun updateMaxZoom(maxZoom: Float) {
        updateZoomBounds(_hudState.value.minZoomRatio, maxZoom)
    }

    fun cycleStampTemplate() {
        viewModelScope.launch {
            stampPrefs.updateConfig { cfg ->
                val entries = StampLayoutTemplate.entries
                val next = entries[(entries.indexOf(cfg.layoutTemplate) + 1) % entries.size]
                val style = if (next == StampLayoutTemplate.CLASSIC) StampTemplate.CLASSIC_WHITE else StampTemplate.TACTICAL_DARK
                cfg.copy(layoutTemplate = next, template = style)
            }
        }
    }

    fun selectLayoutTemplate(layout: StampLayoutTemplate) {
        viewModelScope.launch {
            stampPrefs.updateConfig { cfg ->
                val nextTemplate = if (layout == StampLayoutTemplate.CLASSIC) {
                    StampTemplate.CLASSIC_WHITE
                } else {
                    cfg.template
                }
                cfg.copy(layoutTemplate = layout, template = nextTemplate)
            }
        }
    }

    fun cycleStampPosition() {
        viewModelScope.launch {
            stampPrefs.updateConfig { cfg ->
                val entries = StampPosition.entries
                val next = entries[(entries.indexOf(cfg.stampPosition) + 1) % entries.size]
                cfg.copy(stampPosition = next)
            }
        }
    }

    fun cycleMapStyle() {
        viewModelScope.launch {
            stampPrefs.updateConfig { cfg ->
                val entries = MapStyle.entries
                val next = entries[(entries.indexOf(cfg.mapStyle) + 1) % entries.size]
                cfg.copy(mapStyle = next)
            }
        }
    }

    fun cycleTimerDelay() {
        viewModelScope.launch {
            stampPrefs.updateConfig { cfg ->
                val next = when (cfg.timerDelaySeconds) {
                    0 -> 3
                    3 -> 10
                    else -> 0
                }
                cfg.copy(timerDelaySeconds = next)
            }
        }
    }

    fun updateStampConfig(transform: (StampConfig) -> StampConfig) {
        viewModelScope.launch {
            stampPrefs.updateConfig(transform)
        }
    }

    // Manual Location Actions
    fun selectCurrentGpsLocation() {
        updateStampConfig {
            it.copy(useManualLocation = false, selectedManualLocationId = null)
        }
    }

    fun selectManualLocation(id: String) {
        updateStampConfig {
            it.copy(useManualLocation = true, selectedManualLocationId = id)
        }
    }

    fun addManualLocation(
        shortName: String,
        fullAddress: String,
        latitude: Double,
        longitude: Double,
        activateImmediately: Boolean = true
    ) {
        val newItem = ManualLocationItem(
            id = UUID.randomUUID().toString(),
            shortName = shortName.trim(),
            fullAddress = fullAddress.trim(),
            latitude = latitude,
            longitude = longitude
        )
        updateStampConfig { cfg ->
            val updated = listOf(newItem) + cfg.parsedManualLocations()
            cfg.copy(
                manualLocationsJson = StampConfig.serializeManualLocations(updated),
                useManualLocation = if (activateImmediately) true else cfg.useManualLocation,
                selectedManualLocationId = if (activateImmediately) newItem.id else cfg.selectedManualLocationId
            )
        }
    }

    fun deleteManualLocation(id: String) {
        updateStampConfig { cfg ->
            val updated = cfg.parsedManualLocations().filterNot { it.id == id }
            val wasSelected = cfg.selectedManualLocationId == id
            cfg.copy(
                manualLocationsJson = StampConfig.serializeManualLocations(updated),
                useManualLocation = if (wasSelected) false else cfg.useManualLocation,
                selectedManualLocationId = if (wasSelected) null else cfg.selectedManualLocationId
            )
        }
    }

    private suspend fun obtainCaptureMiniMapBitmap(
        telemetry: GpsTelemetry,
        config: StampConfig
    ): Bitmap {
        val styleKey = "${config.mapStyle}_${config.offlineOnlyMapMode}_${config.accentColor}_${config.template}_${config.layoutTemplate}"
        val movedBeyondThreshold = hasMovedBeyondMiniMapThreshold(
            lastLat = lastRenderedLat,
            lastLon = lastRenderedLon,
            newLat = telemetry.latitude,
            newLon = telemetry.longitude
        )
        val cached = _miniMapBitmap.value
        if (cached != null && !cached.isRecycled && !movedBeyondThreshold && styleKey == lastRenderedStyleKey) {
            return cached
        }
        val isLight = config.template == StampTemplate.CLASSIC_WHITE ||
            config.layoutTemplate == StampLayoutTemplate.CLASSIC
        val rendered = if (config.offlineOnlyMapMode) {
            null
        } else {
            withTimeoutOrNull(2500L) {
                miniMapRenderer.renderMiniMapBitmap(
                    latitude = telemetry.latitude,
                    longitude = telemetry.longitude,
                    zoom = 15,
                    outputSizePx = 280,
                    mapStyle = config.mapStyle,
                    offlineOnly = false,
                    accentColorInt = config.accentColor.argbInt,
                    isLightCard = isLight
                )
            }
        }
        return rendered ?: miniMapRenderer.renderMiniMapBitmap(
            latitude = telemetry.latitude,
            longitude = telemetry.longitude,
            zoom = 15,
            outputSizePx = 280,
            mapStyle = config.mapStyle,
            offlineOnly = true,
            accentColorInt = config.accentColor.argbInt,
            isLightCard = isLight
        )
    }

    private fun currentCaptureTelemetry(): GpsTelemetry {
        val live = locationManager.telemetry.value
        val cfg = stampConfig.value
        val manual = cfg.selectedManualLocation()
        if (manual != null) {
            return live.copy(
                latitude = manual.latitude,
                longitude = manual.longitude,
                addressLine = manual.fullAddress,
                cityState = manual.shortName,
                country = "",
                signalState = GpsSignalState.LOCKED,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
        val combined = telemetry.value
        return if (combined.latitude != null && combined.longitude != null) combined else live
    }

    private suspend fun resolveCaptureTelemetry(): GpsTelemetry {
        val current = currentCaptureTelemetry()
        if (current.latitude?.isFinite() == true && current.longitude?.isFinite() == true) {
            return current
        }
        val fallbackLoc = locationManager.awaitBestLocationForCapture(timeoutMs = 3_500L)
            ?: return current
        return current.copy(
            latitude = fallbackLoc.latitude,
            longitude = fallbackLoc.longitude,
            altitudeMeters = current.altitudeMeters ?: if (fallbackLoc.hasAltitude()) fallbackLoc.altitude else null,
            accuracyMeters = current.accuracyMeters ?: if (fallbackLoc.hasAccuracy()) fallbackLoc.accuracy else null,
            provider = current.provider.ifBlank { fallbackLoc.provider.orEmpty().uppercase(java.util.Locale.US) },
            signalState = if (fallbackLoc.provider == "last_known") GpsSignalState.COARSE else GpsSignalState.LOCKED,
            lastUpdatedMillis = System.currentTimeMillis()
        )
    }

    fun saveCapturedPhoto(
        jpegBytes: ByteArray,
        isFrontCamera: Boolean,
        deviceOrientationDegrees: Int = 0,
        triggerShareImmediately: Boolean = false,
        previewAspectRatio: Float? = null,
        onSaved: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            _hudState.update { it.copy(isCapturing = true) }
            val currentTel = resolveCaptureTelemetry()
            val currentCfg = stampConfig.value
            val currentRatio = _hudState.value.aspectRatio
            val mapBmp = obtainCaptureMiniMapBitmap(currentTel, currentCfg)

            val result = mediaStoreSaver.saveStampedJpegBytes(
                jpegBytes = jpegBytes,
                telemetry = currentTel,
                config = currentCfg,
                miniMapBitmap = mapBmp,
                mirrorHorizontal = isFrontCamera && currentCfg.mirrorFrontCamera,
                isFrontCamera = isFrontCamera,
                deviceOrientationDegrees = deviceOrientationDegrees,
                targetAspectRatio = currentRatio,
                customCropAspectRatio = previewAspectRatio
            )

            result.onSuccess { entity ->
                val insertedId = photoRepository.insertPhoto(entity)
                val savedEntity = entity.copy(id = insertedId)
                if (currentCfg.showNumbering || (currentCfg.customFileNameEnabled && currentCfg.fnIncludeSequence)) {
                    stampPrefs.incrementSequenceNumber()
                }
                val hasLatLon = entity.latitude?.isFinite() == true && entity.longitude?.isFinite() == true
                _hudState.update {
                    it.copy(
                        isCapturing = false,
                        statusMessage = if (hasLatLon) {
                            "Saved to Gallery with EXIF GPS • ${entity.displayName}"
                        } else {
                            "Saved without GPS — enable Location for EXIF tags"
                        }
                    )
                }
                if (triggerShareImmediately || currentCfg.autoShareAfterCapture || currentCfg.emailAfterCapture) {
                    _postCaptureEvent.tryEmit(savedEntity)
                }
                onSaved(insertedId)
            }.onFailure { err ->
                _hudState.update {
                    it.copy(
                        isCapturing = false,
                        statusMessage = err.message ?: "Failed to save photo"
                    )
                }
            }
        }
    }

    fun saveRecordedVideo(
        rawVideoFile: File,
        isFrontCamera: Boolean = false
    ) {
        viewModelScope.launch {
            _hudState.update {
                it.copy(
                    isRecordingVideo = false,
                    isQuickVideoHold = false,
                    isQuickVideoLocked = false,
                    recordingElapsedSeconds = 0,
                    statusMessage = "Stamping GPS onto video..."
                )
            }
            val currentTel = resolveCaptureTelemetry()
            val currentCfg = stampConfig.value
            val mapBmp = obtainCaptureMiniMapBitmap(currentTel, currentCfg)

            val result = mediaStoreSaver.saveStampedVideoFile(
                rawVideoFile = rawVideoFile,
                telemetry = currentTel,
                config = currentCfg,
                miniMapBitmap = mapBmp,
                isFrontCamera = isFrontCamera
            )

            result.onSuccess { entity ->
                val insertedId = photoRepository.insertPhoto(entity)
                val savedEntity = entity.copy(id = insertedId)
                if (currentCfg.showNumbering || (currentCfg.customFileNameEnabled && currentCfg.fnIncludeSequence)) {
                    stampPrefs.incrementSequenceNumber()
                }
                _hudState.update {
                    it.copy(statusMessage = "Video saved: ${entity.displayName}")
                }
                if (currentCfg.autoShareAfterCapture || currentCfg.emailAfterCapture) {
                    _postCaptureEvent.tryEmit(savedEntity)
                }
            }.onFailure { err ->
                _hudState.update {
                    it.copy(statusMessage = err.message ?: "Failed to save video")
                }
            }
        }
    }

    fun stampImportedPhoto(sourceUri: Uri) {
        viewModelScope.launch {
            _hudState.update { it.copy(isCapturing = true) }
            val currentTel = resolveCaptureTelemetry()
            val currentCfg = stampConfig.value
            val mapBmp = obtainCaptureMiniMapBitmap(currentTel, currentCfg)

            val result = mediaStoreSaver.stampAndSaveFromUri(
                sourceUri = sourceUri,
                telemetry = currentTel,
                config = currentCfg,
                miniMapBitmap = mapBmp
            )

            result.onSuccess { entity ->
                photoRepository.insertPhoto(entity)
                if (currentCfg.showNumbering || (currentCfg.customFileNameEnabled && currentCfg.fnIncludeSequence)) {
                    stampPrefs.incrementSequenceNumber()
                }
                _hudState.update {
                    it.copy(
                        isCapturing = false,
                        statusMessage = "Stamped & saved ${entity.displayName}"
                    )
                }
            }.onFailure { err ->
                _hudState.update {
                    it.copy(
                        isCapturing = false,
                        statusMessage = err.message ?: "Failed to stamp imported photo"
                    )
                }
            }
        }
    }

    fun setStatusMessage(msg: String) {
        _hudState.update { it.copy(statusMessage = msg) }
    }

    fun clearStatusMessage() {
        _hudState.update { it.copy(statusMessage = null) }
    }

    class Factory(
        private val locationManager: LocationTelemetryManager,
        private val stampPrefs: StampPreferencesRepository,
        private val photoRepository: PhotoRepository,
        private val miniMapRenderer: MiniMapTileRenderer,
        private val mediaStoreSaver: MediaStoreSaver,
        private val connectivityObserver: NetworkConnectivityObserver? = null,
        private val locationSyncStore: LocationMetadataSyncStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CameraViewModel(
                locationManager,
                stampPrefs,
                photoRepository,
                miniMapRenderer,
                mediaStoreSaver,
                connectivityObserver,
                locationSyncStore
            ) as T
        }
    }
}
