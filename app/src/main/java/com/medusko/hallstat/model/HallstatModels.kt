package com.medusko.hallstat.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    BLACK("Black"),
    LIGHT("Light"),
    FEELS_LIKE("Feels Like"),
    SYSTEM("System")
}

enum class AppFont(val id: String, val label: String) {
    SANS("sans", "Sans"),
    POPPINS("poppins", "Poppins"),
    COURIER("courier", "Courier"),
    MONO("mono", "Mono"),
    SERIF("serif", "Serif")
}

enum class TempUnit(val symbol: String, val label: String) {
    FAHRENHEIT("°F", "Fahrenheit"),
    CELSIUS("°C", "Celsius");

    fun formatTemp(tempF: Double): String {
        val value = if (this == FAHRENHEIT) tempF else (tempF - 32.0) * 5.0 / 9.0
        return "${value.roundToInt()}°"
    }

    fun formatWind(windMph: Double): String {
        return if (this == FAHRENHEIT) {
            "${windMph.roundToInt()} mph"
        } else {
            "${(windMph * 1.60934).roundToInt()} km/h"
        }
    }

    fun formatPrecip(mm: Double): String {
        val safeMm = mm.coerceAtLeast(0.0)
        return if (this == FAHRENHEIT) {
            val inches = safeMm / 25.4
            when {
                safeMm < 0.05 -> "0.00 in"
                inches < 0.01 -> "<0.01 in"
                else -> String.format(Locale.US, "%.2f in", inches)
            }
        } else {
            when {
                safeMm < 0.05 -> "0.0 mm"
                safeMm < 0.1 -> "<0.1 mm"
                else -> String.format(Locale.US, "%.1f mm", safeMm)
            }
        }
    }

    fun formatPrecipRate(mmPerHour: Double): String {
        return "${formatPrecip(mmPerHour)}/h"
    }

    fun formatVisibility(meters: Double): String {
        val safeM = meters.coerceAtLeast(0.0)
        return if (this == FAHRENHEIT) {
            val miles = safeM / 1609.344
            if (miles >= 9.95) "${miles.roundToInt()} mi" else String.format(Locale.US, "%.1f mi", miles)
        } else {
            val km = safeM / 1000.0
            if (km >= 9.95) "${km.roundToInt()} km" else String.format(Locale.US, "%.1f km", km)
        }
    }
}

enum class RefreshInterval(val label: String, val intervalMs: Long) {
    ONE_MINUTE("1 min", 60_000L),
    FIVE_MINUTES("5 min", 300_000L),
    FIFTEEN_MINUTES("15 min", 900_000L),
    ONE_HOUR("1 hour", 3_600_000L)
}

enum class WeatherFeedProvider(val label: String, val shortLabel: String) {
    OPEN_METEO("Open-Meteo (Global Free)", "Open-Meteo"),
    NOAA_NWS("NOAA / NWS (US + Open-Meteo)", "NOAA / NWS")
}

enum class PowerwallConnectionMode(val label: String, val badgeLabel: String) {
    DEMO("Live Demo Simulation", "DEMO"),
    LOCAL_GATEWAY("Local Gateway HTTPS (PW2/+)", "LAN LIVE"),
    PYPOWERWALL_PROXY("pypowerwall / Proxy (PW3)", "PROXY")
}

enum class PowerwallActivityState(val label: String) {
    CHARGING_FROM_SOLAR("Charging from Solar"),
    CHARGING_FROM_GRID("Charging from Grid"),
    POWERING_HOME("Powering Home"),
    EXPORTING_SOLAR("Exporting Solar"),
    STANDBY("Standby"),
    OFF_GRID_BACKUP("Off-Grid Backup")
}

enum class TeslaDeviceKind(val label: String) {
    POWERWALL("Powerwall / Gateway"),
    WALL_CONNECTOR("Wall Connector")
}

data class DiscoveredTeslaDevice(
    val ip: String,
    val kind: TeslaDeviceKind,
    val title: String,
    val detail: String
)

data class WeatherMetricToggles(
    val showSunrise: Boolean = true,
    val showFeelsLike: Boolean = true,
    val showWind: Boolean = true,
    val showWindGusts: Boolean = true,
    val showHumidity: Boolean = true,
    val showUv: Boolean = true,
    val showVisibility: Boolean = true,
    val showSunset: Boolean = true,
    val showMoonPhase: Boolean = true,
    val showPollen: Boolean = true,
    val showSolarOutlook: Boolean = true,
    val showSunArcMoon: Boolean = true
) {
    val hasStripMetrics: Boolean
        get() = showSunrise || showFeelsLike || showWind || showWindGusts ||
            showHumidity || showUv || showVisibility || showSunset || showMoonPhase

    val anyEnabled: Boolean
        get() = hasStripMetrics || showPollen || showSolarOutlook || showSunArcMoon
}

data class LocationSlot(
    val id: String,
    val isCurrentLocation: Boolean,
    val name: String,
    val region: String,
    val latitude: Double,
    val longitude: Double
)

data class GeocodedCity(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
) {
    val displaySubtitle: String
        get() = listOf(region, country).filter { it.isNotBlank() }.joinToString(", ")
}

