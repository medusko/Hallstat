package com.medusko.hallstat.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.medusko.hallstat.model.AirQualitySnapshot
import com.medusko.hallstat.model.AstronomyHelper
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HallstatPrivacy
import com.medusko.hallstat.model.HazardSeverity
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PollenSnapshot
import com.medusko.hallstat.model.PositionedTileBytes
import com.medusko.hallstat.model.PrecipitationMapData
import com.medusko.hallstat.model.RadarTimelineFrame
import com.medusko.hallstat.model.RegionalWeatherCell
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherHazard
import com.medusko.hallstat.model.WebMercatorProjection
import com.medusko.hallstat.model.WmoWeatherCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import kotlin.math.floor
import kotlin.math.roundToInt

class WeatherRepository(private val context: Context?) {

    private data class GeocodeCacheEntry(val key: String, val result: Pair<String, String>, val timestampMs: Long)
    private data class IpLocationCacheEntry(val slot: LocationSlot, val approximate: Boolean, val timestampMs: Long)

    @Volatile
    private var geocodeCache: GeocodeCacheEntry? = null

    /** IP geolocation is cached so the public IP is shared with geojs.io at most once per hour. */
    @Volatile
    private var ipLocationCache: IpLocationCacheEntry? = null

    private data class RadarTimelineCacheEntry(val frames: List<RadarTimelineFrame>, val fetchedMs: Long)

    @Volatile
    private var radarTimelineCache: RadarTimelineCacheEntry? = null
    @Volatile
    private var openMeteoCooldownUntilMs: Long = 0L
    /**
     * Raw PNG tile bytes, bounded by total bytes (LRU). Radar keys include the frame epoch, so the
     * previous count-based map filled with stale frames and then dropped everything at once.
     */
    private val tileByteCache = BoundedLruCache<String, ByteArray>(TILE_BYTE_CACHE_MAX_BYTES) { _, bytes ->
        bytes.size.toLong()
    }

    /** Last good forecast per rounded grid cell, capped so roaming locations cannot grow it forever. */
    private val lastGoodWeatherByGrid = BoundedLruCache<String, LocationWeather>(LAST_GOOD_WEATHER_MAX_ENTRIES)

