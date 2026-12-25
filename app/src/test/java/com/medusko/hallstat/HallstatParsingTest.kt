package com.medusko.hallstat

import com.medusko.hallstat.data.HallstatPreferences
import com.medusko.hallstat.data.PowerwallClient
import com.medusko.hallstat.data.TeslaLanScanner
import com.medusko.hallstat.data.WeatherRepository
import com.medusko.hallstat.model.AppFont
import com.medusko.hallstat.model.AqiSeverity
import com.medusko.hallstat.model.HallstatPrivacy
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.model.WmoWeatherCodes
import com.medusko.hallstat.ui.HallstatUiState
import com.medusko.hallstat.ui.theme.FeelsLikeMood
import com.medusko.hallstat.ui.theme.FeelsLikeTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HallstatParsingTest {

    @Test
    fun parsePowerwallTelemetry_chargingFromSolar() {
        val soe = """{"percentage": 74.6}"""
        val agg = """
            {
              "site": {"instant_power": -1200.0, "instant_average_voltage": 241.5, "frequency": 60.0},
              "battery": {"instant_power": -2500.0},
              "load": {"instant_power": 1800.0},
              "solar": {"instant_power": 5500.0}
            }
        """.trimIndent()
        val grid = """{"grid_status": "SystemGridConnected"}"""
        val op = """{"backup_reserve_percent": 25.0}"""

        val stats = PowerwallClient.parsePowerwallTelemetry(
            soeJson = soe,
            aggregatesJson = agg,
            gridStatusJson = grid,
            operationJson = op,
            mode = PowerwallConnectionMode.LOCAL_GATEWAY,
            sourceLabel = "Gateway 192.168.0.55"
        )

        assertNotNull(stats)
        requireNotNull(stats)
        assertEquals(74.6, stats.batteryPercent, 0.01)
        assertEquals(25.0, stats.backupReservePercent, 0.01)
        assertEquals(1.8, stats.houseLoadKw, 0.01)
        assertEquals(5.5, stats.solarPowerKw, 0.01)
        assertEquals(-2.5, stats.batteryFlowKw, 0.01)
        assertEquals(-1.2, stats.gridFlowKw, 0.01)
        assertEquals(100, stats.selfPoweredPercent)
        assertTrue(stats.gridConnected)
        assertEquals(PowerwallActivityState.CHARGING_FROM_SOLAR, stats.activityState)
    }

    @Test
    fun parsePowerwallTelemetry_offGridAndDischarging() {
        val soe = """{"percentage": 42.0}"""
        val agg = """
            {
              "site": {"instant_power": 0.0},
              "battery": {"instant_power": 2100.0},
              "load": {"instant_power": 2100.0},
              "solar": {"instant_power": 0.0}
            }
        """.trimIndent()
        val grid = """{"grid_status": "SystemIslandedActive"}"""

        val stats = PowerwallClient.parsePowerwallTelemetry(soe, agg, grid)
        assertNotNull(stats)
        requireNotNull(stats)
        assertFalse(stats.gridConnected)
        assertEquals(PowerwallActivityState.OFF_GRID_BACKUP, stats.activityState)
        assertEquals(2.1, stats.batteryFlowKw, 0.01)
    }

    @Test
    fun parseWallConnectorVitals_unpluggedAndCharging() {
        // Exact shape captured from user's Gen 3 Wall Connector at 192.168.0.42
        val unpluggedJson = """
            {"contactor_closed":false,"vehicle_connected":false,"session_s":0,"grid_v":240.6,"grid_hz":60.073,"vehicle_current_a":0.0,"session_energy_wh":60238.199}
        """.trimIndent()
        val unplugged = PowerwallClient.parseWallConnectorVitals(unpluggedJson, "192.168.0.42")
        assertNotNull(unplugged)
        requireNotNull(unplugged)
        assertTrue(unplugged.isReachable)
        assertFalse(unplugged.vehicleConnected)
        assertFalse(unplugged.isCharging)
        assertEquals(0.0, unplugged.powerKw, 0.001)
        assertEquals(240.6, unplugged.gridVoltageV ?: 0.0, 0.01)
        assertEquals("Unplugged", unplugged.statusLabel)

        val chargingJson = """
            {"contactor_closed":true,"vehicle_connected":true,"session_s":900,"grid_v":240.0,"grid_hz":60.0,"vehicle_current_a":40.0,"session_energy_wh":12500.0}
        """.trimIndent()
        val charging = PowerwallClient.parseWallConnectorVitals(chargingJson, "192.168.0.42")
        assertNotNull(charging)
        requireNotNull(charging)
        assertTrue(charging.vehicleConnected)
        assertTrue(charging.isCharging)
        assertEquals(9.6, charging.powerKw, 0.01)
        assertEquals("Charging (40A)", charging.statusLabel)
    }

    @Test
    fun parseOpenMeteoForecast_slicesHourlyFromCurrentHour() {
        val sampleJson = """
            {
              "current": {
                "time": "2026-12-19T15:30",
                "temperature_2m": 58.8,
                "relative_humidity_2m": 73,
                "apparent_temperature": 55.2,
                "weather_code": 2,
                "wind_speed_10m": 11.2,
                "wind_direction_10m": 290
              },
              "hourly": {
                "time": ["2026-12-19T14:00", "2026-12-19T15:00", "2026-12-19T16:00", "2026-12-19T17:00"],
                "temperature_2m": [59.0, 58.8, 56.1, 53.0],
                "weather_code": [1, 2, 2, 3],
                "precipitation_probability": [5, 10, 20, 30]
              },
              "daily": {
                "time": ["2026-12-19", "2026-12-20"],
                "weather_code": [2, 61],
                "temperature_2m_max": [60.0, 55.0],
                "temperature_2m_min": [46.0, 44.0],
                "sunrise": ["2026-12-19T07:21", "2026-12-20T07:22"],
                "sunset": ["2026-12-19T16:54", "2026-12-20T16:55"],
                "uv_index_max": [3.0, 2.0],
                "precipitation_probability_max": [25, 70]
              }
            }
        """.trimIndent()

        val parsed = WeatherRepository.parseOpenMeteoForecast("current", sampleJson, "Open-Meteo")
        assertEquals("current", parsed.locationId)
        assertEquals(58.8, parsed.tempF, 0.01)
        assertEquals(3, parsed.hourlyRestOfDay.size)
        assertEquals("Now", parsed.hourlyRestOfDay.first().timeLabel)
        assertEquals("4 PM", parsed.hourlyRestOfDay[1].timeLabel)
        assertEquals("16:00", parsed.hourlyRestOfDay[1].formattedTime(true))
        assertEquals("7:21 AM", parsed.sunrise)
        assertEquals("07:21", parsed.formattedSunrise(true))
        assertEquals("16:54", parsed.formattedSunset(true))
        assertEquals(1, parsed.dailyForecast.size)
        assertEquals("Sun", parsed.dailyForecast.first().dayLabel)
    }

    @Test
    fun aqiSeverityAndFontScaleSnap() {
        assertEquals(AqiSeverity.GOOD, AqiSeverity.fromUsAqi(42))
        assertEquals(AqiSeverity.MODERATE, AqiSeverity.fromUsAqi(72))
        assertEquals(AqiSeverity.SENSITIVE, AqiSeverity.fromUsAqi(125))
        assertEquals(AqiSeverity.UNHEALTHY, AqiSeverity.fromUsAqi(175))
        assertEquals(AqiSeverity.VERY_UNHEALTHY, AqiSeverity.fromUsAqi(250))
        assertEquals(AqiSeverity.HAZARDOUS, AqiSeverity.fromUsAqi(350))

        assertEquals(100, HallstatPreferences.snapFontScale(90))
        assertEquals(110, HallstatPreferences.snapFontScale(112))
        assertEquals(115, HallstatPreferences.snapFontScale(113))
        assertEquals(125, HallstatPreferences.snapFontScale(124))
        assertEquals(135, HallstatPreferences.snapFontScale(137))
        assertEquals(155, HallstatPreferences.snapFontScale(155))
        assertEquals(200, HallstatPreferences.snapFontScale(220))
        assertEquals(5, AppFont.entries.size)
        assertEquals("Poppins", AppFont.POPPINS.label)
    }

    @Test
    fun refreshIntervalsAndMetricToggles() {
        assertEquals(60_000L, RefreshInterval.ONE_MINUTE.intervalMs)
        assertEquals(300_000L, RefreshInterval.FIVE_MINUTES.intervalMs)
        assertEquals(900_000L, RefreshInterval.FIFTEEN_MINUTES.intervalMs)
        assertEquals(3_600_000L, RefreshInterval.ONE_HOUR.intervalMs)

        val allOff = WeatherMetricToggles(
            showSunrise = false,
            showFeelsLike = false,
            showWind = false,
            showHumidity = false,
            showUv = false,
            showSunset = false,
            showWindGusts = false,
            showVisibility = false,
            showMoonPhase = false,
            showPollen = false,
            showSolarOutlook = false,
            showSunArcMoon = false
        )
        assertFalse(allOff.anyEnabled)
        assertFalse(allOff.hasStripMetrics)
        assertTrue(WeatherMetricToggles().anyEnabled)
        assertTrue(WeatherMetricToggles().showMoonPhase)
        assertEquals(7.9, com.medusko.hallstat.model.HallstatDefaults.DEFAULT_MAP_ZOOM, 0.001)
        val sampleMoon = com.medusko.hallstat.model.AstronomyHelper.moonPhase(1_734_739_200_000L)
        assertTrue(sampleMoon.compactMetricLabel.contains("%"))
        assertEquals("68°", TempUnit.FAHRENHEIT.formatTemp(68.0))
        assertEquals("20°", TempUnit.CELSIUS.formatTemp(68.0))
        assertEquals("Clear Sky", WmoWeatherCodes.labelFor(0))
        assertEquals("Black", ThemeMode.BLACK.label)
        assertEquals(20, com.medusko.hallstat.model.HallstatDefaults.MAX_VISIBLE_SLOTS)
    }

    @Test
    fun isPrivateLanHost_validatesLocalRanges() {
        assertTrue(PowerwallClient.isPrivateLanHost("192.168.0.55"))
        assertTrue(PowerwallClient.isPrivateLanHost("10.0.0.12:8675"))
        assertTrue(PowerwallClient.isPrivateLanHost("172.16.4.2"))
        assertTrue(PowerwallClient.isPrivateLanHost("172.31.255.1"))
        assertTrue(PowerwallClient.isPrivateLanHost("127.0.0.1:8787"))
        assertTrue(PowerwallClient.isPrivateLanHost("localhost:8787"))
        assertTrue(PowerwallClient.isPrivateLanHost("powerwall.local"))
        assertFalse(PowerwallClient.isPrivateLanHost("example.com"))
        assertFalse(PowerwallClient.isPrivateLanHost("10.attacker.com"))
        assertFalse(PowerwallClient.isPrivateLanHost("192.168.evil.org"))
        assertFalse(PowerwallClient.isPrivateLanHost("172.16.bad.net"))
        assertFalse(PowerwallClient.isPrivateLanHost("172.32.0.1"))
        assertFalse(PowerwallClient.isPrivateLanHost("192.168.0.55@evil.com"))
        assertFalse(PowerwallClient.isPrivateLanHost("8.8.8.8"))
    }

    @Test
    fun privateSubnetValidationAndCoordinateRounding() {
        assertEquals("192.168.0", TeslaLanScanner.normalizeSubnetPrefix("192.168.0"))
        assertEquals("10.0.1", TeslaLanScanner.normalizeSubnetPrefix("10.0.1.55"))
        assertEquals("172.20.5", TeslaLanScanner.normalizeSubnetPrefix("172.20.5.0/24"))
        assertEquals(null, TeslaLanScanner.normalizeSubnetPrefix("8.8.8"))
        assertEquals(null, TeslaLanScanner.normalizeSubnetPrefix("1.1.1.0/24"))
        assertEquals(null, TeslaLanScanner.normalizeSubnetPrefix("172.32.0"))

        assertEquals(37.77, HallstatPrivacy.roundCoord(37.7749, true), 0.0001)
        assertEquals(-122.42, HallstatPrivacy.roundCoord(-122.4194, true), 0.0001)
        assertEquals("37.77,-122.42", HallstatPrivacy.gridKey(37.7749, -122.4194, true))
        assertEquals("37.7749,-122.4194", HallstatPrivacy.gridKey(37.7749, -122.4194, false))
    }

    @Test
    fun parseNwsAlertsAndAirQuality() {
        val alertsJson = """
            {
              "features": [
                {
                  "properties": {
                    "id": "nws-1",
                    "event": "High Wind Warning",
                    "severity": "Severe",
                    "headline": "High Wind Warning until Sunday",
                    "description": "Strong gusts expected across the bay.",
                    "instruction": "Secure loose outdoor objects.",
                    "expires": "2026-12-20T08:00:00Z"
                  }
                }
              ]
            }
        """.trimIndent()
        val hazards = WeatherRepository.parseNwsAlertsJson(alertsJson)
        assertEquals(1, hazards.size)
        assertEquals("High Wind Warning", hazards.first().event)
        assertEquals("NOAA / NWS", hazards.first().source)

        val aqiJson = """{"current":{"us_aqi":58,"pm2_5":8.3,"pm10":9.1}}"""
        val aqi = WeatherRepository.parseAirQualityJson(aqiJson)
        assertNotNull(aqi)
        requireNotNull(aqi)
        assertEquals(58, aqi.usAqi)
        assertEquals("Moderate", aqi.categoryLabel)
    }

    @Test
    fun parseProxyBaseUrl_enforcesSchemeAndHostRules() {
        val lan = PowerwallClient.parseProxyBaseUrl("http://192.168.0.20:8675/")
        requireNotNull(lan)
        assertEquals("http://192.168.0.20:8675", lan.baseUrl)
        assertEquals("192.168.0.20:8675", lan.hostPort)
        assertTrue(lan.isLan)
        assertFalse(lan.isHttps)

        val bare = PowerwallClient.parseProxyBaseUrl("pw.local:8675")
        requireNotNull(bare)
        assertEquals("http://pw.local:8675", bare.baseUrl)

        val remote = PowerwallClient.parseProxyBaseUrl("HTTPS://Proxy.Example.com/pw")
        requireNotNull(remote)
        assertTrue(remote.isHttps)
        assertFalse(remote.isLan)
        assertEquals("https://proxy.example.com/pw", remote.baseUrl)

        assertEquals(null, PowerwallClient.parseProxyBaseUrl("http://user:pw@192.168.0.20"))
        assertEquals(null, PowerwallClient.parseProxyBaseUrl("http://192.168.0.20/?x=1"))
        assertEquals(null, PowerwallClient.parseProxyBaseUrl("ftp://192.168.0.20"))
        assertEquals(null, PowerwallClient.parseProxyBaseUrl("http://192.168.0.20:99999"))
        assertEquals(null, PowerwallClient.parseProxyBaseUrl("http://bad host"))
    }

    @Test
    fun normalizeKeyHost_bindsPinsAndTokensPerHost() {
        assertEquals("192.168.0.55", HallstatPreferences.normalizeKeyHost(" https://192.168.0.55:443/ "))
        assertEquals("192.168.0.20:8675", HallstatPreferences.normalizeKeyHost("http://192.168.0.20:8675/api"))
        assertEquals("pw.local", HallstatPreferences.normalizeKeyHost("PW.local"))
    }

    @Test
    fun sha256Hex_matchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            PowerwallClient.sha256Hex("abc".toByteArray())
        )
    }

    @Test
    fun utcOffsetAndRefreshStaleness_formatCorrectly() {
        assertEquals("UTC+0", com.medusko.hallstat.model.LocationWeather.formatUtcOffset(0))
        assertEquals("UTC+9", com.medusko.hallstat.model.LocationWeather.formatUtcOffset(32400))
        assertEquals("UTC-8", com.medusko.hallstat.model.LocationWeather.formatUtcOffset(-28800))
        assertEquals("UTC+5:30", com.medusko.hallstat.model.LocationWeather.formatUtcOffset(19800))

        val sampleJson = """
            {
              "timezone": "Asia/Tokyo",
              "utc_offset_seconds": 32400,
              "current": {
                "time": "2026-12-20T08:00",
                "temperature_2m": 42.0,
                "relative_humidity_2m": 55,
                "apparent_temperature": 39.0,
                "weather_code": 1,
                "wind_speed_10m": 6.0,
                "wind_direction_10m": 0
              },
              "hourly": {"time": [], "temperature_2m": [], "weather_code": [], "precipitation_probability": []},
              "daily": {"time": ["2026-12-20"], "weather_code": [1], "temperature_2m_max": [48.0], "temperature_2m_min": [35.0], "sunrise": ["2026-12-20T06:45"], "sunset": ["2026-12-20T16:32"], "uv_index_max": [2.0], "precipitation_probability_max": [0]}
            }
        """.trimIndent()
        val fixedNowMs = 1_734_735_600_000L // 2024-12-20T23:00:00Z -> 08:00 JST
        val parsed = WeatherRepository.parseOpenMeteoForecast("tokyo", sampleJson, "Open-Meteo", nowEpochMs = fixedNowMs - 1_800_000L)
        assertEquals("Asia/Tokyo", parsed.timezoneId)
        assertFalse(parsed.isRefreshStale(fixedNowMs))
        assertTrue(parsed.isRefreshStale(fixedNowMs + 2_000_000L))
        assertEquals("Current time: 08:00 (UTC+9)", parsed.formattedCurrentTimeWithUtc(fixedNowMs, true))
        assertEquals("Current time: 8:00 AM (UTC+9)", parsed.formattedCurrentTimeWithUtc(fixedNowMs, false))
        assertTrue(parsed.formattedLastRefreshed(fixedNowMs, false).contains("(30 min ago)"))
        assertTrue(parsed.isSameTimeZone(parsed, fixedNowMs))
        val laCity = parsed.copy(timezoneId = "America/Los_Angeles", utcOffsetSeconds = -28800)
        assertFalse(laCity.isSameTimeZone(parsed, fixedNowMs))
    }

    @Test
    fun parseOpenMeteoForecast_populatesTodayPrecipitationTimelineAndRainDetection() {
        val rainyJson = """
            {
              "timezone": "America/Los_Angeles",
              "utc_offset_seconds": -28800,
              "current": {
                "time": "2026-12-20T14:15",
                "temperature_2m": 53.4,
                "relative_humidity_2m": 88,
                "apparent_temperature": 51.0,
                "weather_code": 61,
                "wind_speed_10m": 14.0,
                "wind_direction_10m": 210,
                "precipitation": 1.4,
                "cloud_cover": 92
              },
              "hourly": {
                "time": [
                  "2026-12-20T12:00",
                  "2026-12-20T13:00",
                  "2026-12-20T14:00",
                  "2026-12-20T15:00",
                  "2026-12-20T16:00",
                  "2026-12-21T00:00"
                ],
                "temperature_2m": [55.0, 54.0, 53.4, 52.8, 52.0, 49.0],
                "weather_code": [3, 51, 61, 63, 80, 2],
                "precipitation_probability": [20, 55, 85, 90, 60, 10],
                "precipitation": [0.0, 0.4, 1.8, 4.2, 1.1, 0.0],
                "cloud_cover": [75, 88, 92, 96, 84, 30]
              },
              "daily": {
                "time": ["2026-12-20", "2026-12-21"],
                "weather_code": [63, 2],
                "temperature_2m_max": [56.0, 58.0],
                "temperature_2m_min": [47.0, 45.0],
                "sunrise": ["2026-12-20T07:20", "2026-12-21T07:21"],
                "sunset": ["2026-12-20T16:54", "2026-12-21T16:55"],
                "uv_index_max": [2.0, 3.0],
                "precipitation_probability_max": [90, 15],
                "precipitation_sum": [7.5, 0.0]
              }
            }
        """.trimIndent()

        val parsed = WeatherRepository.parseOpenMeteoForecast("sf", rainyJson, "Open-Meteo")
        assertTrue(parsed.willRainToday)
        assertEquals(92, parsed.cloudCoverPercent)
        assertEquals(5, parsed.todayTimeline.size)
        assertTrue(parsed.todayTimeline[0].isPast)
        assertTrue(parsed.todayTimeline[2].isNow)
        assertFalse(parsed.todayTimeline[3].isPast)
        assertEquals(7.5, parsed.effectiveTodayPrecipMm(), 0.01)
        assertEquals("0.30 in", TempUnit.FAHRENHEIT.formatPrecip(7.5))
        assertEquals("7.5 mm", TempUnit.CELSIUS.formatPrecip(7.5))
        assertTrue(parsed.precipitationWindowSummary(TempUnit.FAHRENHEIT, false).contains("Active precipitation"))

        val dryJson = """
            {
              "current": {
                "time": "2026-12-20T14:00",
                "temperature_2m": 68.0,
                "relative_humidity_2m": 40,
                "apparent_temperature": 67.0,
                "weather_code": 0,
                "wind_speed_10m": 5.0,
                "wind_direction_10m": 90,
                "precipitation": 0.0,
                "cloud_cover": 5
              },
              "hourly": {
                "time": ["2026-12-20T14:00", "2026-12-20T15:00"],
                "temperature_2m": [68.0, 67.0],
                "weather_code": [0, 1],
                "precipitation_probability": [0, 5],
                "precipitation": [0.0, 0.0],
                "cloud_cover": [5, 10]
              },
              "daily": {
                "time": ["2026-12-20"],
                "weather_code": [0],
                "temperature_2m_max": [70.0],
                "temperature_2m_min": [52.0],
                "sunrise": ["2026-12-20T07:00"],
                "sunset": ["2026-12-20T17:00"],
                "uv_index_max": [4.0],
                "precipitation_probability_max": [5],
                "precipitation_sum": [0.0]
              }
            }
        """.trimIndent()
        val dryParsed = WeatherRepository.parseOpenMeteoForecast("dry", dryJson, "Open-Meteo")
        assertFalse(dryParsed.willRainToday)
    }

    @Test
    fun parseRainViewerAndRegionalGrid_extractsTilesAndCloudCells() {
        val rvJson = """
            {
              "host": "https://tilecache.rainviewer.com",
              "radar": {
                "past": [
                  {"time": 1797818400, "path": "/v2/radar/older"},
                  {"time": 1797819000, "path": "/v2/radar/latest123"}
                ]
              }
            }
        """.trimIndent()
        val frame = WeatherRepository.parseRainViewerRadarFrame(rvJson)
        requireNotNull(frame)
        assertEquals("https://tilecache.rainviewer.com/v2/radar/latest123", frame.first)
        assertEquals(1797819000L, frame.second)

        val coords = WeatherRepository.buildRegionalGridCoords(37.77, -122.42, gridSize = 3, approximatePrivacy = true)
        assertEquals(9, coords.size)
        val gridJson = """
            [
              {"current": {"cloud_cover": 80, "precipitation": 0.6, "wind_speed_10m": 14.5, "wind_direction_10m": 270}},
              {"current": {"cloud_cover": 95, "precipitation": 2.4, "wind_speed_10m": 22.0, "wind_direction_10m": 0}}
            ]
        """.trimIndent()
        val cells = WeatherRepository.parseRegionalGridJson(gridJson, coords)
        assertEquals(2, cells.size)
        assertEquals(80, cells[0].cloudCoverPercent)
        assertEquals(2.4, cells[1].precipitationMm, 0.01)
        assertEquals(14.5, cells[0].windSpeedMph, 0.01)
        assertEquals(270, cells[0].windDirectionDeg)

        // Wind FROM West (270 deg) blows East (+1, 0); wind FROM North (0 deg) blows South (0, +1)
        val westVec = WmoWeatherCodes.windFlowVector(270)
        assertEquals(1.0f, westVec.first, 0.001f)
        assertEquals(0.0f, westVec.second, 0.001f)
        val northVec = WmoWeatherCodes.windFlowVector(0)
        assertEquals(0.0f, northVec.first, 0.001f)
        assertEquals(1.0f, northVec.second, 0.001f)

        val tx = com.medusko.hallstat.model.WebMercatorProjection.lonToTileX(-122.42, 6)
        val ty = com.medusko.hallstat.model.WebMercatorProjection.latToTileY(37.77, 6)
        assertTrue(tx in 10.0..11.0)
        assertTrue(ty in 24.0..25.5)

        val wx = com.medusko.hallstat.model.WebMercatorProjection.lonToWorldPx(-122.42, 6.5)
        val wy = com.medusko.hallstat.model.WebMercatorProjection.latToWorldPx(37.77, 6.5)
        assertEquals(-122.42, com.medusko.hallstat.model.WebMercatorProjection.worldPxToLon(wx, 6.5), 0.001)
        assertEquals(37.77, com.medusko.hallstat.model.WebMercatorProjection.worldPxToLat(wy, 6.5), 0.001)
    }

    @Test
    fun parseRainViewerTimelinePollenSolarAndAstronomy() {
        val rvTimelineJson = """
            {
              "host": "https://tilecache.rainviewer.com",
              "radar": {
                "past": [
                  {"time": 1797817800, "path": "/v2/radar/f1"},
                  {"time": 1797818400, "path": "/v2/radar/f2"}
                ],
                "nowcast": [
                  {"time": 1797819000, "path": "/v2/radar/n1"}
                ]
              }
            }
        """.trimIndent()
        val frames = WeatherRepository.parseRainViewerTimelineFrames(rvTimelineJson)
        assertEquals(3, frames.size)
        assertFalse(frames[0].isNowcast)
        assertTrue(frames[2].isNowcast)
        assertEquals("https://tilecache.rainviewer.com/v2/radar/n1", frames[2].baseUrl)

        val baseWeather = WeatherRepository.parseOpenMeteoForecast(
            "munich",
            """
            {
              "current": {"time": "2026-05-01T14:00", "temperature_2m": 68.0, "relative_humidity_2m": 45, "apparent_temperature": 67.0, "weather_code": 1, "wind_speed_10m": 10.0, "wind_direction_10m": 180, "wind_gusts_10m": 18.5, "visibility": 16093.0},
              "hourly": {"time": ["2026-05-01T14:00"], "temperature_2m": [68.0], "weather_code": [1], "precipitation_probability": [5], "shortwave_radiation": [680.0]},
              "daily": {"time": ["2026-05-01"], "weather_code": [1], "temperature_2m_max": [72.0], "temperature_2m_min": [52.0], "sunrise": ["2026-05-01T06:00"], "sunset": ["2026-05-01T20:15"], "uv_index_max": [6.0], "precipitation_probability_max": [5], "sunshine_duration": [36000.0]}
            }
            """.trimIndent(),
            "Open-Meteo"
        )
        assertEquals(18.5, baseWeather.windGustsMph, 0.01)
        assertEquals(680.0, baseWeather.peakSolarWm2(), 0.01)
        assertEquals(10.0, baseWeather.sunshineHours(), 0.01)

        val measuredPollenJson = """
            {"current":{"us_aqi":32,"alder_pollen":12.0,"birch_pollen":45.0,"grass_pollen":8.0,"ragweed_pollen":2.0}}
        """.trimIndent()
        val measuredPollen = WeatherRepository.parsePollenFromAirQualityOrEstimate(
            rawAqiJson = measuredPollenJson,
            latitude = 48.13,
            weather = baseWeather
        )
        assertTrue(measuredPollen.isMeasured)
        assertEquals("Tree", measuredPollen.dominantType)

        val estimatedPollen = WeatherRepository.parsePollenFromAirQualityOrEstimate(
            rawAqiJson = """{"current":{"us_aqi":28}}""",
            latitude = 37.77,
            weather = baseWeather
        )
        assertFalse(estimatedPollen.isMeasured)
        assertTrue(estimatedPollen.badgeText.startsWith("Pollen "))

        assertEquals("10 mi", TempUnit.FAHRENHEIT.formatVisibility(16093.0))
        assertEquals("16 km", TempUnit.CELSIUS.formatVisibility(16000.0))

        val moon = com.medusko.hallstat.model.AstronomyHelper.moonPhase(1_734_739_200_000L)
        assertTrue(moon.illuminationPercent in 0..100)
        assertTrue(moon.phaseName.isNotBlank())

        val daylight = com.medusko.hallstat.model.AstronomyHelper.daylightProgress(
            sunriseIso = "2026-12-20T07:20",
            sunsetIso = "2026-12-20T16:54",
            timezoneId = "America/Los_Angeles",
            utcOffsetSeconds = -28800,
            nowEpochMs = 1_797_800_400_000L
        )
        assertTrue(daylight.daylightDurationLabel.contains("daylight"))
    }

    @Test
    fun parseMetNorwayForecast_populatesHourlyDailyAndSolarIrradianceBars() {
        val metJson = """
            {
              "type": "Feature",
              "properties": {
                "timeseries": [
                  {
                    "time": "2026-12-21T20:00:00Z",
                    "data": {
                      "instant": {
                        "details": {
                          "air_temperature": 16.5,
                          "relative_humidity": 52.0,
                          "wind_from_direction": 310.0,
                          "wind_speed": 4.2,
                          "wind_speed_of_gust": 7.1,
                          "cloud_area_fraction": 20.0,
                          "fog_area_fraction": 0.0,
                          "ultraviolet_index_clear_sky": 3.1
                        }
                      },
                      "next_1_hours": {
                        "summary": { "symbol_code": "fair_day" },
                        "details": { "precipitation_amount": 0.0, "probability_of_precipitation": 5.0 }
                      }
                    }
                  },
                  {
                    "time": "2026-12-21T21:00:00Z",
                    "data": {
                      "instant": {
                        "details": {
                          "air_temperature": 17.8,
                          "relative_humidity": 48.0,
                          "wind_from_direction": 300.0,
                          "wind_speed": 4.8,
                          "cloud_area_fraction": 15.0,
                          "ultraviolet_index_clear_sky": 3.4
                        }
                      },
                      "next_1_hours": {
                        "summary": { "symbol_code": "clearsky_day" },
                        "details": { "precipitation_amount": 0.0 }
                      }
                    }
                  },
                  {
                    "time": "2026-12-22T20:00:00Z",
                    "data": {
                      "instant": {
                        "details": {
                          "air_temperature": 14.0,
                          "relative_humidity": 78.0,
                          "wind_from_direction": 190.0,
                          "wind_speed": 6.0,
                          "cloud_area_fraction": 85.0
                        }
                      },
                      "next_6_hours": {
                        "summary": { "symbol_code": "lightrain_day" },
                        "details": {
                          "air_temperature_max": 15.5,
                          "air_temperature_min": 8.0,
                          "precipitation_amount": 3.6,
                          "probability_of_precipitation": 72.0
                        }
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        // 2026-12-21T20:10:00Z -> 12:10 PST in San Jose (37.33, -121.89)
        val fixedNowMs = java.time.Instant.parse("2026-12-21T20:10:00Z").toEpochMilli()
        val parsed = WeatherRepository.parseMetNorwayForecast(
            locationId = "sjc",
            rawJson = metJson,
            latitude = 37.33,
            longitude = -121.89,
            timezoneIdHint = "America/Los_Angeles",
            utcOffsetHint = -28800,
            nowEpochMs = fixedNowMs
        )
        assertFalse(parsed.isError)
        assertEquals(61.7, parsed.tempF, 0.2)
        assertEquals(1, parsed.weatherCode)
        assertEquals(24, parsed.todayTimeline.size)
        assertTrue(parsed.hourlyRestOfDay.size >= 2)
        assertEquals(1, parsed.dailyForecast.size)
        assertEquals(61, parsed.dailyForecast[0].weatherCode)
        assertEquals(72, parsed.dailyForecast[0].precipProbPercent)
        assertTrue(parsed.peakSolarWm2() > 350.0)
        assertTrue(parsed.sunshineHours() > 3.0)

        val gridCoords = WeatherRepository.buildRegionalGridCoords(37.33, -121.89, gridSize = 5)
        val synthCells = WeatherRepository.synthesizeRegionalCells(gridCoords, parsed)
        assertEquals(25, synthCells.size)
    }

    @Test
    fun leaveMapZoomedInAndFeelsLikeTheme_meetContrastAndMoodRules() {
        assertEquals(8, BuildConfig.VERSION_CODE)
        assertEquals("1.0.0-rc.5", BuildConfig.VERSION_NAME)
        assertTrue(HallstatUiState().leaveMapZoomedIn)
        assertEquals("Feels Like", ThemeMode.FEELS_LIKE.label)

        // Midday local time (12:15 PM PST) vs midnight local time (02:00 AM PST)
        val middayMs = java.time.Instant.parse("2026-12-24T20:15:00Z").toEpochMilli()
        val nightMs = java.time.Instant.parse("2026-12-24T10:00:00Z").toEpochMilli()

        fun sampleWeather(code: Int, cloud: Int, feelsF: Double = 72.0): com.medusko.hallstat.model.LocationWeather {
            return com.medusko.hallstat.model.LocationWeather(
                locationId = "test",
                tempF = feelsF,
                feelsLikeF = feelsF,
                highF = feelsF + 4.0,
                lowF = feelsF - 8.0,
                humidityPercent = 50,
                windSpeedMph = 6.0,
                windCardinal = "W",
                uvIndex = 4.0,
                precipProbPercent = 0,
                weatherCode = code,
                conditionLabel = WmoWeatherCodes.labelFor(code),
                sunrise = "7:20 AM",
                sunset = "4:55 PM",
                providerLabel = "Test",
                updatedEpochMs = middayMs,
                hourlyRestOfDay = emptyList(),
                dailyForecast = emptyList(),
                sunriseIso = "2026-12-24T07:20",
                sunsetIso = "2026-12-24T16:55",
                timezoneId = "America/Los_Angeles",
                utcOffsetSeconds = -28800,
                cloudCoverPercent = cloud
            )
        }

        val sunnyPalette = FeelsLikeTheme.paletteForWeather(sampleWeather(0, 5, 76.0), middayMs)
        assertEquals(FeelsLikeMood.SUNNY_WARM, sunnyPalette.mood)
        assertFalse(sunnyPalette.isDark)
        // Warm yellow sky: red and green channels dominate blue
        assertTrue(sunnyPalette.skyMid.red > sunnyPalette.skyMid.blue + 0.25f)
        assertTrue(sunnyPalette.skyMid.green > sunnyPalette.skyMid.blue + 0.20f)

        val grayCloudyPalette = FeelsLikeTheme.paletteForWeather(sampleWeather(3, 92, 54.0), middayMs)
        assertEquals(FeelsLikeMood.CLOUDY_GRAY, grayCloudyPalette.mood)
        assertFalse(grayCloudyPalette.isDark)
        // Gray cloudish sky: neutral balanced RGB channels
        assertTrue(kotlin.math.abs(grayCloudyPalette.skyMid.red - grayCloudyPalette.skyMid.blue) < 0.15f)

        assertEquals(FeelsLikeMood.RAINY_SLATE, FeelsLikeTheme.resolveMood(sampleWeather(63, 95), middayMs))
        assertEquals(FeelsLikeMood.SNOWY_FROST, FeelsLikeTheme.resolveMood(sampleWeather(73, 90, 28.0), middayMs))
        assertEquals(FeelsLikeMood.STORMY_DUSK, FeelsLikeTheme.resolveMood(sampleWeather(95, 98), middayMs))
        assertEquals(FeelsLikeMood.NIGHT_CLEAR, FeelsLikeTheme.resolveMood(sampleWeather(0, 10), nightMs))
        assertEquals(FeelsLikeMood.NIGHT_CLOUDY, FeelsLikeTheme.resolveMood(sampleWeather(3, 90), nightMs))

        fun contrastRatio(fg: Color, bg: Color): Float {
            val l1 = fg.luminance()
            val l2 = bg.luminance()
            val lighter = maxOf(l1, l2)
            val darker = minOf(l1, l2)
            return (lighter + 0.05f) / (darker + 0.05f)
        }

        // Verify WCAG readability across all 8 Feels Like weather palettes
        for (mood in FeelsLikeMood.entries) {
            val pal = FeelsLikeTheme.paletteFor(mood)
            val cs = pal.colorScheme
            for (sky in listOf(pal.skyTop, pal.skyMid, pal.skyBottom)) {
                val compositedCard = cs.surface.compositeOver(sky)
                val primaryTextContrast = contrastRatio(cs.onSurface, compositedCard)
                val secondaryTextContrast = contrastRatio(cs.onSurfaceVariant, compositedCard)
                val accentContrast = contrastRatio(cs.primary, compositedCard)
                val bareSkyHeaderContrast = contrastRatio(cs.onSurfaceVariant, sky)

                assertTrue("Primary text contrast too low for $mood: $primaryTextContrast", primaryTextContrast >= 10.0f)
                assertTrue("Secondary text contrast too low for $mood: $secondaryTextContrast", secondaryTextContrast >= 5.5f)
                assertTrue("Primary accent contrast too low for $mood: $accentContrast", accentContrast >= 4.5f)
                assertTrue("Bare sky header contrast too low for $mood: $bareSkyHeaderContrast", bareSkyHeaderContrast >= 4.5f)
            }
        }
    }
}
