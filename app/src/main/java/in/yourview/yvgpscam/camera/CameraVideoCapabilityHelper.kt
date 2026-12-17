package `in`.yourview.yvgpscam.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.media.CamcorderProfile
import android.media.EncoderProfiles
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import `in`.yourview.yvgpscam.data.model.VideoQualityLevel

object CameraVideoCapabilityHelper {

    // Exact standard CameraX Quality levels mapped in CapabilitiesByQuality (UHD, FHD, HD, SD).
    // Excluding QUALITY_LOW / QUALITY_QCIF prevents false positives on emulators or virtual cameras
    // where CapabilitiesByQuality reports "No supported EncoderProfiles".
    internal val CAMERA_X_PROFILE_QUALITIES = intArrayOf(
        CamcorderProfile.QUALITY_2160P,
        CamcorderProfile.QUALITY_1080P,
        CamcorderProfile.QUALITY_720P,
        CamcorderProfile.QUALITY_480P
    )

    internal fun qualityForCamcorderProfile(profileQuality: Int): Quality? = when (profileQuality) {
        CamcorderProfile.QUALITY_2160P -> Quality.UHD
        CamcorderProfile.QUALITY_1080P -> Quality.FHD
        CamcorderProfile.QUALITY_720P -> Quality.HD
        CamcorderProfile.QUALITY_480P -> Quality.SD
        else -> null
    }

