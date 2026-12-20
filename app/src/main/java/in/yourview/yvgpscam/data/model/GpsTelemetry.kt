package `in`.yourview.yvgpscam.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class GpsSignalState {
    ACQUIRING,
    COARSE,
    LOCKED,
    PERMISSION_DENIED
}

data class GpsTelemetry(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val speedKmh: Float? = null,
    val bearingDegrees: Float? = null,
    val compassAzimuth: Float = 0f,
    val compassCardinal: String = "N",
    val magneticFieldMicroTesla: Float? = null,
    val pressureHpa: Float? = null,
    val weatherTempCelsius: Float? = null,
    val weatherHumidityPercent: Int? = null,
    val weatherWindKmh: Float? = null,
    val addressLine: String = "",
    val cityState: String = "",
    val country: String = "",
    val countryCode: String = "",
    val postalCode: String = "",
    val signalState: GpsSignalState = GpsSignalState.ACQUIRING,
    val lastUpdatedMillis: Long = System.currentTimeMillis(),
    val provider: String = "",
    val satellitesUsed: Int = 0,
    val satellitesVisible: Int = 0
) {
    val hasFix: Boolean
        get() = latitude?.isFinite() == true && longitude?.isFinite() == true

    val fullLocality: String
        get() = listOf(cityState, country).filter { it.isNotBlank() }.joinToString(", ")

    val plusCode: String?
        get() {
            val lat = latitude?.takeIf { it.isFinite() } ?: return null
            val lon = longitude?.takeIf { it.isFinite() } ?: return null
            return encodePlusCode(lat, lon)
        }

    val countryFlagEmoji: String
        get() = countryCodeToFlagEmoji(countryCode)

    fun formatTimeZoneOffset(timeMillis: Long = System.currentTimeMillis()): String {
        val tz = java.util.TimeZone.getDefault()
        val offsetMillis = tz.getOffset(timeMillis)
        val sign = if (offsetMillis >= 0) "+" else "-"
        val totalMinutes = abs(offsetMillis) / 60000
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return String.format(Locale.US, "GMT %s%02d:%02d", sign, hours, mins)
    }

    val displayHeadlineAddress: String
        get() = when {
            cityState.isNotBlank() && country.isNotBlank() -> "$cityState, $country"
            addressLine.isNotBlank() -> addressLine
            hasFix -> "Coordinates Locked"
            signalState == GpsSignalState.PERMISSION_DENIED -> "Location Permission Required"
            else -> "Acquiring Satellite Fix..."
        }

    val displayStreetAddress: String
        get() {
            val lat = latitude?.takeIf { it.isFinite() }
            val lon = longitude?.takeIf { it.isFinite() }
            return when {
                addressLine.isNotBlank() -> addressLine
                lat != null && lon != null -> "Lat ${formatSingleCoord(lat, true)}  Lon ${formatSingleCoord(lon, false)}"
                else -> "Waiting for GPS telemetry signal"
            }
        }

    fun formatCoordinates(format: CoordinateFormat): String {
        val lat = latitude?.takeIf { it.isFinite() } ?: return "Lat --.------°  Lon --.------°"
        val lon = longitude?.takeIf { it.isFinite() } ?: return "Lat --.------°  Lon --.------°"
        return when (format) {
            CoordinateFormat.DECIMAL_DEGREES -> {
                val latDir = if (lat >= 0) "N" else "S"
                val lonDir = if (lon >= 0) "E" else "W"
                String.format(
                    Locale.US,
                    "%.6f° %s,  %.6f° %s",
                    abs(lat), latDir, abs(lon), lonDir
                )
            }
            CoordinateFormat.DMS -> {
                "${toDms(lat, true)}   ${toDms(lon, false)}"
            }
            CoordinateFormat.UTM -> toUtm(lat, lon)
            CoordinateFormat.MGRS -> toMgrs(lat, lon)
        }
    }

    fun formatAltitude(unitSystem: UnitSystem): String {
        val altM = altitudeMeters?.takeIf { it.isFinite() } ?: return if (unitSystem == UnitSystem.IMPERIAL) "-- ft" else "-- m"
        return if (unitSystem == UnitSystem.IMPERIAL) {
            String.format(Locale.US, "%.0f ft", altM * 3.28084)
        } else {
            String.format(Locale.US, "%.0f m", altM)
        }
    }

    fun formatAccuracy(unitSystem: UnitSystem): String {
        val accM = accuracyMeters?.takeIf { it.isFinite() } ?: return if (unitSystem == UnitSystem.IMPERIAL) "-- ft" else "-- m"
        return if (unitSystem == UnitSystem.IMPERIAL) {
            String.format(Locale.US, "±%.0fft", accM * 3.28084f)
        } else {
            String.format(Locale.US, "±%.0fm", accM)
        }
    }

    fun formatPressure(unitSystem: UnitSystem): String {
        val p = pressureHpa?.takeIf { it.isFinite() } ?: return if (unitSystem == UnitSystem.IMPERIAL) "-- inHg" else "-- hPa"
        return if (unitSystem == UnitSystem.IMPERIAL) {
            String.format(Locale.US, "%.2f inHg", p * 0.029529983f)
        } else {
            String.format(Locale.US, "%.0f hPa", p)
        }
    }

    fun formatSpeedValue(valueKmh: Float?, unitSystem: UnitSystem): String? {
        val v = valueKmh?.takeIf { it.isFinite() } ?: return null
        return if (unitSystem == UnitSystem.IMPERIAL) {
            String.format(Locale.US, "%.0f mph", v * 0.621371f)
        } else {
            String.format(Locale.US, "%.0f km/h", v)
        }
    }

    fun formatTemperature(unitSystem: UnitSystem): String {
        val c = weatherTempCelsius?.takeIf { it.isFinite() } ?: return if (unitSystem == UnitSystem.IMPERIAL) "--°F" else "--°C"
        return if (unitSystem == UnitSystem.IMPERIAL) {
            String.format(Locale.US, "%.0f°F", c * 9f / 5f + 32f)
        } else {
            String.format(Locale.US, "%.0f°C", c)
        }
    }

    fun formatTimestamp(format: DateTimeFormat, timeMillis: Long = System.currentTimeMillis()): String {
        val pattern = when (format) {
            DateTimeFormat.READABLE_12H -> "EEEE, dd MMMM yyyy hh:mm:ss a"
            DateTimeFormat.ISO_LOCAL -> "yyyy-MM-dd  HH:mm:ss z"
            DateTimeFormat.COMPACT_24H -> "dd/MM/yy  HH:mm:ss"
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
    }

    companion object {
        private const val OLC_ALPHABET = "23456789CFGHJMPQRVWX"

        fun encodePlusCode(latitude: Double, longitude: Double): String {
            if (!latitude.isFinite() || !longitude.isFinite()) return ""
            var lat = latitude.coerceIn(-90.0, 90.0)
            if (lat == 90.0) lat = 89.999999
            var lon = ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            lat += 90.0
            lon += 180.0

            val sb = StringBuilder()
            var resolution = 20.0
            for (pair in 0 until 5) {
                val latDigit = floor(lat / resolution).toInt().coerceIn(0, 19)
                val lonDigit = floor(lon / resolution).toInt().coerceIn(0, 19)
                lat -= latDigit * resolution
                lon -= lonDigit * resolution
                sb.append(OLC_ALPHABET[latDigit])
                sb.append(OLC_ALPHABET[lonDigit])
                if (pair == 3) sb.append('+')
                resolution /= 20.0
            }
            return sb.toString()
        }

        fun countryCodeToFlagEmoji(code: String): String {
            val clean = code.trim().uppercase(Locale.US)
            if (clean.length != 2 || !clean[0].isLetter() || !clean[1].isLetter()) return ""
            val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
            val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
            return String(Character.toChars(first)) + String(Character.toChars(second))
        }

        fun formatSingleCoord(value: Double, isLat: Boolean): String {
            if (!value.isFinite()) return "--.------°"
            val dir = if (isLat) {
                if (value >= 0) "N" else "S"
            } else {
                if (value >= 0) "E" else "W"
            }
            return String.format(Locale.US, "%.6f° %s", abs(value), dir)
        }

        fun toDms(decimal: Double, isLat: Boolean): String {
            if (!decimal.isFinite()) return "--°--'--\""
            val dir = if (isLat) {
                if (decimal >= 0) "N" else "S"
            } else {
                if (decimal >= 0) "E" else "W"
            }
            val absVal = abs(decimal)
            val degrees = absVal.toInt()
            val minutesFull = (absVal - degrees) * 60.0
            val minutes = minutesFull.toInt()
            val seconds = (minutesFull - minutes) * 60.0
            return String.format(Locale.US, "%d°%02d'%05.2f\"%s", degrees, minutes, seconds, dir)
        }

        fun azimuthToCardinal(azimuth: Float): String {
            if (!azimuth.isFinite()) return "N"
            val normalized = ((azimuth % 360f) + 360f) % 360f
            val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val index = (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
            return directions[index]
        }

        private data class UtmParts(
            val zone: Int,
            val band: Char,
            val easting: Double,
            val northing: Double
        )

        private fun computeUtmParts(latitude: Double, longitude: Double): UtmParts? {
            if (!latitude.isFinite() || !longitude.isFinite()) return null
            val lat = latitude.coerceIn(-80.0, 84.0)
            val lon = ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

            val a = 6378137.0
            val eSq = 0.00669437999014
            val ePrimeSq = eSq / (1.0 - eSq)
            val k0 = 0.9996

            val zone = (floor((lon + 180.0) / 6.0).toInt() + 1).coerceIn(1, 60)
            val lonOrigin = ((zone - 1) * 6 - 180 + 3).toDouble()

            val latRad = Math.toRadians(lat)
            val lonRad = Math.toRadians(lon)
            val lonOriginRad = Math.toRadians(lonOrigin)

            val sinLat = sin(latRad)
            val cosLat = cos(latRad)
            val tanLat = tan(latRad)

            val n = a / sqrt(1.0 - eSq * sinLat * sinLat)
            val t = tanLat * tanLat
            val c = ePrimeSq * cosLat * cosLat
            val bigA = cosLat * (lonRad - lonOriginRad)

            val e4 = eSq * eSq
            val e6 = e4 * eSq
            val m = a * (
                (1.0 - eSq / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0) * latRad -
                    (3.0 * eSq / 8.0 + 3.0 * e4 / 32.0 + 45.0 * e6 / 1024.0) * sin(2.0 * latRad) +
                    (15.0 * e4 / 256.0 + 45.0 * e6 / 1024.0) * sin(4.0 * latRad) -
                    (35.0 * e6 / 3072.0) * sin(6.0 * latRad)
                )

            val easting = k0 * n * (
                bigA + (1.0 - t + c) * bigA * bigA * bigA / 6.0 +
                    (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ePrimeSq) *
                    bigA * bigA * bigA * bigA * bigA / 120.0
                ) + 500000.0

            var northing = k0 * (
                m + n * tanLat * (
                    bigA * bigA / 2.0 +
                        (5.0 - t + 9.0 * c + 4.0 * c * c) * bigA * bigA * bigA * bigA / 24.0 +
                        (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ePrimeSq) *
                        bigA * bigA * bigA * bigA * bigA * bigA / 720.0
                    )
                )
            if (lat < 0.0) {
                northing += 10000000.0
            }

            val bands = "CDEFGHJKLMNPQRSTUVWX"
            val bandIdx = floor((lat + 80.0) / 8.0).toInt().coerceIn(0, bands.length - 1)
            return UtmParts(zone = zone, band = bands[bandIdx], easting = easting, northing = northing)
        }

        fun toUtm(latitude: Double, longitude: Double): String {
            val parts = computeUtmParts(latitude, longitude) ?: return "UTM --"
            return String.format(
                Locale.US,
                "UTM %d%c  %.0fE  %.0fN",
                parts.zone,
                parts.band,
                parts.easting,
                parts.northing
            )
        }

        fun toMgrs(latitude: Double, longitude: Double): String {
            val parts = computeUtmParts(latitude, longitude) ?: return "MGRS --"
            val setNumber = ((parts.zone - 1) % 6) + 1
            val colLetters = when ((setNumber - 1) % 3) {
                0 -> "ABCDEFGH"
                1 -> "JKLMNPQR"
                else -> "STUVWXYZ"
            }
            val rowLetters = if (setNumber % 2 == 1) "ABCDEFGHJKLMNPQRSTUV" else "FGHJKLMNPQRSTUVABCDE"
            val colIdx = (floor(parts.easting / 100000.0).toInt() - 1).coerceIn(0, colLetters.length - 1)
            val rowIdx = (floor(parts.northing / 100000.0).toInt() % 20).let { if (it < 0) it + 20 else it }
            val east100k = (parts.easting % 100000.0).toInt().coerceIn(0, 99999)
            val north100k = (parts.northing % 100000.0).toInt().coerceIn(0, 99999)
            return String.format(
                Locale.US,
                "%02d%c %c%c %05d %05d",
                parts.zone,
                parts.band,
                colLetters[colIdx],
                rowLetters[rowIdx],
                east100k,
                north100k
            )
        }
    }
}
