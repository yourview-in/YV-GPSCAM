package `in`.yourview.yvgpscam.camera

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import `in`.yourview.yvgpscam.BuildConfig
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import `in`.yourview.yvgpscam.data.model.StampConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Shared EXIF 2.2/2.3 GPS metadata writer ensuring every saved, unstamped-original,
 * imported, and Drive-restored JPEG carries standards-compliant latitude/longitude
 * tags readable by GIS software, Lightroom, ExifTool, Windows/macOS, and web uploaders.
 */
object ExifGpsWriter {

    private const val TAG = "ExifGpsWriter"
    const val GPS_VERSION_ID_EXIF_2_2 = "2,2,0,0"
    const val GPS_MAP_DATUM_WGS84 = "WGS-84"

    fun hasValidCoordinates(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    /**
     * Converts decimal degrees into an exact EXIF DMS unsigned rational string:
     * `DD/1,MM/1,SSSSSS/10000` (sub-centimeter precision, carry-safe against 60s/60m overflow).
     */
    fun toExifDmsRational(decimalDegrees: Double): String {
        val totalTenThousandths = (abs(decimalDegrees) * 3600.0 * 10_000.0).roundToLong()
        val degrees = totalTenThousandths / 36_000_000L
        val remAfterDeg = totalTenThousandths % 36_000_000L
        val minutes = remAfterDeg / 600_000L
        val secTenThousandths = remAfterDeg % 600_000L
        return "$degrees/1,$minutes/1,$secTenThousandths/10000"
    }

    /**
     * Formats a UTC timestamp into `HH:mm:ss` as required by AndroidX `ExifInterface.setAttribute`
     * for `TAG_GPS_TIMESTAMP`, which converts it to EXIF 2.2/2.3 `URATIONAL[3]` (`H/1,M/1,S/1`)
     * when writing the JPEG GPS IFD. Passing raw `H/1,M/1,S/1` causes AndroidX to drop the tag!
     */
    fun toExifGpsTimeStamp(timestampMillis: Long): String {
        val utc = TimeZone.getTimeZone("UTC")
        return SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = utc }
            .format(Date(timestampMillis))
    }

    fun toExifGpsDateStamp(timestampMillis: Long): String {
        val utc = TimeZone.getTimeZone("UTC")
        return SimpleDateFormat("yyyy:MM:dd", Locale.US).apply { timeZone = utc }
            .format(Date(timestampMillis))
    }

    fun normalizeAzimuthDegrees(azimuth: Float): Int {
        if (!azimuth.isFinite()) return 0
        val normalized = ((azimuth % 360f) + 360f) % 360f
        return normalized.roundToInt() % 360
    }

