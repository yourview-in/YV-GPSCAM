package `in`.yourview.yvgpscam.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.data.model.StampConfig
import `in`.yourview.yvgpscam.work.DcimGalleryExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class PhotoRepository(
    private val context: Context,
    private val photoDao: CapturedPhotoDao
) {
    val allPhotos: Flow<List<CapturedPhotoEntity>> = photoDao.getAllPhotos()

    fun getPhotoById(id: Long): Flow<CapturedPhotoEntity?> = photoDao.getPhotoById(id)

    fun searchPhotos(query: String): Flow<List<CapturedPhotoEntity>> =
        if (query.isBlank()) photoDao.getAllPhotos() else photoDao.searchPhotos(query.trim())

    suspend fun insertPhoto(photo: CapturedPhotoEntity): Long = photoDao.insertPhoto(photo)

    suspend fun getAllPhotosSnapshot(): List<CapturedPhotoEntity> = photoDao.getAllPhotosSnapshot()

    suspend fun getPhotosMissingAddress(limit: Int = 50): List<CapturedPhotoEntity> =
        photoDao.getPhotosMissingAddress(limit)

    suspend fun updatePhotoAddress(id: Long, addressLine: String, cityState: String, country: String) =
        photoDao.updatePhotoAddress(id, addressLine, cityState, country)

    suspend fun deletePhoto(photo: CapturedPhotoEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(photo.mediaUri)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() }
            }
        }
        DcimGalleryExporter.deleteMirroredDcimCopy(context, photo.displayName)
        photoDao.deletePhotoById(photo.id)
    }

    suspend fun deletePhotos(photos: List<CapturedPhotoEntity>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (photos.isEmpty()) return@runCatching 0
            photos.forEach { photo ->
                runCatching {
                    val uri = Uri.parse(photo.mediaUri)
                    if (uri.scheme == "content") {
                        context.contentResolver.delete(uri, null, null)
                    } else if (uri.scheme == "file") {
                        uri.path?.let { File(it).delete() }
                    }
                }
                DcimGalleryExporter.deleteMirroredDcimCopy(context, photo.displayName)
            }
            photos.map { it.id }.chunked(500).forEach { chunk ->
                photoDao.deletePhotosByIds(chunk)
            }
            photos.size
        }
    }

    suspend fun renamePhotosWithTemplate(
        photos: List<CapturedPhotoEntity>,
        template: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val seenNames = mutableSetOf<String>()
            var renamedCount = 0

            photos.forEachIndexed { idx, photo ->
                val baseFilename = formatTemplateFilename(photo, template, idx + 1)
                val ext = if (photo.isVideo || baseFilename.endsWith(".mp4", ignoreCase = true)) ".mp4" else ".jpg"
                val stem = baseFilename.removeSuffix(".mp4").removeSuffix(".jpg")
                var candidate = baseFilename
                var suffix = 2
                while (!seenNames.add(candidate.lowercase(Locale.US))) {
                    candidate = "${stem}_$suffix$ext"
                    suffix++
                }

                var updatedUri = photo.mediaUri
                val parsedUri = Uri.parse(photo.mediaUri)
                if (parsedUri.scheme == "content") {
                    runCatching {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, candidate)
                        }
                        context.contentResolver.update(parsedUri, values, null, null)
                    }
                } else if (parsedUri.scheme == "file") {
                    val filePath = parsedUri.path
                    if (!filePath.isNullOrBlank()) {
                        val srcFile = File(filePath)
                        if (srcFile.exists()) {
                            val targetFile = File(srcFile.parentFile, candidate)
                            if (srcFile.absolutePath == targetFile.absolutePath || srcFile.renameTo(targetFile)) {
                                updatedUri = Uri.fromFile(targetFile).toString()
                            }
                        }
                    }
                }

                DcimGalleryExporter.renameMirroredDcimCopy(context, photo.displayName, candidate)
                photoDao.updatePhotoDisplayNameAndUri(photo.id, candidate, updatedUri)
                renamedCount++
            }
            renamedCount
        }
    }

    companion object {
        fun formatTemplateFilename(
            photo: CapturedPhotoEntity,
            template: String,
            indexOneBased: Int = 1
        ): String {
            val rawTemplate = template.trim().ifBlank { "${StampConfig.FIXED_BRAND_NAME}_{date}_{index}" }
            val dateStr = SimpleDateFormat("yyMMdd", Locale.US).format(Date(photo.capturedAtMillis))
            val timeStr = SimpleDateFormat("HHmmss", Locale.US).format(Date(photo.capturedAtMillis))
            val dateTimeStr = "${dateStr}_$timeStr"
            val latStr = photo.latitude?.let { lat ->
                val hemi = if (lat >= 0) "N" else "S"
                String.format(Locale.US, "%.4f%s", abs(lat), hemi)
            } ?: "NoLat"
            val lonStr = photo.longitude?.let { lon ->
                val hemi = if (lon >= 0) "E" else "W"
                String.format(Locale.US, "%.4f%s", abs(lon), hemi)
            } ?: "NoLon"
            val coordsStr = if (photo.latitude != null && photo.longitude != null) {
                "${latStr}_$lonStr"
            } else {
                "NoGPS"
            }
            val cityStr = photo.cityState
                .ifBlank { photo.country }
                .ifBlank { "Field" }
                .replace(Regex("[^A-Za-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "Field" }
            val indexStr = String.format(Locale.US, "%02d", indexOneBased)
            val origStr = photo.displayName
                .substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                .ifBlank { "photo" }

            val expanded = rawTemplate
                .replace("{date}", dateStr, ignoreCase = true)
                .replace("{time}", timeStr, ignoreCase = true)
                .replace("{datetime}", dateTimeStr, ignoreCase = true)
                .replace("{lat}", latStr, ignoreCase = true)
                .replace("{lon}", lonStr, ignoreCase = true)
                .replace("{coords}", coordsStr, ignoreCase = true)
                .replace("{city}", cityStr, ignoreCase = true)
                .replace("{index}", indexStr, ignoreCase = true)
                .replace("{orig}", origStr, ignoreCase = true)

            val ext = if (photo.isVideo) "mp4" else "jpg"
            var sanitized = expanded
                .removeSuffix(".jpg")
                .removeSuffix(".jpeg")
                .removeSuffix(".JPG")
                .removeSuffix(".mp4")
                .removeSuffix(".MP4")
                .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                .replace(Regex("_+"), "_")
                .trim('_', '.')
                .ifBlank { "${StampConfig.FIXED_BRAND_NAME}_${dateStr}_$indexStr" }

            if (!sanitized.contains(StampConfig.FIXED_BRAND_NAME, ignoreCase = true)) {
                sanitized = "${StampConfig.FIXED_BRAND_NAME}_$sanitized"
            }

            return "$sanitized.$ext"
        }
    }
}
