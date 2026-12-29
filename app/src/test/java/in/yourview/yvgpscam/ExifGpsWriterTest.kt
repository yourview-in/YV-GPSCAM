package `in`.yourview.yvgpscam

import android.content.Context
import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import `in`.yourview.yvgpscam.camera.ExifGpsWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExifGpsWriterTest {

    private fun createTestJpegBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF1E88E5.toInt())
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    @Test
    fun `embedExifIntoJpegBytes writes strict EXIF 2_2 GPS tags for northern and eastern coordinates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = createTestJpegBytes()
        val lat = 17.385044
        val lon = 78.486671
        val alt = 512.45
        val timestamp = 1_766_900_000_000L // UTC deterministic timestamp

        val tagged = ExifGpsWriter.embedExifIntoJpegBytes(
            cacheDir = context.cacheDir,
            jpegBytes = raw,
            timestampMillis = timestamp,
            latitude = lat,
            longitude = lon,
            altitudeMeters = alt,
            compassAzimuth = 135.4f,
            addressHeadline = "Charminar Rd, Hyderabad",
            customNote = "Survey Pillar A1",
            imageWidth = 64,
            imageHeight = 64
        )

        val exif = ExifInterface(ByteArrayInputStream(tagged))
        val parsed = exif.latLong
        assertNotNull("Expected non-null latLong after round-trip", parsed)
        assertEquals(lat, parsed!![0], 0.0001)
        assertEquals(lon, parsed[1], 0.0001)

        assertEquals("N", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
        assertEquals("E", exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF))
        assertEquals("WGS-84", exif.getAttribute(ExifInterface.TAG_GPS_MAP_DATUM))

        val gpsTime = exif.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP)
        assertNotNull("Expected TAG_GPS_TIMESTAMP to survive round-trip", gpsTime)
        assertTrue(
            "Expected valid UTC GPSTimeStamp but got '$gpsTime'",
            Regex("^\\d{2}:\\d{2}:\\d{2}$").matches(gpsTime!!) ||
                Regex("^\\d{1,2}/1,\\d{1,2}/1,\\d{1,2}/1$").matches(gpsTime)
        )

        val gpsDate = exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP)
        assertNotNull(gpsDate)
        assertTrue(
            "Expected YYYY:MM:DD GPSDateStamp but got '$gpsDate'",
            Regex("^\\d{4}:\\d{2}:\\d{2}$").matches(gpsDate!!)
        )

        assertEquals("0", exif.getAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF))
        assertEquals(alt, exif.getAltitude(Double.NaN), 0.1)
        assertEquals("135/1", exif.getAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION))
        assertEquals("M", exif.getAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF))

        val versionId = exif.getAttribute(ExifInterface.TAG_GPS_VERSION_ID)
        assertNotNull("Expected GPSVersionID tag", versionId)

        val recovered = ExifGpsWriter.readLatLongFromBytes(tagged)
        assertNotNull(recovered)
        assertEquals(lat, recovered!![0], 0.0001)
        assertEquals(lon, recovered[1], 0.0001)

        // Verify Android platform android.media.ExifInterface (used by Gallery/system apps) also parses lat/lon
        val tempFile = java.io.File.createTempFile("platform_exif_check_", ".jpg", context.cacheDir)
        try {
            tempFile.writeBytes(tagged)
            val platformExif = android.media.ExifInterface(tempFile.absolutePath)
            val platformCoords = FloatArray(2)
            assertTrue(
                "Expected platform android.media.ExifInterface.getLatLong() to return true",
                platformExif.getLatLong(platformCoords)
            )
            assertEquals(lat.toFloat(), platformCoords[0], 0.001f)
            assertEquals(lon.toFloat(), platformCoords[1], 0.001f)
            assertEquals("N", platformExif.getAttribute(android.media.ExifInterface.TAG_GPS_LATITUDE_REF))
            assertEquals("E", platformExif.getAttribute(android.media.ExifInterface.TAG_GPS_LONGITUDE_REF))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `embedExifIntoJpegBytes handles southern western negative altitude and overflowing azimuth`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = createTestJpegBytes()
        val lat = -33.868820
        val lon = -70.669265
        val alt = -42.75

        val tagged = ExifGpsWriter.embedExifIntoJpegBytes(
            cacheDir = context.cacheDir,
            jpegBytes = raw,
            timestampMillis = 1_766_900_123_000L,
            latitude = lat,
            longitude = lon,
            altitudeMeters = alt,
            compassAzimuth = -45f,
            imageWidth = 64,
            imageHeight = 64
        )

        val exif = ExifInterface(ByteArrayInputStream(tagged))
        val parsed = exif.latLong
        assertNotNull(parsed)
        assertEquals(lat, parsed!![0], 0.0001)
        assertEquals(lon, parsed[1], 0.0001)
        assertEquals("S", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
        assertEquals("W", exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF))
        assertEquals("1", exif.getAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF))
        assertEquals(alt, exif.getAltitude(Double.NaN), 0.1)
        assertEquals("315/1", exif.getAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION))
    }

    @Test
    fun `toExifDmsRational avoids 60-minute or 60-second carry overflow and validates bounds`() {
        val dms = ExifGpsWriter.toExifDmsRational(17.99999999)
        assertEquals("18/1,0/1,0/10000", dms)

        val dmsMid = ExifGpsWriter.toExifDmsRational(12.345678)
        val parts = dmsMid.split(",")
        assertEquals(3, parts.size)
        val minutes = parts[1].substringBefore("/").toInt()
        val secNum = parts[2].substringBefore("/").toInt()
        assertTrue(minutes in 0..59)
        assertTrue(secNum in 0..599999)

        assertFalse(ExifGpsWriter.hasValidCoordinates(95.0, 10.0))
        assertFalse(ExifGpsWriter.hasValidCoordinates(10.0, -181.0))
        assertFalse(ExifGpsWriter.hasValidCoordinates(Double.NaN, 10.0))
        assertTrue(ExifGpsWriter.hasValidCoordinates(0.0, 0.0))
        assertEquals(0, ExifGpsWriter.normalizeAzimuthDegrees(359.9f))
        assertEquals(5, ExifGpsWriter.normalizeAzimuthDegrees(725f))
        assertTrue(abs(ExifGpsWriter.normalizeAzimuthDegrees(-10f) - 350) == 0)
    }

    @Test
    fun `LocationTelemetryManager getBestLastKnownLocationSync recovers persisted real fix across sessions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("yvgpscam_last_address", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("last_fix_lat", "17.440081")
            .putString("last_fix_lon", "78.348915")
            .putString("last_fix_alt", "536.2")
            .putLong("last_fix_time", System.currentTimeMillis() - (2L * 60L * 60L * 1000L)) // 2h ago (> 1h live window)
            .apply()

        val manager = `in`.yourview.yvgpscam.sensors.LocationTelemetryManager(context)
        val recovered = manager.getBestLastKnownLocationSync()
        assertNotNull("Expected 2h-old persisted real fix to be recovered for EXIF capture", recovered)
        assertEquals(17.440081, recovered!!.latitude, 0.00001)
        assertEquals(78.348915, recovered.longitude, 0.00001)
        assertEquals(536.2, recovered.altitude, 0.1)
    }

    @Test
    fun `MediaStoreSaver embeds EXIF GPS lat and lon into saved stamped photo bytes`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val saver = `in`.yourview.yvgpscam.camera.MediaStoreSaver(
            context = context,
            stampRenderer = `in`.yourview.yvgpscam.camera.PhotoStampRenderer(context)
        )
        val raw = createTestJpegBytes()
        val lat = 19.076090
        val lon = 72.877426
        val tel = `in`.yourview.yvgpscam.data.model.GpsTelemetry(
            latitude = lat,
            longitude = lon,
            altitudeMeters = 14.2,
            compassAzimuth = 92f,
            addressLine = "Mumbai, India"
        )
        val entity = saver.saveStampedJpegBytes(
            jpegBytes = raw,
            telemetry = tel,
            config = `in`.yourview.yvgpscam.data.model.StampConfig(),
            miniMapBitmap = null
        ).getOrThrow()

        assertEquals(lat, entity.latitude!!, 0.00001)
        assertEquals(lon, entity.longitude!!, 0.00001)

        val uri = android.net.Uri.parse(entity.mediaUri)
        val readBack = `in`.yourview.yvgpscam.camera.ExifMetadataReader.readFromUri(context, uri.toString())
        assertNotNull("Saved photo must contain EXIF GPS latitude", readBack.gpsLatitude)
        assertNotNull("Saved photo must contain EXIF GPS longitude", readBack.gpsLongitude)
        assertEquals(lat, readBack.gpsLatitude!!, 0.0001)
        assertEquals(lon, readBack.gpsLongitude!!, 0.0001)
        assertEquals("WGS-84", readBack.gpsMapDatum)
        assertNotNull(readBack.gpsDateStamp)
        assertNotNull(readBack.gpsTimeStamp)
    }

    @Test
    fun `raw JPEG APP1 TIFF GPS IFD binary matches strict exif-js and web parser requirements`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val raw = createTestJpegBytes()
        val lat = 17.485102
        val lon = 78.390575
        val tagged = ExifGpsWriter.embedExifIntoJpegBytes(
            cacheDir = context.cacheDir,
            jpegBytes = raw,
            timestampMillis = 1_798_535_983_000L, // 2026-12-29
            latitude = lat,
            longitude = lon,
            altitudeMeters = 515.0,
            compassAzimuth = 120f,
            addressHeadline = "Kukatpally, Hyderabad",
            customNote = "Site Check",
            imageWidth = 64,
            imageHeight = 64
        )

        // Walk JPEG markers from SOI
        assertEquals(0xFF, tagged[0].toInt() and 0xFF)
        assertEquals(0xD8, tagged[1].toInt() and 0xFF)
        var pos = 2
        val markers = mutableListOf<String>()
        var exifSegmentStart = -1
        var exifSegmentLength = 0
        while (pos + 4 <= tagged.size) {
            val ff = tagged[pos].toInt() and 0xFF
            if (ff != 0xFF) break
            val marker = tagged[pos + 1].toInt() and 0xFF
            if (marker == 0xDA) {
                markers.add("SOS@$pos")
                break
            }
            val segLen = ((tagged[pos + 2].toInt() and 0xFF) shl 8) or (tagged[pos + 3].toInt() and 0xFF)
            markers.add(String.format("0xFF%02X@%d(len=%d)", marker, pos, segLen))
            if (marker == 0xE1 && pos + 10 <= tagged.size) {
                val hdr = String(tagged, pos + 4, 6, Charsets.ISO_8859_1)
                if (hdr == "Exif\u0000\u0000") {
                    exifSegmentStart = pos + 10
                    exifSegmentLength = segLen - 8
                }
            }
            pos += 2 + segLen
        }
        println("JPEG markers: $markers")
        assertEquals("Expected single canonical APP1 Exif segment immediately after SOI", 12, exifSegmentStart)
        assertTrue("Expected APP1 Exif segment", exifSegmentLength >= 8)

        fun u16(offset: Int, bigEndian: Boolean): Int {
            val b0 = tagged[offset].toInt() and 0xFF
            val b1 = tagged[offset + 1].toInt() and 0xFF
            return if (bigEndian) (b0 shl 8) or b1 else (b1 shl 8) or b0
        }
        fun u32(offset: Int, bigEndian: Boolean): Long {
            val b0 = (tagged[offset].toLong() and 0xFFL)
            val b1 = (tagged[offset + 1].toLong() and 0xFFL)
            val b2 = (tagged[offset + 2].toLong() and 0xFFL)
            val b3 = (tagged[offset + 3].toLong() and 0xFFL)
            return if (bigEndian) (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
            else (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }

        val endianTag = String(tagged, exifSegmentStart, 2, Charsets.ISO_8859_1)
        val bigEndian = endianTag == "MM"
        println("TIFF endian: $endianTag, magic=${u16(exifSegmentStart + 2, bigEndian)}")
        assertEquals("II", endianTag)
        assertEquals(0x002A, u16(exifSegmentStart + 2, bigEndian))

        val ifd0Off = u32(exifSegmentStart + 4, bigEndian).toInt()
        val ifd0Abs = exifSegmentStart + ifd0Off
        val ifd0Count = u16(ifd0Abs, bigEndian)
        var gpsPointer = -1
        var exifPointer = -1
        val ifd0Tags = mutableListOf<String>()
        var prevIfd0Tag = -1
        for (i in 0 until ifd0Count) {
            val entry = ifd0Abs + 2 + i * 12
            val tag = u16(entry, bigEndian)
            assertTrue("IFD0 tags must be strictly sorted ascending", tag > prevIfd0Tag)
            prevIfd0Tag = tag
            val type = u16(entry + 2, bigEndian)
            val count = u32(entry + 4, bigEndian)
            val valueRaw = u32(entry + 8, bigEndian)
            ifd0Tags.add(String.format("0x%04X(type=%d,cnt=%d,val=%d)", tag, type, count, valueRaw))
            if (tag == 0x8825) gpsPointer = valueRaw.toInt()
            if (tag == 0x8769) exifPointer = valueRaw.toInt()
        }
        println("IFD0 ($ifd0Count entries): $ifd0Tags")
        assertTrue("Expected GPSInfoIFDPointer (0x8825) in IFD0", gpsPointer > 0)
        assertTrue("Expected ExifIFDPointer (0x8769) in IFD0", exifPointer > 0)

        // Verify Exif Sub-IFD ascending order
        val exifAbs = exifSegmentStart + exifPointer
        val exifCount = u16(exifAbs, bigEndian)
        var prevExifTag = -1
        for (i in 0 until exifCount) {
            val tag = u16(exifAbs + 2 + i * 12, bigEndian)
            assertTrue("ExifIFD tags must be strictly sorted ascending", tag > prevExifTag)
            prevExifTag = tag
        }

        // Verify GPS IFD ascending order and exact CIPA DC-008 types
        val gpsAbs = exifSegmentStart + gpsPointer
        val gpsCount = u16(gpsAbs, bigEndian)
        val gpsTags = mutableListOf<String>()
        var foundVersion = false
        var foundLat = false
        var foundLon = false
        var foundProc = false
        var foundLatRef = ""
        var foundLonRef = ""
        var prevGpsTag = -1
        var exifJsLat = Double.NaN
        var exifJsLon = Double.NaN
        for (i in 0 until gpsCount) {
            val entry = gpsAbs + 2 + i * 12
            val tag = u16(entry, bigEndian)
            assertTrue("GPS IFD tags must be strictly sorted ascending", tag > prevGpsTag)
            prevGpsTag = tag
            val type = u16(entry + 2, bigEndian)
            val count = u32(entry + 4, bigEndian)
            val valOff = u32(entry + 8, bigEndian)
            val detail = when (type) {
                5 -> { // URATIONAL
                    val arrAbs = exifSegmentStart + valOff.toInt()
                    val nums = LongArray(count.toInt())
                    val dens = LongArray(count.toInt())
                    val rats = (0 until count.toInt()).joinToString(",") { r ->
                        val n = u32(arrAbs + r * 8, bigEndian)
                        val d = u32(arrAbs + r * 8 + 4, bigEndian)
                        assertTrue("RATIONAL denominator must be non-zero", d > 0L)
                        nums[r] = n
                        dens[r] = d
                        "$n/$d"
                    }
                    if (tag == 0x0002) {
                        foundLat = true
                        assertEquals("GPSLatitude must be RATIONAL[3]", 3L, count)
                        exifJsLat = (nums[0].toDouble() / dens[0]) + (nums[1].toDouble() / dens[1]) / 60.0 + (nums[2].toDouble() / dens[2]) / 3600.0
                    }
                    if (tag == 0x0004) {
                        foundLon = true
                        assertEquals("GPSLongitude must be RATIONAL[3]", 3L, count)
                        exifJsLon = (nums[0].toDouble() / dens[0]) + (nums[1].toDouble() / dens[1]) / 60.0 + (nums[2].toDouble() / dens[2]) / 3600.0
                    }
                    rats
                }
                2 -> { // ASCII
                    val s = if (count <= 4) {
                        String(tagged, entry + 8, count.toInt(), Charsets.ISO_8859_1).trimEnd('\u0000')
                    } else {
                        String(tagged, exifSegmentStart + valOff.toInt(), count.toInt(), Charsets.ISO_8859_1).trimEnd('\u0000')
                    }
                    if (tag == 0x0001) foundLatRef = s
                    if (tag == 0x0003) foundLonRef = s
                    "'$s'"
                }
                1 -> { // BYTE
                    val bytes = (0 until count.toInt().coerceAtMost(4)).map { b ->
                        tagged[entry + 8 + b].toInt() and 0xFF
                    }
                    if (tag == 0x0000) {
                        foundVersion = true
                        assertEquals("GPSVersionID must be BYTE[4]", 4L, count)
                        assertEquals("GPSVersionID must be [2, 2, 0, 0]", listOf(2, 2, 0, 0), bytes)
                    }
                    bytes.joinToString(",")
                }
                7 -> { // UNDEFINED
                    val rawBytes = if (count <= 4) {
                        tagged.copyOfRange(entry + 8, entry + 8 + count.toInt())
                    } else {
                        tagged.copyOfRange(exifSegmentStart + valOff.toInt(), exifSegmentStart + valOff.toInt() + count.toInt())
                    }
                    val txt = String(rawBytes, Charsets.ISO_8859_1)
                    if (tag == 0x001B) {
                        foundProc = true
                        assertEquals("ASCII\u0000\u0000\u0000GPS", txt)
                    }
                    "UNDEFINED($txt)"
                }
                else -> "raw=0x${valOff.toString(16)}"
            }
            gpsTags.add(String.format("0x%04X(type=%d,cnt=%d)=%s", tag, type, count, detail))
        }
        println("ExifIFD ptr=$exifPointer | GPS IFD ($gpsCount entries): $gpsTags")
        assertTrue("Expected GPSVersionID (0x0000) BYTE[4]=[2,2,0,0]", foundVersion)
        assertTrue("Expected GPSLatitude (0x0002) in GPS IFD", foundLat)
        assertTrue("Expected GPSLongitude (0x0004) in GPS IFD", foundLon)
        assertTrue("Expected GPSProcessingMethod (0x001B) UNDEFINED", foundProc)
        assertEquals("N", foundLatRef)
        assertEquals("E", foundLonRef)
        assertEquals(lat, exifJsLat, 0.00001)
        assertEquals(lon, exifJsLon, 0.00001)

        // Verify AndroidX ExifInterface reads our binary APP1 cleanly
        val exif = ExifInterface(ByteArrayInputStream(tagged))
        println("AndroidX getAttribute(LAT)=${exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)}")
        println("AndroidX getAttribute(LON)=${exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE)}")
        println("AndroidX getAttribute(VER)=${exif.getAttribute(ExifInterface.TAG_GPS_VERSION_ID)}")
        println("AndroidX getAttribute(PROC)=${exif.getAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD)}")
        println("AndroidX getAttribute(TIME)=${exif.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP)}")
    }
}
