import Foundation

public enum ThemeMode: String, Codable, CaseIterable, Identifiable {
    case dark = "Dark"
    case black = "Black"
    case light = "Light"
    case system = "System"
    public var id: String { rawValue }
}

public enum TempUnit: String, Codable, CaseIterable, Identifiable {
    case fahrenheit = "F"
    case celsius = "C"
    public var id: String { rawValue }
    public var symbol: String { self == .fahrenheit ? "°F" : "°C" }

    public func formatTemp(_ tempF: Double) -> String {
        let value = self == .fahrenheit ? tempF : (tempF - 32.0) * 5.0 / 9.0
        return "\(Int(value.rounded()))°"
    }

    public func formatWind(_ mph: Double) -> String {
        if self == .fahrenheit {
            return "\(Int(mph.rounded())) mph"
        }
        return "\(Int((mph * 1.60934).rounded())) km/h"
    }
}

public enum RefreshInterval: Int, Codable, CaseIterable, Identifiable {
    case oneMinute = 60
    case fiveMinutes = 300
    case fifteenMinutes = 900
    case oneHour = 3600

    public var id: Int { rawValue }
    public var label: String {
        switch self {
        case .oneMinute: return "1 min"
        case .fiveMinutes: return "5 min"
        case .fifteenMinutes: return "15 min"
        case .oneHour: return "1 hour"
        }
    }
}

public enum WeatherFeedProvider: String, Codable, CaseIterable, Identifiable {
    case openMeteo = "open-meteo"
    case noaaNws = "noaa"
    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .openMeteo: return "Open-Meteo (Global Free)"
        case .noaaNws: return "NOAA / NWS (US + Open-Meteo)"
        }
    }
}

public enum PowerwallConnectionMode: String, Codable, CaseIterable, Identifiable {
    case demo = "demo"
    case localGateway = "gateway"
    case pypowerwallProxy = "proxy"

    public var id: String { rawValue }
    public var label: String {
        switch self {
        case .demo: return "Live Demo Simulation"
        case .localGateway: return "Local Gateway HTTPS (PW2/+)"
        case .pypowerwallProxy: return "pypowerwall / Proxy (PW3)"
        }
    }
    public var badgeLabel: String {
        switch self {
        case .demo: return "DEMO"
        case .localGateway: return "LAN LIVE"
        case .pypowerwallProxy: return "PROXY"
        }
    }
}

public enum PowerwallActivityState: String, Codable {
    case chargingFromSolar
    case chargingFromGrid
    case poweringHome
    case exportingSolar
    case standby
    case offGridBackup
}

public enum HazardSeverity: Int, Codable, Comparable {
    case advisory = 0
    case moderate = 1
    case severe = 2
    case extreme = 3

    public static func < (lhs: HazardSeverity, rhs: HazardSeverity) -> Bool {
        lhs.rawValue < rhs.rawValue
    }

    public var label: String {
        switch self {
        case .advisory: return "Advisory"
        case .moderate: return "Moderate"
        case .severe: return "Severe"
        case .extreme: return "Extreme"
        }
    }
}

public struct WeatherHazard: Codable, Identifiable, Equatable {
    public let id: String
    public let event: String
    public let severity: HazardSeverity
    public let headline: String
    public let description: String
    public let instruction: String
    public let expires: String
    public let source: String

    public init(
        id: String,
        event: String,
        severity: HazardSeverity,
        headline: String,
        description: String,
        instruction: String,
        expires: String,
        source: String
    ) {
        self.id = id
        self.event = event
        self.severity = severity
        self.headline = headline
        self.description = description
        self.instruction = instruction
        self.expires = expires
        self.source = source
    }
}

public enum AqiSeverity: String, Codable {
    case good = "Good"
    case moderate = "Moderate"
    case sensitive = "Sensitive"
    case unhealthy = "Unhealthy"
    case veryUnhealthy = "Very Unhealthy"
    case hazardous = "Hazardous"

    public var darkHex: UInt32 {
        switch self {
        case .good: return 0x10B981
        case .moderate: return 0xF59E0B
        case .sensitive: return 0xF97316
        case .unhealthy: return 0xEF4444
        case .veryUnhealthy: return 0xE11D48
        case .hazardous: return 0x9F1239
        }
    }

