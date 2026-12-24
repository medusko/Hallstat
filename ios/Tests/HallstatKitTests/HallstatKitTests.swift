import XCTest
@testable import HallstatKit

final class HallstatKitTests: XCTestCase {
    func testParsePowerwallChargingFromSolar() {
        let soe = #"{"percentage": 74.6}"#.data(using: .utf8)!
        let agg = #"""
        {
          "site": {"instant_power": -1200.0, "instant_average_voltage": 241.5, "frequency": 60.0},
          "battery": {"instant_power": -2500.0},
          "load": {"instant_power": 1800.0},
          "solar": {"instant_power": 5500.0}
        }
        """#.data(using: .utf8)!

        let stats = HallstatEnergyParser.parsePowerwall(soeData: soe, aggregatesData: agg)
        XCTAssertNotNil(stats)
        XCTAssertEqual(stats?.batteryPercent ?? 0, 74.6, accuracy: 0.01)
        XCTAssertEqual(stats?.solarPowerKw ?? 0, 5.5, accuracy: 0.01)
        XCTAssertEqual(stats?.batteryFlowKw ?? 0, -2.5, accuracy: 0.01)
        XCTAssertEqual(stats?.selfPoweredPercent, 100)
        XCTAssertEqual(stats?.activityState, .chargingFromSolar)
    }

    func testParseWallConnectorVitals() {
        let json = #"{"contactor_closed":false,"vehicle_connected":false,"grid_v":240.6,"grid_hz":60.073,"vehicle_current_a":0.0}"#.data(using: .utf8)!
        let unplugged = HallstatEnergyParser.parseWallConnectorVitals(data: json, host: "192.168.0.42")
        XCTAssertNotNil(unplugged)
        XCTAssertEqual(unplugged?.statusLabel, "Unplugged")
        XCTAssertEqual(unplugged?.gridVoltageV ?? 0, 240.6, accuracy: 0.01)

        let chargingJson = #"{"contactor_closed":true,"vehicle_connected":true,"grid_v":240.0,"grid_hz":60.0,"vehicle_current_a":32.0}"#.data(using: .utf8)!
        let charging = HallstatEnergyParser.parseWallConnectorVitals(data: chargingJson, host: "192.168.0.42")
        XCTAssertTrue(charging?.isCharging ?? false)
        XCTAssertEqual(charging?.powerKw ?? 0, 7.68, accuracy: 0.01)
    }

    func testParseNwsAlertsAndAqi() {
        let alerts = #"""
        {
          "features": [
            {
              "properties": {
                "id": "alert-1",
                "event": "High Wind Warning",
                "severity": "Severe",
                "headline": "High Wind Warning in effect",
                "description": "Strong gusts expected.",
                "instruction": "Secure loose objects.",
                "expires": "2026-12-20T06:00:00Z"
              }
            }
          ]
        }
        """#.data(using: .utf8)!
        let parsed = HallstatWeatherParser.parseNwsAlerts(data: alerts)
        XCTAssertEqual(parsed.count, 1)
        XCTAssertEqual(parsed[0].severity, .severe)
        XCTAssertEqual(parsed[0].event, "High Wind Warning")

        let aqiData = #"{"current":{"us_aqi":58,"pm2_5":8.3,"pm10":9.1}}"#.data(using: .utf8)!
        let aqi = HallstatWeatherParser.parseAirQuality(data: aqiData)
        XCTAssertEqual(aqi?.usAqi, 58)
        XCTAssertEqual(aqi?.categoryLabel, "Moderate")
    }

    func testPrivateLanHostDetection() {
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("192.168.0.55"))
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("10.0.0.12:8675"))
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("172.16.4.2"))
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("172.31.255.1"))
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("powerwall.local"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("example.com"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("10.attacker.com"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("172.16.bad.net"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("172.32.0.1"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("192.168.0.55@evil.com"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("8.8.8.8"))

        XCTAssertEqual(HallstatEnergyParser.normalizePrivateSubnetPrefix("192.168.0.55"), "192.168.0")
        XCTAssertEqual(HallstatEnergyParser.normalizePrivateSubnetPrefix("172.20.5"), "172.20.5")
        XCTAssertNil(HallstatEnergyParser.normalizePrivateSubnetPrefix("8.8.8"))
        XCTAssertNil(HallstatEnergyParser.normalizePrivateSubnetPrefix("172.32.0"))

        XCTAssertEqual(HallstatPrivacy.gridKey(lat: 37.7749, lon: -122.4194, approximate: true), "37.77,-122.42")
        XCTAssertEqual(HallstatPrivacy.gridKey(lat: 37.7749, lon: -122.4194, approximate: false), "37.7749,-122.4194")
    }

    func testProxyBaseUrlValidation() {
        XCTAssertNil(HallstatEnergyParser.proxyBaseUrlError("http://192.168.0.20:8675"))
        XCTAssertNil(HallstatEnergyParser.proxyBaseUrlError("http://pypowerwall.local:8675/"))
        XCTAssertNil(HallstatEnergyParser.proxyBaseUrlError("https://10.0.0.5:8443"))
        XCTAssertNil(HallstatEnergyParser.proxyBaseUrlError("https://proxy.example.com/pw"))

        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError(""))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("http://proxy.example.com:8675"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("ftp://192.168.0.20"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("192.168.0.20:8675"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("http://user:pw@192.168.0.20:8675"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("http://192.168.0.20:8675/?x=1"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("http://192.168.0.20:8675/#frag"))
        XCTAssertNotNil(HallstatEnergyParser.proxyBaseUrlError("http://8.8.8.8"))

        XCTAssertEqual(
            HallstatEnergyParser.validatedProxyBaseUrl("http://192.168.0.20:8675/")?.absoluteString,
            "http://192.168.0.20:8675"
        )
        XCTAssertEqual(
            HallstatEnergyParser.validatedProxyBaseUrl("HTTPS://Proxy.Example.com/pw/")?.absoluteString,
            "https://proxy.example.com/pw"
        )
        XCTAssertNil(HallstatEnergyParser.validatedProxyBaseUrl("http://proxy.example.com"))
    }

    private func makeStore(seed: [String: String] = [:]) -> (HallstatStore, HallstatInMemorySecureStorage) {
        let suite = "hallstat.tests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        let secure = HallstatInMemorySecureStorage(seed: seed)
        return (HallstatStore(defaults: defaults, secureStorage: secure), secure)
    }

    func testTlsPinMapNeverOverwritesExistingPin() {
        let (store, _) = makeStore()
        XCTAssertEqual(HallstatStore.tlsPinKey(host: "192.168.0.55", port: 443), "192.168.0.55")
        XCTAssertEqual(HallstatStore.tlsPinKey(host: "10.0.0.5", port: 8443), "10.0.0.5:8443")

        XCTAssertEqual(store.pinTlsIfAbsent("AA11", for: "192.168.0.55"), .pinned)
        XCTAssertEqual(store.pinTlsIfAbsent("aa11", for: "192.168.0.55"), .matched)
        XCTAssertEqual(store.pinTlsIfAbsent("bb22", for: "192.168.0.55"), .mismatch)
        XCTAssertEqual(store.gatewayTlsPin(for: "192.168.0.55"), "aa11")

        XCTAssertEqual(store.pinTlsIfAbsent("cc33", for: "10.0.0.5:8443"), .pinned)
        XCTAssertEqual(store.gatewayTlsPin(for: "10.0.0.5:8443"), "cc33")
        XCTAssertEqual(store.gatewayTlsPin(for: "192.168.0.55"), "aa11")
        XCTAssertEqual(store.tlsPins().count, 2)
    }

    func testLegacyPinMigratesIntoMap() {
        let (store, secure) = makeStore(seed: [
            "pw_tls_pin_host": "192.168.0.55",
            "pw_tls_pin": "DEADBEEF",
            "pw_token": "legacy-token"
        ])
        XCTAssertEqual(store.gatewayTlsPin(for: "192.168.0.55"), "deadbeef")
        XCTAssertNil(secure.read(account: "pw_tls_pin_host"))
        XCTAssertNil(secure.read(account: "pw_tls_pin"))
        XCTAssertNil(secure.read(account: "pw_token"))
        XCTAssertNotNil(secure.read(account: "pw_tls_pins"))
    }

    func testGatewayTokensAreHostScopedAndClearedWithCredentials() {
        let (store, secure) = makeStore()
        store.setCachedGatewayToken("tok-a", for: "192.168.0.55")
        store.setCachedGatewayToken("tok-b", for: "192.168.0.56")
        XCTAssertEqual(store.cachedGatewayToken(for: "192.168.0.55"), "tok-a")
        XCTAssertEqual(store.cachedGatewayToken(for: "192.168.0.56"), "tok-b")
        XCTAssertEqual(store.cachedGatewayToken(for: "192.168.0.57"), "")

        store.pinTlsIfAbsent("aa11", for: "192.168.0.55")
        store.clearPowerwallCredentials()
        XCTAssertEqual(store.cachedGatewayToken(for: "192.168.0.55"), "")
        XCTAssertEqual(store.cachedGatewayToken(for: "192.168.0.56"), "")
        XCTAssertTrue(store.tlsPins().isEmpty)
        XCTAssertTrue(secure.allAccounts().isEmpty)
    }

    func testIpFallbackIsOptInByDefault() {
        let (store, _) = makeStore()
        XCTAssertFalse(store.allowIpFallback)
    }

    func testBlackThemePersistenceAndPalette() {
        let (store, _) = makeStore()
        store.themeMode = .black
        XCTAssertEqual(store.themeMode, .black)
        XCTAssertEqual(store.appFont, .sans)
        store.appFont = .poppins
        XCTAssertEqual(store.appFont, .poppins)
        XCTAssertEqual(HallstatStore.snapFontScale(92), 100)
        XCTAssertEqual(HallstatStore.snapFontScale(112), 110)
        XCTAssertEqual(HallstatStore.snapFontScale(113), 115)
        XCTAssertEqual(HallstatStore.snapFontScale(137), 135)
        XCTAssertEqual(HallstatStore.snapFontScale(220), 200)
        store.fontScalePercent = 118
        XCTAssertEqual(store.fontScalePercent, 120)
        let oledPalette = HallstatPalette(isDark: true, isBlack: true)
        XCTAssertTrue(oledPalette.isDark)
        XCTAssertTrue(oledPalette.isBlack)
        XCTAssertEqual(oledPalette.background, .black)
        XCTAssertEqual(oledPalette.surface, .black)
        XCTAssertEqual(HallstatDefaults.maxVisibleSlots, 20)
    }

    func testUtcOffsetAndRefreshStaleness() {
        XCTAssertEqual(LocationWeather.formatUtcOffset(0), "UTC+0")
        XCTAssertEqual(LocationWeather.formatUtcOffset(32400), "UTC+9")
        XCTAssertEqual(LocationWeather.formatUtcOffset(-28800), "UTC-8")
        XCTAssertEqual(LocationWeather.formatUtcOffset(19800), "UTC+5:30")

        let fixedNow = Date(timeIntervalSince1970: 1_734_735_600) // 2024-12-20T23:00:00Z
        let freshWeather = LocationWeather(
            locationId: "tokyo",
            tempF: 42,
            feelsLikeF: 39,
            highF: 48,
            lowF: 35,
            humidityPercent: 55,
            windSpeedMph: 6,
            windCardinal: "N",
            uvIndex: 2,
            weatherCode: 1,
            conditionLabel: "Mostly Clear",
            sunrise: "6:45 AM",
            sunset: "4:32 PM",
            sunriseIso: "2024-12-20T06:45",
            sunsetIso: "2024-12-20T16:32",
            hourlyRestOfDay: [],
            dailyForecast: [],
            hazards: [],
            airQuality: nil,
            updatedAt: fixedNow.addingTimeInterval(-1800),
            timezoneId: "Asia/Tokyo",
            utcOffsetSeconds: 32400
        )
        XCTAssertFalse(freshWeather.isRefreshStale(at: fixedNow))
        XCTAssertEqual(freshWeather.formattedCurrentTimeWithUtc(at: fixedNow, use24Hour: true), "Current time: 08:00 (UTC+9)")
        XCTAssertEqual(freshWeather.formattedCurrentTimeWithUtc(at: fixedNow, use24Hour: false), "Current time: 8:00 AM (UTC+9)")

        var staleWeather = freshWeather
        staleWeather.updatedAt = fixedNow.addingTimeInterval(-3605)
        XCTAssertTrue(staleWeather.isRefreshStale(at: fixedNow))
        XCTAssertTrue(staleWeather.formattedLastRefreshed(at: fixedNow, use24Hour: false).contains("(60 min ago)"))

        var sameTzCity = freshWeather
        sameTzCity.timezoneId = "Asia/Tokyo"
        XCTAssertTrue(sameTzCity.isSameTimeZone(as: freshWeather, at: fixedNow))

        var diffTzCity = freshWeather
        diffTzCity.timezoneId = "America/Los_Angeles"
        diffTzCity.utcOffsetSeconds = -28800
        XCTAssertFalse(diffTzCity.isSameTimeZone(as: freshWeather, at: fixedNow))

        let pw = PowerwallStats(
            batteryPercent: 90,
            backupReservePercent: 20,
            activityState: .chargingFromSolar,
            activitySummary: "Charging",
            houseLoadKw: 2.50,
            solarPowerKw: 4.60,
            batteryFlowKw: -1.50,
            gridFlowKw: -0.60,
            gridConnected: true,
            gridStatusLabel: "Grid Connected",
            voltageV: 241,
            frequencyHz: 60,
            selfPoweredPercent: 100,
            modeUsed: .demo,
            sourceLabel: "Simulated",
            errorMessage: nil
        )
        let explanation = pw.detailedFlowExplanation(wallConnector: WallConnectorStats(), showWallCharger: true)
        XCTAssertTrue(explanation.contains("Solar powering home"))
        XCTAssertTrue(explanation.contains("Charging Powerwall"))
        XCTAssertTrue(explanation.contains("Exporting to grid"))
    }

    func testPrecipitationTimelineRainDetectionAndRadarParsing() {
        let rainyJson = #"""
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
            "time": ["2026-12-20T12:00", "2026-12-20T13:00", "2026-12-20T14:00", "2026-12-20T15:00", "2026-12-21T00:00"],
            "temperature_2m": [55.0, 54.0, 53.4, 52.8, 49.0],
            "weather_code": [3, 51, 61, 63, 2],
            "precipitation_probability": [20, 55, 85, 90, 10],
            "precipitation": [0.0, 0.4, 1.8, 4.2, 0.0],
            "cloud_cover": [75, 88, 92, 96, 30]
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
        """#.data(using: .utf8)!

        let parsed = HallstatWeatherParser.parseOpenMeteo(locationId: "sf", data: rainyJson)
        XCTAssertNotNil(parsed)
        XCTAssertTrue(parsed?.willRainToday ?? false)
        XCTAssertEqual(parsed?.cloudCoverPercent, 92)
        XCTAssertEqual(parsed?.todayTimeline.count, 4)
        XCTAssertTrue(parsed?.todayTimeline[0].isPast ?? false)
        XCTAssertTrue(parsed?.todayTimeline[2].isNow ?? false)
        XCTAssertEqual(TempUnit.fahrenheit.formatPrecip(7.5), "0.30 in")
        XCTAssertEqual(TempUnit.celsius.formatPrecip(7.5), "7.5 mm")

        let rvData = #"{"host":"https://tilecache.rainviewer.com","radar":{"past":[{"time":1797819000,"path":"/v2/radar/abc123"}]}}"#.data(using: .utf8)!
        let frame = HallstatWeatherParser.parseRainViewerRadarFrame(data: rvData)
        XCTAssertEqual(frame?.baseUrl, "https://tilecache.rainviewer.com/v2/radar/abc123")
        XCTAssertEqual(frame?.epochSec, 1797819000)

        let coords = HallstatWeatherParser.buildRegionalGridCoords(centerLat: 37.77, centerLon: -122.42, gridSize: 3)
        XCTAssertEqual(coords.count, 9)
        let gridData = #"[{"current":{"cloud_cover":82,"precipitation":1.5,"wind_speed_10m":16.2,"wind_direction_10m":270}}]"#.data(using: .utf8)!
        let cells = HallstatWeatherParser.parseRegionalGrid(data: gridData, coords: coords)
        XCTAssertEqual(cells.count, 1)
        XCTAssertEqual(cells[0].cloudCoverPercent, 82)
        XCTAssertEqual(cells[0].windSpeedMph, 16.2, accuracy: 0.01)
        XCTAssertEqual(cells[0].windDirectionDeg, 270)

        let westFlow = WmoWeatherCodes.windFlowVector(fromDegrees: 270)
        XCTAssertEqual(westFlow.vx, 1.0, accuracy: 0.001)
        XCTAssertEqual(westFlow.vy, 0.0, accuracy: 0.001)
        let northFlow = WmoWeatherCodes.windFlowVector(fromDegrees: 0)
        XCTAssertEqual(northFlow.vx, 0.0, accuracy: 0.001)
        XCTAssertEqual(northFlow.vy, 1.0, accuracy: 0.001)

        let wx = WebMercatorProjection.lonToWorldPx(-122.42, displayZoom: 6.5)
        let wy = WebMercatorProjection.latToWorldPx(37.77, displayZoom: 6.5)
        XCTAssertEqual(WebMercatorProjection.worldPxToLon(wx, displayZoom: 6.5), -122.42, accuracy: 0.001)
        XCTAssertEqual(WebMercatorProjection.worldPxToLat(wy, displayZoom: 6.5), 37.77, accuracy: 0.001)
    }

    func testRadarTimelinePollenSolarAstronomyAndBackwardsCompatibleToggles() throws {
        // Legacy 6-field JSON stored in UserDefaults must decode cleanly with new fields defaulting to true
        let legacyJson = #"{"showSunrise":true,"showFeelsLike":false,"showWind":true,"showHumidity":true,"showUv":true,"showSunset":true}"#.data(using: .utf8)!
        let decodedToggles = try JSONDecoder().decode(WeatherMetricToggles.self, from: legacyJson)
        XCTAssertFalse(decodedToggles.showFeelsLike)
        XCTAssertTrue(decodedToggles.showWindGusts)
        XCTAssertTrue(decodedToggles.showVisibility)
        XCTAssertTrue(decodedToggles.showPollen)
        XCTAssertTrue(decodedToggles.showMoonPhase)
        XCTAssertTrue(decodedToggles.showSolarOutlook)
        XCTAssertTrue(decodedToggles.showSunArcMoon)
        XCTAssertEqual(HallstatDefaults.defaultMapZoom, 7.3, accuracy: 0.001)

        let rvTimeline = #"""
        {"host":"https://tilecache.rainviewer.com","radar":{"past":[{"time":1797817800,"path":"/v2/radar/f1"},{"time":1797818400,"path":"/v2/radar/f2"}],"nowcast":[{"time":1797819000,"path":"/v2/radar/n1"}]}}
        """#.data(using: .utf8)!
        let frames = HallstatWeatherParser.parseRainViewerTimelineFrames(data: rvTimeline)
        XCTAssertEqual(frames.count, 3)
        XCTAssertFalse(frames[0].isNowcast)
        XCTAssertTrue(frames[2].isNowcast)

        let solarJson = #"""
        {
          "current": {"time": "2026-05-01T14:00", "temperature_2m": 68.0, "relative_humidity_2m": 45, "apparent_temperature": 67.0, "weather_code": 1, "wind_speed_10m": 10.0, "wind_direction_10m": 180, "wind_gusts_10m": 19.0, "visibility": 16093.0},
          "hourly": {"time": ["2026-05-01T14:00"], "temperature_2m": [68.0], "weather_code": [1], "precipitation_probability": [5], "shortwave_radiation": [690.0]},
          "daily": {"time": ["2026-05-01"], "weather_code": [1], "temperature_2m_max": [72.0], "temperature_2m_min": [52.0], "sunrise": ["2026-05-01T06:00"], "sunset": ["2026-05-01T20:15"], "uv_index_max": [6.0], "precipitation_probability_max": [5], "sunshine_duration": [36000.0]}
        }
        """#.data(using: .utf8)!
        let parsed = try XCTUnwrap(HallstatWeatherParser.parseOpenMeteo(locationId: "munich", data: solarJson))
        XCTAssertEqual(parsed.windGustsMph, 19.0, accuracy: 0.01)
        XCTAssertEqual(parsed.peakSolarWm2(), 690.0, accuracy: 0.01)
        XCTAssertEqual(parsed.sunshineHours(), 10.0, accuracy: 0.01)

        let measuredPollenData = #"{"current":{"us_aqi":32,"alder_pollen":12.0,"birch_pollen":50.0,"grass_pollen":5.0}}"#.data(using: .utf8)!
        let measuredPollen = HallstatWeatherParser.parsePollenFromAirQualityOrEstimate(data: measuredPollenData, latitude: 48.13, weather: parsed)
        XCTAssertTrue(measuredPollen.isMeasured)
        XCTAssertEqual(measuredPollen.dominantType, "Tree")

        let estPollen = HallstatWeatherParser.parsePollenFromAirQualityOrEstimate(data: nil, latitude: 37.77, weather: parsed)
        XCTAssertFalse(estPollen.isMeasured)
        XCTAssertTrue(estPollen.badgeText.hasPrefix("Pollen "))

        XCTAssertEqual(TempUnit.fahrenheit.formatVisibility(16093.0), "10 mi")
        XCTAssertEqual(TempUnit.celsius.formatVisibility(16000.0), "16 km")

        let moon = AstronomyHelper.moonPhase(at: Date(timeIntervalSince1970: 1_734_739_200))
        XCTAssertTrue((0...100).contains(moon.illuminationPercent))
        XCTAssertFalse(moon.phaseName.isEmpty)

        let daylight = AstronomyHelper.daylightProgress(
            sunriseIso: "2026-12-20T07:20",
            sunsetIso: "2026-12-20T16:54",
            timeZone: TimeZone(identifier: "America/Los_Angeles")!,
            now: Date(timeIntervalSince1970: 1_797_800_400)
        )
        XCTAssertTrue(daylight.daylightDurationLabel.contains("daylight"))
    }

    func testMetNorwayFailoverParserAndSolarIrradianceSynthesis() throws {
        let metJson = #"""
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
        """#.data(using: .utf8)!

        let iso = ISO8601DateFormatter()
        let fixedNow = try XCTUnwrap(iso.date(from: "2026-12-21T20:10:00Z"))
        let parsed = try XCTUnwrap(
            HallstatWeatherParser.parseMetNorway(
                locationId: "sjc",
                data: metJson,
                latitude: 37.33,
                longitude: -121.89,
                timezoneIdHint: "America/Los_Angeles",
                utcOffsetHint: -28800,
                now: fixedNow
            )
        )
        XCTAssertFalse(parsed.isOfflineFallback)
        XCTAssertEqual(parsed.tempF, 61.7, accuracy: 0.2)
        XCTAssertEqual(parsed.weatherCode, 1)
        XCTAssertEqual(parsed.todayTimeline.count, 24)
        XCTAssertGreaterThanOrEqual(parsed.hourlyRestOfDay.count, 2)
        XCTAssertEqual(parsed.dailyForecast.count, 1)
        XCTAssertEqual(parsed.dailyForecast[0].weatherCode, 61)
        XCTAssertEqual(parsed.dailyForecast[0].precipProbPercent, 72)
        XCTAssertGreaterThan(parsed.peakSolarWm2(), 350.0)
        XCTAssertGreaterThan(parsed.sunshineHours(), 3.0)

        let gridCoords = HallstatWeatherParser.buildRegionalGridCoords(centerLat: 37.33, centerLon: -121.89, gridSize: 5)
        let synthCells = HallstatWeatherParser.synthesizeRegionalCells(coords: gridCoords, weather: parsed)
        XCTAssertEqual(synthCells.count, 25)
    }

    @MainActor
    func testFeelsLikeThemeLeaveMapZoomedInAndRc4Version() throws {
        let (store, _) = makeStore()
        XCTAssertTrue(store.leaveMapZoomedIn)
        XCTAssertEqual(store.savedMapZoom, HallstatDefaults.defaultMapZoom, accuracy: 0.001)
        XCTAssertEqual(HallstatDefaults.versionName, "1.0.0-rc.4")
        XCTAssertEqual(HallstatDefaults.buildNumber, 7)

        let vm = HallstatViewModel(store: store)
        XCTAssertTrue(vm.leaveMapZoomedIn)
        vm.onMapViewportChanged(lat: 37.77, lon: -122.42, zoom: 8.9)
        XCTAssertEqual(vm.mapZoom, 8.9, accuracy: 0.001)
        XCTAssertEqual(store.savedMapZoom, 8.9, accuracy: 0.001)

        // Switching locations preserves manual zoom when leaveMapZoomedIn is enabled
        vm.onLocationTapped("custom_2")
        XCTAssertEqual(vm.mapZoom, 8.9, accuracy: 0.001)

        // Recentering without resetting zoom keeps manual zoom
        vm.resetMapViewport(resetZoom: false)
        XCTAssertEqual(vm.mapZoom, 8.9, accuracy: 0.001)

        // Explicit zoom reset returns to default 7.3
        vm.resetMapViewport(resetZoom: true)
        XCTAssertEqual(vm.mapZoom, HallstatDefaults.defaultMapZoom, accuracy: 0.001)

        store.themeMode = .feelsLike
        XCTAssertEqual(store.themeMode, .feelsLike)

        let iso = ISO8601DateFormatter()
        let midday = try XCTUnwrap(iso.date(from: "2026-12-24T20:15:00Z"))
        let midnight = try XCTUnwrap(iso.date(from: "2026-12-24T10:00:00Z"))

        func makeWeather(code: Int, cloud: Int, feelsF: Double = 74.0) -> LocationWeather {
            LocationWeather(
                locationId: "test",
                tempF: feelsF,
                feelsLikeF: feelsF,
                highF: feelsF + 4,
                lowF: feelsF - 8,
                humidityPercent: 50,
                windSpeedMph: 6,
                windCardinal: "W",
                uvIndex: 4,
                weatherCode: code,
                conditionLabel: WmoWeatherCodes.label(for: code),
                sunrise: "7:20 AM",
                sunset: "4:55 PM",
                sunriseIso: "2026-12-24T07:20",
                sunsetIso: "2026-12-24T16:55",
                hourlyRestOfDay: [],
                dailyForecast: [],
                hazards: [],
                airQuality: nil,
                updatedAt: midday,
                timezoneId: "America/Los_Angeles",
                utcOffsetSeconds: -28800,
                cloudCoverPercent: cloud
            )
        }

        let sunnyMood = FeelsLikeMood.resolve(for: makeWeather(code: 0, cloud: 8), now: midday)
        XCTAssertEqual(sunnyMood, .sunnyWarm)
        XCTAssertFalse(sunnyMood.isDark)
        let sunnyPal = HallstatPalette(feelsLikeMood: sunnyMood, feelsLikeTempF: 78)
        XCTAssertFalse(sunnyPal.isDark)
        XCTAssertEqual(sunnyPal.feelsLikeMood, .sunnyWarm)

        let grayMood = FeelsLikeMood.resolve(for: makeWeather(code: 3, cloud: 92, feelsF: 54), now: midday)
        XCTAssertEqual(grayMood, .cloudyGray)
        XCTAssertFalse(grayMood.isDark)

        XCTAssertEqual(FeelsLikeMood.resolve(for: makeWeather(code: 63, cloud: 95), now: midday), .rainySlate)
        XCTAssertEqual(FeelsLikeMood.resolve(for: makeWeather(code: 73, cloud: 90, feelsF: 26), now: midday), .snowyFrost)
        XCTAssertEqual(FeelsLikeMood.resolve(for: makeWeather(code: 95, cloud: 98), now: midday), .stormyDusk)
        XCTAssertEqual(FeelsLikeMood.resolve(for: makeWeather(code: 0, cloud: 10), now: midnight), .nightClear)
        XCTAssertEqual(FeelsLikeMood.resolve(for: makeWeather(code: 3, cloud: 90), now: midnight), .nightCloudy)
    }
}