    /** Releases tile memory in response to ComponentCallbacks2.onTrimMemory. */
    fun trimMemory(level: Int) {
        tileByteCache.trimToSize(
            BoundedLruCache.trimTargetFor(level, TILE_BYTE_CACHE_MAX_BYTES, keepHalfWhenHidden = true)
        )
    }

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
        val gridKey = HallstatPrivacy.gridKey(safeLat, safeLon, approximatePrivacy)
        val inUsBox = safeLat in 18.0..72.0 && safeLon in -172.0..-64.0
        try {
            coroutineScope {
                val forecastDeferred = async {
                    if (System.currentTimeMillis() < openMeteoCooldownUntilMs) {
                        null
                    } else {
                        try {
                            fetchOpenMeteo(slot.id, latStr, lonStr, "Open-Meteo")
                        } catch (e: Exception) {
                            if (e.message?.contains("429") == true) {
                                openMeteoCooldownUntilMs = System.currentTimeMillis() + OPEN_METEO_COOLDOWN_MS
                            }
                            null
                        }
                    }
                }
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
                        val aqiUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$latStr&longitude=$lonStr&current=us_aqi,pm2_5,pm10,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen&timezone=auto"
                        httpGet(aqiUrl)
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

                val rawAqiJson = aqiDeferred.await()
                val (aqiTzId, aqiUtcOffset) = parseTimezoneFromAqiJson(rawAqiJson)
                val base = forecastDeferred.await()
                    ?: fetchMetNorway(
                        locationId = slot.id,
                        latStr = latStr,
                        lonStr = lonStr,
                        latitude = safeLat,
                        longitude = safeLon,
                        timezoneIdHint = aqiTzId,
                        utcOffsetHint = aqiUtcOffset
                    )
                val hazards = alertsDeferred.await().toMutableList()
                val aqi = rawAqiJson?.let { parseAirQualityJson(it) }
                val pollen = parsePollenFromAirQualityOrEstimate(rawAqiJson, safeLat, base)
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
                val resolved = base.copy(
                    providerLabel = noaaLabel ?: base.providerLabel,
                    hazards = hazards,
                    airQuality = aqi,
                    latitude = safeLat,
                    pollen = pollen
                )
                lastGoodWeatherByGrid.put(gridKey, resolved)
                resolved
            }
        } catch (_: Exception) {
            lastGoodWeatherByGrid.get(gridKey)?.copy(locationId = slot.id)
                ?: buildAstronomicalOfflineFallback(slot.id, safeLat, safeLon)
        }
    }

    private fun fetchMetNorway(
        locationId: String,
        latStr: String,
        lonStr: String,
        latitude: Double,
        longitude: Double,
        timezoneIdHint: String,
        utcOffsetHint: Int?
    ): LocationWeather {
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=$latStr&lon=$lonStr"
        val raw = httpGet(url)
        return parseMetNorwayForecast(
            locationId = locationId,
            rawJson = raw,
            latitude = latitude,
            longitude = longitude,
            timezoneIdHint = timezoneIdHint,
            utcOffsetHint = utcOffsetHint,
            providerLabel = "MET Norway"
        )
    }

    private fun fetchOpenMeteo(
        locationId: String,
        latStr: String,
        lonStr: String,
        providerLabel: String
    ): LocationWeather {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latStr&longitude=$lonStr" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,precipitation,cloud_cover" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cloud_cover,shortwave_radiation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum,sunshine_duration" +
            "&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=mm&timezone=auto&forecast_days=8"
        val raw = httpGet(url)
        return parseOpenMeteoForecast(locationId, raw, providerLabel)
    }

    suspend fun fetchPrecipitationMapData(
        slot: LocationSlot,
        isDarkStyle: Boolean,
        approximatePrivacy: Boolean = true,
        force: Boolean = false,
        centerLatOverride: Double? = null,
        centerLonOverride: Double? = null,
        displayZoom: Double = HallstatDefaults.DEFAULT_MAP_ZOOM,
        preloadRadarLoop: Boolean = true,
        activeWeather: LocationWeather? = null
    ): PrecipitationMapData = withContext(Dispatchers.IO) {
        val cityLat = HallstatPrivacy.roundCoord(slot.latitude, approximatePrivacy)
        val cityLon = HallstatPrivacy.roundCoord(slot.longitude, approximatePrivacy)
        val viewLat = (centerLatOverride ?: cityLat).coerceIn(-82.0, 82.0)
        val viewLon = (((centerLonOverride ?: cityLon) + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        val clampedDisplayZoom = displayZoom.coerceIn(4.0, 10.0)
        val baseZoom = floor(clampedDisplayZoom).toInt().coerceIn(4, 10)
        val radarZoom = baseZoom.coerceAtMost(7) // RainViewer free API supports up to z=7

        val centerTileX = floor(WebMercatorProjection.lonToTileX(viewLon, baseZoom)).toInt()
        val centerTileY = floor(WebMercatorProjection.latToTileY(viewLat, baseZoom)).toInt()
        val radarCenterX = floor(WebMercatorProjection.lonToTileX(viewLon, radarZoom)).toInt()
        val radarCenterY = floor(WebMercatorProjection.latToTileY(viewLat, radarZoom)).toInt()

        val gridSize = 5
        val gridLatCenter = HallstatPrivacy.roundCoord(viewLat, approximatePrivacy)
        val gridLonCenter = HallstatPrivacy.roundCoord(viewLon, approximatePrivacy)
        val stepScale = (64.0 / (1 shl baseZoom).toDouble()).coerceIn(0.20, 3.0)
        val gridCoords = buildRegionalGridCoords(
            centerLat = gridLatCenter,
            centerLon = gridLonCenter,
            gridSize = gridSize,
            approximatePrivacy = approximatePrivacy,
            stepScale = stepScale
        )
        val synthesizedCells = synthesizeRegionalCells(
            coords = gridCoords,
            weather = activeWeather ?: lastGoodWeatherByGrid.get(HallstatPrivacy.gridKey(cityLat, cityLon, approximatePrivacy))
        )

        coroutineScope {
            val gridTask = async { synthesizedCells }

            val radarFramesTask = async { fetchRadarTimelineFrames(force) }

            val offsets3x3 = listOf(
                -1 to -1, 0 to -1, 1 to -1,
                -1 to 0, 0 to 0, 1 to 0,
                -1 to 1, 0 to 1, 1 to 1
            )

            val baseTilesTask = offsets3x3.map { (dx, dy) ->
                async {
                    val tx = WebMercatorProjection.wrapTileX(centerTileX + dx, baseZoom)
                    val ty = WebMercatorProjection.clampTileY(centerTileY + dy, baseZoom)
                    val styleKey = if (isDarkStyle) "esri_dark" else "osm_light"
                    val cacheKey = "base:$styleKey:$baseZoom:$tx:$ty"
                    val primaryUrl = if (isDarkStyle) {
                        "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$baseZoom/$ty/$tx"
                    } else {
                        "https://tile.openstreetmap.org/$baseZoom/$tx/$ty.png"
                    }
                    // Fallback key includes the style: dark and light fall back to different providers
                    val fallbackKey = "base:fallback:$styleKey:$baseZoom:$tx:$ty"
                    fetchCachedTileBytes(cacheKey, primaryUrl)
                        ?.let { PositionedTileBytes(baseZoom, centerTileX + dx, ty, it, cacheKey) }
                        ?: fetchCachedTileBytes(
                            fallbackKey,
                            if (isDarkStyle) "https://tile.openstreetmap.org/$baseZoom/$tx/$ty.png"
                            else "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/$baseZoom/$ty/$tx"
                        )?.let { PositionedTileBytes(baseZoom, centerTileX + dx, ty, it, fallbackKey) }
                }
            }

            val labelTilesTask = if (isDarkStyle) {
                offsets3x3.map { (dx, dy) ->
                    async {
                        val tx = WebMercatorProjection.wrapTileX(centerTileX + dx, baseZoom)
                        val ty = WebMercatorProjection.clampTileY(centerTileY + dy, baseZoom)
                        val cacheKey = "ref:esri_dark:$baseZoom:$tx:$ty"
                        val url = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/$baseZoom/$ty/$tx"
                        fetchCachedTileBytes(cacheKey, url)?.let { PositionedTileBytes(baseZoom, centerTileX + dx, ty, it, cacheKey) }
                    }
                }
            } else {
                emptyList()
            }

            val allFrames = radarFramesTask.await()
            val selectedFrames = if (preloadRadarLoop) allFrames.takeLast(8) else allFrames.takeLast(1)
            val radarByEpoch = ConcurrentHashMap<Long, List<PositionedTileBytes>>()
            selectedFrames.map { frame ->
                async {
                    val frameTiles = offsets3x3.map { (dx, dy) ->
                        async {
                            val tx = WebMercatorProjection.wrapTileX(radarCenterX + dx, radarZoom)
                            val ty = WebMercatorProjection.clampTileY(radarCenterY + dy, radarZoom)
                            val cacheKey = "radar:${frame.epochSec}:$radarZoom:$tx:$ty"
                            val url = "${frame.baseUrl}/256/$radarZoom/$tx/$ty/2/1_1.png"
                            fetchCachedTileBytes(cacheKey, url)?.let {
                                PositionedTileBytes(radarZoom, radarCenterX + dx, ty, it, cacheKey)
                            }
                        }
                    }.awaitAll().filterNotNull()
                    radarByEpoch[frame.epochSec] = frameTiles
                }
            }.awaitAll()

            val latestEpoch = selectedFrames.lastOrNull()?.epochSec
            PrecipitationMapData(
                centerLat = viewLat,
                centerLon = viewLon,
                cityLat = cityLat,
                cityLon = cityLon,
                zoom = baseZoom,
                displayZoom = clampedDisplayZoom,
                radarZoom = radarZoom,
                gridSize = gridSize,
                cells = gridTask.await(),
                baseTiles = baseTilesTask.awaitAll().filterNotNull(),
                labelTiles = labelTilesTask.awaitAll().filterNotNull(),
                radarFrames = selectedFrames,
                radarTilesByEpoch = radarByEpoch.toMap(),
                radarTimestampSec = latestEpoch,
                isDarkStyle = isDarkStyle,
                fetchedEpochMs = System.currentTimeMillis()
            )
        }
    }

    private fun fetchRadarTimelineFrames(force: Boolean): List<RadarTimelineFrame> {
        val now = System.currentTimeMillis()
        val cached = radarTimelineCache
        if (!force && cached != null && (now - cached.fetchedMs) < MAP_CACHE_TTL_MS) {
            return cached.frames
        }
        return try {
            val raw = httpGet("https://api.rainviewer.com/public/weather-maps.json")
            val parsed = parseRainViewerTimelineFrames(raw)
            if (parsed.isEmpty()) return cached?.frames.orEmpty()
            radarTimelineCache = RadarTimelineCacheEntry(parsed, now)
            parsed
        } catch (_: Exception) {
            cached?.frames.orEmpty()
        }
    }

    private fun fetchCachedTileBytes(cacheKey: String, urlStr: String): ByteArray? {
        tileByteCache.get(cacheKey)?.let { return it }
        return try {
            val bytes = httpGetBytes(urlStr, MAX_TILE_BYTES)
            if (bytes.isNotEmpty()) {
                tileByteCache.put(cacheKey, bytes)
                bytes
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGetBytes(urlStr: String, maxBytes: Int): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            useCaches = true
            setRequestProperty("Accept", "image/png,image/*;q=0.8")
            setRequestProperty("User-Agent", "Hallstat/1.0 (https://medusko.com; support@medusko.com)")
        }
        return try {
            val code = conn.responseCode
            val stream: InputStream? = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null || code !in 200..299) {
                stream?.close()
                throw IllegalStateException("HTTP $code for map tile")
            }
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IllegalStateException("Map tile exceeded max size")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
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
        private const val MAP_CACHE_TTL_MS = 10L * 60L * 1000L
        private const val OPEN_METEO_COOLDOWN_MS = 15L * 60L * 1000L
        private const val MAX_TILE_BYTES = 256 * 1024
        /** Roughly 3-4 full viewports of base, label, and 8-frame radar tiles. */
        private const val TILE_BYTE_CACHE_MAX_BYTES = 8L * 1024 * 1024
        private const val LAST_GOOD_WEATHER_MAX_ENTRIES = 16L

        fun synthesizeRegionalCells(
            coords: List<GridCoordSpec>,
            weather: LocationWeather?
        ): List<RegionalWeatherCell> {
            if (weather == null) return emptyList()
            val baseCloud = weather.cloudCoverPercent.coerceIn(0, 100)
            val basePrecip = weather.currentPrecipMm.coerceAtLeast(0.0)
            val baseWind = weather.windSpeedMph.coerceAtLeast(0.0)
            val baseDir = ((weather.windDirectionDeg % 360) + 360) % 360
            return coords.map { spec ->
                val dRow = spec.row - 2
                val dCol = spec.col - 2
                val cloudAdj = (baseCloud + dRow * 3 - dCol * 2).coerceIn(0, 100)
                val windAdj = (baseWind * (1.0 + (dCol - dRow) * 0.04)).coerceAtLeast(0.0)
                val dirAdj = ((baseDir + dRow * 4 - dCol * 3) % 360 + 360) % 360
                RegionalWeatherCell(
                    row = spec.row,
                    col = spec.col,
                    latitude = spec.third,
                    longitude = spec.fourth,
                    cloudCoverPercent = cloudAdj,
                    precipitationMm = basePrecip,
                    windSpeedMph = windAdj,
                    windDirectionDeg = dirAdj
                )
            }
        }

        private fun parseTimezoneFromAqiJson(rawJson: String?): Pair<String, Int?> {
            if (rawJson.isNullOrBlank()) return "" to null
            return try {
                val obj = JSONObject(rawJson)
                val tz = obj.optString("timezone", "")
                val off = if (obj.has("utc_offset_seconds")) obj.optInt("utc_offset_seconds", 0) else null
                tz to off
            } catch (_: Exception) {
                "" to null
            }
        }

        fun metSymbolToWmoCode(symbol: String): Int {
            val base = symbol.lowercase(Locale.US)
                .substringBefore('_')
            return when {
                base.contains("thunder") -> 95
                base == "clearsky" -> 0
                base == "fair" -> 1
                base == "partlycloudy" -> 2
                base == "cloudy" -> 3
                base == "fog" -> 45
                base.contains("sleet") -> 67
                base == "heavysnow" || base == "heavysnowshowers" -> 75
                base == "lightsnow" || base == "lightsnowshowers" -> 71
                base.contains("snow") -> 73
                base == "heavyrain" -> 65
                base == "heavyrainshowers" -> 82
                base == "lightrainshowers" || base == "rainshowers" -> 80
                base == "lightrain" -> 61
                base.contains("rain") -> 63
                else -> 2
            }
        }

        fun parseMetNorwayForecast(
            locationId: String,
            rawJson: String,
            latitude: Double,
            longitude: Double,
            timezoneIdHint: String = "",
            utcOffsetHint: Int? = null,
            providerLabel: String = "MET Norway",
            nowEpochMs: Long = System.currentTimeMillis()
        ): LocationWeather {
            val root = JSONObject(rawJson)
            val timeseries = root.getJSONObject("properties").getJSONArray("timeseries")
            if (timeseries.length() == 0) throw IllegalStateException("Empty MET Norway timeseries")

            val estOffsetSec = utcOffsetHint ?: ((longitude / 15.0).roundToInt().coerceIn(-12, 14) * 3600)
            val zone: ZoneId = try {
                if (timezoneIdHint.isNotBlank()) ZoneId.of(timezoneIdHint)
                else ZoneOffset.ofTotalSeconds(estOffsetSec.coerceIn(-64800, 64800))
            } catch (_: Exception) {
                ZoneOffset.ofTotalSeconds(estOffsetSec.coerceIn(-64800, 64800))
            }
            val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
            val resolvedOffsetSec = utcOffsetHint ?: nowZdt.offset.totalSeconds
            val todayDate = nowZdt.toLocalDate()
            val todayDateStr = todayDate.toString()
            val dayOfYear = todayDate.dayOfYear
            val curHour = nowZdt.hour

            val (srMins, ssMins) = AstronomyHelper.estimateSunriseSunsetMinutes(
                latitude = latitude,
                longitude = longitude,
                dayOfYear = dayOfYear,
                utcOffsetSeconds = resolvedOffsetSec
            )
            val sunriseIso = String.format(Locale.US, "%sT%02d:%02d", todayDateStr, srMins / 60, srMins % 60)
            val sunsetIso = String.format(Locale.US, "%sT%02d:%02d", todayDateStr, ssMins / 60, ssMins % 60)

            data class MetPoint(
                val localZdt: java.time.ZonedDateTime,
                val tempF: Double,
                val feelsF: Double,
                val humidity: Int,
                val windMph: Double,
                val windGustMph: Double,
                val windDeg: Int,
                val cloudPct: Int,
                val fogPct: Double,
                val uvClear: Double,
                val precipMm: Double,
                val precipProb: Int,
                val wmoCode: Int,
                val min6hF: Double?,
                val max6hF: Double?
            )

            val points = ArrayList<MetPoint>(timeseries.length())
            for (i in 0 until timeseries.length()) {
                val entry = timeseries.optJSONObject(i) ?: continue
                val timeStr = entry.optString("time", "")
                val inst = try { Instant.parse(timeStr) } catch (_: Exception) { continue }
                val localZdt = inst.atZone(zone)
                val dataObj = entry.optJSONObject("data") ?: continue
                val details = dataObj.optJSONObject("instant")?.optJSONObject("details") ?: continue

                val tempC = details.optDouble("air_temperature", 15.0)
                val tempF = tempC * 9.0 / 5.0 + 32.0
                val feelsC = details.optDouble("apparent_air_temperature", tempC)
                val feelsF = if (feelsC.isNaN()) tempF else (feelsC * 9.0 / 5.0 + 32.0)
                val hum = details.optDouble("relative_humidity", 55.0).roundToInt().coerceIn(0, 100)
                val windMs = details.optDouble("wind_speed", 0.0).let { if (it.isNaN()) 0.0 else it.coerceAtLeast(0.0) }
                val windMph = windMs * 2.23694
                val gustMs = details.optDouble("wind_speed_of_gust", Double.NaN)
                val gustMph = if (!gustMs.isNaN() && gustMs > 0.0) maxOf(windMph, gustMs * 2.23694) else windMph * 1.42
                val windDeg = ((details.optDouble("wind_from_direction", 0.0).roundToInt() % 360) + 360) % 360
                val cloudPct = details.optDouble("cloud_area_fraction", 25.0).roundToInt().coerceIn(0, 100)
                val fogPct = details.optDouble("fog_area_fraction", 0.0).let { if (it.isNaN()) 0.0 else it.coerceIn(0.0, 100.0) }
                val uvClear = details.optDouble("ultraviolet_index_clear_sky", 0.0).let { if (it.isNaN()) 0.0 else it.coerceAtLeast(0.0) }

                val n1 = dataObj.optJSONObject("next_1_hours")
                val n6 = dataObj.optJSONObject("next_6_hours")
                val n12 = dataObj.optJSONObject("next_12_hours")
                val sym = n1?.optJSONObject("summary")?.optString("symbol_code", "")
                    ?.takeIf { it.isNotBlank() }
                    ?: n6?.optJSONObject("summary")?.optString("symbol_code", "")?.takeIf { it.isNotBlank() }
                    ?: n12?.optJSONObject("summary")?.optString("symbol_code", "")
                    ?: "partlycloudy_day"
                val wmoCode = metSymbolToWmoCode(sym)

                val n1Det = n1?.optJSONObject("details")
                val n6Det = n6?.optJSONObject("details")
                val precipMm = when {
                    n1Det != null && n1Det.has("precipitation_amount") -> n1Det.optDouble("precipitation_amount", 0.0).coerceAtLeast(0.0)
                    n6Det != null && n6Det.has("precipitation_amount") -> (n6Det.optDouble("precipitation_amount", 0.0) / 6.0).coerceAtLeast(0.0)
                    else -> 0.0
                }
                val explicitProb = n1Det?.optDouble("probability_of_precipitation", Double.NaN)
                    ?.takeIf { !it.isNaN() }
                    ?: n6Det?.optDouble("probability_of_precipitation", Double.NaN)?.takeIf { !it.isNaN() }
                val precipProb = when {
                    explicitProb != null -> explicitProb.roundToInt().coerceIn(0, 100)
                    precipMm >= 2.5 -> 90
                    precipMm >= 0.8 -> 75
                    precipMm >= 0.15 -> 55
                    precipMm > 0.01 || WmoWeatherCodes.isPrecipitationCode(wmoCode) -> 38
                    else -> 0
                }
                val min6hF = n6Det?.optDouble("air_temperature_min", Double.NaN)?.takeIf { !it.isNaN() }?.let { it * 9.0 / 5.0 + 32.0 }
                val max6hF = n6Det?.optDouble("air_temperature_max", Double.NaN)?.takeIf { !it.isNaN() }?.let { it * 9.0 / 5.0 + 32.0 }

                points.add(
                    MetPoint(
                        localZdt = localZdt,
                        tempF = tempF,
                        feelsF = feelsF,
                        humidity = hum,
                        windMph = windMph,
                        windGustMph = gustMph,
                        windDeg = windDeg,
                        cloudPct = cloudPct,
                        fogPct = fogPct,
                        uvClear = uvClear,
                        precipMm = precipMm,
                        precipProb = precipProb,
                        wmoCode = wmoCode,
                        min6hF = min6hF,
                        max6hF = max6hF
                    )
                )
            }

            if (points.isEmpty()) throw IllegalStateException("No valid MET Norway points")

            val startIdx = points.indexOfFirst {
                !it.localZdt.toInstant().isBefore(Instant.ofEpochMilli(nowEpochMs - 3_500_000L))
            }.coerceAtLeast(0)
            val cur = points[startIdx]

            val hourlyItems = ArrayList<HourlyForecastItem>(18)
            for (i in startIdx until minOf(startIdx + 18, points.size)) {
                val p = points[i]
                val isoLocal = String.format(
                    Locale.US,
                    "%sT%02d:00",
                    p.localZdt.toLocalDate().toString(),
                    p.localZdt.hour
                )
                val midMins = p.localZdt.hour * 60.0 - 30.0
                val solWm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                    latitude = latitude,
                    longitude = longitude,
                    dayOfYear = p.localZdt.dayOfYear,
                    utcOffsetSeconds = resolvedOffsetSec,
                    localMinutesOfDay = midMins,
                    cloudCoverPercent = p.cloudPct
                )
                val isNow = (i == startIdx)
                hourlyItems.add(
                    HourlyForecastItem(
                        timeLabel = if (isNow) "Now" else formatIsoHour(isoLocal),
                        tempF = p.tempF,
                        weatherCode = p.wmoCode,
                        condition = WmoWeatherCodes.shortLabelFor(p.wmoCode),
                        precipProbPercent = p.precipProb,
                        isNow = isNow,
                        isoTimestamp = isoLocal,
                        precipitationMm = p.precipMm,
                        cloudCoverPercent = p.cloudPct,
                        shortwaveRadiationWm2 = solWm2,
                        isPast = false
                    )
                )
            }

            val todayByHour = points.filter { it.localZdt.toLocalDate() == todayDate }.associateBy { it.localZdt.hour }
            val todayTimeline = ArrayList<HourlyForecastItem>(24)
            var sunshineSec = 0.0
            for (hr in 0..23) {
                val p = todayByHour[hr]
                val cloud = p?.cloudPct ?: cur.cloudPct
                val code = p?.wmoCode ?: cur.wmoCode
                val tF = p?.tempF ?: cur.tempF
                val mm = p?.precipMm ?: 0.0
                val prob = p?.precipProb ?: 0
                val isoLocal = String.format(Locale.US, "%sT%02d:00", todayDateStr, hr)
                val solWm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                    latitude = latitude,
                    longitude = longitude,
                    dayOfYear = dayOfYear,
                    utcOffsetSeconds = resolvedOffsetSec,
                    localMinutesOfDay = hr * 60.0 - 30.0,
                    cloudCoverPercent = cloud
                )
                if (solWm2 >= 120.0) {
                    sunshineSec += 3600.0 * (1.0 - (cloud / 100.0) * 0.78).coerceIn(0.15, 1.0)
                }
                val isNow = (hr == curHour)
                todayTimeline.add(
                    HourlyForecastItem(
                        timeLabel = if (isNow) "Now" else formatIsoHour(isoLocal),
                        tempF = tF,
                        weatherCode = code,
                        condition = WmoWeatherCodes.shortLabelFor(code),
                        precipProbPercent = prob,
                        isNow = isNow,
                        isoTimestamp = isoLocal,
                        precipitationMm = mm,
                        cloudCoverPercent = cloud,
                        shortwaveRadiationWm2 = solWm2,
                        isPast = hr < curHour
                    )
                )
            }

            val todayPts = points.filter { it.localZdt.toLocalDate() == todayDate }.ifEmpty { listOf(cur) }
            val todayHigh = maxOf(
                todayPts.maxOf { it.tempF },
                todayPts.mapNotNull { it.max6hF }.maxOrNull() ?: cur.tempF
            )
            val todayLow = minOf(
                todayPts.minOf { it.tempF },
                todayPts.mapNotNull { it.min6hF }.minOrNull() ?: cur.tempF
            )
            val todayUv = todayPts.maxOf {
                val cf = it.cloudPct / 100.0
                (it.uvClear * (1.0 - 0.65 * cf * cf)).coerceAtLeast(0.0)
            }
            val todayPrecipSum = todayTimeline.sumOf { it.precipitationMm }
            val todayPrecipProbMax = todayTimeline.maxOfOrNull { it.precipProbPercent } ?: cur.precipProb

            val visibilityMeters = when {
                cur.fogPct >= 50.0 -> 1200.0
                cur.fogPct >= 20.0 -> 4800.0
                cur.precipMm >= 4.0 -> 6400.0
                cur.precipMm >= 0.8 -> 11200.0
                else -> 16093.0
            }

            val futureByDate = points
                .filter { it.localZdt.toLocalDate().isAfter(todayDate) }
                .groupBy { it.localZdt.toLocalDate() }
                .toSortedMap()

            val dailyItems = ArrayList<DailyForecastItem>(6)
            for ((date, dayPts) in futureByDate.entries.take(6)) {
                val hi = maxOf(
                    dayPts.maxOf { it.tempF },
                    dayPts.mapNotNull { it.max6hF }.maxOrNull() ?: dayPts.maxOf { it.tempF }
                )
                val lo = minOf(
                    dayPts.minOf { it.tempF },
                    dayPts.mapNotNull { it.min6hF }.minOrNull() ?: dayPts.minOf { it.tempF }
                )
                val middayPt = dayPts.minByOrNull { kotlin.math.abs(it.localZdt.hour - 13) } ?: dayPts.first()
                val domCode = dayPts.maxByOrNull { if (WmoWeatherCodes.isPrecipitationCode(it.wmoCode)) 100 + it.wmoCode else 0 }
                    ?.takeIf { WmoWeatherCodes.isPrecipitationCode(it.wmoCode) }?.wmoCode
                    ?: middayPt.wmoCode
                val maxProb = dayPts.maxOf { it.precipProb }
                val dateStr = date.toString()
                dailyItems.add(
                    DailyForecastItem(
                        dayLabel = formatDayName(dateStr),
                        dateLabel = formatShortDate(dateStr),
                        weatherCode = domCode,
                        condition = WmoWeatherCodes.shortLabelFor(domCode),
                        lowF = lo,
                        highF = hi,
                        precipProbPercent = maxProb
                    )
                )
            }

            return LocationWeather(
                locationId = locationId,
                tempF = cur.tempF,
                feelsLikeF = cur.feelsF,
                highF = todayHigh,
                lowF = todayLow,
                humidityPercent = cur.humidity,
                windSpeedMph = cur.windMph,
                windCardinal = WmoWeatherCodes.cardinalFromDegrees(cur.windDeg),
                uvIndex = todayUv,
                precipProbPercent = cur.precipProb,
                weatherCode = cur.wmoCode,
                conditionLabel = WmoWeatherCodes.labelFor(cur.wmoCode),
                sunrise = formatIsoTime(sunriseIso),
                sunset = formatIsoTime(sunsetIso),
                providerLabel = providerLabel,
                updatedEpochMs = nowEpochMs,
                hourlyRestOfDay = hourlyItems,
                dailyForecast = dailyItems,
                isError = false,
                sunriseIso = sunriseIso,
                sunsetIso = sunsetIso,
                timezoneId = timezoneIdHint,
                utcOffsetSeconds = resolvedOffsetSec,
                currentPrecipMm = cur.precipMm,
                cloudCoverPercent = cur.cloudPct,
                todayPrecipSumMm = todayPrecipSum,
                todayPrecipProbMax = todayPrecipProbMax,
                todayTimeline = todayTimeline,
                windDirectionDeg = cur.windDeg,
                windGustsMph = cur.windGustMph,
                visibilityMeters = visibilityMeters,
                sunshineDurationSec = sunshineSec
            )
        }

        private fun buildAstronomicalOfflineFallback(
            locationId: String,
            latitude: Double,
            longitude: Double,
            nowEpochMs: Long = System.currentTimeMillis()
        ): LocationWeather {
            val estOffsetSec = (longitude / 15.0).roundToInt().coerceIn(-12, 14) * 3600
            val zone = ZoneOffset.ofTotalSeconds(estOffsetSec)
            val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
            val dateStr = zdt.toLocalDate().toString()
            val doy = zdt.dayOfYear
            val curHr = zdt.hour
            val (srMins, ssMins) = AstronomyHelper.estimateSunriseSunsetMinutes(latitude, longitude, doy, estOffsetSec)
            val srIso = String.format(Locale.US, "%sT%02d:%02d", dateStr, srMins / 60, srMins % 60)
            val ssIso = String.format(Locale.US, "%sT%02d:%02d", dateStr, ssMins / 60, ssMins % 60)
            val timeline = (0..23).map { hr ->
                val iso = String.format(Locale.US, "%sT%02d:00", dateStr, hr)
                val wm2 = AstronomyHelper.estimateSolarIrradianceWm2(latitude, longitude, doy, estOffsetSec, hr * 60.0 - 30.0, 25)
                HourlyForecastItem(
                    timeLabel = if (hr == curHr) "Now" else formatIsoHour(iso),
                    tempF = 62.0,
                    weatherCode = 2,
                    condition = "Cloudy",
                    precipProbPercent = 0,
                    isNow = hr == curHr,
                    isoTimestamp = iso,
                    cloudCoverPercent = 25,
                    shortwaveRadiationWm2 = wm2,
                    isPast = hr < curHr
                )
            }
            return LocationWeather(
                locationId = locationId,
                tempF = 62.0,
                feelsLikeF = 61.0,
                highF = 67.0,
                lowF = 48.0,
                humidityPercent = 58,
                windSpeedMph = 7.0,
                windCardinal = "NW",
                uvIndex = 3.0,
                precipProbPercent = 0,
                weatherCode = 2,
                conditionLabel = "Offline",
                sunrise = formatIsoTime(srIso),
                sunset = formatIsoTime(ssIso),
                providerLabel = "Cached / Offline",
                updatedEpochMs = nowEpochMs,
                hourlyRestOfDay = emptyList(),
                dailyForecast = emptyList(),
                isError = true,
                sunriseIso = srIso,
                sunsetIso = ssIso,
                utcOffsetSeconds = estOffsetSec,
                latitude = latitude,
                todayTimeline = timeline,
                sunshineDurationSec = ((ssMins - srMins).coerceAtLeast(0) * 45.0)
            )
        }

        data class GridCoordSpec(val row: Int, val col: Int, val third: Double, val fourth: Double)

        fun buildRegionalGridCoords(
            centerLat: Double,
            centerLon: Double,
            gridSize: Int = 5,
            approximatePrivacy: Boolean = true,
            stepScale: Double = 1.0
        ): List<GridCoordSpec> {
            val half = gridSize / 2
            val latStep = 1.0 * stepScale
            val lonStep = 1.25 * stepScale
            val list = ArrayList<GridCoordSpec>(gridSize * gridSize)
            for (r in 0 until gridSize) {
                val lat = (centerLat + (half - r) * latStep).coerceIn(-84.0, 84.0)
                for (c in 0 until gridSize) {
                    var lon = centerLon + (c - half) * lonStep
                    if (lon > 180.0) lon -= 360.0
                    if (lon < -180.0) lon += 360.0
                    list.add(
                        GridCoordSpec(
                            row = r,
                            col = c,
                            third = HallstatPrivacy.roundCoord(lat, approximatePrivacy),
                            fourth = HallstatPrivacy.roundCoord(lon, approximatePrivacy)
                        )
                    )
                }
            }
            return list
        }

        fun parseRegionalGridJson(rawJson: String, coords: List<GridCoordSpec>): List<RegionalWeatherCell> {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return emptyList()
            val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().put(JSONObject(trimmed))
            val out = ArrayList<RegionalWeatherCell>(coords.size)
            val count = minOf(arr.length(), coords.size)
            for (i in 0 until count) {
                val cur = arr.optJSONObject(i)?.optJSONObject("current") ?: continue
                val spec = coords[i]
                val rawWindSpd = cur.optDouble("wind_speed_10m", 0.0)
                val rawWindDir = cur.optInt("wind_direction_10m", 0)
                out.add(
                    RegionalWeatherCell(
                        row = spec.row,
                        col = spec.col,
                        latitude = spec.third,
                        longitude = spec.fourth,
                        cloudCoverPercent = cur.optInt("cloud_cover", 0).coerceIn(0, 100),
                        precipitationMm = cur.optDouble("precipitation", 0.0).coerceAtLeast(0.0),
                        windSpeedMph = if (rawWindSpd.isNaN()) 0.0 else rawWindSpd.coerceAtLeast(0.0),
                        windDirectionDeg = ((rawWindDir % 360) + 360) % 360
                    )
                )
            }
            return out
        }

        fun parseRainViewerTimelineFrames(rawJson: String): List<RadarTimelineFrame> {
            return try {
                val root = JSONObject(rawJson)
                val host = root.optString("host", "https://tilecache.rainviewer.com").trimEnd('/')
                if (!host.startsWith("https://")) return emptyList()
                val radar = root.optJSONObject("radar") ?: return emptyList()
                val out = mutableListOf<RadarTimelineFrame>()
                val past = radar.optJSONArray("past")
                if (past != null) {
                    for (i in 0 until past.length()) {
                        val item = past.optJSONObject(i) ?: continue
                        val path = item.optString("path", "")
                        val time = item.optLong("time", 0L)
                        if (path.isNotBlank() && time > 0L) {
                            out.add(RadarTimelineFrame(time, "$host$path", isNowcast = false))
                        }
                    }
                }
                val nowcast = radar.optJSONArray("nowcast")
                if (nowcast != null) {
                    for (i in 0 until nowcast.length()) {
                        val item = nowcast.optJSONObject(i) ?: continue
                        val path = item.optString("path", "")
                        val time = item.optLong("time", 0L)
                        if (path.isNotBlank() && time > 0L) {
                            out.add(RadarTimelineFrame(time, "$host$path", isNowcast = true))
                        }
                    }
                }
                out
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun parseRainViewerRadarFrame(rawJson: String): Pair<String, Long>? {
            val frames = parseRainViewerTimelineFrames(rawJson)
            val latestPast = frames.lastOrNull { !it.isNowcast } ?: frames.lastOrNull() ?: return null
            return latestPast.baseUrl to latestPast.epochSec
        }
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

        fun parsePollenFromAirQualityOrEstimate(
            rawAqiJson: String?,
            latitude: Double,
            weather: LocationWeather
        ): PollenSnapshot {
            fun readNullable(obj: JSONObject?, key: String): Double? {
                if (obj == null || !obj.has(key) || obj.isNull(key)) return null
                val v = obj.optDouble(key, Double.NaN)
                return if (v.isNaN()) null else v
            }
            val current = try {
                rawAqiJson?.let { JSONObject(it).optJSONObject("current") }
            } catch (_: Exception) {
                null
            }
            val doy = try {
                LocalDate.now(weather.resolvedZoneId()).dayOfYear
            } catch (_: Exception) {
                LocalDate.now().dayOfYear
            }
            return PollenSnapshot.fromMeasuredOrEstimate(
                alder = readNullable(current, "alder_pollen"),
                birch = readNullable(current, "birch_pollen"),
                grass = readNullable(current, "grass_pollen"),
                mugwort = readNullable(current, "mugwort_pollen"),
                olive = readNullable(current, "olive_pollen"),
                ragweed = readNullable(current, "ragweed_pollen"),
                latitude = latitude,
                dayOfYear = doy,
                tempF = weather.tempF,
                humidityPercent = weather.humidityPercent,
                windSpeedMph = weather.windSpeedMph,
                precipMm = weather.currentPrecipMm,
                weatherCode = weather.weatherCode
            )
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
            val windGustsRaw = current.optDouble("wind_gusts_10m", windMph)
            val windGustsMph = if (windGustsRaw.isNaN()) windMph else maxOf(windMph, windGustsRaw)
            val visRaw = current.optDouble("visibility", 16093.0)
            val visibilityMeters = if (visRaw.isNaN()) 16093.0 else visRaw.coerceAtLeast(0.0)
            val windDeg = current.optInt("wind_direction_10m", 0)
            val currentTimeIso = current.optString("time", "")
            val currentPrecipMm = current.optDouble("precipitation", 0.0).coerceAtLeast(0.0)
            val currentCloudCover = current.optInt("cloud_cover", 0).coerceIn(0, 100)

            val dailyTimes = daily?.optJSONArray("time")
            val dailyCodes = daily?.optJSONArray("weather_code")
            val dailyMax = daily?.optJSONArray("temperature_2m_max")
            val dailyMin = daily?.optJSONArray("temperature_2m_min")
            val dailyPrecip = daily?.optJSONArray("precipitation_probability_max")
            val dailyPrecipSum = daily?.optJSONArray("precipitation_sum")
            val dailySunshine = daily?.optJSONArray("sunshine_duration")
            val dailyUv = daily?.optJSONArray("uv_index_max")
            val dailySunrise = daily?.optJSONArray("sunrise")
            val dailySunset = daily?.optJSONArray("sunset")

            val todayHigh = dailyMax?.optDouble(0, tempF + 5.0) ?: (tempF + 5.0)
            val todayLow = dailyMin?.optDouble(0, tempF - 5.0) ?: (tempF - 5.0)
            val todayUv = dailyUv?.optDouble(0, 0.0) ?: 0.0
            val todayPrecip = dailyPrecip?.optInt(0, 0) ?: 0
            val todayPrecipSumMm = (dailyPrecipSum?.optDouble(0, 0.0) ?: 0.0).coerceAtLeast(0.0)
            val todaySunshineRaw = dailySunshine?.optDouble(0, 0.0) ?: 0.0
            val todaySunshineSec = if (todaySunshineRaw.isNaN()) 0.0 else todaySunshineRaw.coerceAtLeast(0.0)
            val sunriseIso = dailySunrise?.optString(0, "").orEmpty()
            val sunsetIso = dailySunset?.optString(0, "").orEmpty()
            val sunrise = formatIsoTime(sunriseIso)
            val sunset = formatIsoTime(sunsetIso)

            val hourlyTimes = hourly?.optJSONArray("time")
            val hourlyTemps = hourly?.optJSONArray("temperature_2m")
            val hourlyCodes = hourly?.optJSONArray("weather_code")
            val hourlyPrecip = hourly?.optJSONArray("precipitation_probability")
            val hourlyPrecipMm = hourly?.optJSONArray("precipitation")
            val hourlyCloud = hourly?.optJSONArray("cloud_cover")
            val hourlySolar = hourly?.optJSONArray("shortwave_radiation")

            val hourlyItems = mutableListOf<HourlyForecastItem>()
            val todayTimelineItems = mutableListOf<HourlyForecastItem>()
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
                val todayDatePrefix = dailyTimes?.optString(0, "")?.takeIf { it.length >= 10 }
                    ?: currentTimeIso.take(10)

                for (i in 0 until hourlyTimes.length()) {
                    val iso = hourlyTimes.optString(i, "")
                    if (todayDatePrefix.isNotEmpty()) {
                        if (!iso.startsWith(todayDatePrefix)) {
                            if (todayTimelineItems.isNotEmpty()) break
                            else continue
                        }
                    } else if (todayTimelineItems.size >= 24) {
                        break
                    }
                    val code = hourlyCodes?.optInt(i, weatherCode) ?: weatherCode
                    val isNow = (i == startIdx)
                    val rawMm = hourlyPrecipMm?.optDouble(i, 0.0) ?: 0.0
                    val rawSol = hourlySolar?.optDouble(i, 0.0) ?: 0.0
                    todayTimelineItems.add(
                        HourlyForecastItem(
                            timeLabel = if (isNow) "Now" else formatIsoHour(iso),
                            tempF = hourlyTemps?.optDouble(i, tempF) ?: tempF,
                            weatherCode = code,
                            condition = WmoWeatherCodes.shortLabelFor(code),
                            precipProbPercent = hourlyPrecip?.optInt(i, 0) ?: 0,
                            isNow = isNow,
                            isoTimestamp = iso,
                            precipitationMm = if (rawMm.isNaN()) 0.0 else rawMm.coerceAtLeast(0.0),
                            cloudCoverPercent = (hourlyCloud?.optInt(i, currentCloudCover) ?: currentCloudCover).coerceIn(0, 100),
                            shortwaveRadiationWm2 = if (rawSol.isNaN()) 0.0 else rawSol.coerceAtLeast(0.0),
                            isPast = i < startIdx
                        )
                    )
                }

                val endIdx = minOf(startIdx + 18, hourlyTimes.length())
                for (i in startIdx until endIdx) {
                    val iso = hourlyTimes.optString(i, "")
                    val code = hourlyCodes?.optInt(i, weatherCode) ?: weatherCode
                    val isNow = (i == startIdx)
                    val rawMm = hourlyPrecipMm?.optDouble(i, 0.0) ?: 0.0
                    val rawSol = hourlySolar?.optDouble(i, 0.0) ?: 0.0
                    hourlyItems.add(
                        HourlyForecastItem(
                            timeLabel = if (isNow) "Now" else formatIsoHour(iso),
                            tempF = hourlyTemps?.optDouble(i, tempF) ?: tempF,
                            weatherCode = code,
                            condition = WmoWeatherCodes.shortLabelFor(code),
                            precipProbPercent = hourlyPrecip?.optInt(i, 0) ?: 0,
                            isNow = isNow,
                            isoTimestamp = iso,
                            precipitationMm = if (rawMm.isNaN()) 0.0 else rawMm.coerceAtLeast(0.0),
                            cloudCoverPercent = (hourlyCloud?.optInt(i, currentCloudCover) ?: currentCloudCover).coerceIn(0, 100),
                            shortwaveRadiationWm2 = if (rawSol.isNaN()) 0.0 else rawSol.coerceAtLeast(0.0),
                            isPast = false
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
                utcOffsetSeconds = utcOffsetSeconds,
                currentPrecipMm = if (currentPrecipMm.isNaN()) 0.0 else currentPrecipMm,
                cloudCoverPercent = currentCloudCover,
                todayPrecipSumMm = if (todayPrecipSumMm.isNaN()) 0.0 else todayPrecipSumMm,
                todayPrecipProbMax = todayPrecip,
                todayTimeline = todayTimelineItems,
                windDirectionDeg = ((windDeg % 360) + 360) % 360,
                windGustsMph = windGustsMph,
                visibilityMeters = visibilityMeters,
                sunshineDurationSec = todaySunshineSec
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