data class HourlyForecastItem(
    val timeLabel: String,
    val tempF: Double,
    val weatherCode: Int,
    val condition: String,
    val precipProbPercent: Int,
    val isNow: Boolean,
    val isoTimestamp: String = "",
    val precipitationMm: Double = 0.0,
    val cloudCoverPercent: Int = 0,
    val shortwaveRadiationWm2: Double = 0.0,
    val isPast: Boolean = false
) {
    fun formattedTime(use24Hour: Boolean): String {
        if (isNow) return "Now"
        return formattedClockHour(use24Hour)
    }

    fun formattedClockHour(use24Hour: Boolean): String {
        if (isoTimestamp.isBlank()) return timeLabel
        return try {
            val dt = LocalDateTime.parse(isoTimestamp)
            dt.format(if (use24Hour) FMT_24H_HOUR else FMT_12H_HOUR)
        } catch (_: Exception) {
            timeLabel
        }
    }

    fun hourOfDay(): Int {
        val tPart = isoTimestamp.substringAfter('T', "")
        return tPart.take(2).toIntOrNull()?.coerceIn(0, 23) ?: 0
    }

    fun shortAxisLabel(use24Hour: Boolean): String {
        val h = hourOfDay()
        if (use24Hour) return String.format(Locale.US, "%02d", h)
        val h12 = if (h % 12 == 0) 12 else h % 12
        val suffix = if (h >= 12) "p" else "a"
        return "$h12$suffix"
    }

    companion object {
        private val FMT_12H_HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("h a", Locale.US)
        private val FMT_24H_HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:00", Locale.US)
    }
}

data class DailyForecastItem(
    val dayLabel: String,
    val dateLabel: String,
    val weatherCode: Int,
    val condition: String,
    val lowF: Double,
    val highF: Double,
    val precipProbPercent: Int
)

enum class HazardSeverity(val label: String) {
    ADVISORY("Advisory"),
    MODERATE("Moderate"),
    SEVERE("Severe"),
    EXTREME("Extreme")
}

data class WeatherHazard(
    val id: String,
    val event: String,
    val severity: HazardSeverity,
    val headline: String,
    val description: String,
    val instruction: String,
    val expires: String,
    val source: String
)

enum class AqiSeverity(val label: String, val darkHex: Long, val lightHex: Long) {
    GOOD("Good", 0xFF10B981, 0xFF047857),
    MODERATE("Moderate", 0xFFF59E0B, 0xFFB45309),
    SENSITIVE("Sensitive", 0xFFF97316, 0xFFC2410C),
    UNHEALTHY("Unhealthy", 0xFFEF4444, 0xFFB91C1C),
    VERY_UNHEALTHY("Very Unhealthy", 0xFFE11D48, 0xFF9F1239),
    HAZARDOUS("Hazardous", 0xFF9F1239, 0xFF7F1D1D);

    companion object {
        fun fromUsAqi(aqi: Int): AqiSeverity = when {
            aqi <= 50 -> GOOD
            aqi <= 100 -> MODERATE
            aqi <= 150 -> SENSITIVE
            aqi <= 200 -> UNHEALTHY
            aqi <= 300 -> VERY_UNHEALTHY
            else -> HAZARDOUS
        }
    }
}

data class AirQualitySnapshot(
    val usAqi: Int,
    val pm25: Double,
    val pm10: Double,
    val categoryLabel: String
) {
    val severity: AqiSeverity
        get() = AqiSeverity.fromUsAqi(usAqi)
}

enum class PollenLevel(val label: String, val shortLabel: String, val darkHex: Long, val lightHex: Long) {
    LOW("Low", "Low", 0xFF10B981, 0xFF047857),
    MODERATE("Moderate", "Mod", 0xFFF59E0B, 0xFFB45309),
    HIGH("High", "High", 0xFFF97316, 0xFFC2410C),
    VERY_HIGH("Very High", "V.High", 0xFFEF4444, 0xFFB91C1C);

    companion object {
        fun fromIndex(idx: Int): PollenLevel = when {
            idx <= 1 -> LOW
            idx == 2 -> MODERATE
            idx == 3 -> HIGH
            else -> VERY_HIGH
        }
    }
}

