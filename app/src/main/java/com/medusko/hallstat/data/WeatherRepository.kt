package com.medusko.hallstat.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.medusko.hallstat.model.AirQualitySnapshot
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HallstatPrivacy
import com.medusko.hallstat.model.HazardSeverity
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherHazard
import com.medusko.hallstat.model.WmoWeatherCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.zip.GZIPInputStream

class WeatherRepository(private val context: Context?) {

    private data class GeocodeCacheEntry(val key: String, val result: Pair<String, String>, val timestampMs: Long)
    private data class IpLocationCacheEntry(val slot: LocationSlot, val approximate: Boolean, val timestampMs: Long)

    @Volatile
    private var geocodeCache: GeocodeCacheEntry? = null

    /** IP geolocation is cached so the public IP is shared with geojs.io at most once per hour. */
    @Volatile
    private var ipLocationCache: IpLocationCacheEntry? = null

    @SuppressLint("MissingPermission")
    suspend fun resolveCurrentLocation(
        hasLocationPermission: Boolean,
        allowIpFallback: Boolean,
        approximatePrivacy: Boolean = true,
        previousFallback: LocationSlot? = null
    ): LocationSlot = withContext(Dispatchers.IO) {
        if (hasLocationPermission && context != null) {
            val loc = getBestLastKnownLocation(context)
            if (loc != null) {
                val safeLat = HallstatPrivacy.roundCoord(loc.latitude, approximatePrivacy)
                val safeLon = HallstatPrivacy.roundCoord(loc.longitude, approximatePrivacy)
                val resolved = reverseGeocode(safeLat, safeLon, approximatePrivacy)
                return@withContext LocationSlot(
                    id = HallstatDefaults.CURRENT_LOCATION_ID,
                    isCurrentLocation = true,
                    name = resolved.first,
                    region = resolved.second,
                    latitude = safeLat,
                    longitude = safeLon
                )
            }
        }

        if (allowIpFallback) {
            // IP geolocation fallback when location permission is declined or unavailable (opt-in)
            val cachedIp = ipLocationCache
            if (cachedIp != null && cachedIp.approximate == approximatePrivacy &&
                System.currentTimeMillis() - cachedIp.timestampMs < IP_LOCATION_CACHE_TTL_MS
            ) {
                return@withContext cachedIp.slot
            }
            try {
                val json = httpGet("https://get.geojs.io/v1/ip/geo.json")
                val obj = JSONObject(json)
                val rawLat = obj.optString("latitude").toDoubleOrNull()
                val rawLon = obj.optString("longitude").toDoubleOrNull()
                val city = obj.optString("city", "").ifBlank { "Current Location" }
                val region = obj.optString("region", "")
                val countryCode = obj.optString("country_code", "")
                val regionLabel = listOf(region, countryCode).filter { it.isNotBlank() }.joinToString(", ")
                if (rawLat != null && rawLon != null) {
                    val slot = LocationSlot(
                        id = HallstatDefaults.CURRENT_LOCATION_ID,
                        isCurrentLocation = true,
                        name = city,
                        region = regionLabel.ifBlank { "IP Location" },
                        latitude = HallstatPrivacy.roundCoord(rawLat, approximatePrivacy),
                        longitude = HallstatPrivacy.roundCoord(rawLon, approximatePrivacy)
                    )
                    ipLocationCache = IpLocationCacheEntry(slot, approximatePrivacy, System.currentTimeMillis())
                    return@withContext slot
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
        provider: WeatherFeedProvider,
        approximatePrivacy: Boolean = true
    ): LocationWeather = withContext(Dispatchers.IO) {
        val latStr = HallstatPrivacy.formatCoord(slot.latitude, approximatePrivacy)
        val lonStr = HallstatPrivacy.formatCoord(slot.longitude, approximatePrivacy)
        val safeLat = HallstatPrivacy.roundCoord(slot.latitude, approximatePrivacy)
        val safeLon = HallstatPrivacy.roundCoord(slot.longitude, approximatePrivacy)
        val inUsBox = safeLat in 18.0..72.0 && safeLon in -172.0..-64.0
        try {
            coroutineScope {
                val forecastDeferred = async { fetchOpenMeteo(slot.id, latStr, lonStr, "Open-Meteo") }
                val alertsDeferred = async {
                    if (inUsBox) {
                        try {
                            parseNwsAlertsJson(httpGet("https://api.weather.gov/alerts/active?point=$latStr,$lonStr"))
                        } catch (_: Exception) {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                }
                val aqiDeferred = async {
                    try {
                        val aqiUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$latStr&longitude=$lonStr&current=us_aqi,pm2_5,pm10"
                        parseAirQualityJson(httpGet(aqiUrl))
                    } catch (_: Exception) {
                        null
                    }
                }
                val noaaLabelDeferred = async {
                    if (provider == WeatherFeedProvider.NOAA_NWS && inUsBox) {
                        fetchNoaaLabel(latStr, lonStr)
                    } else {
                        null
                    }
                }

                val base = forecastDeferred.await()
                val hazards = alertsDeferred.await().toMutableList()
                val aqi = aqiDeferred.await()
                val noaaLabel = noaaLabelDeferred.await()

                if (aqi != null && aqi.usAqi > 100 && hazards.none { it.event.contains("Air Quality", ignoreCase = true) }) {
                    hazards.add(
                        WeatherHazard(
                            id = "aqi_${slot.id}",
                            event = "Air Quality Advisory",
                            severity = if (aqi.usAqi >= 151) HazardSeverity.SEVERE else HazardSeverity.ADVISORY,
                            headline = "US AQI ${aqi.usAqi} (${aqi.categoryLabel})",
                            description = "Current fine particulate level (PM2.5) is ${String.format(Locale.US, "%.1f", aqi.pm25)} ug/m3.",
                            instruction = "Reduce prolonged or heavy outdoor exertion if sensitive to air pollution.",
                            expires = "Current reading",
                            source = "Air Quality Feed"
                        )
                    )
                }

                hazards.addAll(deriveLocalWeatherHazards(slot.id, base, hazards))
                base.copy(
                    providerLabel = noaaLabel ?: base.providerLabel,
                    hazards = hazards,
                    airQuality = aqi
                )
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

    private fun fetchOpenMeteo(
        locationId: String,
        latStr: String,
        lonStr: String,
        providerLabel: String
    ): LocationWeather {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latStr&longitude=$lonStr" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max" +
            "&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=8"
        val raw = httpGet(url)
        return parseOpenMeteoForecast(locationId, raw, providerLabel)
    }

    private fun fetchNoaaLabel(latStr: String, lonStr: String): String? {
        return try {
            val pointsUrl = "https://api.weather.gov/points/$latStr,$lonStr"
            val points = JSONObject(httpGet(pointsUrl))
            val props = points.optJSONObject("properties") ?: return null
            val office = props.optString("gridId", "")
            if (office.isNotBlank()) "NOAA $office" else "NOAA / NWS"
        } catch (_: Exception) {
            null
        }
    }

    private fun reverseGeocode(lat: Double, lon: Double, approximatePrivacy: Boolean): Pair<String, String> {
        val key = HallstatPrivacy.gridKey(lat, lon, approximatePrivacy)
        val now = System.currentTimeMillis()
        val cached = geocodeCache
        if (cached != null && cached.key == key && (now - cached.timestampMs) < GEOCODE_CACHE_TTL_MS) {
            return cached.result
        }
        val latStr = HallstatPrivacy.formatCoord(lat, approximatePrivacy)
        val lonStr = HallstatPrivacy.formatCoord(lon, approximatePrivacy)
        return try {
            val url = "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$latStr&longitude=$lonStr&localityLanguage=en"
            val obj = JSONObject(httpGet(url))
            val city = obj.optString("city").ifBlank { obj.optString("locality") }.ifBlank { "Current Location" }
            val state = obj.optString("principalSubdivision", "")
            val country = obj.optString("countryCode", "")
            val region = listOf(state, country).filter { it.isNotBlank() }.joinToString(", ")
            val result = city to region
            geocodeCache = GeocodeCacheEntry(key, result, now)
            result
        } catch (_: Exception) {
            "Current Location" to "$latStr, $lonStr"
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(ctx: Context): Location? {
        return try {
            val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                "fused",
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
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("User-Agent", "Hallstat/1.0-beta (https://medusko.com; support@medusko.com)")
        }
        // The body stream is consumed and closed by readBoundedUtf8. Skipping disconnect() on
        // success returns the socket to the keep-alive pool, so the ~15 HTTPS requests per weather
        // refresh reuse a handful of TLS sessions instead of a fresh handshake each.
        return try {
            val code = conn.responseCode
            val rawStream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (rawStream == null) throw IllegalStateException("Empty HTTP response ($code)")
            val decoded = if (conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) {
                GZIPInputStream(rawStream)
            } else {
                rawStream
            }
            val body = PowerwallClient.readBoundedUtf8(decoded, PowerwallClient.MAX_RESPONSE_CHARS)
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from weather service")
            }
            body
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
    }

    companion object {
        private const val GEOCODE_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        private const val IP_LOCATION_CACHE_TTL_MS = 60L * 60L * 1000L
        private val FMT_ISO_TIME_12: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        private val FMT_ISO_HOUR_12: DateTimeFormatter = DateTimeFormatter.ofPattern("h a", Locale.US)
        private val FMT_SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        fun parseNwsAlertsJson(rawJson: String): List<WeatherHazard> {
            val root = JSONObject(rawJson)
            val features = root.optJSONArray("features") ?: return emptyList()
            val list = mutableListOf<WeatherHazard>()
            for (i in 0 until features.length()) {
                val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
                val event = props.optString("event", "Weather Alert").ifBlank { "Weather Alert" }
                val rawSeverity = props.optString("severity", "Moderate")
                val severity = when (rawSeverity.lowercase(Locale.US)) {
                    "extreme" -> HazardSeverity.EXTREME
                    "severe" -> HazardSeverity.SEVERE
                    "moderate" -> HazardSeverity.MODERATE
                    else -> HazardSeverity.ADVISORY
                }
                val id = props.optString("id", "nws_$i")
                val headline = props.optString("headline", event).ifBlank { event }
                val description = props.optString("description", "").trim().take(2400)
                val instruction = props.optString("instruction", "").trim().take(1200)
                val rawExpires = props.optString("expires", "")
                val expires = if (rawExpires.length >= 16) rawExpires.substring(0, 16).replace("T", " ") else "Active"
                list.add(
                    WeatherHazard(
                        id = id,
                        event = event,
                        severity = severity,
                        headline = headline,
                        description = description,
                        instruction = instruction,
                        expires = expires,
                        source = "NOAA / NWS"
                    )
                )
            }
            return list
        }

        fun parseAirQualityJson(rawJson: String): AirQualitySnapshot? {
            return try {
                val current = JSONObject(rawJson).optJSONObject("current") ?: return null
                if (!current.has("us_aqi")) return null
                val aqi = current.optInt("us_aqi", 0)
                val pm25 = current.optDouble("pm2_5", 0.0)
                val pm10 = current.optDouble("pm10", 0.0)
                val category = when {
                    aqi <= 50 -> "Good"
                    aqi <= 100 -> "Moderate"
                    aqi <= 150 -> "Unhealthy for Sensitive"
                    aqi <= 200 -> "Unhealthy"
                    aqi <= 300 -> "Very Unhealthy"
                    else -> "Hazardous"
                }
                AirQualitySnapshot(
                    usAqi = aqi,
                    pm25 = pm25,
                    pm10 = pm10,
                    categoryLabel = category
                )
            } catch (_: Exception) {
                null
            }
        }

        fun deriveLocalWeatherHazards(
            locationId: String,
            weather: LocationWeather,
            existing: List<WeatherHazard>
        ): List<WeatherHazard> {
            val generated = mutableListOf<WeatherHazard>()
            fun hasSimilar(keyword: String) = existing.any { it.event.contains(keyword, ignoreCase = true) }

            when (weather.weatherCode) {
                95, 96, 99 -> if (!hasSimilar("thunder") && !hasSimilar("storm")) {
                    generated.add(
                        WeatherHazard(
                            id = "local_storm_$locationId",
                            event = "Thunderstorm Risk",
                            severity = HazardSeverity.SEVERE,
                            headline = "Active thunderstorm conditions reported",
                            description = "Current weather observations indicate thunderstorm or hail potential.",
                            instruction = "Avoid open areas and stay indoors until storms clear.",
                            expires = "Current conditions",
                            source = "Forecast Telemetry"
                        )
                    )
                }
                66, 67, 75, 85, 86 -> if (!hasSimilar("snow") && !hasSimilar("ice") && !hasSimilar("winter")) {
                    generated.add(
                        WeatherHazard(
                            id = "local_winter_$locationId",
                            event = "Winter Weather Risk",
                            severity = HazardSeverity.MODERATE,
                            headline = weather.conditionLabel,
                            description = "Heavy snow or freezing precipitation may create slippery roads and reduced visibility.",
                            instruction = "Use caution when traveling and check local road conditions.",
                            expires = "Current conditions",
                            source = "Forecast Telemetry"
                        )
                    )
                }
                65, 82 -> if (!hasSimilar("rain") && !hasSimilar("flood")) {
                    generated.add(
                        WeatherHazard(
                            id = "local_rain_$locationId",
                            event = "Heavy Rain Advisory",
                            severity = HazardSeverity.ADVISORY,
                            headline = "Heavy rain or downpours observed",
                            description = "Heavy precipitation may cause ponding on roads and lowered visibility.",
                            instruction = "Allow extra travel time and avoid flooded roadways.",
                            expires = "Current conditions",
                            source = "Forecast Telemetry"
                        )
                    )
                }
                45, 48 -> if (!hasSimilar("fog")) {
                    generated.add(
                        WeatherHazard(
                            id = "local_fog_$locationId",
                            event = "Dense Fog Notice",
                            severity = HazardSeverity.ADVISORY,
                            headline = "Foggy conditions with reduced visibility",
                            description = "Surface fog may limit visibility during morning or evening commutes.",
                            instruction = "Drive with low-beam headlights and increase following distance.",
                            expires = "Current conditions",
                            source = "Forecast Telemetry"
                        )
                    )
                }
            }

            if (weather.windSpeedMph >= 25.0 && !hasSimilar("wind")) {
                generated.add(
                    WeatherHazard(
                        id = "local_wind_$locationId",
                        event = "High Wind Advisory",
                        severity = HazardSeverity.ADVISORY,
                        headline = "Sustained winds at ${weather.windSpeedMph.toInt()} mph (${weather.windCardinal})",
                        description = "Strong winds may affect high-profile vehicles and loose outdoor items.",
                        instruction = "Secure outdoor furniture and use care while driving.",
                        expires = "Current conditions",
                        source = "Forecast Telemetry"
                    )
                )
            }
            if (weather.tempF >= 98.0 && !hasSimilar("heat")) {
                generated.add(
                    WeatherHazard(
                        id = "local_heat_$locationId",
                        event = "Heat Advisory",
                        severity = HazardSeverity.MODERATE,
                        headline = "High temperature near ${weather.tempF.toInt()}°F",
                        description = "Elevated heat increases the risk of dehydration and heat-related illness.",
                        instruction = "Stay hydrated and limit strenuous outdoor activity during peak afternoon hours.",
                        expires = "Current conditions",
                        source = "Forecast Telemetry"
                    )
                )
            } else if (weather.tempF <= 28.0 && !hasSimilar("freeze") && !hasSimilar("cold")) {
                generated.add(
                    WeatherHazard(
                        id = "local_freeze_$locationId",
                        event = "Freeze Notice",
                        severity = HazardSeverity.ADVISORY,
                        headline = "Sub-freezing temperature (${weather.tempF.toInt()}°F)",
                        description = "Below-freezing air temperatures may cause black ice and frost damage.",
                        instruction = "Protect sensitive plants, exposed pipes, and watch for icy surfaces.",
                        expires = "Current conditions",
                        source = "Forecast Telemetry"
                    )
                )
            }
            if (weather.uvIndex >= 8.0 && !hasSimilar("uv")) {
                generated.add(
                    WeatherHazard(
                        id = "local_uv_$locationId",
                        event = "High UV Exposure",
                        severity = HazardSeverity.ADVISORY,
                        headline = "Peak UV index ${weather.uvIndex.toInt()}",
                        description = "Very high ultraviolet radiation expected during midday hours.",
                        instruction = "Use broad-spectrum sunscreen, sunglasses, and seek shade between 10 AM and 4 PM.",
                        expires = "Today",
                        source = "Forecast Telemetry"
                    )
                )
            }
            return generated
        }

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
            val sunriseIso = dailySunrise?.optString(0, "").orEmpty()
            val sunsetIso = dailySunset?.optString(0, "").orEmpty()
            val sunrise = formatIsoTime(sunriseIso)
            val sunset = formatIsoTime(sunsetIso)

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
                            isNow = isNow,
                            isoTimestamp = iso
                        )
                    )
                }
            }

            val currentPrecip = hourlyItems.firstOrNull()?.precipProbPercent ?: todayPrecip

            val dailyItems = mutableListOf<DailyForecastItem>()
            if (dailyTimes != null && dailyTimes.length() > 1) {
                val count = minOf(dailyTimes.length(), 7)
                for (i in 1 until count) {
                    val dateStr = dailyTimes.optString(i, "")
                    val code = dailyCodes?.optInt(i, weatherCode) ?: weatherCode
                    dailyItems.add(
                        DailyForecastItem(
                            dayLabel = formatDayName(dateStr),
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

            val timezoneId = root.optString("timezone", "")
            val utcOffsetSeconds = if (root.has("utc_offset_seconds")) root.optInt("utc_offset_seconds", 0) else null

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
                isError = false,
                sunriseIso = sunriseIso,
                sunsetIso = sunsetIso,
                timezoneId = timezoneId,
                utcOffsetSeconds = utcOffsetSeconds
            )
        }

        private fun formatIsoTime(iso: String): String {
            if (iso.isBlank()) return "--"
            return try {
                LocalDateTime.parse(iso).format(FMT_ISO_TIME_12)
            } catch (_: Exception) {
                iso.substringAfter("T", iso).take(5)
            }
        }

        private fun formatIsoHour(iso: String): String {
            if (iso.isBlank()) return "--"
            return try {
                LocalDateTime.parse(iso).format(FMT_ISO_HOUR_12)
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
                LocalDate.parse(dateStr).format(FMT_SHORT_DATE)
            } catch (_: Exception) {
                dateStr
            }
        }
    }
}
