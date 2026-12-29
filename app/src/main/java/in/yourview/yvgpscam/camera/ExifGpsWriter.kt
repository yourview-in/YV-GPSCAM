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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Shared EXIF 2.2/2.3 GPS metadata writer ensuring every saved, unstamped-original,
 * imported, and Drive-restored JPEG carries strictly spec-compliant TIFF 6.0 / CIPA DC-008
 * latitude/longitude tags readable by Android, GIS tools, Lightroom, ExifTool, Windows/macOS,
 * and JavaScript/Salesforce web uploaders (`exif-js`, `piexifjs`, `exifr`, `metadata-extractor`).
 *
 * Writes the JPEG `APP1` Exif segment directly in pure Kotlin (little-endian TIFF `II*`) to avoid
 * AndroidX ExifInterface 1.3.7 serialization bugs (corrupt `GPSVersionID` count=7 ASCII string,
 * wrong `GPSProcessingMethod` type=ASCII instead of UNDEFINED, and unsorted IFD entries).
 */
object ExifGpsWriter {

    private const val TAG = "ExifGpsWriter"
    const val GPS_VERSION_ID_EXIF_2_2 = "2,2,0,0"
    const val GPS_MAP_DATUM_WGS84 = "WGS-84"

    private const val TIFF_TYPE_BYTE = 1
    private const val TIFF_TYPE_ASCII = 2
    private const val TIFF_TYPE_SHORT = 3
    private const val TIFF_TYPE_LONG = 4
    private const val TIFF_TYPE_RATIONAL = 5
    private const val TIFF_TYPE_UNDEFINED = 7

    private const val MAX_ASCII_DESCRIPTION_BYTES = 200
    private val USER_COMMENT_ASCII_PREFIX = byteArrayOf(
        'A'.code.toByte(), 'S'.code.toByte(), 'C'.code.toByte(), 'I'.code.toByte(),
        'I'.code.toByte(), 0, 0, 0
    )
    private val EXIF_APP1_HEADER = byteArrayOf(
        'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0
    )