    public static func from(usAqi: Int) -> AqiSeverity {
        if usAqi <= 50 { return .good }
        if usAqi <= 100 { return .moderate }
        if usAqi <= 150 { return .sensitive }
        if usAqi <= 200 { return .unhealthy }
        if usAqi <= 300 { return .veryUnhealthy }
        return .hazardous
    }
}

public struct AirQualitySnapshot: Codable, Equatable {
    public let usAqi: Int
    public let pm25: Double
    public let pm10: Double
    public let categoryLabel: String

    public var severity: AqiSeverity { AqiSeverity.from(usAqi: usAqi) }

    public init(usAqi: Int, pm25: Double, pm10: Double, categoryLabel: String) {
        self.usAqi = usAqi
        self.pm25 = pm25
        self.pm10 = pm10
        self.categoryLabel = categoryLabel
    }
}

public struct WeatherMetricToggles: Codable, Equatable {
    public var showSunrise: Bool = true
    public var showFeelsLike: Bool = true
    public var showWind: Bool = true
    public var showHumidity: Bool = true
    public var showUv: Bool = true
    public var showSunset: Bool = true

    public init(
        showSunrise: Bool = true,
        showFeelsLike: Bool = true,
        showWind: Bool = true,
        showHumidity: Bool = true,
        showUv: Bool = true,
        showSunset: Bool = true
    ) {
        self.showSunrise = showSunrise
        self.showFeelsLike = showFeelsLike
        self.showWind = showWind
        self.showHumidity = showHumidity
        self.showUv = showUv
        self.showSunset = showSunset
    }

    public var anyEnabled: Bool {
        showSunrise || showFeelsLike || showWind || showHumidity || showUv || showSunset
    }
}

public struct LocationSlot: Codable, Identifiable, Equatable {
    public let id: String
    public let isCurrentLocation: Bool
    public var name: String
    public var region: String
    public var latitude: Double
    public var longitude: Double

    public init(
        id: String,
        isCurrentLocation: Bool,
        name: String,
        region: String,
        latitude: Double,
        longitude: Double
    ) {
        self.id = id
        self.isCurrentLocation = isCurrentLocation
        self.name = name
        self.region = region
        self.latitude = latitude
        self.longitude = longitude
    }
}

public struct GeocodedCity: Codable, Identifiable, Equatable {
    public var id: String { "\(name)_\(latitude)_\(longitude)" }
    public let name: String
    public let region: String
    public let country: String
    public let latitude: Double
    public let longitude: Double

    public var subtitle: String {
        [region, country].filter { !$0.isEmpty }.joined(separator: ", ")
    }
}

public struct HourlyForecastItem: Codable, Identifiable, Equatable {
    public var id: String { "\(timeLabel)_\(isoTimestamp)_\(tempF)" }
    public let timeLabel: String
    public let tempF: Double
    public let weatherCode: Int
    public let condition: String
    public let precipProbPercent: Int
    public let isNow: Bool
    public let isoTimestamp: String

    public init(
        timeLabel: String,
        tempF: Double,
        weatherCode: Int,
        condition: String,
        precipProbPercent: Int,
        isNow: Bool,
        isoTimestamp: String = ""
    ) {
        self.timeLabel = timeLabel
        self.tempF = tempF
        self.weatherCode = weatherCode
        self.condition = condition
        self.precipProbPercent = precipProbPercent
        self.isNow = isNow
        self.isoTimestamp = isoTimestamp
    }

    public func formattedTime(use24Hour: Bool) -> String {
        if isNow { return "Now" }
        let parts = isoTimestamp.split(separator: "T")
        guard parts.count == 2, let hour = Int(parts[1].prefix(2)) else { return timeLabel }
        if use24Hour { return String(format: "%02d:00", hour) }
        let suffix = hour >= 12 ? "PM" : "AM"
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(h12) \(suffix)"
    }
}

public struct DailyForecastItem: Codable, Identifiable, Equatable {
    public var id: String { "\(dayLabel)_\(dateLabel)" }
    public let dayLabel: String
    public let dateLabel: String
    public let weatherCode: Int
    public let condition: String
    public let lowF: Double
    public let highF: Double
    public let precipProbPercent: Int
}

