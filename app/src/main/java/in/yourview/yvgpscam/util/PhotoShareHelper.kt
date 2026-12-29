package `in`.yourview.yvgpscam.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import `in`.yourview.yvgpscam.camera.ExifGpsWriter
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Prepares lossless, unredacted EXIF-tagged photo URIs via `FileProvider` for all in-app sharing.
 *
 * Why this matters: On Android 10+ Scoped Storage, sharing a `content://media/external/...` URI
 * directly via `ACTION_SEND` can cause `MediaProvider` to redact (zero out) GPS EXIF tags when the
 * receiving app lacks `ACCESS_MEDIA_LOCATION`. Serving the verified JPEG from `cacheDir/shared/`
 * via `FileProvider` bypasses `MediaProvider` redaction completely, and upgrades any older saved
 * JPEG's `APP1` Exif header to our canonical EXIF 2.2/TIFF 6.0 binary format before sharing.
 */
object PhotoShareHelper {

    private const val TAG = "PhotoShareHelper"
    private const val SHARED_DIR_NAME = "shared"
    private const val STALE_CACHE_MS = 24L * 60L * 60L * 1000L

    suspend fun prepareShareableUri(context: Context, photo: CapturedPhotoEntity): Uri =
        withContext(Dispatchers.IO) {
            val originalUri = Uri.parse(photo.mediaUri)
            if (photo.isVideo) {
                return@withContext originalUri
            }
            val appContext = context.applicationContext
            runCatching {
                val rawBytes = readOriginalBytes(appContext, originalUri)
                    ?: return@withContext originalUri

                val dbLat = photo.latitude
                val dbLon = photo.longitude
                val hasDbCoords = ExifGpsWriter.hasValidCoordinates(dbLat, dbLon)
                val fallbackCoords = if (!hasDbCoords) ExifGpsWriter.readLatLongFromBytes(rawBytes) else null
                val finalLat = if (hasDbCoords) dbLat else fallbackCoords?.getOrNull(0)
                val finalLon = if (hasDbCoords) dbLon else fallbackCoords?.getOrNull(1)

                val shareBytes = if (ExifGpsWriter.hasValidCoordinates(finalLat, finalLon)) {
                    val address = listOf(photo.addressLine, photo.cityState, photo.country)
                        .filter { it.isNotBlank() }
                        .joinToString(", ")
                    ExifGpsWriter.embedExifIntoJpegBytes(
                        cacheDir = appContext.cacheDir,
                        jpegBytes = rawBytes,
                        timestampMillis = photo.capturedAtMillis,
                        latitude = finalLat,
                        longitude = finalLon,
                        altitudeMeters = photo.altitudeMeters ?: ExifGpsWriter.readAltitudeFromBytes(rawBytes),
                        compassAzimuth = photo.compassAzimuth,
                        addressHeadline = address,
                        customNote = photo.customNote,
                        imageWidth = photo.width,
                        imageHeight = photo.height
                    )
                } else {
                    rawBytes
                }

                val sharedDir = File(appContext.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
                pruneStaleSharedFiles(sharedDir)

                val safeName = sanitizeShareFileName(photo.displayName, photo.id)
                val outFile = File(sharedDir, safeName)
                outFile.writeBytes(shareBytes)

                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    outFile
                )
            }.onFailure { err ->
                Log.w(TAG, "Falling back to original URI for sharing", err)
            }.getOrDefault(originalUri)
        }