    fun hasValidCoordinates(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    /**
     * Converts decimal degrees into exact unsigned DMS components:
     * `(degrees, minutes, secTenThousandths)` where `minutes` is `0..59` and
     * `secTenThousandths` is `0..599999` (representing `sec / 10000`, carry-safe).
     */
    fun toExifDmsComponents(decimalDegrees: Double): Triple<Long, Long, Long> {
        val totalTenThousandths = (abs(decimalDegrees) * 3600.0 * 10_000.0).roundToLong()
        val degrees = totalTenThousandths / 36_000_000L
        val remAfterDeg = totalTenThousandths % 36_000_000L
        val minutes = remAfterDeg / 600_000L
        val secTenThousandths = remAfterDeg % 600_000L
        return Triple(degrees, minutes, secTenThousandths)
    }

    /**
     * Converts decimal degrees into an exact EXIF DMS unsigned rational string:
     * `DD/1,MM/1,SSSSSS/10000` (sub-centimeter precision, carry-safe against 60s/60m overflow).
     */
    fun toExifDmsRational(decimalDegrees: Double): String {
        val (degrees, minutes, secTenThousandths) = toExifDmsComponents(decimalDegrees)
        return "$degrees/1,$minutes/1,$secTenThousandths/10000"
    }

    /**
     * Formats a UTC timestamp into `HH:mm:ss` for AndroidX `ExifInterface.setAttribute`
     * on `TAG_GPS_TIMESTAMP` (fallback path only).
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

    /**
     * Fallback AndroidX ExifInterface tag writer (used only for in-place FD/URI writes).
     * Intentionally omits `TAG_GPS_VERSION_ID` and `TAG_GPS_PROCESSING_METHOD` because
     * AndroidX ExifInterface 1.3.7 serializes those with non-compliant count/type values.
     */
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
        runCatching { exif.setAttribute(ExifInterface.TAG_MODEL, sanitizeAscii(model.ifBlank { "Android GPS Camera" })) }
        runCatching { exif.setAttribute(ExifInterface.TAG_SOFTWARE, sanitizeAscii(software)) }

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
                exif.setAttribute(
                    ExifInterface.TAG_IMAGE_DESCRIPTION,
                    sanitizeAscii(descParts.joinToString(" | "), MAX_ASCII_DESCRIPTION_BYTES)
                )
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
                exif.setAttribute(
                    ExifInterface.TAG_USER_COMMENT,
                    sanitizeAscii(commentParts.joinToString(" | "), MAX_ASCII_DESCRIPTION_BYTES)
                )
            }
        }

        if (hasCoords && latitude != null && longitude != null) {
            runCatching {
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toExifDmsRational(latitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (latitude >= 0.0) "N" else "S")
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toExifDmsRational(longitude))
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (longitude >= 0.0) "E" else "W")
            }.onFailure { err ->
                Log.w(TAG, "Direct DMS GPS tag write failed; falling back to setLatLong", err)
                runCatching { exif.setLatLong(latitude, longitude) }
            }

            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_MAP_DATUM, GPS_MAP_DATUM_WGS84) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, toExifGpsDateStamp(timestampMillis)) }
            runCatching { exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, toExifGpsTimeStamp(timestampMillis)) }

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
     * Embeds strictly spec-compliant EXIF 2.2/2.3 GPS tags into JPEG bytes.
     * Primary path builds a canonical little-endian TIFF 6.0 `APP1` segment directly in memory
     * (strictly ascending IFD tag order, `GPSVersionID` = `BYTE[4]` `[2,2,0,0]`,
     * `GPSProcessingMethod` = `UNDEFINED` with `"ASCII\0\0\0"` prefix, `GPSLatitude`/`GPSLongitude`
     * = `RATIONAL[3]`), splices it cleanly immediately after SOI, and verifies round-trip parsing.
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

        // Primary Path: Pure-Kotlin canonical EXIF 2.2/2.3 APP1 binary writer
        val directResult = runCatching {
            spliceCanonicalApp1IntoJpeg(
                jpegBytes = jpegBytes,
                app1Segment = buildCanonicalExifApp1Segment(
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
            )
        }.onFailure { err ->
            Log.w(TAG, "Direct binary EXIF APP1 writer failed; falling back to ExifInterface", err)
        }.getOrNull()

        if (directResult != null) {
            if (!expectCoords) return directResult
            val verify = readLatLongFromBytes(directResult)
            if (verify != null && hasValidCoordinates(verify[0], verify[1])) {
                return directResult
            }
            Log.w(TAG, "Direct binary EXIF verification failed; falling back to ExifInterface")
        }

        // Secondary Fallback: AndroidX temp-file writer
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

        // Failsafe Pass 3: minimal core GPS tags only
        if (expectCoords && latitude != null && longitude != null) {
            val minimalPassResult = writeExifPass(
                cacheDir = cacheDir,
                jpegBytes = jpegBytes,
                expectCoords = true
            ) { exif ->
                runCatching {
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toExifDmsRational(latitude))
                    exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (latitude >= 0.0) "N" else "S")
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toExifDmsRational(longitude))
                    exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (longitude >= 0.0) "E" else "W")
                }.onFailure {
                    runCatching { exif.setLatLong(latitude, longitude) }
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

    private data class IfdEntry(
        val tag: Int,
        val type: Int,
        val count: Long,
        val data: ByteArray
    )

    private fun asciiBytes(text: String, maxBytes: Int = MAX_ASCII_DESCRIPTION_BYTES): ByteArray {
        val clean = sanitizeAscii(text, maxBytes)
        val raw = clean.toByteArray(Charsets.US_ASCII)
        return raw + byteArrayOf(0)
    }

    private fun sanitizeAscii(text: String, maxBytes: Int = MAX_ASCII_DESCRIPTION_BYTES): String {
        val sb = StringBuilder(text.length.coerceAtMost(maxBytes))
        for (ch in text) {
            if (sb.length >= maxBytes) break
            val code = ch.code
            if (code in 0x20..0x7E) {
                sb.append(ch)
            } else if (code == '\n'.code || code == '\r'.code || code == '\t'.code) {
                sb.append(' ')
            }
        }
        return sb.toString().trim()
    }

    private fun le16(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte()
    )

    private fun le32(value: Long): ByteArray = byteArrayOf(
        (value and 0xFFL).toByte(),
        ((value ushr 8) and 0xFFL).toByte(),
        ((value ushr 16) and 0xFFL).toByte(),
        ((value ushr 24) and 0xFFL).toByte()
    )

    private fun rationalBytes(vararg pairs: Pair<Long, Long>): ByteArray {
        val out = ByteArray(pairs.size * 8)
        var pos = 0
        for ((num, den) in pairs) {
            val safeDen = if (den == 0L) 1L else den
            val n = le32(num and 0xFFFFFFFFL)
            val d = le32(safeDen and 0xFFFFFFFFL)
            System.arraycopy(n, 0, out, pos, 4)
            System.arraycopy(d, 0, out, pos + 4, 4)
            pos += 8
        }
        return out
    }

    private fun ifdByteSize(entries: List<IfdEntry>): Int = 2 + entries.size * 12 + 4

    /**
     * Constructs a canonical, strictly spec-compliant EXIF 2.2 `APP1` segment (including `0xFF 0xE1`
     * marker and 2-byte length) with little-endian TIFF (`II*`), ascending IFD tags, and exact CIPA
     * DC-008 field types.
     */
    private fun buildCanonicalExifApp1Segment(
        timestampMillis: Long,
        latitude: Double?,
        longitude: Double?,
        altitudeMeters: Double?,
        compassAzimuth: Float?,
        addressHeadline: String,
        customNote: String,
        software: String,
        model: String,
        imageWidth: Int,
        imageHeight: Int
    ): ByteArray {
        val hasCoords = hasValidCoordinates(latitude, longitude)
        val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(timestampMillis))
        val safeModel = model.ifBlank { "Android GPS Camera" }
        val descParts = listOfNotNull(
            addressHeadline.takeIf { it.isNotBlank() },
            customNote.takeIf { it.isNotBlank() }
        )
        val descText = descParts.joinToString(" | ")
        val commentText = buildList {
            if (descText.isNotBlank()) add(descText)
            if (hasCoords && latitude != null && longitude != null) {
                add(String.format(Locale.US, "%.6f, %.6f", latitude, longitude))
            }
        }.joinToString(" | ")

        // 1. Build Exif Sub-IFD (sorted ascending later)
        val exifEntries = mutableListOf<IfdEntry>()
        exifEntries.add(IfdEntry(0x9000, TIFF_TYPE_UNDEFINED, 4, "0220".toByteArray(Charsets.US_ASCII)))
        val dtBytes = asciiBytes(exifDate, 19)
        exifEntries.add(IfdEntry(0x9003, TIFF_TYPE_ASCII, dtBytes.size.toLong(), dtBytes)) // DateTimeOriginal
        exifEntries.add(IfdEntry(0x9004, TIFF_TYPE_ASCII, dtBytes.size.toLong(), dtBytes)) // DateTimeDigitized
        if (commentText.isNotBlank()) {
            val commentBody = sanitizeAscii(commentText, MAX_ASCII_DESCRIPTION_BYTES)
            if (commentBody.isNotEmpty()) {
                val uc = USER_COMMENT_ASCII_PREFIX + commentBody.toByteArray(Charsets.US_ASCII)
                exifEntries.add(IfdEntry(0x9286, TIFF_TYPE_UNDEFINED, uc.size.toLong(), uc)) // UserComment
            }
        }
        exifEntries.add(IfdEntry(0xA001, TIFF_TYPE_SHORT, 1, le16(1))) // ColorSpace = sRGB
        if (imageWidth > 0) {
            exifEntries.add(IfdEntry(0xA002, TIFF_TYPE_LONG, 1, le32(imageWidth.toLong())))
        }
        if (imageHeight > 0) {
            exifEntries.add(IfdEntry(0xA003, TIFF_TYPE_LONG, 1, le32(imageHeight.toLong())))
        }
        exifEntries.sortBy { it.tag }

        // 2. Build GPS Sub-IFD (strictly CIPA DC-008 compliant)
        val gpsEntries = mutableListOf<IfdEntry>()
        if (hasCoords && latitude != null && longitude != null) {
            val (latDeg, latMin, latSec) = toExifDmsComponents(latitude)
            val (lonDeg, lonMin, lonSec) = toExifDmsComponents(longitude)
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = timestampMillis
            }
            val gpsHour = utcCal.get(Calendar.HOUR_OF_DAY).toLong()
            val gpsMinute = utcCal.get(Calendar.MINUTE).toLong()
            val gpsSecond = utcCal.get(Calendar.SECOND).toLong()
            val gpsDateBytes = asciiBytes(toExifGpsDateStamp(timestampMillis), 10)
            val procBytes = USER_COMMENT_ASCII_PREFIX + "GPS".toByteArray(Charsets.US_ASCII)
            val datumBytes = asciiBytes(GPS_MAP_DATUM_WGS84, 16)

            // 0x0000: GPSVersionID — BYTE[4] = 2, 2, 0, 0 (inline!)
            gpsEntries.add(IfdEntry(0x0000, TIFF_TYPE_BYTE, 4, byteArrayOf(2, 2, 0, 0)))
            // 0x0001: GPSLatitudeRef — ASCII[2] = "N\0" or "S\0"
            gpsEntries.add(IfdEntry(0x0001, TIFF_TYPE_ASCII, 2, byteArrayOf((if (latitude >= 0.0) 'N' else 'S').code.toByte(), 0)))
            // 0x0002: GPSLatitude — RATIONAL[3] = [deg/1, min/1, sec*10000/10000]
            gpsEntries.add(IfdEntry(0x0002, TIFF_TYPE_RATIONAL, 3, rationalBytes(latDeg to 1L, latMin to 1L, latSec to 10_000L)))
            // 0x0003: GPSLongitudeRef — ASCII[2] = "E\0" or "W\0"
            gpsEntries.add(IfdEntry(0x0003, TIFF_TYPE_ASCII, 2, byteArrayOf((if (longitude >= 0.0) 'E' else 'W').code.toByte(), 0)))
            // 0x0004: GPSLongitude — RATIONAL[3] = [deg/1, min/1, sec*10000/10000]
            gpsEntries.add(IfdEntry(0x0004, TIFF_TYPE_RATIONAL, 3, rationalBytes(lonDeg to 1L, lonMin to 1L, lonSec to 10_000L)))
            // 0x0005 & 0x0006: GPSAltitudeRef & GPSAltitude
            altitudeMeters?.takeIf { it.isFinite() }?.let { alt ->
                val altCm = (abs(alt) * 100.0).roundToLong().coerceAtMost(Int.MAX_VALUE.toLong())
                gpsEntries.add(IfdEntry(0x0005, TIFF_TYPE_BYTE, 1, byteArrayOf(if (alt >= 0.0) 0 else 1)))
                gpsEntries.add(IfdEntry(0x0006, TIFF_TYPE_RATIONAL, 1, rationalBytes(altCm to 100L)))
            }
            // 0x0007: GPSTimeStamp — RATIONAL[3] = [H/1, M/1, S/1] UTC
            gpsEntries.add(IfdEntry(0x0007, TIFF_TYPE_RATIONAL, 3, rationalBytes(gpsHour to 1L, gpsMinute to 1L, gpsSecond to 1L)))
            // 0x0010 & 0x0011: GPSImgDirectionRef & GPSImgDirection
            compassAzimuth?.takeIf { it.isFinite() }?.let { azimuth ->
                val deg = normalizeAzimuthDegrees(azimuth).toLong()
                gpsEntries.add(IfdEntry(0x0010, TIFF_TYPE_ASCII, 2, byteArrayOf('M'.code.toByte(), 0)))
                gpsEntries.add(IfdEntry(0x0011, TIFF_TYPE_RATIONAL, 1, rationalBytes(deg to 1L)))
            }
            // 0x0012: GPSMapDatum — ASCII "WGS-84\0"
            gpsEntries.add(IfdEntry(0x0012, TIFF_TYPE_ASCII, datumBytes.size.toLong(), datumBytes))
            // 0x001B: GPSProcessingMethod — UNDEFINED "ASCII\0\0\0GPS"
            gpsEntries.add(IfdEntry(0x001B, TIFF_TYPE_UNDEFINED, procBytes.size.toLong(), procBytes))
            // 0x001D: GPSDateStamp — ASCII "YYYY:MM:DD\0" UTC
            gpsEntries.add(IfdEntry(0x001D, TIFF_TYPE_ASCII, gpsDateBytes.size.toLong(), gpsDateBytes))
            gpsEntries.sortBy { it.tag }
        }

        // 3. Build IFD0 entries (with placeholder pointers replaced after calculating fixed sizes)
        val ifd0Entries = mutableListOf<IfdEntry>()
        if (imageWidth > 0) {
            ifd0Entries.add(IfdEntry(0x0100, TIFF_TYPE_LONG, 1, le32(imageWidth.toLong())))
        }
        if (imageHeight > 0) {
            ifd0Entries.add(IfdEntry(0x0101, TIFF_TYPE_LONG, 1, le32(imageHeight.toLong())))
        }
        if (descText.isNotBlank()) {
            val descBytes = asciiBytes(descText, MAX_ASCII_DESCRIPTION_BYTES)
            if (descBytes.size > 1) {
                ifd0Entries.add(IfdEntry(0x010E, TIFF_TYPE_ASCII, descBytes.size.toLong(), descBytes))
            }
        }
        val makeBytes = asciiBytes("YVGPSCAM", 32)
        val modelBytes = asciiBytes(safeModel, 64)
        val swBytes = asciiBytes(software, 64)
        ifd0Entries.add(IfdEntry(0x010F, TIFF_TYPE_ASCII, makeBytes.size.toLong(), makeBytes))
        ifd0Entries.add(IfdEntry(0x0110, TIFF_TYPE_ASCII, modelBytes.size.toLong(), modelBytes))
        ifd0Entries.add(IfdEntry(0x0112, TIFF_TYPE_SHORT, 1, le16(1))) // Orientation = Normal
        ifd0Entries.add(IfdEntry(0x0131, TIFF_TYPE_ASCII, swBytes.size.toLong(), swBytes))
        ifd0Entries.add(IfdEntry(0x0132, TIFF_TYPE_ASCII, dtBytes.size.toLong(), dtBytes))

        val exifIfdOffset = 8 + ifdByteSize(
            // Include ExifIFDPointer + optional GPSInfoIFDPointer in count
            ifd0Entries + listOfNotNull(
                IfdEntry(0x8769, TIFF_TYPE_LONG, 1, le32(0)),
                if (gpsEntries.isNotEmpty()) IfdEntry(0x8825, TIFF_TYPE_LONG, 1, le32(0)) else null
            )
        )
        val gpsIfdOffset = exifIfdOffset + ifdByteSize(exifEntries)
        ifd0Entries.add(IfdEntry(0x8769, TIFF_TYPE_LONG, 1, le32(exifIfdOffset.toLong())))
        if (gpsEntries.isNotEmpty()) {
            ifd0Entries.add(IfdEntry(0x8825, TIFF_TYPE_LONG, 1, le32(gpsIfdOffset.toLong())))
        }
        ifd0Entries.sortBy { it.tag }

        val dataSectionStart = gpsIfdOffset + if (gpsEntries.isNotEmpty()) ifdByteSize(gpsEntries) else 0
        val outOfLine = ByteArrayOutputStream(256)

        fun serializeIfd(entries: List<IfdEntry>): ByteArray {
            val buf = ByteArrayOutputStream(ifdByteSize(entries))
            buf.write(le16(entries.size))
            for (entry in entries) {
                buf.write(le16(entry.tag))
                buf.write(le16(entry.type))
                buf.write(le32(entry.count))
                if (entry.data.size <= 4) {
                    buf.write(entry.data)
                    repeat(4 - entry.data.size) { buf.write(0) }
                } else {
                    if ((outOfLine.size() and 1) != 0) {
                        outOfLine.write(0) // Word-align out-of-line TIFF values
                    }
                    val offset = dataSectionStart + outOfLine.size()
                    buf.write(le32(offset.toLong()))
                    outOfLine.write(entry.data)
                }
            }
            buf.write(le32(0)) // Next IFD offset = 0 (no thumbnail IFD1)
            return buf.toByteArray()
        }

        val ifd0Bytes = serializeIfd(ifd0Entries)
        val exifBytes = serializeIfd(exifEntries)
        val gpsBytes = if (gpsEntries.isNotEmpty()) serializeIfd(gpsEntries) else ByteArray(0)
        val extraBytes = outOfLine.toByteArray()

        val tiff = ByteArrayOutputStream(8 + ifd0Bytes.size + exifBytes.size + gpsBytes.size + extraBytes.size)
        // Little-endian TIFF header: "II", 0x002A, offset to IFD0 = 8
        tiff.write(byteArrayOf('I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00))
        tiff.write(le32(8))
        tiff.write(ifd0Bytes)
        tiff.write(exifBytes)
        tiff.write(gpsBytes)
        tiff.write(extraBytes)
        val tiffBytes = tiff.toByteArray()

        val segmentPayloadLen = 2 + EXIF_APP1_HEADER.size + tiffBytes.size
        require(segmentPayloadLen <= 0xFFFF) { "EXIF APP1 payload exceeds 64KB JPEG limit" }

        val app1 = ByteArrayOutputStream(2 + segmentPayloadLen)
        app1.write(0xFF)
        app1.write(0xE1)
        app1.write((segmentPayloadLen ushr 8) and 0xFF)
        app1.write(segmentPayloadLen and 0xFF)
        app1.write(EXIF_APP1_HEADER)
        app1.write(tiffBytes)
        return app1.toByteArray()
    }

    /**
     * Inserts a canonical `APP1` Exif segment immediately after JPEG `SOI` (`0xFF 0xD8`), stripping
     * any prior `APP1 Exif` segments so web uploaders never encounter duplicate/stale EXIF blocks.
     * Leaves `APP0`, `DQT`, `DHT`, `SOF`, `SOS`, and compressed scan data byte-for-byte intact.
     */
    private fun spliceCanonicalApp1IntoJpeg(jpegBytes: ByteArray, app1Segment: ByteArray): ByteArray {
        require(jpegBytes.size >= 4 && (jpegBytes[0].toInt() and 0xFF) == 0xFF && (jpegBytes[1].toInt() and 0xFF) == 0xD8) {
            "Input bytes are not a valid JPEG starting with SOI"
        }
        val out = ByteArrayOutputStream(jpegBytes.size + app1Segment.size)
        out.write(0xFF)
        out.write(0xD8)
        out.write(app1Segment)

        var pos = 2
        while (pos < jpegBytes.size) {
            if ((jpegBytes[pos].toInt() and 0xFF) != 0xFF || pos + 1 >= jpegBytes.size) {
                out.write(jpegBytes, pos, jpegBytes.size - pos)
                break
            }
            var markerStart = pos
            var markerPos = pos + 1
            while (markerPos < jpegBytes.size && (jpegBytes[markerPos].toInt() and 0xFF) == 0xFF) {
                markerPos++
            }
            if (markerPos >= jpegBytes.size) {
                out.write(jpegBytes, markerStart, jpegBytes.size - markerStart)
                break
            }
            val marker = jpegBytes[markerPos].toInt() and 0xFF
            // Start of Scan (0xDA) or End of Image (0xD9): copy rest verbatim
            if (marker == 0xDA || marker == 0xD9) {
                out.write(jpegBytes, markerStart, jpegBytes.size - markerStart)
                break
            }
            // Standalone markers without length (TEM=0x01, RST0..7=0xD0..0xD7)
            if (marker == 0x01 || marker in 0xD0..0xD7) {
                out.write(jpegBytes, markerStart, markerPos - markerStart + 1)
                pos = markerPos + 1
                continue
            }
            if (markerPos + 2 >= jpegBytes.size) {
                out.write(jpegBytes, markerStart, jpegBytes.size - markerStart)
                break
            }
            val segLen = ((jpegBytes[markerPos + 1].toInt() and 0xFF) shl 8) or
                (jpegBytes[markerPos + 2].toInt() and 0xFF)
            val segEnd = markerPos + 1 + segLen
            if (segLen < 2 || segEnd > jpegBytes.size) {
                out.write(jpegBytes, markerStart, jpegBytes.size - markerStart)
                break
            }
            val isExistingExifApp1 = marker == 0xE1 &&
                segLen >= 8 &&
                hasExifHeaderAt(jpegBytes, markerPos + 3)

            if (!isExistingExifApp1) {
                out.write(jpegBytes, markerStart, segEnd - markerStart)
            }
            pos = segEnd
        }
        return out.toByteArray()
    }

    private fun hasExifHeaderAt(bytes: ByteArray, offset: Int): Boolean {
        if (offset + EXIF_APP1_HEADER.size > bytes.size) return false
        for (i in EXIF_APP1_HEADER.indices) {
            if (bytes[offset + i] != EXIF_APP1_HEADER[i]) return false
        }
        return true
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
