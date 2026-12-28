package `in`.yourview.yvgpscam.data.cloud

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import `in`.yourview.yvgpscam.camera.ExifGpsWriter
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object CloudBackupMediaHelper {

    suspend fun readPhotoJpegBytesForDrive(
        context: Context,
        mediaUri: String,
        photoMetadata: CapturedPhotoEntity? = null
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(mediaUri)
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            if (mimeType.startsWith("video/", ignoreCase = true) ||
                mediaUri.endsWith(".mp4", ignoreCase = true)
            ) {
                throw IllegalStateException("Video captures are excluded from JPEG cloud backup")
            }

            // Check image bounds before decoding non-JPEG sources to prevent OOM
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read photo file for Google Drive backup")
            if (rawBytes.size >= 2 && rawBytes[0] == 0xFF.toByte() && rawBytes[1] == 0xD8.toByte()) {
                return@runCatching rawBytes
            }
            // Fallback sampled transcode to JPEG if source image is PNG/WebP
            var sampleSize = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim > 0 && maxDim / sampleSize > 3200) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize.coerceAtLeast(1) }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: throw IllegalStateException("Unsupported photo format for backup")
            val bmpW = bmp.width
            val bmpH = bmp.height
            val jpegBytes = try {
                val baos = ByteArrayOutputStream(256 * 1024)
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                baos.toByteArray()
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (photoMetadata != null) {
                val address = listOf(photoMetadata.addressLine, photoMetadata.cityState, photoMetadata.country)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                ExifGpsWriter.embedExifIntoJpegBytes(
                    cacheDir = context.cacheDir,
                    jpegBytes = jpegBytes,
                    timestampMillis = photoMetadata.capturedAtMillis,
                    latitude = photoMetadata.latitude,
                    longitude = photoMetadata.longitude,
                    altitudeMeters = photoMetadata.altitudeMeters,
                    compassAzimuth = photoMetadata.compassAzimuth,
                    addressHeadline = address,
                    customNote = photoMetadata.customNote,
                    imageWidth = bmpW,
                    imageHeight = bmpH
                )
            } else {
                jpegBytes
            }
        }
    }

    suspend fun restoreDriveBytesToDevice(
        context: Context,
        backup: DrivePhotoBackup,
        jpegBytes: ByteArray
    ): Result<CapturedPhotoEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
            val restoredW = if (bounds.outWidth > 0) bounds.outWidth else backup.width
            val restoredH = if (bounds.outHeight > 0) bounds.outHeight else backup.height

            val fileName = if (backup.displayName.endsWith(".jpg", ignoreCase = true) ||
                backup.displayName.endsWith(".jpeg", ignoreCase = true)
            ) {
                backup.displayName
            } else {
                "YVGPSCAM_RESTORED_${backup.capturedAtMillis}.jpg"
            }

            val savedUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YVGPSCAM")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val inserted = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("MediaStore refused restore URI")
                var completed = false
                try {
                    resolver.openOutputStream(inserted)?.use { out ->
                        BufferedOutputStream(out, 64 * 1024).use { bos ->
                            bos.write(jpegBytes)
                            bos.flush()
                        }
                    } ?: throw IllegalStateException("Failed to write restored image")

                    applyRestoredExif(context, inserted, backup)

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(inserted, values, null, null)
                    completed = true
                    inserted
                } finally {
                    if (!completed) {
                        runCatching { resolver.delete(inserted, null, null) }
                    }
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "YVGPSCAM").apply {
                    mkdirs()
                }
                val outFile = File(dir, fileName)
                BufferedOutputStream(FileOutputStream(outFile), 64 * 1024).use { fos ->
                    fos.write(jpegBytes)
                    fos.flush()
                }
                runCatching {
                    val exif = ExifInterface(outFile)
                    populateExif(exif, backup)
                    exif.saveAttributes()
                }
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                }.getOrElse { Uri.fromFile(outFile) }
            }

            CapturedPhotoEntity(
                mediaUri = savedUri.toString(),
                displayName = fileName,
                capturedAtMillis = backup.capturedAtMillis,
                latitude = backup.latitude,
                longitude = backup.longitude,
                altitudeMeters = backup.altitudeMeters,
                accuracyMeters = backup.accuracyMeters,
                compassAzimuth = backup.compassAzimuth,
                compassCardinal = backup.compassCardinal,
                addressLine = backup.addressLine,
                cityState = backup.cityState,
                country = backup.country,
                customNote = backup.customNote,
                templateName = backup.templateName,
                width = restoredW,
                height = restoredH
            )
        }
    }

    private fun applyRestoredExif(context: Context, uri: Uri, backup: DrivePhotoBackup) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                populateExif(exif, backup)
                exif.saveAttributes()
            }
        }
    }

    private fun populateExif(exif: ExifInterface, backup: DrivePhotoBackup) {
        val address = listOf(backup.addressLine, backup.cityState, backup.country)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        ExifGpsWriter.applyStandardExifTags(
            exif = exif,
            timestampMillis = backup.capturedAtMillis,
            latitude = backup.latitude,
            longitude = backup.longitude,
            altitudeMeters = backup.altitudeMeters,
            compassAzimuth = backup.compassAzimuth,
            addressHeadline = address,
            customNote = backup.customNote,
            software = "YVGPSCAM Drive Restore",
            imageWidth = backup.width,
            imageHeight = backup.height
        )
    }
}

class CloudMediaGateway(context: Context) {
    private val appContext = context.applicationContext

    suspend fun readJpegBytesForDrive(photo: CapturedPhotoEntity): Result<ByteArray> =
        CloudBackupMediaHelper.readPhotoJpegBytesForDrive(appContext, photo.mediaUri, photo)

    suspend fun restoreDrivePhotoToDevice(
        backup: DrivePhotoBackup,
        jpegBytes: ByteArray
    ): Result<CapturedPhotoEntity> =
        CloudBackupMediaHelper.restoreDriveBytesToDevice(appContext, backup, jpegBytes)
}
