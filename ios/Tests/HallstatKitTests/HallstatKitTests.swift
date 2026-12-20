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
}
