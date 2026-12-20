package com.medusko.hallstat.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WmoWeatherCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class WeatherRepository(private val context: Context?) {

    @SuppressLint("MissingPermission")
    suspend fun resolveCurrentLocation(
        hasLocationPermission: Boolean,
        allowIpFallback: Boolean,
        previousFallback: LocationSlot? = null
    ): LocationSlot = withContext(Dispatchers.IO) {
        if (hasLocationPermission && context != null) {
            val loc = getBestLastKnownLocation(context)
            if (loc != null) {
                val resolved = reverseGeocode(loc.latitude, loc.longitude)
                return@withContext LocationSlot(
                    id = HallstatDefaults.CURRENT_LOCATION_ID,
                    isCurrentLocation = true,
                    name = resolved.first,
                    region = resolved.second,
                    latitude = loc.latitude,
                    longitude = loc.longitude
                )
            }
        }

        if (allowIpFallback) {
            // IP geolocation fallback when GPS permission is declined or unavailable
            try {
                val json = httpGet("https://get.geojs.io/v1/ip/geo.json")
                val obj = JSONObject(json)
                val lat = obj.optString("latitude").toDoubleOrNull()
                val lon = obj.optString("longitude").toDoubleOrNull()
                val city = obj.optString("city", "").ifBlank { "Current Location" }
                val region = obj.optString("region", "")
                val countryCode = obj.optString("country_code", "")
                val regionLabel = listOf(region, countryCode).filter { it.isNotBlank() }.joinToString(", ")
                if (lat != null && lon != null) {
                    return@withContext LocationSlot(
                        id = HallstatDefaults.CURRENT_LOCATION_ID,
                        isCurrentLocation = true,
                        name = city,
                        region = regionLabel.ifBlank { "IP Location" },
                        latitude = lat,
                        longitude = lon
                    )
                }
            } catch (_: Exception) {
            }
        }

        previousFallback?.copy(id = HallstatDefaults.CURRENT_LOCATION_ID, isCurrentLocation = true)
            ?: LocationSlot(
                id = HallstatDefaults.CURRENT_LOCATION_ID,
                isCurrentLocation = true,
                name = "San Francisco",
                region = "California, US",
                latitude = 37.7749,
                longitude = -122.4194
            )
    }

    suspend fun searchCities(query: String): List<GeocodedCity> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        return@withContext try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json"
            val json = httpGet(url)
            parseGeocodingResponse(json)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchWeather(
        slot: LocationSlot,
        provider: WeatherFeedProvider
    ): LocationWeather = withContext(Dispatchers.IO) {
        try {
            when (provider) {
                WeatherFeedProvider.OPEN_METEO -> fetchOpenMeteo(slot, "Open-Meteo")
                WeatherFeedProvider.NOAA_NWS -> fetchNoaaEnriched(slot)
            }
        } catch (_: Exception) {
            LocationWeather(
                locationId = slot.id,
                tempF = 64.0,
                feelsLikeF = 63.0,
                highF = 69.0,
                lowF = 54.0,
                humidityPercent = 58,
                windSpeedMph = 8.0,
                windCardinal = "NW",
                uvIndex = 3.0,
                precipProbPercent = 10,
                weatherCode = 2,
                conditionLabel = "Offline",
                sunrise = "7:05 AM",
                sunset = "4:55 PM",
                providerLabel = "Cached / Offline",
                updatedEpochMs = System.currentTimeMillis(),
                hourlyRestOfDay = emptyList(),
                dailyForecast = emptyList(),
                isError = true
            )
        }
    }

    private fun fetchOpenMeteo(slot: LocationSlot, providerLabel: String): LocationWeather {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m" +
                "&hourly=temperature_2m,weather_code,precipitation_probability" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max" +
                "&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=7",
            slot.latitude,
            slot.longitude
        )
        val raw = httpGet(url)
        return parseOpenMeteoForecast(slot.id, raw, providerLabel)
    }

    private fun fetchNoaaEnriched(slot: LocationSlot): LocationWeather {
        val base = fetchOpenMeteo(slot, "Open-Meteo (Global)")
        // NOAA/NWS covers US territories; enrich station label when available
        val inUsBox = slot.latitude in 18.0..72.0 && slot.longitude in -172.0..-64.0
        if (!inUsBox) return base
        return try {
            val pointsUrl = String.format(Locale.US, "https://api.weather.gov/points/%.4f,%.4f", slot.latitude, slot.longitude)
            val points = JSONObject(httpGet(pointsUrl))
            val props = points.optJSONObject("properties") ?: return base
            val relLoc = props.optJSONObject("relativeLocation")?.optJSONObject("properties")
            val city = relLoc?.optString("city", "").orEmpty()
            val office = props.optString("gridId", "")
            val badge = when {
                office.isNotBlank() && city.isNotBlank() -> "NOAA $office"
                office.isNotBlank() -> "NOAA $office"
                else -> "NOAA / NWS"
            }
            base.copy(providerLabel = badge)
        } catch (_: Exception) {
            base
        }
    }

    private fun reverseGeocode(lat: Double, lon: Double): Pair<String, String> {
        return try {
            val url = String.format(
                Locale.US,
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.4f&longitude=%.4f&localityLanguage=en",
                lat,
                lon
            )
            val obj = JSONObject(httpGet(url))
            val city = obj.optString("city").ifBlank { obj.optString("locality") }.ifBlank { "Current Location" }
            val state = obj.optString("principalSubdivision", "")
            val country = obj.optString("countryCode", "")
            val region = listOf(state, country).filter { it.isNotBlank() }.joinToString(", ")
            city to region
        } catch (_: Exception) {
            "Current Location" to String.format(Locale.US, "%.2f, %.2f", lat, lon)
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(ctx: Context): Location? {
        return try {
            val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers.mapNotNull { provider ->
                try {
                    manager.getLastKnownLocation(provider)
                } catch (_: Exception) {
                    null
                }
            }.maxByOrNull { it.time }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Hallstat/1.0-beta (https://medusko.com; support@medusko.com)")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null) throw IllegalStateException("Empty HTTP response ($code)")
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from weather service")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun parseGeocodingResponse(rawJson: String): List<GeocodedCity> {
            val root = JSONObject(rawJson)
            val results = root.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<GeocodedCity>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val name = item.optString("name", "")
                if (name.isBlank()) continue
                list.add(
                    GeocodedCity(
                        name = name,
                        region = item.optString("admin1", ""),
                        country = item.optString("country_code", item.optString("country", "")),
                        latitude = item.optDouble("latitude", 0.0),
                        longitude = item.optDouble("longitude", 0.0)
                    )
                )
            }
            return list
        }

        fun parseOpenMeteoForecast(
            locationId: String,
            rawJson: String,
            providerLabel: String,
            nowEpochMs: Long = System.currentTimeMillis()
        ): LocationWeather {
            val root = JSONObject(rawJson)
            val current = root.getJSONObject("current")
            val hourly = root.optJSONObject("hourly")
            val daily = root.optJSONObject("daily")

            val tempF = current.optDouble("temperature_2m", 64.0)
            val feelsLikeF = current.optDouble("apparent_temperature", tempF)
            val humidity = current.optInt("relative_humidity_2m", 50)
            val weatherCode = current.optInt("weather_code", 2)
            val windMph = current.optDouble("wind_speed_10m", 0.0)
            val windDeg = current.optInt("wind_direction_10m", 0)
            val currentTimeIso = current.optString("time", "")

            val dailyTimes = daily?.optJSONArray("time")
            val dailyCodes = daily?.optJSONArray("weather_code")
            val dailyMax = daily?.optJSONArray("temperature_2m_max")
            val dailyMin = daily?.optJSONArray("temperature_2m_min")
            val dailyPrecip = daily?.optJSONArray("precipitation_probability_max")
            val dailyUv = daily?.optJSONArray("uv_index_max")
            val dailySunrise = daily?.optJSONArray("sunrise")
            val dailySunset = daily?.optJSONArray("sunset")

            val todayHigh = dailyMax?.optDouble(0, tempF + 5.0) ?: (tempF + 5.0)
            val todayLow = dailyMin?.optDouble(0, tempF - 5.0) ?: (tempF - 5.0)
            val todayUv = dailyUv?.optDouble(0, 0.0) ?: 0.0
            val todayPrecip = dailyPrecip?.optInt(0, 0) ?: 0
            val sunrise = formatIsoTime(dailySunrise?.optString(0, "").orEmpty())
            val sunset = formatIsoTime(dailySunset?.optString(0, "").orEmpty())

            val hourlyTimes = hourly?.optJSONArray("time")
            val hourlyTemps = hourly?.optJSONArray("temperature_2m")
            val hourlyCodes = hourly?.optJSONArray("weather_code")
            val hourlyPrecip = hourly?.optJSONArray("precipitation_probability")

            val hourlyItems = mutableListOf<HourlyForecastItem>()
            if (hourlyTimes != null && hourlyTimes.length() > 0) {
                val hourPrefix = if (currentTimeIso.length >= 13) currentTimeIso.substring(0, 13) else ""
                var startIdx = 0
                if (hourPrefix.isNotEmpty()) {
                    for (i in 0 until hourlyTimes.length()) {
                        val t = hourlyTimes.optString(i, "")
                        if (t.startsWith(hourPrefix)) {
                            startIdx = i
                            break
                        }
                    }
                }
                val endIdx = minOf(startIdx + 18, hourlyTimes.length())
                for (i in startIdx until endIdx) {
                    val iso = hourlyTimes.optString(i, "")
                    val code = hourlyCodes?.optInt(i, weatherCode) ?: weatherCode
                    val isNow = (i == startIdx)
                    hourlyItems.add(
                        HourlyForecastItem(
                            timeLabel = if (isNow) "Now" else formatIsoHour(iso),
                            tempF = hourlyTemps?.optDouble(i, tempF) ?: tempF,
                            weatherCode = code,
                            condition = WmoWeatherCodes.shortLabelFor(code),
                            precipProbPercent = hourlyPrecip?.optInt(i, 0) ?: 0,
                            isNow = isNow
                        )
                    )
                }
            }

            val currentPrecip = hourlyItems.firstOrNull()?.precipProbPercent ?: todayPrecip

            val dailyItems = mutableListOf<DailyForecastItem>()
            if (dailyTimes != null && dailyTimes.length() > 0) {
                val count = minOf(dailyTimes.length(), 6)
                for (i in 0 until count) {
                    val dateStr = dailyTimes.optString(i, "")
                    val code = dailyCodes?.optInt(i, weatherCode) ?: weatherCode
                    dailyItems.add(
                        DailyForecastItem(
                            dayLabel = if (i == 0) "Today" else formatDayName(dateStr),
                            dateLabel = formatShortDate(dateStr),
                            weatherCode = code,
                            condition = WmoWeatherCodes.shortLabelFor(code),
                            lowF = dailyMin?.optDouble(i, todayLow) ?: todayLow,
                            highF = dailyMax?.optDouble(i, todayHigh) ?: todayHigh,
                            precipProbPercent = dailyPrecip?.optInt(i, 0) ?: 0
                        )
                    )
                }
            }

            return LocationWeather(
                locationId = locationId,
                tempF = tempF,
                feelsLikeF = feelsLikeF,
                highF = todayHigh,
                lowF = todayLow,
                humidityPercent = humidity,
                windSpeedMph = windMph,
                windCardinal = WmoWeatherCodes.cardinalFromDegrees(windDeg),
                uvIndex = todayUv,
                precipProbPercent = currentPrecip,
                weatherCode = weatherCode,
                conditionLabel = WmoWeatherCodes.labelFor(weatherCode),
                sunrise = sunrise,
                sunset = sunset,
                providerLabel = providerLabel,
                updatedEpochMs = nowEpochMs,
                hourlyRestOfDay = hourlyItems,
                dailyForecast = dailyItems,
                isError = false
            )
        }

        private fun formatIsoTime(iso: String): String {
            if (iso.isBlank()) return "--"
            return try {
                val dt = LocalDateTime.parse(iso)
                dt.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
            } catch (_: Exception) {
                iso.substringAfter("T", iso).take(5)
            }
        }

        private fun formatIsoHour(iso: String): String {
            if (iso.isBlank()) return "--"
            return try {
                val dt = LocalDateTime.parse(iso)
                dt.format(DateTimeFormatter.ofPattern("h a", Locale.US))
            } catch (_: Exception) {
                iso.substringAfter("T", iso).take(5)
            }
        }

        private fun formatDayName(dateStr: String): String {
            return try {
                val d = LocalDate.parse(dateStr)
                d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
            } catch (_: Exception) {
                dateStr.takeLast(5)
            }
        }

        private fun formatShortDate(dateStr: String): String {
            return try {
                val d = LocalDate.parse(dateStr)
                d.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            } catch (_: Exception) {
                dateStr
            }
        }
    }
}
