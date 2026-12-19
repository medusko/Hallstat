package com.medusko.hallstat

import com.medusko.hallstat.data.PowerwallClient
import com.medusko.hallstat.data.WeatherRepository
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.TempUnit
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
            sourceLabel = "Gateway 192.168.1.50"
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
    fun parsePowerwallTelemetry_gridPullSelfPoweredMath() {
        val soe = """{"percentage": 20.0}"""
        val agg = """
            {
              "site": {"instant_power": 1500.0},
              "battery": {"instant_power": 500.0},
              "load": {"instant_power": 2000.0},
              "solar": {"instant_power": 0.0}
            }
        """.trimIndent()

        val stats = PowerwallClient.parsePowerwallTelemetry(soe, agg)
        assertNotNull(stats)
        requireNotNull(stats)
        assertEquals(25, stats.selfPoweredPercent)
        assertEquals(PowerwallActivityState.POWERING_HOME, stats.activityState)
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

        val parsed = WeatherRepository.parseOpenMeteoForecast(0, sampleJson, "Open-Meteo")
        assertEquals(58.8, parsed.tempF, 0.01)
        assertEquals("WNW".take(1), parsed.windCardinal.take(1))
        assertEquals(3, parsed.hourlyRestOfDay.size)
        assertEquals("Now", parsed.hourlyRestOfDay.first().timeLabel)
        assertTrue(parsed.hourlyRestOfDay.first().isNow)
        assertEquals("4 PM", parsed.hourlyRestOfDay[1].timeLabel)
        assertEquals(2, parsed.dailyForecast.size)
        assertEquals("Today", parsed.dailyForecast.first().dayLabel)
    }

    @Test
    fun tempUnitAndWmoConversions() {
        assertEquals("68°", TempUnit.FAHRENHEIT.formatTemp(68.0))
        assertEquals("20°", TempUnit.CELSIUS.formatTemp(68.0))
        assertEquals("Clear Sky", WmoWeatherCodes.labelFor(0))
        assertEquals("NW", WmoWeatherCodes.cardinalFromDegrees(315))
    }

    @Test
    fun isPrivateLanHost_validatesLocalRanges() {
        assertTrue(PowerwallClient.isPrivateLanHost("192.168.1.50"))
        assertTrue(PowerwallClient.isPrivateLanHost("10.0.0.12:8675"))
        assertTrue(PowerwallClient.isPrivateLanHost("172.16.4.2"))
        assertTrue(PowerwallClient.isPrivateLanHost("powerwall.local"))
        assertFalse(PowerwallClient.isPrivateLanHost("example.com"))
    }
}
