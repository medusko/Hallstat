package com.medusko.hallstat.model

import kotlin.math.roundToInt

enum class ThemeMode(val label: String) {
    DARK("Dark"),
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

    fun convertValue(tempF: Double): Double {
        return if (this == FAHRENHEIT) tempF else (tempF - 32.0) * 5.0 / 9.0
    }

    fun formatWind(windMph: Double): String {
        return if (this == FAHRENHEIT) {
            "${windMph.roundToInt()} mph"
        } else {
            "${(windMph * 1.60934).roundToInt()} km/h"
        }
    }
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

data class LocationSlot(
    val index: Int,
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
    val isNow: Boolean
)

data class DailyForecastItem(
    val dayLabel: String,
    val dateLabel: String,
    val weatherCode: Int,
    val condition: String,
    val lowF: Double,
    val highF: Double,
    val precipProbPercent: Int
)

data class LocationWeather(
    val slotIndex: Int,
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
    val isError: Boolean = false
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
)

data class PowerwallConfig(
    val mode: PowerwallConnectionMode = PowerwallConnectionMode.DEMO,
    val gatewayHost: String = "",
    val gatewayEmail: String = "",
    val gatewayPassword: String = "",
    val proxyBaseUrl: String = ""
)

object HallstatDefaults {
    val defaultLocations = listOf(
        LocationSlot(
            index = 0,
            isCurrentLocation = true,
            name = "Current Location",
            region = "Detecting...",
            latitude = 37.7749,
            longitude = -122.4194
        ),
        LocationSlot(
            index = 1,
            isCurrentLocation = false,
            name = "San Francisco",
            region = "California, US",
            latitude = 37.7749,
            longitude = -122.4194
        ),
        LocationSlot(
            index = 2,
            isCurrentLocation = false,
            name = "New York",
            region = "New York, US",
            latitude = 40.7128,
            longitude = -74.0060
        ),
        LocationSlot(
            index = 3,
            isCurrentLocation = false,
            name = "Tokyo",
            region = "Japan",
            latitude = 35.6762,
            longitude = 139.6503
        ),
        LocationSlot(
            index = 4,
            isCurrentLocation = false,
            name = "Hallstatt",
            region = "Upper Austria, AT",
            latitude = 47.5622,
            longitude = 13.6493
        )
    )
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
        2 -> "Ptly Cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow Shwr"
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
