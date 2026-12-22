package `in`.yourview.yvgpscam.util

import android.content.Context
import `in`.yourview.yvgpscam.data.model.CapturedPhotoEntity
import `in`.yourview.yvgpscam.data.model.GpsTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedGeoExport(
    val file: File,
    val mimeType: String,
    val formatLabel: String,
    val photoCount: Int
)

/**
 * Exports captured geotagged photos/videos to GIS-standard KML (Google Earth)
 * and spreadsheet-ready CSV field log files under cacheDir/reports/.
 */
object GeoReportExporter {

    suspend fun exportKml(
        context: Context,
        title: String,
        photos: List<CapturedPhotoEntity>
    ): Result<GeneratedGeoExport> = runCatching {
        val content = withContext(Dispatchers.Default) { buildKmlString(title, photos) }
        val photoCount = photos.count { it.latitude != null && it.longitude != null }
        withContext(Dispatchers.IO) {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(reportsDir, "YVGPSCAM_Waypoints_$stamp.kml")
            outFile.writeText(content, Charsets.UTF_8)
            GeneratedGeoExport(
                file = outFile,
                mimeType = "application/vnd.google-earth.kml+xml",
                formatLabel = "KML",
                photoCount = photoCount
            )
        }
    }

    suspend fun exportCsv(
        context: Context,
        photos: List<CapturedPhotoEntity>
    ): Result<GeneratedGeoExport> = runCatching {
        val content = withContext(Dispatchers.Default) { buildCsvString(photos) }
        withContext(Dispatchers.IO) {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(reportsDir, "YVGPSCAM_FieldLog_$stamp.csv")
            outFile.writeText(content, Charsets.UTF_8)
            GeneratedGeoExport(
                file = outFile,
                mimeType = "text/csv",
                formatLabel = "CSV",
                photoCount = photos.size
            )
        }
    }

    internal fun buildKmlString(title: String, photos: List<CapturedPhotoEntity>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val sb = StringBuilder(256 + photos.size * 420)
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        sb.appendLine("<Document>")
        sb.appendLine("  <name>${escapeXml(title.ifBlank { "YVGPSCAM Field Log" })}</name>")
        sb.appendLine("  <description>Exported from YVGPSCAM GPS Map Camera</description>")
        photos.forEach { photo ->
            val lat = photo.latitude?.takeIf { it.isFinite() } ?: return@forEach
            val lon = photo.longitude?.takeIf { it.isFinite() } ?: return@forEach
            val alt = photo.altitudeMeters?.takeIf { it.isFinite() } ?: 0.0
            val descParts = buildList {
                if (photo.addressLine.isNotBlank()) add("Address: ${photo.addressLine}")
                if (photo.cityState.isNotBlank()) add("Location: ${photo.cityState}, ${photo.country}")
                add("Plus Code: ${GpsTelemetry.encodePlusCode(lat, lon)}")
                add(GpsTelemetry.toUtm(lat, lon))
                add("MGRS: ${GpsTelemetry.toMgrs(lat, lon)}")
                photo.accuracyMeters?.takeIf { it.isFinite() }?.let { add(String.format(Locale.US, "Accuracy: ±%.1fm", it)) }
                add(String.format(Locale.US, "Compass: %.0f° %s", photo.compassAzimuth, photo.compassCardinal))
                if (photo.customNote.isNotBlank()) add("Note: ${photo.customNote}")
                add("Captured: ${dateFmt.format(Date(photo.capturedAtMillis))}")
                add("File: ${photo.displayName}")
            }
            sb.appendLine("  <Placemark>")
            sb.appendLine("    <name>${escapeXml(photo.displayName)}</name>")
            sb.appendLine("    <description>${escapeXml(descParts.joinToString("\n"))}</description>")
            sb.appendLine("    <Point>")
            sb.appendLine(String.format(Locale.US, "      <coordinates>%.7f,%.7f,%.2f</coordinates>", lon, lat, alt))
            sb.appendLine("    </Point>")
            sb.appendLine("  </Placemark>")
        }
        sb.appendLine("</Document>")
        sb.appendLine("</kml>")
        return sb.toString()
    }

    internal fun buildCsvString(photos: List<CapturedPhotoEntity>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder(192 + photos.size * 220)
        sb.appendLine("FileName,MediaType,CapturedAt,Latitude,Longitude,AltitudeMeters,AccuracyMeters,PlusCode,UTM,MGRS,CompassAzimuth,Cardinal,Address,CityState,Country,Template,Note")
        photos.forEach { photo ->
            val lat = photo.latitude?.takeIf { it.isFinite() }
            val lon = photo.longitude?.takeIf { it.isFinite() }
            val plusCode = if (lat != null && lon != null) GpsTelemetry.encodePlusCode(lat, lon) else ""
            val utm = if (lat != null && lon != null) GpsTelemetry.toUtm(lat, lon) else ""
            val mgrs = if (lat != null && lon != null) GpsTelemetry.toMgrs(lat, lon) else ""
            val row = listOf(
                photo.displayName,
                photo.mediaType,
                dateFmt.format(Date(photo.capturedAtMillis)),
                lat?.let { String.format(Locale.US, "%.7f", it) }.orEmpty(),
                lon?.let { String.format(Locale.US, "%.7f", it) }.orEmpty(),
                photo.altitudeMeters?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                photo.accuracyMeters?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                plusCode,
                utm,
                mgrs,
                String.format(Locale.US, "%.0f", photo.compassAzimuth),
                photo.compassCardinal,
                photo.addressLine,
                photo.cityState,
                photo.country,
                photo.templateName,
                photo.customNote
            )
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String =
        input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun escapeCsv(input: String): String {
        val clean = input.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