    fun launchShareSingle(
        context: Context,
        scope: CoroutineScope,
        photo: CapturedPhotoEntity,
        chooserTitle: String = "Share Geotagged Capture",
        preferEmail: Boolean = false,
        emailRecipient: String = "",
        includeCaption: Boolean = true,
        errorMessage: String = "No compatible share app found"
    ) {
        scope.launch {
            val shareUri = prepareShareableUri(context, photo)
            val intent = buildSingleShareIntent(
                photo = photo,
                shareUri = shareUri,
                preferEmail = preferEmail,
                emailRecipient = emailRecipient,
                includeCaption = includeCaption
            )
            runCatching {
                context.startActivity(Intent.createChooser(intent, chooserTitle))
            }.onFailure {
                Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchShareMultiple(
        context: Context,
        scope: CoroutineScope,
        photos: List<CapturedPhotoEntity>,
        errorMessage: String = "Unable to open share sheet"
    ) {
        if (photos.isEmpty()) return
        if (photos.size == 1) {
            launchShareSingle(
                context = context,
                scope = scope,
                photo = photos.first(),
                errorMessage = errorMessage
            )
            return
        }
        scope.launch {
            val uris = ArrayList<Uri>(photos.size)
            for (p in photos) {
                uris.add(prepareShareableUri(context, p))
            }
            val intent = buildMultipleShareIntent(photos, uris)
            runCatching {
                context.startActivity(
                    Intent.createChooser(intent, "Share ${photos.size} Geotagged Captures")
                )
            }.onFailure {
                Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun buildSingleShareIntent(
        photo: CapturedPhotoEntity,
        shareUri: Uri,
        preferEmail: Boolean = false,
        emailRecipient: String = "",
        includeCaption: Boolean = true
    ): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = if (photo.isVideo) "video/mp4" else "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = ClipData.newRawUri(photo.displayName, shareUri)
            if (includeCaption) {
                putExtra(Intent.EXTRA_TEXT, buildShareCaption(photo))
            }
            if (preferEmail) {
                putExtra(Intent.EXTRA_SUBJECT, "YVGPSCAM Field Capture: ${photo.displayName}")
                if (emailRecipient.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(emailRecipient))
                }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildMultipleShareIntent(
        photos: List<CapturedPhotoEntity>,
        shareUris: ArrayList<Uri>
    ): Intent {
        val summary = buildString {
            append("Shared ${photos.size} geotagged captures via YVGPSCAM\n")
            photos.take(5).forEachIndexed { idx, p ->
                val coords = if (p.latitude != null && p.longitude != null) {
                    String.format(Locale.US, "%.6f, %.6f", p.latitude, p.longitude)
                } else {
                    "No GPS"
                }
                append("${idx + 1}. ${p.displayName} ($coords)\n")
            }
            if (photos.size > 5) append("...and ${photos.size - 5} more")
        }
        val allImages = photos.none { it.isVideo }
        val clip = shareUris.firstOrNull()?.let { first ->
            ClipData.newRawUri(photos.firstOrNull()?.displayName ?: "YVGPSCAM", first).apply {
                for (i in 1 until shareUris.size) {
                    addItem(ClipData.Item(shareUris[i]))
                }
            }
        }
        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = if (allImages) "image/jpeg" else "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, shareUris)
            if (clip != null) clipData = clip
            putExtra(Intent.EXTRA_TEXT, summary.trim())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun buildShareCaption(photo: CapturedPhotoEntity): String {
        val coords = if (photo.latitude != null && photo.longitude != null) {
            String.format(Locale.US, "%.6f, %.6f", photo.latitude, photo.longitude)
        } else {
            "GPS unavailable"
        }
        val locationLine = listOf(photo.addressLine, photo.cityState, photo.country)
            .filter { it.isNotBlank() }
            .joinToString(", ")
        return buildString {
            append("Captured with YVGPSCAM\nCoordinates: $coords")
            if (locationLine.isNotBlank()) append("\nLocation: $locationLine")
            if (photo.customNote.isNotBlank()) append("\nNote: ${photo.customNote}")
        }
    }

    private fun readOriginalBytes(context: Context, uri: Uri): ByteArray? {
        if (uri.scheme == "file") {
            return runCatching {
                uri.path?.let { File(it).takeIf(File::isFile)?.readBytes() }
            }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            uri.scheme == "content" &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            runCatching {
                val originalUri = MediaStore.setRequireOriginal(uri)
                context.contentResolver.openInputStream(originalUri)?.use { it.readBytes() }
            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun sanitizeShareFileName(displayName: String, fallbackId: Long): String {
        val cleaned = displayName.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_', '.')
        val withStem = if (cleaned.isBlank()) "YVGPSCAM_$fallbackId.jpg" else cleaned
        return if (withStem.endsWith(".jpg", ignoreCase = true) || withStem.endsWith(".jpeg", ignoreCase = true)) {
            withStem
        } else {
            "$withStem.jpg"
        }
    }

    private fun pruneStaleSharedFiles(sharedDir: File) {
        runCatching {
            val cutoff = System.currentTimeMillis() - STALE_CACHE_MS
            sharedDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }
}
