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
        XCTAssertTrue(HallstatEnergyParser.isPrivateLanHost("powerwall.local"))
        XCTAssertFalse(HallstatEnergyParser.isPrivateLanHost("example.com"))
    }
}
