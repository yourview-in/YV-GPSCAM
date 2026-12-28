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
}