data class PollenSnapshot(
    val level: PollenLevel,
    val dominantType: String,
    val treeIndex: Int,
    val grassIndex: Int,
    val weedIndex: Int,
    val peakGrainsM3: Double? = null,
    val isMeasured: Boolean = false
) {
    val badgeText: String
        get() = "Pollen ${level.shortLabel}"

    val summaryLine: String
        get() {
            val base = "Tree: ${indexLabel(treeIndex)}  |  Grass: ${indexLabel(grassIndex)}  |  Weed: ${indexLabel(weedIndex)}"
            val pk = peakGrainsM3
            return if (isMeasured && pk != null) {
                String.format(Locale.US, "%s  (%.0f grains/m3)", base, pk)
            } else {
                base
            }
        }

    companion object {
        private fun grainsToIndex(grains: Double, modThreshold: Double, highThreshold: Double, veryHighThreshold: Double): Int = when {
            grains < 1.0 -> 0
            grains < modThreshold -> 1
            grains < highThreshold -> 2
            grains < veryHighThreshold -> 3
            else -> 4
        }

        fun fromMeasuredOrEstimate(
            alder: Double?,
            birch: Double?,
            grass: Double?,
            mugwort: Double?,
            olive: Double?,
            ragweed: Double?,
            latitude: Double,
            dayOfYear: Int,
            tempF: Double,
            humidityPercent: Int,
            windSpeedMph: Double,
            precipMm: Double,
            weatherCode: Int
        ): PollenSnapshot {
            val measured = listOf(alder, birch, grass, mugwort, olive, ragweed)
            if (measured.any { it != null && !it.isNaN() }) {
                val treeG = maxOf(alder ?: 0.0, birch ?: 0.0, olive ?: 0.0).coerceAtLeast(0.0)
                val grassG = (grass ?: 0.0).coerceAtLeast(0.0)
                val weedG = maxOf(mugwort ?: 0.0, ragweed ?: 0.0).coerceAtLeast(0.0)
                val tIdx = grainsToIndex(treeG, 15.0, 70.0, 220.0)
                val gIdx = grainsToIndex(grassG, 10.0, 35.0, 100.0)
                val wIdx = grainsToIndex(weedG, 10.0, 40.0, 120.0)
                val maxIdx = maxOf(1, tIdx, gIdx, wIdx)
                val peak = maxOf(treeG, grassG, weedG)
                val dom = when {
                    peak < 1.0 -> "Minimal"
                    treeG >= grassG && treeG >= weedG -> "Tree"
                    grassG >= weedG -> "Grass"
                    else -> "Weed"
                }
                return PollenSnapshot(
                    level = if (maxOf(tIdx, gIdx, wIdx) <= 1) PollenLevel.LOW else PollenLevel.fromIndex(maxIdx),
                    dominantType = dom,
                    treeIndex = tIdx,
                    grassIndex = gIdx,
                    weedIndex = wIdx,
                    peakGrainsM3 = peak,
                    isMeasured = true
                )
            }

            // Seasonal & meteorological pollen dispersal model outside CAMS European coverage
            val adjDoy = if (latitude < -10.0) ((dayOfYear + 182) % 365) + 1 else dayOfYear.coerceIn(1, 366)
            val subtropicalBoost = if (abs(latitude) < 34.0) 0.55 else 0.0
            fun bell(center: Double, halfWidth: Double): Double {
                val d = abs(adjDoy - center)
                return if (d >= halfWidth) 0.0 else cos((d / halfWidth) * (PI / 2.0)).pow(1.4)
            }
            var treeScore = bell(102.0, 58.0) * 3.1 + subtropicalBoost
            var grassScore = bell(158.0, 56.0) * 2.9 + subtropicalBoost * 0.8
            var weedScore = bell(244.0, 52.0) * 2.8 + subtropicalBoost * 0.6

            val weatherMult = when {
                tempF < 37.0 -> 0.12
                precipMm >= 0.35 || WmoWeatherCodes.isPrecipitationCode(weatherCode) -> 0.32
                tempF in 56.0..86.0 && humidityPercent < 62 && windSpeedMph >= 7.0 -> 1.25
                tempF in 48.0..90.0 -> 1.0
                else -> 0.65
            }
            treeScore *= weatherMult
            grassScore *= weatherMult
            weedScore *= weatherMult

            val tIdx = treeScore.roundToInt().coerceIn(0, 4)
            val gIdx = grassScore.roundToInt().coerceIn(0, 4)
            val wIdx = weedScore.roundToInt().coerceIn(0, 4)
            val peakIdx = maxOf(tIdx, gIdx, wIdx)
            val dom = when {
                peakIdx == 0 -> "Minimal"
                treeScore >= grassScore && treeScore >= weedScore -> "Tree"
                grassScore >= weedScore -> "Grass"
                else -> "Weed"
            }
            return PollenSnapshot(
                level = PollenLevel.fromIndex(peakIdx.coerceAtLeast(1)),
                dominantType = dom,
                treeIndex = tIdx,
                grassIndex = gIdx,
                weedIndex = wIdx,
                peakGrainsM3 = null,
                isMeasured = false
            )
        }

        fun indexLabel(idx: Int): String = when (idx) {
            0 -> "None"
            1 -> "Low"
            2 -> "Moderate"
            3 -> "High"
            else -> "Very High"
        }
    }
}

data class DaylightProgress(
    val fraction: Float,
    val isDaytime: Boolean,
    val daylightDurationLabel: String,
    val statusLabel: String
)

data class MoonPhaseInfo(
    val phaseFraction: Double,
    val illuminationPercent: Int,
    val phaseName: String
) {
    val shortPhaseName: String
        get() = when (phaseName) {
            "New Moon" -> "New"
            "Waxing Crescent", "Waxing Gibbous" -> "Waxing"
            "First Quarter" -> "1st Qtr"
            "Full Moon" -> "Full"
            "Waning Gibbous", "Waning Crescent" -> "Waning"
            "Last Quarter" -> "Last Qtr"
            else -> phaseName
        }

    val compactMetricLabel: String
        get() = "$shortPhaseName · $illuminationPercent%"
}

object AstronomyHelper {
    private const val SYNODIC_MONTH_SEC = 29.530588853 * 86400.0
    private const val REF_NEW_MOON_SEC = 947182440.0 // 2000-01-06T18:14:00Z

    fun moonPhase(nowEpochMs: Long): MoonPhaseInfo {
        val nowSec = nowEpochMs / 1000.0
        val elapsed = (((nowSec - REF_NEW_MOON_SEC) % SYNODIC_MONTH_SEC) + SYNODIC_MONTH_SEC) % SYNODIC_MONTH_SEC
        val frac = (elapsed / SYNODIC_MONTH_SEC).coerceIn(0.0, 1.0)
        val illum = (((1.0 - cos(2.0 * PI * frac)) * 0.5) * 100.0).roundToInt().coerceIn(0, 100)
        val name = when {
            frac < 0.03 || frac >= 0.97 -> "New Moon"
            frac < 0.22 -> "Waxing Crescent"
            frac < 0.28 -> "First Quarter"
            frac < 0.47 -> "Waxing Gibbous"
            frac < 0.53 -> "Full Moon"
            frac < 0.72 -> "Waning Gibbous"
            frac < 0.78 -> "Last Quarter"
            else -> "Waning Crescent"
        }
        return MoonPhaseInfo(frac, illum, name)
    }

