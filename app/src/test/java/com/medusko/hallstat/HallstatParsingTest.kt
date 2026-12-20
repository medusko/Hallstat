package com.medusko.hallstat

import com.medusko.hallstat.data.HallstatPreferences
import com.medusko.hallstat.data.PowerwallClient
import com.medusko.hallstat.data.TeslaLanScanner
import com.medusko.hallstat.data.WeatherRepository
import com.medusko.hallstat.model.AqiSeverity
import com.medusko.hallstat.model.HallstatPrivacy
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.model.WmoWeatherCodes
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
        assertEquals(125, HallstatPreferences.snapFontScale(124))
        assertEquals(150, HallstatPreferences.snapFontScale(155))
        assertEquals(200, HallstatPreferences.snapFontScale(220))
    }

    @Test
    fun refreshIntervalsAndMetricToggles() {
        assertEquals(60_000L, RefreshInterval.ONE_MINUTE.intervalMs)
        assertEquals(300_000L, RefreshInterval.FIVE_MINUTES.intervalMs)
        assertEquals(900_000L, RefreshInterval.FIFTEEN_MINUTES.intervalMs)
        assertEquals(3_600_000L, RefreshInterval.ONE_HOUR.intervalMs)

        val allOff = WeatherMetricToggles(false, false, false, false, false, false)
        assertFalse(allOff.anyEnabled)
        assertTrue(WeatherMetricToggles().anyEnabled)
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
}