    fun applyStandardExifTags(
        exif: ExifInterface,
        telemetry: GpsTelemetry,
        config: StampConfig,
        timestampMillis: Long,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ) {
        applyStandardExifTags(
            exif = exif,
            timestampMillis = timestampMillis,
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
    }

    fun applyStandardExifTags(
        exif: ExifInterface,
        timestampMillis: Long,
        latitude: Double?,
        longitude: Double?,
        altitudeMeters: Double?,
        compassAzimuth: Float?,
        addressHeadline: String = "",
        customNote: String = "",
        software: String = "YVGPSCAM ${BuildConfig.VERSION_NAME}",
        model: String = Build.MODEL ?: "Android GPS Camera",
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ) {
        runCatching {
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        }

        val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(timestampMillis))
        runCatching { exif.setAttribute(ExifInterface.TAG_DATETIME, exifDate) }
        runCatching { exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDate) }
        runCatching { exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifDate) }
        runCatching { exif.setAttribute(ExifInterface.TAG_MAKE, "YVGPSCAM") }
        runCatching { exif.setAttribute(ExifInterface.TAG_MODEL, model.ifBlank { "Android GPS Camera" }) }
        runCatching { exif.setAttribute(ExifInterface.TAG_SOFTWARE, software) }

        if (imageWidth > 0 && imageHeight > 0) {
            runCatching { exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, imageWidth.toString()) }
            runCatching { exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, imageHeight.toString()) }
            runCatching { exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, imageWidth.toString()) }
            runCatching { exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, imageHeight.toString()) }
        }

        val hasCoords = hasValidCoordinates(latitude, longitude)
        val descParts = listOfNotNull(
            addressHeadline.takeIf { it.isNotBlank() },
            customNote.takeIf { it.isNotBlank() }
        )
        if (descParts.isNotEmpty()) {
            runCatching {
                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, descParts.joinToString(" | "))
            }
        }
        val commentParts = buildList {
            if (descParts.isNotEmpty()) addAll(descParts)
            if (hasCoords && latitude != null && longitude != null) {
                add(String.format(Locale.US, "%.6f, %.6f", latitude, longitude))
            }
        }
        if (commentParts.isNotEmpty()) {
            runCatching {
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, commentParts.joinToString(" | "))
            }
        }

        if (hasCoords && latitude != null && longitude != null) {
            // Core GPS coordinates written first with isolated catch blocks so optional tag quirks
            // can never prevent latitude/longitude from reaching the JPEG file.
            runCatching {
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toExifDmsRational(latitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (latitude >= 0.0) "N" else "S")
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toExifDmsRational(longitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (longitude >= 0.0) "E" else "W")
            }.onFailure { err ->
                Log.w(TAG, "Direct DMS GPS tag write failed; falling back to setLatLong", err)
                runCatching { exif.setLatLong(latitude, longitude) }
            }

            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_VERSION_ID, GPS_VERSION_ID_EXIF_2_2) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_MAP_DATUM, GPS_MAP_DATUM_WGS84) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, toExifGpsDateStamp(timestampMillis)) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, toExifGpsTimeStamp(timestampMillis)) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD, "GPS") }

            altitudeMeters?.takeIf { it.isFinite() }?.let { alt ->
                runCatching {
                    val altCentimeters = (abs(alt) * 100.0).roundToLong().coerceAtMost(Int.MAX_VALUE.toLong())
                    exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, "$altCentimeters/100")
                    exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, if (alt >= 0.0) "0" else "1")
                }
            }

            compassAzimuth?.takeIf { it.isFinite() }?.let { azimuth ->
                runCatching {
                    val deg = normalizeAzimuthDegrees(azimuth)
                    exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, "$deg/1")
                    exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "M")
                }
            }
        }
    }

    /**
     * Embeds standards-compliant EXIF GPS tags into JPEG bytes via a temporary writable file
     * and verifies latitude/longitude survived round-trip serialization.
     */
    fun embedExifIntoJpegBytes(
        cacheDir: File,
        jpegBytes: ByteArray,
        timestampMillis: Long,
        latitude: Double?,
        longitude: Double?,
        altitudeMeters: Double?,
        compassAzimuth: Float?,
        addressHeadline: String = "",
        customNote: String = "",
        software: String = "YVGPSCAM ${BuildConfig.VERSION_NAME}",
        model: String = Build.MODEL ?: "Android GPS Camera",
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): ByteArray {
        val expectCoords = hasValidCoordinates(latitude, longitude)
        val fullPassResult = writeExifPass(
            cacheDir = cacheDir,
            jpegBytes = jpegBytes,
            expectCoords = expectCoords
        ) { exif ->
            applyStandardExifTags(
                exif = exif,
                timestampMillis = timestampMillis,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters,
                compassAzimuth = compassAzimuth,
                addressHeadline = addressHeadline,
                customNote = customNote,
                software = software,
                model = model,
                imageWidth = imageWidth,
                imageHeight = imageHeight
            )
        }
        if (fullPassResult != null) return fullPassResult

        // Failsafe Pass 2: write minimal core GPS tags only so nothing can prevent lat/lon persistence
        if (expectCoords && latitude != null && longitude != null) {
            val minimalPassResult = writeExifPass(
                cacheDir = cacheDir,
                jpegBytes = jpegBytes,
                expectCoords = true
            ) { exif ->
                runCatching { exif.setLatLong(latitude, longitude) }.onFailure {
                    runCatching {
                        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toExifDmsRational(latitude))
                        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (latitude >= 0.0) "N" else "S")
                        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toExifDmsRational(longitude))
                        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (longitude >= 0.0) "E" else "W")
                    }
                }
                runCatching { exif.setAttribute(ExifInterface.TAG_GPS_MAP_DATUM, GPS_MAP_DATUM_WGS84) }
                runCatching { exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, toExifGpsDateStamp(timestampMillis)) }
                runCatching { exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, toExifGpsTimeStamp(timestampMillis)) }
            }
            if (minimalPassResult != null) {
                Log.i(TAG, "Recovered EXIF GPS embedding via minimal core GPS pass")
                return minimalPassResult
            }
        }
        return jpegBytes
    }

    private fun writeExifPass(
        cacheDir: File,
        jpegBytes: ByteArray,
        expectCoords: Boolean,
        writer: (ExifInterface) -> Unit
    ): ByteArray? {
        val tempFile = File.createTempFile("yvgpscam_exif_", ".jpg", cacheDir)
        return try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(jpegBytes)
                fos.flush()
            }
            val exif = ExifInterface(tempFile)
            writer(exif)
            exif.saveAttributes()

            if (expectCoords) {
                val verify = runCatching { ExifInterface(tempFile).latLong }.getOrNull()
                if (verify == null || verify.size < 2 || !hasValidCoordinates(verify[0], verify[1])) {
                    Log.w(TAG, "Post-save EXIF verification returned invalid/null latLong")
                    return null
                }
            }
            tempFile.readBytes()
        } catch (err: Throwable) {
            Log.w(TAG, "EXIF embed pass failed", err)
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun readLatLongFromBytes(bytes: ByteArray): DoubleArray? =
        runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).latLong
                ?.takeIf { it.size >= 2 && hasValidCoordinates(it[0], it[1]) }
        }.getOrNull()

    fun readLatLongFromUri(context: Context, uri: Uri): DoubleArray? =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).latLong
                    ?.takeIf { it.size >= 2 && hasValidCoordinates(it[0], it[1]) }
            }
        }.getOrNull()

    fun readAltitudeFromBytes(bytes: ByteArray): Double? =
        runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAltitude(Double.NaN)
                .takeIf { it.isFinite() }
        }.getOrNull()

    fun readAltitudeFromUri(context: Context, uri: Uri): Double? =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAltitude(Double.NaN)
                    .takeIf { it.isFinite() }
            }
        }.getOrNull()
}