    private fun parseMinutesOfDay(iso: String): Int? {
        val tPart = iso.substringAfter('T', iso)
        if (tPart.length < 5) return null
        val h = tPart.substring(0, 2).toIntOrNull() ?: return null
        val m = tPart.substring(3, 5).toIntOrNull() ?: return null
        return (h.coerceIn(0, 23) * 60) + m.coerceIn(0, 59)
    }

    private fun fmtSpan(mins: Int): String {
        val safe = mins.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun daylightProgress(
        sunriseIso: String,
        sunsetIso: String,
        timezoneId: String,
        utcOffsetSeconds: Int?,
        nowEpochMs: Long
    ): DaylightProgress {
        val zone = try {
            when {
                timezoneId.isNotBlank() -> ZoneId.of(timezoneId)
                utcOffsetSeconds != null -> java.time.ZoneOffset.ofTotalSeconds(utcOffsetSeconds.coerceIn(-64800, 64800))
                else -> ZoneId.systemDefault()
            }
        } catch (_: Exception) {
            ZoneId.systemDefault()
        }
        return daylightProgress(sunriseIso, sunsetIso, zone, nowEpochMs)
    }

    fun daylightProgress(sunriseIso: String, sunsetIso: String, zone: ZoneId, nowEpochMs: Long): DaylightProgress {
        val srMins = parseMinutesOfDay(sunriseIso) ?: 420
        val ssMins = parseMinutesOfDay(sunsetIso) ?: 1050
        val span = (ssMins - srMins).coerceAtLeast(1)
        val durLabel = "${fmtSpan(span)} daylight"
        val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
        val curMins = zdt.hour * 60 + zdt.minute
        return when {
            curMins in srMins..ssMins -> {
                val frac = ((curMins - srMins).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val rem = ssMins - curMins
                DaylightProgress(frac, true, durLabel, "Sunset in ${fmtSpan(rem)}")
            }
            curMins < srMins -> {
                DaylightProgress(0f, false, durLabel, "Sunrise in ${fmtSpan(srMins - curMins)}")
            }
            else -> {
                val untilNextSr = (1440 - curMins) + srMins
                DaylightProgress(1f, false, durLabel, "Sunrise in ${fmtSpan(untilNextSr)}")
            }
        }
    }

    /** Estimates local sunrise and sunset minutes-of-day (0..1439) from coordinates, day-of-year, and UTC offset. */
    fun estimateSunriseSunsetMinutes(
        latitude: Double,
        longitude: Double,
        dayOfYear: Int,
        utcOffsetSeconds: Int
    ): Pair<Int, Int> {
        val latRad = Math.toRadians(latitude.coerceIn(-66.0, 66.0))
        val declDeg = -23.44 * cos((2.0 * PI / 365.0) * (dayOfYear + 10))
        val declRad = Math.toRadians(declDeg)
        val tzMeridian = (utcOffsetSeconds / 3600.0) * 15.0
        val solarNoonMins = 720.0 - 4.0 * (longitude - tzMeridian)
        val cosOmega = (-tan(latRad) * tan(declRad)).coerceIn(-0.98, 0.98)
        val halfDayMins = Math.toDegrees(acos(cosOmega)) * 4.0
        val sr = (solarNoonMins - halfDayMins).roundToInt().coerceIn(60, 660)
        val ss = (solarNoonMins + halfDayMins).roundToInt().coerceIn(sr + 120, 1380)
        return sr to ss
    }

    /** Physics-based clear-sky + cloud-attenuated global horizontal irradiance (W/m²) at a given local minute-of-day. */
    fun estimateSolarIrradianceWm2(
        latitude: Double,
        longitude: Double,
        dayOfYear: Int,
        utcOffsetSeconds: Int,
        localMinutesOfDay: Double,
        cloudCoverPercent: Int
    ): Double {
        val latRad = Math.toRadians(latitude.coerceIn(-75.0, 75.0))
        val declDeg = -23.44 * cos((2.0 * PI / 365.0) * (dayOfYear + 10))
        val declRad = Math.toRadians(declDeg)
        val tzMeridian = (utcOffsetSeconds / 3600.0) * 15.0
        val solarNoonMins = 720.0 - 4.0 * (longitude - tzMeridian)
        val hourAngleRad = Math.toRadians((localMinutesOfDay - solarNoonMins) / 4.0)
        val sinElev = sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(hourAngleRad)
        if (sinElev <= 0.015) return 0.0
        val clearSkyWm2 = 1098.0 * sinElev * exp(-0.059 / sinElev)
        val cloudFrac = (cloudCoverPercent.coerceIn(0, 100) / 100.0)
        val cloudTransmittance = (1.0 - 0.72 * cloudFrac.pow(3.2)).coerceIn(0.18, 1.0)
        return (clearSkyWm2 * cloudTransmittance).coerceAtLeast(0.0)
    }
}

data class RegionalWeatherCell(
    val row: Int,
    val col: Int,
    val latitude: Double,
    val longitude: Double,
    val cloudCoverPercent: Int,
    val precipitationMm: Double,
    val windSpeedMph: Double = 0.0,
    val windDirectionDeg: Int = 0
)

data class MapTileBytes(
    val dx: Int,
    val dy: Int,
    val bytes: ByteArray
)

data class PositionedTileBytes(
    val zoom: Int,
    val tileX: Int,
    val tileY: Int,
    val bytes: ByteArray,
    /** Stable identity of the tile image (layer, style, zoom, wrapped x/y, radar epoch). */
    val cacheKey: String = ""
)

data class RadarTimelineFrame(
    val epochSec: Long,
    val baseUrl: String,
    val isNowcast: Boolean = false
)

data class PrecipitationMapData(
    val centerLat: Double,
    val centerLon: Double,
    val cityLat: Double = centerLat,
    val cityLon: Double = centerLon,
    val zoom: Int = 7,
    val displayZoom: Double = HallstatDefaults.DEFAULT_MAP_ZOOM,
    val radarZoom: Int = 7,
    val startTileX: Int = 0,
    val startTileY: Int = 0,
    val cityPixelX: Float = 256f,
    val cityPixelY: Float = 256f,
    val gridSize: Int = 5,
    val cells: List<RegionalWeatherCell> = emptyList(),
    val baseTiles: List<PositionedTileBytes> = emptyList(),
    val labelTiles: List<PositionedTileBytes> = emptyList(),
    val radarFrames: List<RadarTimelineFrame> = emptyList(),
    val radarTilesByEpoch: Map<Long, List<PositionedTileBytes>> = emptyMap(),
    val radarTimestampSec: Long? = null,
    val isDarkStyle: Boolean = true,
    val fetchedEpochMs: Long = System.currentTimeMillis()
)

object WebMercatorProjection {
    fun lonToTileX(lon: Double, zoom: Int): Double {
        val n = (1 shl zoom).toDouble()
        val wrapped = (((lon + 180.0) % 360.0) + 360.0) % 360.0
        return (wrapped / 360.0) * n
    }

    fun latToTileY(lat: Double, zoom: Int): Double {
        val n = (1 shl zoom).toDouble()
        val clamped = lat.coerceIn(-85.0, 85.0)
        val rad = Math.toRadians(clamped)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / Math.PI) / 2.0 * n
    }

    fun lonToWorldPx(lon: Double, displayZoom: Double): Double {
        val world = 256.0 * 2.0.pow(displayZoom)
        val wrapped = (((lon + 180.0) % 360.0) + 360.0) % 360.0
        return (wrapped / 360.0) * world
    }

    fun latToWorldPx(lat: Double, displayZoom: Double): Double {
        val world = 256.0 * 2.0.pow(displayZoom)
        val clamped = lat.coerceIn(-85.0, 85.0)
        val rad = Math.toRadians(clamped)
        return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / Math.PI) * 0.5) * world
    }

    fun worldPxToLon(wx: Double, displayZoom: Double): Double {
        val world = 256.0 * 2.0.pow(displayZoom)
        val norm = (((wx / world) % 1.0) + 1.0) % 1.0
        return norm * 360.0 - 180.0
    }

    fun worldPxToLat(wy: Double, displayZoom: Double): Double {
        val world = 256.0 * 2.0.pow(displayZoom)
        val norm = (wy / world).coerceIn(0.01, 0.99)
        val n = Math.PI - 2.0 * Math.PI * norm
        val sinhN = 0.5 * (exp(n) - exp(-n))
        return Math.toDegrees(atan(sinhN)).coerceIn(-84.0, 84.0)
    }

    fun wrapTileX(tileX: Int, zoom: Int): Int {
        val n = 1 shl zoom
        return ((tileX % n) + n) % n
    }

    fun clampTileY(tileY: Int, zoom: Int): Int {
        val n = 1 shl zoom
        return tileY.coerceIn(0, n - 1)
    }
}

