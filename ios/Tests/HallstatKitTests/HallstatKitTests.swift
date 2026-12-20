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
}