public struct LocationWeather: Codable, Equatable {
    public let locationId: String
    public let tempF: Double
    public let feelsLikeF: Double
    public let highF: Double
    public let lowF: Double
    public let humidityPercent: Int
    public let windSpeedMph: Double
    public let windCardinal: String
    public let uvIndex: Double
    public let weatherCode: Int
    public let conditionLabel: String
    public let sunrise: String
    public let sunset: String
    public let sunriseIso: String
    public let sunsetIso: String
    public let hourlyRestOfDay: [HourlyForecastItem]
    public let dailyForecast: [DailyForecastItem]
    public var hazards: [WeatherHazard]
    public var airQuality: AirQualitySnapshot?
    public var updatedAt: Date
    public var timezoneId: String
    public var utcOffsetSeconds: Int?

    public init(
        locationId: String,
        tempF: Double,
        feelsLikeF: Double,
        highF: Double,
        lowF: Double,
        humidityPercent: Int,
        windSpeedMph: Double,
        windCardinal: String,
        uvIndex: Double,
        weatherCode: Int,
        conditionLabel: String,
        sunrise: String,
        sunset: String,
        sunriseIso: String,
        sunsetIso: String,
        hourlyRestOfDay: [HourlyForecastItem],
        dailyForecast: [DailyForecastItem],
        hazards: [WeatherHazard],
        airQuality: AirQualitySnapshot?,
        updatedAt: Date = Date(),
        timezoneId: String = "",
        utcOffsetSeconds: Int? = nil
    ) {
        self.locationId = locationId
        self.tempF = tempF
        self.feelsLikeF = feelsLikeF
        self.highF = highF
        self.lowF = lowF
        self.humidityPercent = humidityPercent
        self.windSpeedMph = windSpeedMph
        self.windCardinal = windCardinal
        self.uvIndex = uvIndex
        self.weatherCode = weatherCode
        self.conditionLabel = conditionLabel
        self.sunrise = sunrise
        self.sunset = sunset
        self.sunriseIso = sunriseIso
        self.sunsetIso = sunsetIso
        self.hourlyRestOfDay = hourlyRestOfDay
        self.dailyForecast = dailyForecast
        self.hazards = hazards
        self.airQuality = airQuality
        self.updatedAt = updatedAt
        self.timezoneId = timezoneId
        self.utcOffsetSeconds = utcOffsetSeconds
    }

    public func formattedSunrise(use24Hour: Bool) -> String {
        Self.formatClock(iso: sunriseIso, fallback: sunrise, use24Hour: use24Hour)
    }

    public func formattedSunset(use24Hour: Bool) -> String {
        Self.formatClock(iso: sunsetIso, fallback: sunset, use24Hour: use24Hour)
    }

    public func resolvedTimeZone() -> TimeZone {
        if !timezoneId.isEmpty, let tz = TimeZone(identifier: timezoneId) {
            return tz
        }
        if let secs = utcOffsetSeconds, let tz = TimeZone(secondsFromGMT: secs) {
            return tz
        }
        return .current
    }

    public static func formatUtcOffset(_ totalSeconds: Int) -> String {
        if totalSeconds == 0 { return "UTC+0" }
        let sign = totalSeconds >= 0 ? "+" : "-"
        let absSec = abs(totalSeconds)
        let hours = absSec / 3600
        let mins = (absSec % 3600) / 60
        if mins == 0 {
            return "UTC\(sign)\(hours)"
        }
        return String(format: "UTC%@%d:%02d", sign, hours, mins)
    }

    public func resolvedOffsetSeconds(at now: Date = Date()) -> Int {
        let tz = resolvedTimeZone()
        if !timezoneId.isEmpty, TimeZone(identifier: timezoneId) != nil {
            return tz.secondsFromGMT(for: now)
        }
        return utcOffsetSeconds ?? tz.secondsFromGMT(for: now)
    }

    public func isSameTimeZone(as referenceWeather: LocationWeather?, at now: Date = Date()) -> Bool {
        if let ref = referenceWeather {
            if !timezoneId.isEmpty, !ref.timezoneId.isEmpty,
               timezoneId.caseInsensitiveCompare(ref.timezoneId) == .orderedSame {
                return true
            }
            return resolvedOffsetSeconds(at: now) == ref.resolvedOffsetSeconds(at: now)
        }
        let localTz = TimeZone.current
        if !timezoneId.isEmpty, timezoneId.caseInsensitiveCompare(localTz.identifier) == .orderedSame {
            return true
        }
        return resolvedOffsetSeconds(at: now) == localTz.secondsFromGMT(for: now)
    }