data class LocationWeather(
    val locationId: String,
    val tempF: Double,
    val feelsLikeF: Double,
    val highF: Double,
    val lowF: Double,
    val humidityPercent: Int,
    val windSpeedMph: Double,
    val windCardinal: String,
    val uvIndex: Double,
    val precipProbPercent: Int,
    val weatherCode: Int,
    val conditionLabel: String,
    val sunrise: String,
    val sunset: String,
    val providerLabel: String,
    val updatedEpochMs: Long,
    val hourlyRestOfDay: List<HourlyForecastItem>,
    val dailyForecast: List<DailyForecastItem>,
    val hazards: List<WeatherHazard> = emptyList(),
    val airQuality: AirQualitySnapshot? = null,
    val isError: Boolean = false,
    val sunriseIso: String = "",
    val sunsetIso: String = "",
    val timezoneId: String = "",
    val utcOffsetSeconds: Int? = null,
    val currentPrecipMm: Double = 0.0,
    val cloudCoverPercent: Int = 0,
    val todayPrecipSumMm: Double = 0.0,
    val todayPrecipProbMax: Int = 0,
    val todayTimeline: List<HourlyForecastItem> = emptyList(),
    val windDirectionDeg: Int = 0,
    val windGustsMph: Double = 0.0,
    val visibilityMeters: Double = 16093.0,
    val sunshineDurationSec: Double = 0.0,
    val latitude: Double = 37.77,
    val pollen: PollenSnapshot? = null
) {
    fun peakSolarWm2(): Double {
        val timeline = todayTimeline.ifEmpty { hourlyRestOfDay }
        return timeline.maxOfOrNull { it.shortwaveRadiationWm2 } ?: 0.0
    }

    fun sunshineHours(): Double = (sunshineDurationSec / 3600.0).coerceIn(0.0, 24.0)

    fun solarOutlookSummary(use24Hour: Boolean): String {
        val timeline = todayTimeline.ifEmpty { hourlyRestOfDay }
        val peakItem = timeline.maxByOrNull { it.shortwaveRadiationWm2 }
        val peakW = (peakItem?.shortwaveRadiationWm2 ?: 0.0).roundToInt()
        val sunHrs = sunshineHours()
        val rating = when {
            peakW >= 550 || sunHrs >= 7.5 -> "Strong Solar"
            peakW >= 260 || sunHrs >= 3.8 -> "Moderate Solar"
            else -> "Cloud-Limited Solar"
        }
        val activeHours = timeline.filter { it.shortwaveRadiationWm2 >= max(140.0, peakW * 0.42) }
        val windowClause = if (activeHours.size >= 2) {
            "${activeHours.first().formattedClockHour(use24Hour)} to ${activeHours.last().formattedClockHour(use24Hour)}"
        } else if (peakItem != null && peakW > 40) {
            "Peak ${peakItem.formattedClockHour(use24Hour)}"
        } else {
            "Low irradiance"
        }
        val hrsClause = if (sunHrs > 0.05) String.format(Locale.US, "%.1fh sun • ", sunHrs) else ""
        val peakClause = if (peakW > 0) "Peak $peakW W/m² ($windowClause)" else windowClause
        return "$rating • $hrsClause$peakClause"
    }
    val willRainToday: Boolean
        get() {
            if (isError) return false
            if (WmoWeatherCodes.isPrecipitationCode(weatherCode)) return true
            if (currentPrecipMm >= 0.05 || todayPrecipSumMm >= 0.10) return true
            if (todayPrecipProbMax >= 35) return true
            if (todayTimeline.any {
                    it.precipitationMm >= 0.05 ||
                        it.precipProbPercent >= 30 ||
                        (!it.isPast && WmoWeatherCodes.isPrecipitationCode(it.weatherCode))
                }
            ) {
                return true
            }
            return hourlyRestOfDay.take(12).any {
                it.precipitationMm >= 0.05 ||
                    it.precipProbPercent >= 35 ||
                    WmoWeatherCodes.isPrecipitationCode(it.weatherCode)
            }
        }

    fun effectiveTodayPrecipMm(): Double {
        val timelineSum = todayTimeline.sumOf { it.precipitationMm }
        return kotlin.math.max(todayPrecipSumMm, timelineSum)
    }

    fun maxTodayPrecipProb(): Int {
        val timelineMax = todayTimeline.maxOfOrNull { it.precipProbPercent } ?: 0
        val hourlyMax = hourlyRestOfDay.take(12).maxOfOrNull { it.precipProbPercent } ?: 0
        return maxOf(todayPrecipProbMax, timelineMax, hourlyMax, precipProbPercent)
    }

    fun precipitationWindowSummary(tempUnit: TempUnit, use24Hour: Boolean): String {
        val timeline = todayTimeline.ifEmpty { hourlyRestOfDay.take(18) }
        if (timeline.isEmpty()) {
            return "${conditionLabel} • ${maxTodayPrecipProb()}% precip chance"
        }
        val peakItem = timeline.maxByOrNull { it.precipitationMm * 100.0 + it.precipProbPercent.toDouble() }
        val peakMm = peakItem?.precipitationMm ?: 0.0
        val nowItem = timeline.firstOrNull { it.isNow }
        val rainingRightNow = currentPrecipMm >= 0.05 ||
            WmoWeatherCodes.isPrecipitationCode(weatherCode) ||
            (nowItem != null && (nowItem.precipitationMm >= 0.05 || WmoWeatherCodes.isPrecipitationCode(nowItem.weatherCode)))

        val upcomingWet = timeline.filter {
            !it.isPast && (it.precipitationMm >= 0.05 || it.precipProbPercent >= 30 || WmoWeatherCodes.isPrecipitationCode(it.weatherCode))
        }

        return when {
            rainingRightNow -> {
                val peakClause = if (peakItem != null && peakMm >= 0.05) {
                    "Peak ${tempUnit.formatPrecipRate(peakMm)} around ${peakItem.formattedClockHour(use24Hour)}"
                } else {
                    "Up to ${maxTodayPrecipProb()}% chance today"
                }
                "Active precipitation now • $peakClause"
            }
            upcomingWet.isNotEmpty() -> {
                val firstH = upcomingWet.first().formattedClockHour(use24Hour)
                val lastH = upcomingWet.last().formattedClockHour(use24Hour)
                val windowText = if (firstH == lastH) "Expected around $firstH" else "Expected $firstH to $lastH"
                val peakClause = if (peakItem != null && peakMm >= 0.05) {
                    "Peak ${tempUnit.formatPrecipRate(peakMm)}"
                } else {
                    "${maxTodayPrecipProb()}% chance"
                }
                "$windowText • $peakClause"
            }
            else -> {
                val total = effectiveTodayPrecipMm()
                if (total >= 0.05) {
                    "Earlier precipitation tapering off • ${tempUnit.formatPrecip(total)} today"
                } else {
                    val peakProb = maxTodayPrecipProb()
                    if (peakProb <= 0) "No precipitation expected today"
                    else "Scattered rain chance ($peakProb% peak)"
                }
            }
        }
    }
    fun formattedSunrise(use24Hour: Boolean): String = formatClockFromIso(sunriseIso, sunrise, use24Hour)
    fun formattedSunset(use24Hour: Boolean): String = formatClockFromIso(sunsetIso, sunset, use24Hour)

    fun resolvedZoneId(): ZoneId {
        if (timezoneId.isNotBlank()) {
            try {
                return ZoneId.of(timezoneId)
            } catch (_: Exception) {}
        }
        val secs = utcOffsetSeconds
        if (secs != null) {
            try {
                return ZoneOffset.ofTotalSeconds(secs)
            } catch (_: Exception) {}
        }
        return ZoneId.systemDefault()
    }

    fun resolvedOffsetSeconds(nowEpochMs: Long): Int {
        val zone = resolvedZoneId()
        return Instant.ofEpochMilli(nowEpochMs).atZone(zone).offset.totalSeconds
    }

    fun isSameTimeZone(referenceWeather: LocationWeather?, nowEpochMs: Long): Boolean {
        if (referenceWeather != null) {
            if (timezoneId.isNotBlank() && referenceWeather.timezoneId.isNotBlank() &&
                timezoneId.equals(referenceWeather.timezoneId, ignoreCase = true)
            ) {
                return true
            }
            return resolvedOffsetSeconds(nowEpochMs) == referenceWeather.resolvedOffsetSeconds(nowEpochMs)
        }
        val sysZone = ZoneId.systemDefault()
        if (timezoneId.isNotBlank() && timezoneId.equals(sysZone.id, ignoreCase = true)) {
            return true
        }
        val sysOffset = Instant.ofEpochMilli(nowEpochMs).atZone(sysZone).offset.totalSeconds
        return resolvedOffsetSeconds(nowEpochMs) == sysOffset
    }

    fun formattedCurrentTimeWithUtc(nowEpochMs: Long, use24Hour: Boolean): String {
        val zone = resolvedZoneId()
        val zoned = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
        val timeStr = zoned.format(if (use24Hour) FMT_24H_TIME else FMT_12H_TIME)
        val totalSecs = zoned.offset.totalSeconds
        return "Current time: $timeStr (${formatUtcOffset(totalSecs)})"
    }

    fun formattedLastRefreshed(nowEpochMs: Long, use24Hour: Boolean): String {
        val zoned = Instant.ofEpochMilli(updatedEpochMs).atZone(ZoneId.systemDefault())
        val timeStr = zoned.format(if (use24Hour) FMT_24H_TIME else FMT_12H_TIME)
        val dateStr = zoned.format(FMT_REFRESH_DATE)
        val mins = kotlin.math.max(0L, (nowEpochMs - updatedEpochMs) / 60_000L)
        val agoLabel = if (mins == 0L) "(<1 min ago)" else "($mins min ago)"
        return "Last refreshed at $timeStr on $dateStr $agoLabel"
    }

    fun isRefreshStale(nowEpochMs: Long): Boolean = (nowEpochMs - updatedEpochMs) > 3_600_000L

    private fun formatClockFromIso(iso: String, fallback: String, use24Hour: Boolean): String {
        if (iso.isBlank()) return fallback
        return try {
            val dt = LocalDateTime.parse(iso)
            dt.format(if (use24Hour) FMT_24H_TIME else FMT_12H_TIME)
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        private val FMT_12H_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        private val FMT_24H_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        private val FMT_REFRESH_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US)

        fun formatUtcOffset(totalSeconds: Int): String {
            if (totalSeconds == 0) return "UTC+0"
            val sign = if (totalSeconds >= 0) "+" else "-"
            val absSec = abs(totalSeconds)
            val hours = absSec / 3600
            val mins = (absSec % 3600) / 60
            return if (mins == 0) {
                "UTC$sign$hours"
            } else {
                String.format(Locale.US, "UTC%s%d:%02d", sign, hours, mins)
            }
        }
    }
}

