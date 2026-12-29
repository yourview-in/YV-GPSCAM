package `in`.yourview.yvgpscam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import `in`.yourview.yvgpscam.camera.ExifGpsWriter
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.util.PhotoShareHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhotoShareHelperTest {

    private fun createPlainJpegFile(dir: File, name: String): File {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF00897B.toInt())
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
        bmp.recycle()
        val file = File(dir, name)
        file.writeBytes(baos.toByteArray())
        return file
    }

    private fun samplePhoto(
        id: Long = 42L,
        mediaUri: String,
        displayName: String = "YVGPSCAM_261229_144943_34.jpg",
        lat: Double? = 17.485102,
        lon: Double? = 78.390575,
        mediaType: String = "PHOTO"
    ) = CapturedPhotoEntity(
        id = id,
        mediaUri = mediaUri,
        displayName = displayName,
        capturedAtMillis = 1_798_535_983_000L,
        latitude = lat,
        longitude = lon,
        altitudeMeters = 515.0,
        accuracyMeters = 4.2f,
        compassAzimuth = 120f,
        compassCardinal = "SE",
        addressLine = "Kukatpally Housing Board",
        cityState = "Hyderabad, Telangana",
        country = "India",
        customNote = "Field verification",
        templateName = "Classic",
        width = 64,
        height = 64,
        mediaType = mediaType
    )

    @Test
    fun `prepareShareableUri serves unredacted FileProvider JPEG with canonical EXIF GPS even when source lacks EXIF`() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val sourceDir = File(context.cacheDir, "test_sources").apply { mkdirs() }
            val rawFile = createPlainJpegFile(sourceDir, "legacy_no_exif.jpg")
            try {
                val photo = samplePhoto(mediaUri = Uri.fromFile(rawFile).toString())

                // Confirm source genuinely has no GPS EXIF
                val sourceExif = ExifInterface(rawFile.absolutePath)
                assertEquals(null, sourceExif.latLong)

                val shareUri = PhotoShareHelper.prepareShareableUri(context, photo)
                assertEquals("content", shareUri.scheme)
                assertEquals("${context.packageName}.fileprovider", shareUri.authority)
                assertTrue(
                    "Expected shared filename to be preserved in FileProvider URI: $shareUri",
                    shareUri.toString().contains("YVGPSCAM_261229_144943_34.jpg")
                )

                val sharedBytes = context.contentResolver.openInputStream(shareUri)?.use { it.readBytes() }
                assertNotNull("Expected readable bytes from FileProvider URI", sharedBytes)

                // Verify AndroidX ExifInterface parses GPS lat/lon accurately
                val exif = ExifInterface(ByteArrayInputStream(sharedBytes!!))
                val coords = exif.latLong
                assertNotNull("Shared JPEG must contain GPS lat/long", coords)
                assertEquals(17.485102, coords!![0], 0.0001)
                assertEquals(78.390575, coords[1], 0.0001)
                assertEquals("N", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
                assertEquals("E", exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF))
                assertEquals("WGS-84", exif.getAttribute(ExifInterface.TAG_GPS_MAP_DATUM))

                // Verify raw binary APP1 GPSVersionID (0x0000) is BYTE[4] = [2, 2, 0, 0]
                val app1MarkerPos = 2
                assertEquals(0xFF, sharedBytes[app1MarkerPos].toInt() and 0xFF)
                assertEquals(0xE1, sharedBytes[app1MarkerPos + 1].toInt() and 0xFF)
                val recovered = ExifGpsWriter.readLatLongFromBytes(sharedBytes)
                assertNotNull(recovered)
                assertEquals(17.485102, recovered!![0], 0.0001)
                assertEquals(78.390575, recovered[1], 0.0001)

                // Verify platform android.media.ExifInterface reads it cleanly too
                val checkFile = File.createTempFile("share_platform_exif_", ".jpg", context.cacheDir)
                try {
                    checkFile.writeBytes(sharedBytes)
                    val platformExif = android.media.ExifInterface(checkFile.absolutePath)
                    val platformCoords = FloatArray(2)
                    assertTrue(platformExif.getLatLong(platformCoords))
                    assertEquals(17.485102f, platformCoords[0], 0.001f)
                    assertEquals(78.390575f, platformCoords[1], 0.001f)
                } finally {
                    checkFile.delete()
                }
            } finally {
                sourceDir.deleteRecursively()
            }
        }

    @Test
    fun `prepareShareableUri passes video URI through untouched`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = "content://media/external/video/media/99"
        val videoPhoto = samplePhoto(mediaUri = original, displayName = "clip.mp4", mediaType = "VIDEO")

        val result = PhotoShareHelper.prepareShareableUri(context, videoPhoto)
        assertEquals(original, result.toString())
    }

    @Test
    fun `buildSingleShareIntent sets EXTRA_STREAM clipData read permission and decimal coordinates`() {
        val shareUri = Uri.parse("content://in.yourview.yvgpscam.fileprovider/yvgpscam_cache/shared/test.jpg")
        val photo = samplePhoto(mediaUri = "content://media/external/images/media/1")

        val intent = PhotoShareHelper.buildSingleShareIntent(
            photo = photo,
            shareUri = shareUri,
            preferEmail = true,
            emailRecipient = "ops@example.com"
        )

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        @Suppress("DEPRECATION")
        assertEquals(shareUri, intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertNotNull("Expected ClipData for URI permission forwarding", intent.clipData)
        assertEquals(shareUri, intent.clipData!!.getItemAt(0).uri)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val caption = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(
            "Expected signed decimal coordinates in share caption, got: $caption",
            caption.contains("17.485102, 78.390575")
        )
    }

    @Test
    fun `buildMultipleShareIntent attaches all URIs in EXTRA_STREAM and clipData`() {
        val uri1 = Uri.parse("content://in.yourview.yvgpscam.fileprovider/yvgpscam_cache/shared/a.jpg")
        val uri2 = Uri.parse("content://in.yourview.yvgpscam.fileprovider/yvgpscam_cache/shared/b.jpg")
        val photos = listOf(
            samplePhoto(id = 1L, mediaUri = "content://media/1", displayName = "a.jpg"),
            samplePhoto(id = 2L, mediaUri = "content://media/2", displayName = "b.jpg", lat = 17.500001, lon = 78.400002)
        )

        val intent = PhotoShareHelper.buildMultipleShareIntent(photos, arrayListOf(uri1, uri2))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("image/jpeg", intent.type)
        assertNotNull(intent.clipData)
        assertEquals(2, intent.clipData!!.itemCount)
        assertEquals(uri1, intent.clipData!!.getItemAt(0).uri)
        assertEquals(uri2, intent.clipData!!.getItemAt(1).uri)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val summary = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(summary.contains("17.485102, 78.390575"))
        assertTrue(summary.contains("17.500001, 78.400002"))
    }
}