    /**
     * Checks whether the underlying Camera2 device exposes at least one CameraX-compatible
     * EncoderProfiles / CamcorderProfile entry before calling `Recorder` or binding `VideoCapture`,
     * preventing both `E/MediaProfiles` and `E/CapabilitiesByQuality: No supported EncoderProfiles`.
     */
    fun hasEncoderProfilesForCameraId(
        cameraId: String?,
        sdkInt: Int = Build.VERSION.SDK_INT,
        api31ProfileChecker: (String, Int) -> Boolean = ::checkApi31EncoderProfiles,
        legacyProfileChecker: (Int, Int) -> Boolean = ::checkLegacyCamcorderProfile
    ): Boolean {
        val cleanId = cameraId?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return if (sdkInt >= Build.VERSION_CODES.S) {
            CAMERA_X_PROFILE_QUALITIES.any { quality ->
                runCatching { api31ProfileChecker(cleanId, quality) }.getOrDefault(false)
            }
        } else {
            val numericId = cleanId.toIntOrNull() ?: return false
            CAMERA_X_PROFILE_QUALITIES.any { quality ->
                runCatching { legacyProfileChecker(numericId, quality) }.getOrDefault(false)
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun hasEncoderProfiles(cameraInfo: CameraInfo): Boolean {
        return getSupportedQualities(cameraInfo).isNotEmpty()
    }

    /**
     * Probes supported CameraX [Quality] tiers silently without triggering
     * `E/MediaProfiles: profile not found` or `E/CapabilitiesByQuality: No supported EncoderProfiles`.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun getSupportedQualities(cameraInfo: CameraInfo): List<Quality> {
        val c2Info = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull() ?: return emptyList()
        val cameraId = runCatching { c2Info.cameraId }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return emptyList()
        val numericId = cameraId.toIntOrNull()
        val streamMap = runCatching {
            c2Info.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        }.getOrNull() ?: return emptyList()

        val recorderSizes = runCatching {
            streamMap.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        }.getOrDefault(emptyList())
        val privateSizes = runCatching {
            streamMap.getOutputSizes(ImageFormat.PRIVATE)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        if (recorderSizes.isEmpty() || privateSizes.isEmpty()) return emptyList()

        return CAMERA_X_PROFILE_QUALITIES.toList().mapNotNull { profileQuality ->
            val mappedQuality = qualityForCamcorderProfile(profileQuality) ?: return@mapNotNull null
            val supported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                checkApi31EncoderProfilesWithSizes(
                    cameraId = cameraId,
                    numericId = numericId,
                    quality = profileQuality,
                    recorderSizes = recorderSizes,
                    privateSizes = privateSizes
                )
            } else {
                numericId != null && checkLegacyCamcorderProfileWithSizes(
                    cameraId = numericId,
                    quality = profileQuality,
                    recorderSizes = recorderSizes,
                    privateSizes = privateSizes
                )
            }
            if (supported) mappedQuality else null
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun supportsConcurrentFourUseCases(cameraInfo: CameraInfo?): Boolean {
        if (cameraInfo == null) return false
        val level = runCatching {
            Camera2CameraInfo.from(cameraInfo)
                .getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        }.getOrNull()
        return level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3
    }

    fun buildQualitySelector(
        desired: VideoQualityLevel,
        supportedQualities: List<Quality> = emptyList()
    ): QualitySelector {
        val preferredOrder = when (desired) {
            VideoQualityLevel.UHD_4K -> listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
            VideoQualityLevel.FHD_1080P -> listOf(Quality.FHD, Quality.HD, Quality.SD, Quality.UHD)
            VideoQualityLevel.HD_720P -> listOf(Quality.HD, Quality.SD, Quality.FHD, Quality.UHD)
        }
        val ordered = if (supportedQualities.isNotEmpty()) {
            preferredOrder.filter { it in supportedQualities }
                .ifEmpty { supportedQualities }
        } else {
            preferredOrder
        }
        return QualitySelector.fromOrderedList(
            ordered,
            FallbackStrategy.lowerQualityOrHigherThan(Quality.LOWEST)
        )
    }

    private fun checkApi31EncoderProfiles(cameraId: String, quality: Int): Boolean {
        return checkApi31EncoderProfilesWithSizes(
            cameraId = cameraId,
            numericId = cameraId.toIntOrNull(),
            quality = quality,
            recorderSizes = null,
            privateSizes = null
        )
    }

    private fun checkApi31EncoderProfilesWithSizes(
        cameraId: String,
        numericId: Int?,
        quality: Int,
        recorderSizes: List<Size>?,
        privateSizes: List<Size>?
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        // Always check CamcorderProfile.hasProfile before CamcorderProfile.getAll so native
        // MediaProfiles never emits "The given camcorder profile camera X quality Y is not found".
        if (numericId != null && !runCatching { CamcorderProfile.hasProfile(numericId, quality) }.getOrDefault(false)) {
            return false
        }
        val profiles = runCatching { CamcorderProfile.getAll(cameraId, quality) }.getOrNull() ?: return false
        val audioProfiles = profiles.audioProfiles
        val audioValid = audioProfiles.isEmpty() || audioProfiles.any { ap ->
            ap.sampleRate > 0 && ap.channels > 0 && ap.bitrate > 0
        }
        if (!audioValid) return false

        return profiles.videoProfiles.any { vp ->
            val recorderMatch = recorderSizes == null ||
                recorderSizes.any { it.width == vp.width && it.height == vp.height }
            val privateMatch = privateSizes == null ||
                privateSizes.any { it.width == vp.width && it.height == vp.height }
            val sdrMatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vp.bitDepth == 8 && vp.hdrFormat == EncoderProfiles.VideoProfile.HDR_NONE
            } else {
                true
            }
            recorderMatch && privateMatch && sdrMatch && isVideoEncoderSupported(
                mediaType = vp.mediaType,
                width = vp.width,
                height = vp.height,
                frameRate = vp.frameRate,
                bitrate = vp.bitrate
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun checkLegacyCamcorderProfile(cameraId: Int, quality: Int): Boolean {
        return checkLegacyCamcorderProfileWithSizes(
            cameraId = cameraId,
            quality = quality,
            recorderSizes = null,
            privateSizes = null
        )
    }

    @Suppress("DEPRECATION")
    private fun checkLegacyCamcorderProfileWithSizes(
        cameraId: Int,
        quality: Int,
        recorderSizes: List<Size>?,
        privateSizes: List<Size>?
    ): Boolean {
        if (!runCatching { CamcorderProfile.hasProfile(cameraId, quality) }.getOrDefault(false)) {
            return false
        }
        val profile = runCatching { CamcorderProfile.get(cameraId, quality) }.getOrNull() ?: return false
        val recorderMatch = recorderSizes == null ||
            recorderSizes.any { it.width == profile.videoFrameWidth && it.height == profile.videoFrameHeight }
        val privateMatch = privateSizes == null ||
            privateSizes.any { it.width == profile.videoFrameWidth && it.height == profile.videoFrameHeight }
        if (!recorderMatch || !privateMatch) return false
        val mediaType = when (profile.videoCodec) {
            MediaRecorder.VideoEncoder.H264 -> MediaFormat.MIMETYPE_VIDEO_AVC
            MediaRecorder.VideoEncoder.HEVC -> MediaFormat.MIMETYPE_VIDEO_HEVC
            MediaRecorder.VideoEncoder.VP8 -> MediaFormat.MIMETYPE_VIDEO_VP8
            MediaRecorder.VideoEncoder.MPEG_4_SP -> MediaFormat.MIMETYPE_VIDEO_MPEG4
            MediaRecorder.VideoEncoder.H263 -> MediaFormat.MIMETYPE_VIDEO_H263
            else -> ""
        }
        return isVideoEncoderSupported(
            mediaType = mediaType,
            width = profile.videoFrameWidth,
            height = profile.videoFrameHeight,
            frameRate = profile.videoFrameRate,
            bitrate = profile.videoBitRate
        )
    }

    internal fun isVideoEncoderSupported(
        mediaType: String?,
        width: Int,
        height: Int,
        frameRate: Int,
        bitrate: Int
    ): Boolean {
        val cleanMime = mediaType?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (width <= 0 || height <= 0 || frameRate <= 0) return false
        val codecList = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS) }.getOrNull()
            ?: return false

        return codecList.codecInfos.any { info ->
            if (!info.isEncoder) return@any false
            val type = info.supportedTypes.firstOrNull { it.equals(cleanMime, ignoreCase = true) }
                ?: return@any false
            val vCaps = runCatching { info.getCapabilitiesForType(type)?.videoCapabilities }.getOrNull()
                ?: return@any false
            val alignedW = width % vCaps.widthAlignment.coerceAtLeast(1) == 0
            val alignedH = height % vCaps.heightAlignment.coerceAtLeast(1) == 0
            val rateOk = runCatching {
                vCaps.areSizeAndRateSupported(width, height, frameRate.toDouble())
            }.getOrDefault(false)
            val bitrateOk = bitrate <= 0 || vCaps.bitrateRange.contains(bitrate)
            alignedW && alignedH && rateOk && bitrateOk
        }
    }
}