data class WallConnectorStats(
    val isEnabled: Boolean = true,
    val host: String = HallstatDefaults.DEFAULT_WALL_CONNECTOR_HOST,
    val isReachable: Boolean = false,
    val vehicleConnected: Boolean = false,
    val isCharging: Boolean = false,
    val powerKw: Double = 0.0,
    val currentAmps: Double = 0.0,
    val gridVoltageV: Double? = null,
    val gridHz: Double? = null,
    val sessionEnergyKwh: Double? = null,
    val statusLabel: String = "Checking..."
)

data class PowerwallStats(
    val batteryPercent: Double,
    val backupReservePercent: Double,
    val activityState: PowerwallActivityState,
    val activitySummary: String,
    val houseLoadKw: Double,
    val solarPowerKw: Double,
    val batteryFlowKw: Double,
    val gridFlowKw: Double,
    val gridConnected: Boolean,
    val gridStatusLabel: String,
    val voltageV: Double?,
    val frequencyHz: Double?,
    val selfPoweredPercent: Int,
    val modeUsed: PowerwallConnectionMode,
    val sourceLabel: String,
    val updatedEpochMs: Long,
    val errorMessage: String? = null
) {
    fun detailedFlowExplanation(wallConnector: WallConnectorStats, showWallCharger: Boolean): String {
        if (!errorMessage.isNullOrBlank()) return errorMessage
        fun fmt(v: Double): String = String.format(Locale.US, "%.2f", abs(v))
        val solarActive = solarPowerKw > 0.05
        val houseActive = houseLoadKw > 0.05
        val pwCharging = batteryFlowKw < -0.05
        val pwDischarging = batteryFlowKw > 0.05
        val gridPulling = gridFlowKw > 0.05
        val gridExporting = gridFlowKw < -0.05
        val evCharging = showWallCharger && wallConnector.isCharging

        val parts = mutableListOf<String>()
        if (!gridConnected) {
            parts.add("Off-grid backup")
            if (solarActive) parts.add("Solar generating ${fmt(solarPowerKw)} kW")
            if (pwDischarging) {
                parts.add("Powerwall powering home (${fmt(batteryFlowKw)} kW)")
            } else if (pwCharging) {
                parts.add("Charging Powerwall from solar (+${fmt(batteryFlowKw)} kW)")
            }
        } else if (solarActive) {
            when {
                pwDischarging && gridPulling -> parts.add("Solar (${fmt(solarPowerKw)} kW), Powerwall & Grid powering home")
                pwDischarging -> parts.add("Solar (${fmt(solarPowerKw)} kW) & Powerwall (${fmt(batteryFlowKw)} kW) powering home")
                gridPulling -> parts.add("Solar (${fmt(solarPowerKw)} kW) & Grid (${fmt(gridFlowKw)} kW) powering home")
                houseActive -> parts.add("Solar powering home (${fmt(houseLoadKw)} kW)")
                else -> parts.add("Solar generating ${fmt(solarPowerKw)} kW")
            }
            if (pwCharging) parts.add("Charging Powerwall (+${fmt(batteryFlowKw)} kW)")
            if (gridExporting) parts.add("Exporting to grid (${fmt(gridFlowKw)} kW)")
        } else {
            when {
                pwDischarging && gridPulling -> parts.add("Powerwall (${fmt(batteryFlowKw)} kW) & Grid (${fmt(gridFlowKw)} kW) powering home")
                pwDischarging -> parts.add("Powerwall powering home (${fmt(batteryFlowKw)} kW)")
                pwCharging -> {
                    parts.add("Charging Powerwall from grid (+${fmt(batteryFlowKw)} kW)")
                    if (houseActive) parts.add("Grid powering home (${fmt(houseLoadKw)} kW)")
                }
                gridPulling -> parts.add("Powering home from grid (${fmt(gridFlowKw)} kW)")
                else -> parts.add("Standby (holding ${backupReservePercent.roundToInt()}% reserve)")
            }
            if (gridExporting) parts.add("Exporting to grid (${fmt(gridFlowKw)} kW)")
        }

        if (evCharging) {
            parts.add("Charging EV (${fmt(wallConnector.powerKw)} kW)")
        }
        return parts.joinToString(" • ")
    }
}

