package com.medusko.hallstat.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    BLACK("Black"),
    LIGHT("Light"),
    SYSTEM("System")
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
    val showHumidity: Boolean = true,
    val showUv: Boolean = true,
    val showSunset: Boolean = true
) {
    val anyEnabled: Boolean
        get() = showSunrise || showFeelsLike || showWind || showHumidity || showUv || showSunset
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
    val isoTimestamp: String = ""
) {
    fun formattedTime(use24Hour: Boolean): String {
        if (isNow) return "Now"
        if (isoTimestamp.isBlank()) return timeLabel
        return try {
            val dt = LocalDateTime.parse(isoTimestamp)
            dt.format(if (use24Hour) FMT_24H_HOUR else FMT_12H_HOUR)
        } catch (_: Exception) {
            timeLabel
        }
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
    GOOD("Good", 0xFF10B981, 0xFF059669),
    MODERATE("Moderate", 0xFFF59E0B, 0xFFD97706),
    SENSITIVE("Sensitive", 0xFFF97316, 0xFFEA580C),
    UNHEALTHY("Unhealthy", 0xFFEF4444, 0xFFDC2626),
    VERY_UNHEALTHY("Very Unhealthy", 0xFFE11D48, 0xFFB91C1C),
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
    val utcOffsetSeconds: Int? = null
) {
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
}