    public func formattedCurrentTimeWithUtc(at now: Date = Date(), use24Hour: Bool) -> String {
        let tz = resolvedTimeZone()
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.amSymbol = "AM"
        fmt.pmSymbol = "PM"
        fmt.timeZone = tz
        fmt.dateFormat = use24Hour ? "HH:mm" : "h:mm a"
        let timeStr = fmt.string(from: now)
        let offsetSecs = resolvedOffsetSeconds(at: now)
        return "Current time: \(timeStr) (\(Self.formatUtcOffset(offsetSecs)))"
    }

    public func formattedLastRefreshed(at now: Date = Date(), use24Hour: Bool) -> String {
        let timeFmt = DateFormatter()
        timeFmt.locale = Locale(identifier: "en_US_POSIX")
        timeFmt.amSymbol = "AM"
        timeFmt.pmSymbol = "PM"
        timeFmt.timeZone = .current
        timeFmt.dateFormat = use24Hour ? "HH:mm" : "h:mm a"

        let dateFmt = DateFormatter()
        dateFmt.locale = Locale(identifier: "en_US")
        dateFmt.timeZone = .current
        dateFmt.dateFormat = "MMMM d, yyyy"

        let mins = max(0, Int(now.timeIntervalSince(updatedAt) / 60.0))
        let agoLabel = mins == 0 ? "(<1 min ago)" : "(\(mins) min ago)"
        return "Last refreshed at \(timeFmt.string(from: updatedAt)) on \(dateFmt.string(from: updatedAt)) \(agoLabel)"
    }

    public func isRefreshStale(at now: Date = Date()) -> Bool {
        now.timeIntervalSince(updatedAt) > 3600
    }

    private static func formatClock(iso: String, fallback: String, use24Hour: Bool) -> String {
        let parts = iso.split(separator: "T")
        guard parts.count == 2 else { return fallback }
        let t = String(parts[1])
        guard let hour = Int(t.prefix(2)) else { return fallback }
        let minute = String(t.dropFirst(3).prefix(2))
        if use24Hour { return String(format: "%02d:%@", hour, minute) }
        let suffix = hour >= 12 ? "PM" : "AM"
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(h12):\(minute) \(suffix)"
    }
}

public struct WallConnectorStats: Codable, Equatable {
    public let isEnabled: Bool
    public let host: String
    public let isReachable: Bool
    public let vehicleConnected: Bool
    public let isCharging: Bool
    public let powerKw: Double
    public let currentAmps: Double
    public let gridVoltageV: Double?
    public let gridHz: Double?
    public let statusLabel: String

    public init(
        isEnabled: Bool = true,
        host: String = HallstatDefaults.defaultWallConnectorHost,
        isReachable: Bool = false,
        vehicleConnected: Bool = false,
        isCharging: Bool = false,
        powerKw: Double = 0.0,
        currentAmps: Double = 0.0,
        gridVoltageV: Double? = nil,
        gridHz: Double? = nil,
        statusLabel: String = "Unplugged"
    ) {
        self.isEnabled = isEnabled
        self.host = host
        self.isReachable = isReachable
        self.vehicleConnected = vehicleConnected
        self.isCharging = isCharging
        self.powerKw = powerKw
        self.currentAmps = currentAmps
        self.gridVoltageV = gridVoltageV
        self.gridHz = gridHz
        self.statusLabel = statusLabel
    }
}

public struct PowerwallStats: Codable, Equatable {
    public let batteryPercent: Double
    public let backupReservePercent: Double
    public let activityState: PowerwallActivityState
    public let activitySummary: String
    public let houseLoadKw: Double
    public let solarPowerKw: Double
    public let batteryFlowKw: Double
    public let gridFlowKw: Double
    public let gridConnected: Bool
    public let gridStatusLabel: String
    public let voltageV: Double?
    public let frequencyHz: Double?
    public let selfPoweredPercent: Int
    public let modeUsed: PowerwallConnectionMode
    public let sourceLabel: String
    public let errorMessage: String?