data class PowerwallConfig(
    val mode: PowerwallConnectionMode = PowerwallConnectionMode.DEMO,
    val gatewayHost: String = HallstatDefaults.DEFAULT_POWERWALL_HOST,
    val gatewayEmail: String = "",
    val gatewayPassword: String = "",
    val proxyBaseUrl: String = "",
    val companionApiToken: String = "",
    val showWallCharger: Boolean = true,
    val wallConnectorHost: String = HallstatDefaults.DEFAULT_WALL_CONNECTOR_HOST
)

object HallstatDefaults {
    const val CURRENT_LOCATION_ID = "current"
    const val MAX_VISIBLE_SLOTS = 20
    const val DEFAULT_POWERWALL_HOST = "192.168.0.55"
    const val DEFAULT_WALL_CONNECTOR_HOST = "192.168.0.42"
    const val DEFAULT_SUBNET_PREFIX = "192.168.0"

    val defaultLocations = listOf(
        LocationSlot(
            id = CURRENT_LOCATION_ID,
            isCurrentLocation = true,
            name = "Current Location",
            region = "Detecting...",
            latitude = 37.7749,
            longitude = -122.4194
        ),
        LocationSlot(
            id = "custom_1",
            isCurrentLocation = false,
            name = "San Francisco",
            region = "California, US",
            latitude = 37.7749,
            longitude = -122.4194
        ),
        LocationSlot(
            id = "custom_2",
            isCurrentLocation = false,
            name = "New York",
            region = "New York, US",
            latitude = 40.7128,
            longitude = -74.0060
        ),
        LocationSlot(
            id = "custom_3",
            isCurrentLocation = false,
            name = "Tokyo",
            region = "Japan",
            latitude = 35.6762,
            longitude = 139.6503
        ),
        LocationSlot(
            id = "custom_4",
            isCurrentLocation = false,
            name = "Hallstatt",
            region = "Upper Austria, AT",
            latitude = 47.5622,
            longitude = 13.6493
        )
    )

