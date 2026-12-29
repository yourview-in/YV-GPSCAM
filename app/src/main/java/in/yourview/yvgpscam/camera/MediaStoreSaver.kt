package `in`.yourview.yvgpscam.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.util.Log
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import `in`.yourview.yvgpscam.BuildConfig
import `in`.yourview.yvgpscam.data.cloud.LocationMetadataSyncStore
import `in`.yourview.yvgpscam.data.cloud.NetworkConnectivityObserver
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.data.model.FileNameField
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.OutputFileSizePreset
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.data.model.StampPosition
import `in`.yourview.yvgpscam.ui.viewmodel.CameraAspectRatio
import `in`.yourview.yvgpscam.work.DcimExportScheduler
import `in`.yourview.yvgpscam.work.DcimGalleryExporter
import `in`.yourview.yvgpscam.work.LocationMetadataSyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

class MediaStoreSaver(
    private val context: Context,
    private val stampRenderer: PhotoStampRenderer
) {
    suspend fun saveStampedJpegBytes(
        jpegBytes: ByteArray,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?,
        mirrorHorizontal: Boolean = false,
        isFrontCamera: Boolean = false,
        deviceOrientationDegrees: Int = 0,
        targetAspectRatio: CameraAspectRatio = CameraAspectRatio.FULL,
        customCropAspectRatio: Float? = null
    ): Result<CapturedPhotoEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val targetMaxDim = config.outputFileSizePreset.maxDimensionPx
            val decoded = decodeOrientedBitmap(jpegBytes, mirrorHorizontal, maxDimensionPx = targetMaxDim)
                ?: throw IllegalStateException("Failed to decode captured photo")
            val cropped = cropBitmapToAspectRatio(decoded, targetAspectRatio, customCropAspectRatio)
            if (cropped !== decoded) decoded.recycle()

            val now = System.currentTimeMillis()
            val effectiveTelemetry = enrichTelemetryFromSourceExif(
                telemetry = telemetry,
                sourceLatLong = ExifGpsWriter.readLatLongFromBytes(jpegBytes),
                sourceAltitude = ExifGpsWriter.readAltitudeFromBytes(jpegBytes)
            )
            val fileName = buildCustomFileName(config, effectiveTelemetry, now)

            if (config.autoSaveOriginalPhoto) {
                runCatching {
                    saveBitmapUnstampedOriginal(
                        bitmap = cropped,
                        fileName = "ORIG_$fileName",
                        jpegQuality = config.photoQuality.jpegQuality,
                        telemetry = effectiveTelemetry,
                        config = config,
                        timestampMillis = now
                    )
                }
            }

            val stamped = stampRenderer.stampBitmap(
                source = cropped,
                telemetry = effectiveTelemetry,
                config = config,
                miniMapBitmap = miniMapBitmap,
                capturedAtMillis = now,
                isFrontCamera = isFrontCamera,
                deviceOrientationDegrees = deviceOrientationDegrees,
                mutateInPlace = true
            )
            if (stamped !== cropped) cropped.recycle()
            persistStampedBitmap(stamped, effectiveTelemetry, config, fileName, now)
        }
    }

    suspend fun stampAndSaveFromUri(
        sourceUri: Uri,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?
    ): Result<CapturedPhotoEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeSampledOrientedBitmapFromUri(
                sourceUri,
                maxDimensionPx = config.outputFileSizePreset.maxDimensionPx
            )
                ?: throw IllegalStateException("Unable to decode selected image")
            val now = System.currentTimeMillis()
            val effectiveTelemetry = enrichTelemetryFromSourceExif(
                telemetry = telemetry,
                sourceLatLong = ExifGpsWriter.readLatLongFromUri(context, sourceUri),
                sourceAltitude = ExifGpsWriter.readAltitudeFromUri(context, sourceUri)
            )
            val fileName = buildCustomFileName(config, effectiveTelemetry, now)
            val stamped = stampRenderer.stampBitmap(
                source = decoded,
                telemetry = effectiveTelemetry,
                config = config,
                miniMapBitmap = miniMapBitmap,
                capturedAtMillis = now,
                mutateInPlace = true
            )
            if (stamped !== decoded) decoded.recycle()
            persistStampedBitmap(stamped, effectiveTelemetry, config, fileName, now)
        }
    }

    private fun enrichTelemetryFromSourceExif(
        telemetry: GpsTelemetry,
        sourceLatLong: DoubleArray?,
        sourceAltitude: Double?
    ): GpsTelemetry {
        val hasLive = ExifGpsWriter.hasValidCoordinates(telemetry.latitude, telemetry.longitude)
        if (hasLive) return telemetry
        val lat = sourceLatLong?.getOrNull(0) ?: return telemetry
        val lon = sourceLatLong.getOrNull(1) ?: return telemetry
        return telemetry.copy(
            latitude = lat,
            longitude = lon,
            altitudeMeters = telemetry.altitudeMeters ?: sourceAltitude
        )
    }

    @OptIn(UnstableApi::class)
    suspend fun saveStampedVideoFile(
        rawVideoFile: File,
        telemetry: GpsTelemetry,
        config: StampConfig,
        miniMapBitmap: Bitmap?,
        isFrontCamera: Boolean = false
    ): Result<CapturedPhotoEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val videoName = buildCustomFileName(config, telemetry, now)
                .removeSuffix(".jpg") + ".mp4"
            val (displayW, displayH) = resolveVideoDisplayDimensions(rawVideoFile)
            val stampedTempFile = File(context.cacheDir, "stamped_${rawVideoFile.nameWithoutExtension}.mp4")
            if (stampedTempFile.exists()) stampedTempFile.delete()

            val cardBitmap = stampRenderer.renderStampCardOnly(
                frameWidth = displayW,
                frameHeight = displayH,
                telemetry = telemetry,
                config = config,
                miniMapBitmap = miniMapBitmap,
                capturedAtMillis = now,
                isFrontCamera = isFrontCamera
            )

            val stampedOk = try {
                burnStampCardOntoVideo(
                    rawVideoFile = rawVideoFile,
                    outputVideoFile = stampedTempFile,
                    cardBitmap = cardBitmap,
                    position = config.stampPosition
                )
            } finally {
                if (!cardBitmap.isRecycled) cardBitmap.recycle()
            }

            val sourceToPersist = if (stampedOk && stampedTempFile.exists() && stampedTempFile.length() > 0L) {
                stampedTempFile
            } else {
                rawVideoFile
            }

            try {
                val persistedUri = persistMp4File(sourceToPersist, videoName)
                buildRecordedVideoEntity(
                    videoUri = persistedUri,
                    telemetry = telemetry,
                    config = config,
                    width = displayW,
                    height = displayH,
                    capturedAtMillis = now,
                    displayNameOverride = videoName
                )
            } finally {
                runCatching { rawVideoFile.delete() }
                runCatching { stampedTempFile.delete() }
            }
        }
    }

    private fun resolveVideoDisplayDimensions(videoFile: File): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                h to w
            } else {
                w to h
            }
        } catch (_: Throwable) {
            1080 to 1920
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun burnStampCardOntoVideo(
        rawVideoFile: File,
        outputVideoFile: File,
        cardBitmap: Bitmap,
        position: StampPosition
    ): Boolean {
        val (anchorX, anchorY) = when (position) {
            StampPosition.TOP_LEFT -> -1f to 1f
            StampPosition.TOP_CENTER -> 0f to 1f
            StampPosition.TOP_RIGHT -> 1f to 1f
            StampPosition.BOTTOM_LEFT -> -1f to -1f
            StampPosition.BOTTOM_CENTER -> 0f to -1f
            StampPosition.BOTTOM_RIGHT -> 1f to -1f
        }
        val (bgX, bgY) = when (position) {
            StampPosition.TOP_LEFT -> -0.94f to 0.94f
            StampPosition.TOP_CENTER -> 0f to 0.94f
            StampPosition.TOP_RIGHT -> 0.94f to 0.94f
            StampPosition.BOTTOM_LEFT -> -0.94f to -0.94f
            StampPosition.BOTTOM_CENTER -> 0f to -0.94f
            StampPosition.BOTTOM_RIGHT -> 0.94f to -0.94f
        }
        val settings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(anchorX, anchorY)
            .setBackgroundFrameAnchor(bgX, bgY)
            .build()
        val overlay = BitmapOverlay.createStaticBitmapOverlay(cardBitmap, settings)
        val overlayEffect = OverlayEffect(listOf(overlay))
        val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(rawVideoFile)))
            .setEffects(Effects(emptyList(), listOf(overlayEffect)))
            .build()

        return withTimeoutOrNull(45_000L) {
            suspendCancellableCoroutine { cont ->
                val mainHandler = Handler(Looper.getMainLooper())
                mainHandler.post {
                    if (!cont.isActive) return@post
                    runCatching {
                        val transformer = Transformer.Builder(context)
                            .addListener(object : Transformer.Listener {
                                override fun onCompleted(composition: androidx.media3.transformer.Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(true)
                                }

                                override fun onError(
                                    composition: androidx.media3.transformer.Composition,
                                    exportResult: ExportResult,
                                    exportException: ExportException
                                ) {
                                    if (cont.isActive) cont.resume(false)
                                }
                            })
                            .build()

                        cont.invokeOnCancellation {
                            mainHandler.post { runCatching { transformer.cancel() } }
                        }
                        transformer.start(editedMediaItem, outputVideoFile.absolutePath)
                    }.onFailure {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            }
        } ?: false
    }

    private fun persistMp4File(sourceFile: File, fileName: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/YVGPSCAM")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore failed to allocate video URI")
            var completed = false
            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    BufferedOutputStream(out, STREAM_BUFFER_BYTES).use { buffered ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(buffered, STREAM_BUFFER_BYTES) }
                        buffered.flush()
                    }
                } ?: throw IllegalStateException("Failed to open output stream for video")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(insertedUri, values, null, null)
                completed = true
                insertedUri
            } finally {
                if (!completed) {
                    runCatching { resolver.delete(insertedUri, null, null) }
                }
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "YVGPSCAM").apply {
                mkdirs()
            }
            val outFile = File(dir, fileName)
            FileInputStream(sourceFile).use { input ->
                BufferedOutputStream(FileOutputStream(outFile), STREAM_BUFFER_BYTES).use { fos ->
                    input.copyTo(fos, STREAM_BUFFER_BYTES)
                    fos.flush()
                }
            }
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }.getOrElse { Uri.fromFile(outFile) }
        }
    }

    fun buildRecordedVideoEntity(
        videoUri: Uri,
        telemetry: GpsTelemetry,
        config: StampConfig,
        width: Int,
        height: Int,
        capturedAtMillis: Long = System.currentTimeMillis(),
        displayNameOverride: String? = null
    ): CapturedPhotoEntity {
        val videoName = displayNameOverride ?: (buildCustomFileName(config, telemetry, capturedAtMillis)
            .removeSuffix(".jpg") + ".mp4")
        return CapturedPhotoEntity(
            mediaUri = videoUri.toString(),
            displayName = videoName,
            capturedAtMillis = capturedAtMillis,
            latitude = telemetry.latitude,
            longitude = telemetry.longitude,
            altitudeMeters = telemetry.altitudeMeters,
            accuracyMeters = telemetry.accuracyMeters,
            compassAzimuth = telemetry.compassAzimuth,
            compassCardinal = telemetry.compassCardinal,
            addressLine = telemetry.addressLine,
            cityState = telemetry.cityState,
            country = telemetry.country,
            customNote = config.customNote,
            templateName = config.layoutTemplate.displayName,
            width = width,
            height = height,
            mediaType = "VIDEO"
        )
    }

    private fun decodeSampledOrientedBitmapFromUri(
        sourceUri: Uri,
        maxDimensionPx: Int = 3200
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        var sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
        var raw: Bitmap? = null
        repeat(3) {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inMutable = true
            }
            raw = try {
                context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (_: OutOfMemoryError) {
                null
            }
            if (raw != null) return@repeat
            sampleSize *= 2
        }
        val decoded = raw ?: return null
        return applyOrientationAndScale(decoded, orientation, mirrorHorizontal = false, maxDimensionPx = maxDimensionPx)
    }

    private fun decodeOrientedBitmap(
        bytes: ByteArray,
        mirrorHorizontal: Boolean,
        maxDimensionPx: Int = 3200
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        val exif = runCatching { ExifInterface(ByteArrayInputStream(bytes)) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        var sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
        var raw: Bitmap? = null
        repeat(3) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inMutable = true
            }
            raw = try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            } catch (_: OutOfMemoryError) {
                null
            }
            if (raw != null) return@repeat
            sampleSize *= 2
        }
        val decoded = raw ?: return null
        return applyOrientationAndScale(decoded, orientation, mirrorHorizontal, maxDimensionPx)
    }

    private fun applyOrientationAndScale(
        raw: Bitmap,
        orientation: Int,
        mirrorHorizontal: Boolean,
        maxDimensionPx: Int
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }

        val maxDim = maxDimensionPx.toFloat()
        val largest = maxOf(raw.width, raw.height).toFloat()
        if (largest > maxDim && largest > 0f) {
            val scale = maxDim / largest
            matrix.postScale(scale, scale)
        }

        return if (!matrix.isIdentity) {
            try {
                val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (transformed !== raw) raw.recycle()
                transformed
            } catch (_: OutOfMemoryError) {
                raw
            }
        } else {
            raw
        }
    }

    private fun saveBitmapUnstampedOriginal(
        bitmap: Bitmap,
        fileName: String,
        jpegQuality: Int,
        telemetry: GpsTelemetry,
        config: StampConfig,
        timestampMillis: Long
    ) {
        val rawBaos = ByteArrayOutputStream(256 * 1024)
        bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 98), rawBaos)
        val rawBytes = rawBaos.toByteArray()
        val taggedBytes = embedExifIntoJpegBytes(
            jpegBytes = rawBytes,
            telemetry = telemetry,
            config = config,
            timestamp = timestampMillis,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val nowSec = timestampMillis / 1000L
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YVGPSCAM/Originals")
                put(MediaStore.Images.Media.DATE_TAKEN, timestampMillis)
                put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                if (bitmap.width > 0) put(MediaStore.Images.Media.WIDTH, bitmap.width)
                if (bitmap.height > 0) put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            var completed = false
            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    BufferedOutputStream(out, STREAM_BUFFER_BYTES).use { buffered ->
                        buffered.write(taggedBytes)
                        buffered.flush()
                    }
                }
                if (taggedBytes === rawBytes) {
                    writeExifToUri(insertedUri, telemetry, config, timestampMillis, bitmap.width, bitmap.height)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                values.put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                resolver.update(insertedUri, values, null, null)
                runCatching {
                    resolver.notifyChange(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null)
                }
                completed = true
            } finally {
                if (!completed) {
                    runCatching { resolver.delete(insertedUri, null, null) }
                }
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "YVGPSCAM/Originals").apply {
                mkdirs()
            }
            val outFile = File(dir, fileName)
            BufferedOutputStream(FileOutputStream(outFile), STREAM_BUFFER_BYTES).use { fos ->
                fos.write(taggedBytes)
                fos.flush()
            }
            if (taggedBytes === rawBytes) {
                writeExifToFile(outFile, telemetry, config, timestampMillis, bitmap.width, bitmap.height)
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(outFile.absolutePath),
                    arrayOf("image/jpeg"),
                    null
                )
            }
        }
    }

    private fun persistStampedBitmap(
        stamped: Bitmap,
        telemetry: GpsTelemetry,
        config: StampConfig,
        fileName: String,
        now: Long
    ): CapturedPhotoEntity {
        val width = stamped.width
        val height = stamped.height
        val encodedBytes = compressBitmapForTargetSize(stamped, config)
        // Embed standards-compliant EXIF GPS Lat/Long into a writable temp JPEG first so every
        // Android version, OEM, GIS tool, and web upload portal reads full GPS metadata reliably.
        val exifTaggedBytes = embedExifIntoJpegBytes(
            jpegBytes = encodedBytes,
            telemetry = telemetry,
            config = config,
            timestamp = now,
            imageWidth = width,
            imageHeight = height
        )

        val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val nowSec = now / 1000L
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YVGPSCAM")
                put(MediaStore.Images.Media.DATE_TAKEN, now)
                put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                if (width > 0) put(MediaStore.Images.Media.WIDTH, width)
                if (height > 0) put(MediaStore.Images.Media.HEIGHT, height)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore failed to allocate photo URI")

            var completed = false
            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    BufferedOutputStream(out, STREAM_BUFFER_BYTES).use { buffered ->
                        buffered.write(exifTaggedBytes)
                        buffered.flush()
                    }
                } ?: throw IllegalStateException("Failed to open output stream for photo")

                // If temp-file EXIF embedding was skipped for any reason, fallback to fd write
                if (exifTaggedBytes === encodedBytes) {
                    writeExifToUri(insertedUri, telemetry, config, now, width, height)
                }

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                values.put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                resolver.update(insertedUri, values, null, null)
                runCatching {
                    resolver.notifyChange(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null)
                }
                completed = true
                insertedUri
            } finally {
                if (!completed) {
                    runCatching { resolver.delete(insertedUri, null, null) }
                }
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "YVGPSCAM").apply {
                mkdirs()
            }
            val outFile = File(dir, fileName)
            BufferedOutputStream(FileOutputStream(outFile), STREAM_BUFFER_BYTES).use { fos ->
                fos.write(exifTaggedBytes)
                fos.flush()
            }
            if (exifTaggedBytes === encodedBytes) {
                writeExifToFile(outFile, telemetry, config, now, width, height)
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(outFile.absolutePath),
                    arrayOf("image/jpeg"),
                    null
                )
            }
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }.getOrElse { Uri.fromFile(outFile) }
        }

        if (!stamped.isRecycled) stamped.recycle()

        // Write the exact verified EXIF-tagged JPEG bytes directly to public DCIM/YVGPSCAM so
        // there is zero risk of MediaProvider/FUSE altering bytes during a copy round-trip.
        val exportedImmediately = runCatching {
            DcimGalleryExporter.exportJpegBytesToPublicDcim(
                context = context,
                jpegBytes = exifTaggedBytes,
                displayName = fileName,
                capturedAtMillis = now,
                width = width,
                height = height
            )
        }.onFailure { err ->
            Log.w("MediaStoreSaver", "Immediate direct DCIM export failed; scheduling retry", err)
        }.getOrNull()

        if (exportedImmediately == null) {
            DcimExportScheduler.enqueueAfterExif(
                context = context,
                sourceUri = uri.toString(),
                displayName = fileName,
                capturedAtMillis = now
            )
        }

        val entity = CapturedPhotoEntity(
            mediaUri = uri.toString(),
            displayName = fileName,
            capturedAtMillis = now,
            latitude = telemetry.latitude,
            longitude = telemetry.longitude,
            altitudeMeters = telemetry.altitudeMeters,
            accuracyMeters = telemetry.accuracyMeters,
            compassAzimuth = telemetry.compassAzimuth,
            compassCardinal = telemetry.compassCardinal,
            addressLine = telemetry.addressLine,
            cityState = telemetry.cityState,
            country = telemetry.country,
            customNote = config.customNote,
            templateName = config.layoutTemplate.displayName,
            width = width,
            height = height,
            mediaType = "PHOTO"
        )

        if (!NetworkConnectivityObserver.isNetworkConnected(context)) {
            LocationMetadataSyncStore.getInstance(context).recordPendingCaptureMetadata(entity)
            LocationMetadataSyncScheduler.enqueueWhenConnected(context)
        }

        return entity
    }

    private fun embedExifIntoJpegBytes(
        jpegBytes: ByteArray,
        telemetry: GpsTelemetry,
        config: StampConfig,
        timestamp: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): ByteArray = ExifGpsWriter.embedExifIntoJpegBytes(
        cacheDir = context.cacheDir,
        jpegBytes = jpegBytes,
        timestampMillis = timestamp,
        latitude = telemetry.latitude,
        longitude = telemetry.longitude,
        altitudeMeters = telemetry.altitudeMeters,
        compassAzimuth = telemetry.compassAzimuth,
        addressHeadline = telemetry.displayHeadlineAddress,
        customNote = config.customNote,
        software = "YVGPSCAM ${BuildConfig.VERSION_NAME}",
        model = Build.MODEL ?: "Android GPS Camera",
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )

    private fun writeExifToUri(
        uri: Uri,
        telemetry: GpsTelemetry,
        config: StampConfig,
        timestamp: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                ExifGpsWriter.applyStandardExifTags(
                    exif = exif,
                    telemetry = telemetry,
                    config = config,
                    timestampMillis = timestamp,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight
                )
                exif.saveAttributes()
            }
        }.onFailure { err ->
            Log.w("MediaStoreSaver", "Failed to write EXIF to MediaStore URI", err)
        }
    }

    private fun writeExifToFile(
        file: File,
        telemetry: GpsTelemetry,
        config: StampConfig,
        timestamp: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ) {
        runCatching {
            val exif = ExifInterface(file)
            ExifGpsWriter.applyStandardExifTags(
                exif = exif,
                telemetry = telemetry,
                config = config,
                timestampMillis = timestamp,
                imageWidth = imageWidth,
                imageHeight = imageHeight
            )
            exif.saveAttributes()
        }.onFailure { err ->
            Log.w("MediaStoreSaver", "Failed to write EXIF to file", err)
        }
    }

    companion object {
        private const val STREAM_BUFFER_BYTES = 64 * 1024

        /**
         * Fast adaptive JPEG encoder that delivers high perceptual quality at low storage size
         * while honoring the user's selected [OutputFileSizePreset] and custom KB cap.
         */
        fun compressBitmapForTargetSize(
            bitmap: Bitmap,
            config: StampConfig
        ): ByteArray {
            val preset = config.outputFileSizePreset
            val targetKb = when (preset) {
                OutputFileSizePreset.CUSTOM -> config.customMaxFileSizeKb.coerceIn(150, 2500)
                else -> preset.targetMaxKb
            }
            val baos = ByteArrayOutputStream(256 * 1024)

            if (targetKb <= 0 || preset == OutputFileSizePreset.MAXIMUM_DETAIL) {
                val maxQuality = config.photoQuality.jpegQuality.coerceIn(75, 98)
                bitmap.compress(Bitmap.CompressFormat.JPEG, maxQuality, baos)
                return baos.toByteArray()
            }

            val targetBytes = targetKb * 1024
            var quality = minOf(preset.initialQuality, config.photoQuality.jpegQuality)
                .coerceIn(preset.minQuality, 95)

            // Fast adaptive quality sweep (at most 4 passes)
            for (attempt in 0..3) {
                baos.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val sizeBytes = baos.size()
                if (sizeBytes <= targetBytes || quality <= preset.minQuality) {
                    break
                }
                val ratio = targetBytes.toFloat() / sizeBytes.toFloat()
                val drop = when {
                    ratio < 0.45f -> 14
                    ratio < 0.65f -> 9
                    else -> 5
                }
                quality = (quality - drop).coerceAtLeast(preset.minQuality)
            }

            // If still over budget on an extremely noisy/detailed frame, apply one crisp scale-down pass
            if (baos.size() > (targetBytes * 1.15f).roundToInt() && maxOf(bitmap.width, bitmap.height) > 1280) {
                val scale = (targetBytes.toFloat() / baos.size().toFloat())
                    .let { kotlin.math.sqrt(it.toDouble()).toFloat() }
                    .coerceIn(0.68f, 0.90f)
                val newW = (bitmap.width * scale).roundToInt().coerceAtLeast(640)
                val newH = (bitmap.height * scale).roundToInt().coerceAtLeast(640)
                val resized = runCatching { Bitmap.createScaledBitmap(bitmap, newW, newH, true) }.getOrNull()
                if (resized != null) {
                    try {
                        val resizedBaos = ByteArrayOutputStream(targetBytes.coerceAtMost(512 * 1024))
                        resized.compress(Bitmap.CompressFormat.JPEG, quality.coerceAtLeast(preset.minQuality), resizedBaos)
                        if (resizedBaos.size() < baos.size()) {
                            return resizedBaos.toByteArray()
                        }
                    } finally {
                        if (resized !== bitmap && !resized.isRecycled) resized.recycle()
                    }
                }
            }

            return baos.toByteArray()
        }

        fun calculateInSampleSize(
            rawWidth: Int,
            rawHeight: Int,
            maxDimensionPx: Int = 3200
        ): Int {
            if (rawWidth <= 0 || rawHeight <= 0 || maxDimensionPx <= 0) return 1
            var inSampleSize = 1
            val largest = maxOf(rawWidth, rawHeight)
            while (largest / inSampleSize > maxDimensionPx * 2) {
                inSampleSize *= 2
            }
            if (largest / inSampleSize > maxDimensionPx) {
                inSampleSize *= 2
            }
            return inSampleSize.coerceAtLeast(1)
        }

        fun cropBitmapToAspectRatio(
            source: Bitmap,
            targetAspectRatio: CameraAspectRatio,
            customCropAspectRatio: Float? = null
        ): Bitmap {
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return source
            val isPortrait = h >= w
            val desiredRatio = when (targetAspectRatio) {
                CameraAspectRatio.FULL -> {
                    val custom = customCropAspectRatio ?: return source
                    if (!custom.isFinite() || custom <= 0.2f || custom >= 5f) return source
                    // Orient the custom viewport ratio to match the upright captured image orientation
                    val normalizedLongOverShort = if (custom >= 1f) custom else 1f / custom
                    if (isPortrait) 1f / normalizedLongOverShort else normalizedLongOverShort
                }
                CameraAspectRatio.RATIO_1_1 -> 1f
                CameraAspectRatio.RATIO_4_3 -> if (isPortrait) 3f / 4f else 4f / 3f
                CameraAspectRatio.RATIO_16_9 -> if (isPortrait) 9f / 16f else 16f / 9f
            }
            val currentRatio = w.toFloat() / h.toFloat()
            if (abs(currentRatio - desiredRatio) <= 0.015f) return source

            val cropW: Int
            val cropH: Int
            if (currentRatio > desiredRatio) {
                cropH = h
                cropW = (h * desiredRatio).roundToInt().coerceIn(1, w)
            } else {
                cropW = w
                cropH = (w / desiredRatio).roundToInt().coerceIn(1, h)
            }
            val x = ((w - cropW) / 2).coerceAtLeast(0)
            val y = ((h - cropH) / 2).coerceAtLeast(0)
            return Bitmap.createBitmap(source, x, y, cropW, cropH)
        }

        private const val MAX_FILE_STEM_LENGTH = 48

        fun buildCustomFileName(
            config: StampConfig,
            telemetry: GpsTelemetry,
            timestampMillis: Long = System.currentTimeMillis()
        ): String {
            val fallbackStamp = SimpleDateFormat("yyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
            if (!config.customFileNameEnabled) {
                return "${StampConfig.FIXED_BRAND_NAME}_$fallbackStamp.jpg"
            }

            val parts = mutableListOf<String>()
            config.parsedFnFieldOrder().forEach { field ->
                when (field) {
                    FileNameField.DATE_TIME -> if (config.fnIncludeDateTime) {
                        parts.add(SimpleDateFormat("yyMMdd_HHmmss", Locale.US).format(Date(timestampMillis)))
                    }
                    FileNameField.SEQUENCE -> if (config.fnIncludeSequence) {
                        parts.add(config.photoSequenceNumber.coerceAtLeast(1).toString())
                    }
                    FileNameField.CUSTOM_1 -> {
                        parts.add(StampConfig.FIXED_BRAND_NAME)
                    }
                    FileNameField.CUSTOM_2 -> if (config.fnIncludeCustom2 && config.fnCustomText2.isNotBlank()) {
                        parts.add(config.fnCustomText2.trim().take(12))
                    }
                    FileNameField.CUSTOM_3 -> if (config.fnIncludeCustom3 && config.fnCustomText3.isNotBlank()) {
                        parts.add(config.fnCustomText3.trim().take(12))
                    }
                    FileNameField.FULL_ADDRESS -> if (config.fnIncludeFullAddress) {
                        val compactLocation = telemetry.cityState
                            .ifBlank { telemetry.country }
                            .ifBlank { telemetry.addressLine }
                            .trim()
                            .take(16)
                        if (compactLocation.isNotBlank()) parts.add(compactLocation)
                    }
                    FileNameField.LAT_LON -> if (config.fnIncludeLatLon && telemetry.latitude != null && telemetry.longitude != null) {
                        parts.add(String.format(Locale.US, "%.3f_%.3f", telemetry.latitude, telemetry.longitude))
                    }
                    FileNameField.PLUS_CODE -> if (config.fnIncludePlusCode) {
                        telemetry.plusCode?.trim()?.take(12)?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                    }
                    FileNameField.TIME_ZONE -> if (config.fnIncludeTimeZone) {
                        parts.add(telemetry.formatTimeZoneOffset(timestampMillis).replace(" ", ""))
                    }
                    FileNameField.NOTE -> if (config.fnIncludeNote && config.customNote.isNotBlank()) {
                        parts.add(config.customNote.trim().take(14))
                    }
                }
            }

            var raw = parts.joinToString("_")
                .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                .replace(Regex("_+"), "_")
                .trim('_', '.')

            if (!raw.contains(StampConfig.FIXED_BRAND_NAME, ignoreCase = true)) {
                raw = if (raw.isBlank()) {
                    "${StampConfig.FIXED_BRAND_NAME}_$fallbackStamp"
                } else {
                    "${StampConfig.FIXED_BRAND_NAME}_$raw"
                }
            }

            if (raw.length > MAX_FILE_STEM_LENGTH) {
                val truncated = raw.take(MAX_FILE_STEM_LENGTH).trimEnd('_', '.')
                raw = if (truncated.contains(StampConfig.FIXED_BRAND_NAME, ignoreCase = true)) {
                    truncated
                } else {
                    val maxPrefix = (MAX_FILE_STEM_LENGTH - StampConfig.FIXED_BRAND_NAME.length - 1).coerceAtLeast(0)
                    val prefix = raw.take(maxPrefix).trimEnd('_', '.')
                    if (prefix.isBlank()) {
                        StampConfig.FIXED_BRAND_NAME
                    } else {
                        "${prefix}_${StampConfig.FIXED_BRAND_NAME}"
                    }
                }
            }

            if (!raw.contains(StampConfig.FIXED_BRAND_NAME, ignoreCase = true)) {
                raw = "${StampConfig.FIXED_BRAND_NAME}_$fallbackStamp"
            }

            return "$raw.jpg"
        }
    }
}