    public func detailedFlowExplanation(wallConnector: WallConnectorStats, showWallCharger: Bool) -> String {
        if let err = errorMessage, !err.isEmpty { return err }
        let fmt: (Double) -> String = { String(format: "%.2f", abs($0)) }
        let solarActive = solarPowerKw > 0.05
        let houseActive = houseLoadKw > 0.05
        let pwCharging = batteryFlowKw < -0.05
        let pwDischarging = batteryFlowKw > 0.05
        let gridPulling = gridFlowKw > 0.05
        let gridExporting = gridFlowKw < -0.05
        let evCharging = showWallCharger && wallConnector.isCharging

        var parts: [String] = []
        if !gridConnected {
            parts.append("Off-grid backup")
            if solarActive { parts.append("Solar generating \(fmt(solarPowerKw)) kW") }
            if pwDischarging {
                parts.append("Powerwall powering home (\(fmt(batteryFlowKw)) kW)")
            } else if pwCharging {
                parts.append("Charging Powerwall from solar (+\(fmt(batteryFlowKw)) kW)")
            }
        } else if solarActive {
            if pwDischarging && gridPulling {
                parts.append("Solar (\(fmt(solarPowerKw)) kW), Powerwall & Grid powering home")
            } else if pwDischarging {
                parts.append("Solar (\(fmt(solarPowerKw)) kW) & Powerwall (\(fmt(batteryFlowKw)) kW) powering home")
            } else if gridPulling {
                parts.append("Solar (\(fmt(solarPowerKw)) kW) & Grid (\(fmt(gridFlowKw)) kW) powering home")
            } else if houseActive {
                parts.append("Solar powering home (\(fmt(houseLoadKw)) kW)")
            } else {
                parts.append("Solar generating \(fmt(solarPowerKw)) kW")
            }
            if pwCharging {
                parts.append("Charging Powerwall (+\(fmt(batteryFlowKw)) kW)")
            }
            if gridExporting {
                parts.append("Exporting to grid (\(fmt(gridFlowKw)) kW)")
            }
        } else {
            if pwDischarging && gridPulling {
                parts.append("Powerwall (\(fmt(batteryFlowKw)) kW) & Grid (\(fmt(gridFlowKw)) kW) powering home")
            } else if pwDischarging {
                parts.append("Powerwall powering home (\(fmt(batteryFlowKw)) kW)")
            } else if pwCharging {
                parts.append("Charging Powerwall from grid (+\(fmt(batteryFlowKw)) kW)")
                if houseActive {
                    parts.append("Grid powering home (\(fmt(houseLoadKw)) kW)")
                }
            } else if gridPulling {
                parts.append("Powering home from grid (\(fmt(gridFlowKw)) kW)")
            } else {
                parts.append("Standby (holding \(Int(backupReservePercent.rounded()))% reserve)")
            }
            if gridExporting {
                parts.append("Exporting to grid (\(fmt(gridFlowKw)) kW)")
            }
        }

        if evCharging {
            parts.append("Charging EV (\(fmt(wallConnector.powerKw)) kW)")
        }
        return parts.joined(separator: " • ")
    }
}

public struct PowerwallConfig: Codable, Equatable {
    public var mode: PowerwallConnectionMode
    public var gatewayHost: String
    public var gatewayEmail: String
    public var gatewayPassword: String
    public var proxyBaseUrl: String
    public var showWallCharger: Bool
    public var wallConnectorHost: String

    public init(
        mode: PowerwallConnectionMode = .demo,
        gatewayHost: String = HallstatDefaults.defaultPowerwallHost,
        gatewayEmail: String = "",
        gatewayPassword: String = "",
        proxyBaseUrl: String = "",
        showWallCharger: Bool = true,
        wallConnectorHost: String = HallstatDefaults.defaultWallConnectorHost
    ) {
        self.mode = mode
        self.gatewayHost = gatewayHost
        self.gatewayEmail = gatewayEmail
        self.gatewayPassword = gatewayPassword
        self.proxyBaseUrl = proxyBaseUrl
        self.showWallCharger = showWallCharger
        self.wallConnectorHost = wallConnectorHost
    }
}

public enum TeslaDeviceKind: String, Codable {
    case powerwall
    case wallConnector
}

public struct DiscoveredTeslaDevice: Identifiable, Equatable {
    public var id: String { "\(kind.rawValue)_\(ip)" }
    public let ip: String
    public let kind: TeslaDeviceKind
    public let title: String
    public let detail: String
}