    const val DEFAULT_MAP_ZOOM = 7.9
}

object HallstatPrivacy {
    fun roundCoord(value: Double, approximate: Boolean): Double {
        return if (approximate) {
            round(value * 100.0) / 100.0
        } else {
            round(value * 10000.0) / 10000.0
        }
    }

    fun formatCoord(value: Double, approximate: Boolean): String {
        val rounded = roundCoord(value, approximate)
        return String.format(Locale.US, if (approximate) "%.2f" else "%.4f", rounded)
    }

    fun gridKey(lat: Double, lon: Double, approximate: Boolean): String {
        return "${formatCoord(lat, approximate)},${formatCoord(lon, approximate)}"
    }
}

object WmoWeatherCodes {
    fun labelFor(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1 -> "Mostly Clear"
        2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing Drizzle"
        61 -> "Light Rain"
        63 -> "Rain"
        65 -> "Heavy Rain"
        66, 67 -> "Freezing Rain"
        71 -> "Light Snow"
        73 -> "Snow"
        75 -> "Heavy Snow"
        77 -> "Snow Grains"
        80, 81 -> "Rain Showers"
        82 -> "Heavy Showers"
        85, 86 -> "Snow Showers"
        95 -> "Thunderstorm"
        96, 99 -> "Storm & Hail"
        else -> "Partly Cloudy"
    }

    fun shortLabelFor(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Fair"
        2 -> "Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Flurries"
        95, 96, 99 -> "Storm"
        else -> "Cloudy"
    }

    fun cardinalFromDegrees(degrees: Int): String {
        val normalized = ((degrees % 360) + 360) % 360
        val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = ((normalized + 22.5) / 45.0).toInt() % 8
        return directions[index]
    }

    fun isPrecipitationCode(code: Int): Boolean {
        return code in 51..67 || code in 71..77 || code in 80..86 || code in 95..99
    }

    /** Converts meteorological 'blowing FROM' degrees into screen-space unit flow vector (x right, y down). */
    fun windFlowVector(fromDegrees: Int): Pair<Float, Float> {
        val toDeg = ((fromDegrees % 360) + 360 + 180) % 360
        val rad = Math.toRadians(toDeg.toDouble())
        return sin(rad).toFloat() to (-cos(rad)).toFloat()
    }
}