public enum HallstatDefaults {
    public static let currentLocationId = "current"
    public static let maxVisibleSlots = 20
    public static let defaultPowerwallHost = "192.168.0.55"
    public static let defaultWallConnectorHost = "192.168.0.42"
    public static let defaultSubnetPrefix = "192.168.0"
    public static var versionName: String {
        if let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String, !v.isEmpty, !v.contains("$(") {
            return v
        }
        return "1.0.0-rc.2"
    }
    public static var buildNumber: Int {
        if let b = Bundle.main.infoDictionary?["CFBundleVersion"] as? String, let parsed = Int(b) {
            return parsed
        }
        return 5
    }

    public static let defaultLocations: [LocationSlot] = [
        LocationSlot(id: currentLocationId, isCurrentLocation: true, name: "Current Location", region: "Detecting...", latitude: 37.7749, longitude: -122.4194),
        LocationSlot(id: "custom_1", isCurrentLocation: false, name: "San Francisco", region: "California, US", latitude: 37.7749, longitude: -122.4194),
        LocationSlot(id: "custom_2", isCurrentLocation: false, name: "New York", region: "New York, US", latitude: 40.7128, longitude: -74.0060),
        LocationSlot(id: "custom_3", isCurrentLocation: false, name: "Tokyo", region: "Japan", latitude: 35.6762, longitude: 139.6503),
        LocationSlot(id: "custom_4", isCurrentLocation: false, name: "Hallstatt", region: "Upper Austria, AT", latitude: 47.5622, longitude: 13.6493)
    ]
}

public enum HallstatPrivacy {
    public static func roundCoord(_ value: Double, approximate: Bool) -> Double {
        if approximate {
            return (value * 100.0).rounded() / 100.0
        }
        return (value * 10000.0).rounded() / 10000.0
    }

    public static func formatCoord(_ value: Double, approximate: Bool) -> String {
        let rounded = roundCoord(value, approximate: approximate)
        return String(format: approximate ? "%.2f" : "%.4f", rounded)
    }

    public static func gridKey(lat: Double, lon: Double, approximate: Bool) -> String {
        "\(formatCoord(lat, approximate: approximate)),\(formatCoord(lon, approximate: approximate))"
    }
}

public enum WmoWeatherCodes {
    public static func label(for code: Int) -> String {
        switch code {
        case 0: return "Clear Sky"
        case 1: return "Mostly Clear"
        case 2: return "Partly Cloudy"
        case 3: return "Overcast"
        case 45, 48: return "Foggy"
        case 51, 53, 55: return "Drizzle"
        case 56, 57: return "Freezing Drizzle"
        case 61: return "Light Rain"
        case 63: return "Rain"
        case 65: return "Heavy Rain"
        case 66, 67: return "Freezing Rain"
        case 71: return "Light Snow"
        case 73: return "Snow"
        case 75: return "Heavy Snow"
        case 77: return "Snow Grains"
        case 80, 81: return "Rain Showers"
        case 82: return "Heavy Showers"
        case 85, 86: return "Snow Showers"
        case 95: return "Thunderstorm"
        case 96, 99: return "Storm & Hail"
        default: return "Partly Cloudy"
        }
    }

    public static func shortLabel(for code: Int) -> String {
        switch code {
        case 0: return "Clear"
        case 1: return "Fair"
        case 2: return "Cloudy"
        case 3: return "Overcast"
        case 45, 48: return "Fog"
        case 51, 53, 55, 56, 57: return "Drizzle"
        case 61, 63, 65, 66, 67: return "Rain"
        case 71, 73, 75, 77: return "Snow"
        case 80, 81, 82: return "Showers"
        case 85, 86: return "Flurries"
        case 95, 96, 99: return "Storm"
        default: return "Cloudy"
        }
    }

    public static func sfSymbol(for code: Int) -> String {
        switch code {
        case 0, 1: return "sun.max.fill"
        case 2: return "cloud.sun.fill"
        case 3: return "cloud.fill"
        case 45, 48: return "cloud.fog.fill"
        case 51, 53, 55, 56, 57: return "cloud.drizzle.fill"
        case 61, 63, 65, 66, 67, 80, 81, 82: return "cloud.rain.fill"
        case 71, 73, 75, 77, 85, 86: return "cloud.snow.fill"
        case 95, 96, 99: return "cloud.bolt.rain.fill"
        default: return "cloud.sun.fill"
        }
    }

    public static func cardinal(from degrees: Int) -> String {
        let normalized = ((degrees % 360) + 360) % 360
        let dirs = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]
        let idx = Int(((Double(normalized) + 22.5) / 45.0)) % 8
        return dirs[idx]
    }
}
