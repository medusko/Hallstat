import Foundation

public enum ThemeMode: String, Codable, CaseIterable, Identifiable {
    case dark = "Dark"
    case black = "Black"
    case light = "Light"
    case feelsLike = "Feels Like"
    case system = "System"
    public var id: String { rawValue }

    public var iconName: String {
        switch self {
        case .dark: return "moon.fill"
        case .black: return "moon.stars.fill"
        case .light: return "sun.max.fill"
        case .feelsLike: return "cloud.sun.fill"
        case .system: return "circle.lefthalf.filled"
        }
    }
}

public enum AppFont: String, Codable, CaseIterable, Identifiable {
    case sans = "sans"
    case poppins = "poppins"
    case courier = "courier"
    case mono = "mono"
    case serif = "serif"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .sans: return "Sans"
        case .poppins: return "Poppins"
        case .courier: return "Courier"
        case .mono: return "Mono"
        case .serif: return "Serif"
        }
    }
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

    public func formatPrecip(_ mm: Double) -> String {
        let safeMm = max(0.0, mm)
        if self == .fahrenheit {
            let inches = safeMm / 25.4
            if safeMm < 0.05 { return "0.00 in" }
            if inches < 0.01 { return "<0.01 in" }
            return String(format: "%.2f in", inches)
        } else {
            if safeMm < 0.05 { return "0.0 mm" }
            if safeMm < 0.1 { return "<0.1 mm" }
            return String(format: "%.1f mm", safeMm)
        }
    }

    public func formatPrecipRate(_ mmPerHour: Double) -> String {
        "\(formatPrecip(mmPerHour))/h"
    }

    public func formatVisibility(_ meters: Double) -> String {
        let safeM = max(0.0, meters)
        if self == .fahrenheit {
            let miles = safeM / 1609.344
            if miles >= 9.95 { return "\(Int(miles.rounded())) mi" }
            return String(format: "%.1f mi", miles)
        } else {
            let km = safeM / 1000.0
            if km >= 9.95 { return "\(Int(km.rounded())) km" }
            return String(format: "%.1f km", km)
        }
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

    public var lightHex: UInt32 {
        switch self {
        case .good: return 0x047857
        case .moderate: return 0xB45309
        case .sensitive: return 0xC2410C
        case .unhealthy: return 0xB91C1C
        case .veryUnhealthy: return 0x9F1239
        case .hazardous: return 0x7F1D1D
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

public enum PollenLevel: String, Codable {
    case low = "Low"
    case moderate = "Moderate"
    case high = "High"
    case veryHigh = "Very High"

    public var label: String { rawValue }
    public var shortLabel: String {
        switch self {
        case .low: return "Low"
        case .moderate: return "Mod"
        case .high: return "High"
        case .veryHigh: return "V.High"
        }
    }

    public var darkHex: UInt32 {
        switch self {
        case .low: return 0x10B981
        case .moderate: return 0xF59E0B
        case .high: return 0xF97316
        case .veryHigh: return 0xEF4444
        }
    }

    public var lightHex: UInt32 {
        switch self {
        case .low: return 0x047857
        case .moderate: return 0xB45309
        case .high: return 0xC2410C
        case .veryHigh: return 0xB91C1C
        }
    }

    public static func fromIndex(_ idx: Int) -> PollenLevel {
        if idx <= 1 { return .low }
        if idx == 2 { return .moderate }
        if idx == 3 { return .high }
        return .veryHigh
    }
}

public struct PollenSnapshot: Codable, Equatable {
    public let level: PollenLevel
    public let dominantType: String
    public let treeIndex: Int
    public let grassIndex: Int
    public let weedIndex: Int
    public let peakGrainsM3: Double?
    public let isMeasured: Bool

    public init(
        level: PollenLevel,
        dominantType: String,
        treeIndex: Int,
        grassIndex: Int,
        weedIndex: Int,
        peakGrainsM3: Double? = nil,
        isMeasured: Bool = false
    ) {
        self.level = level
        self.dominantType = dominantType
        self.treeIndex = treeIndex
        self.grassIndex = grassIndex
        self.weedIndex = weedIndex
        self.peakGrainsM3 = peakGrainsM3
        self.isMeasured = isMeasured
    }

    public var badgeText: String { "Pollen \(level.shortLabel)" }

    public var summaryLine: String {
        let base = "Tree: \(Self.indexLabel(treeIndex))  |  Grass: \(Self.indexLabel(grassIndex))  |  Weed: \(Self.indexLabel(weedIndex))"
        if isMeasured, let pk = peakGrainsM3 {
            return String(format: "%@  (%.0f grains/m3)", base, pk)
        }
        return base
    }

    public static func indexLabel(_ idx: Int) -> String {
        switch idx {
        case 0: return "None"
        case 1: return "Low"
        case 2: return "Moderate"
        case 3: return "High"
        default: return "Very High"
        }
    }

    private static func grainsToIndex(_ g: Double, mod: Double, high: Double, vHigh: Double) -> Int {
        if g < 1.0 { return 0 }
        if g < mod { return 1 }
        if g < high { return 2 }
        if g < vHigh { return 3 }
        return 4
    }

    public static func fromMeasuredOrEstimate(
        alder: Double?,
        birch: Double?,
        grass: Double?,
        mugwort: Double?,
        olive: Double?,
        ragweed: Double?,
        latitude: Double,
        dayOfYear: Int,
        tempF: Double,
        humidityPercent: Int,
        windSpeedMph: Double,
        precipMm: Double,
        weatherCode: Int
    ) -> PollenSnapshot {
        let measured = [alder, birch, grass, mugwort, olive, ragweed]
        if measured.contains(where: { $0 != nil && !$0!.isNaN }) {
            let treeG = max(0.0, max(alder ?? 0.0, max(birch ?? 0.0, olive ?? 0.0)))
            let grassG = max(0.0, grass ?? 0.0)
            let weedG = max(0.0, max(mugwort ?? 0.0, ragweed ?? 0.0))
            let tIdx = grainsToIndex(treeG, mod: 15.0, high: 70.0, vHigh: 220.0)
            let gIdx = grainsToIndex(grassG, mod: 10.0, high: 35.0, vHigh: 100.0)
            let wIdx = grainsToIndex(weedG, mod: 10.0, high: 40.0, vHigh: 120.0)
            let maxIdx = max(1, max(tIdx, max(gIdx, wIdx)))
            let peak = max(treeG, max(grassG, weedG))
            let dom: String = {
                if peak < 1.0 { return "Minimal" }
                if treeG >= grassG && treeG >= weedG { return "Tree" }
                if grassG >= weedG { return "Grass" }
                return "Weed"
            }()
            return PollenSnapshot(
                level: max(tIdx, max(gIdx, wIdx)) <= 1 ? .low : PollenLevel.fromIndex(maxIdx),
                dominantType: dom,
                treeIndex: tIdx,
                grassIndex: gIdx,
                weedIndex: wIdx,
                peakGrainsM3: peak,
                isMeasured: true
            )
        }

        let clampedDoy = min(366, max(1, dayOfYear))
        let adjDoy = latitude < -10.0 ? ((clampedDoy + 182) % 365) + 1 : clampedDoy
        let subtropicalBoost = abs(latitude) < 34.0 ? 0.55 : 0.0
        func bell(_ center: Double, _ halfWidth: Double) -> Double {
            let d = abs(Double(adjDoy) - center)
            return d >= halfWidth ? 0.0 : pow(cos((d / halfWidth) * (.pi / 2.0)), 1.4)
        }
        var treeScore = bell(102.0, 58.0) * 3.1 + subtropicalBoost
        var grassScore = bell(158.0, 56.0) * 2.9 + subtropicalBoost * 0.8
        var weedScore = bell(244.0, 52.0) * 2.8 + subtropicalBoost * 0.6

        let weatherMult: Double = {
            if tempF < 37.0 { return 0.12 }
            if precipMm >= 0.35 || WmoWeatherCodes.isPrecipitationCode(weatherCode) { return 0.32 }
            if (56.0...86.0).contains(tempF) && humidityPercent < 62 && windSpeedMph >= 7.0 { return 1.25 }
            if (48.0...90.0).contains(tempF) { return 1.0 }
            return 0.65
        }()
        treeScore *= weatherMult
        grassScore *= weatherMult
        weedScore *= weatherMult

        let tIdx = min(4, max(0, Int(treeScore.rounded())))
        let gIdx = min(4, max(0, Int(grassScore.rounded())))
        let wIdx = min(4, max(0, Int(weedScore.rounded())))
        let peakIdx = max(tIdx, max(gIdx, wIdx))
        let dom: String = {
            if peakIdx == 0 { return "Minimal" }
            if treeScore >= grassScore && treeScore >= weedScore { return "Tree" }
            if grassScore >= weedScore { return "Grass" }
            return "Weed"
        }()
        return PollenSnapshot(
            level: PollenLevel.fromIndex(max(1, peakIdx)),
            dominantType: dom,
            treeIndex: tIdx,
            grassIndex: gIdx,
            weedIndex: wIdx,
            peakGrainsM3: nil,
            isMeasured: false
        )
    }
}

public struct DaylightProgress: Equatable {
    public let fraction: Double
    public let isDaytime: Bool
    public let daylightDurationLabel: String
    public let statusLabel: String
}

public struct MoonPhaseInfo: Equatable {
    public let phaseFraction: Double
    public let illuminationPercent: Int
    public let phaseName: String

    public var shortPhaseName: String {
        switch phaseName {
        case "New Moon": return "New"
        case "Waxing Crescent", "Waxing Gibbous": return "Waxing"
        case "First Quarter": return "1st Qtr"
        case "Full Moon": return "Full"
        case "Waning Gibbous", "Waning Crescent": return "Waning"
        case "Last Quarter": return "Last Qtr"
        default: return phaseName
        }
    }

    public var compactMetricLabel: String {
        "\(shortPhaseName) · \(illuminationPercent)%"
    }
}

public enum AstronomyHelper {
    private static let synodicMonthSec = 29.530588853 * 86400.0
    private static let refNewMoonSec = 947182440.0 // 2000-01-06T18:14:00Z

    public static func moonPhase(at now: Date = Date()) -> MoonPhaseInfo {
        let nowSec = now.timeIntervalSince1970
        let rem = (nowSec - refNewMoonSec).truncatingRemainder(dividingBy: synodicMonthSec)
        let elapsed = rem < 0 ? rem + synodicMonthSec : rem
        let frac = min(1.0, max(0.0, elapsed / synodicMonthSec))
        let illum = min(100, max(0, Int((((1.0 - cos(2.0 * .pi * frac)) * 0.5) * 100.0).rounded())))
        let name: String = {
            if frac < 0.03 || frac >= 0.97 { return "New Moon" }
            if frac < 0.22 { return "Waxing Crescent" }
            if frac < 0.28 { return "First Quarter" }
            if frac < 0.47 { return "Waxing Gibbous" }
            if frac < 0.53 { return "Full Moon" }
            if frac < 0.72 { return "Waning Gibbous" }
            if frac < 0.78 { return "Last Quarter" }
            return "Waning Crescent"
        }()
        return MoonPhaseInfo(phaseFraction: frac, illuminationPercent: illum, phaseName: name)
    }

    private static func parseMinutesOfDay(_ iso: String) -> Int? {
        let parts = iso.split(separator: "T")
        let tPart = parts.count == 2 ? String(parts[1]) : iso
        guard tPart.count >= 5,
              let h = Int(tPart.prefix(2)),
              let m = Int(tPart.dropFirst(3).prefix(2)) else { return nil }
        return min(23, max(0, h)) * 60 + min(59, max(0, m))
    }

    private static func fmtSpan(_ mins: Int) -> String {
        let safe = max(0, mins)
        let h = safe / 60
        let m = safe % 60
        return h > 0 ? "\(h)h \(m)m" : "\(m)m"
    }

    public static func daylightProgress(
        sunriseIso: String,
        sunsetIso: String,
        timeZone: TimeZone,
        now: Date = Date()
    ) -> DaylightProgress {
        let srMins = parseMinutesOfDay(sunriseIso) ?? 420
        let ssMins = parseMinutesOfDay(sunsetIso) ?? 1050
        let span = max(1, ssMins - srMins)
        let durLabel = "\(fmtSpan(span)) daylight"
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        let comps = cal.dateComponents([.hour, .minute], from: now)
        let curMins = (comps.hour ?? 12) * 60 + (comps.minute ?? 0)
        if curMins >= srMins && curMins <= ssMins {
            let frac = min(1.0, max(0.0, Double(curMins - srMins) / Double(span)))
            return DaylightProgress(
                fraction: frac,
                isDaytime: true,
                daylightDurationLabel: durLabel,
                statusLabel: "Sunset in \(fmtSpan(ssMins - curMins))"
            )
        } else if curMins < srMins {
            return DaylightProgress(
                fraction: 0.0,
                isDaytime: false,
                daylightDurationLabel: durLabel,
                statusLabel: "Sunrise in \(fmtSpan(srMins - curMins))"
            )
        } else {
            return DaylightProgress(
                fraction: 1.0,
                isDaytime: false,
                daylightDurationLabel: durLabel,
                statusLabel: "Sunrise in \(fmtSpan((1440 - curMins) + srMins))"
            )
        }
    }

    /// Estimates local sunrise and sunset minutes-of-day (0...1439) from coordinates, day-of-year, and UTC offset.
    public static func estimateSunriseSunsetMinutes(
        latitude: Double,
        longitude: Double,
        dayOfYear: Int,
        utcOffsetSeconds: Int
    ) -> (sunriseMins: Int, sunsetMins: Int) {
        let latRad = min(66.0, max(-66.0, latitude)) * .pi / 180.0
        let declDeg = -23.44 * cos((2.0 * .pi / 365.0) * Double(dayOfYear + 10))
        let declRad = declDeg * .pi / 180.0
        let tzMeridian = (Double(utcOffsetSeconds) / 3600.0) * 15.0
        let solarNoonMins = 720.0 - 4.0 * (longitude - tzMeridian)
        let cosOmega = min(0.98, max(-0.98, -tan(latRad) * tan(declRad)))
        let halfDayMins = (acos(cosOmega) * 180.0 / .pi) * 4.0
        let sr = min(660, max(60, Int((solarNoonMins - halfDayMins).rounded())))
        let ss = min(1380, max(sr + 120, Int((solarNoonMins + halfDayMins).rounded())))
        return (sr, ss)
    }

    /// Physics-based clear-sky + cloud-attenuated global horizontal irradiance (W/m²) at a given local minute-of-day.
    public static func estimateSolarIrradianceWm2(
        latitude: Double,
        longitude: Double,
        dayOfYear: Int,
        utcOffsetSeconds: Int,
        localMinutesOfDay: Double,
        cloudCoverPercent: Int
    ) -> Double {
        let latRad = min(75.0, max(-75.0, latitude)) * .pi / 180.0
        let declDeg = -23.44 * cos((2.0 * .pi / 365.0) * Double(dayOfYear + 10))
        let declRad = declDeg * .pi / 180.0
        let tzMeridian = (Double(utcOffsetSeconds) / 3600.0) * 15.0
        let solarNoonMins = 720.0 - 4.0 * (longitude - tzMeridian)
        let hourAngleRad = ((localMinutesOfDay - solarNoonMins) / 4.0) * .pi / 180.0
        let sinElev = sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(hourAngleRad)
        if sinElev <= 0.015 { return 0.0 }
        let clearSkyWm2 = 1098.0 * sinElev * exp(-0.059 / sinElev)
        let cloudFrac = Double(min(100, max(0, cloudCoverPercent))) / 100.0
        let cloudTransmittance = min(1.0, max(0.18, 1.0 - 0.72 * pow(cloudFrac, 3.2)))
        return max(0.0, clearSkyWm2 * cloudTransmittance)
    }
}

public struct WeatherMetricToggles: Codable, Equatable {
    public var showSunrise: Bool = true
    public var showFeelsLike: Bool = true
    public var showWind: Bool = true
    public var showHumidity: Bool = true
    public var showUv: Bool = true
    public var showSunset: Bool = true
    public var showWindGusts: Bool = true
    public var showVisibility: Bool = true
    public var showMoonPhase: Bool = true
    public var showPollen: Bool = true
    public var showSolarOutlook: Bool = true
    public var showSunArcMoon: Bool = true

    enum CodingKeys: String, CodingKey {
        case showSunrise, showFeelsLike, showWind, showHumidity, showUv, showSunset
        case showWindGusts, showVisibility, showMoonPhase, showPollen, showSolarOutlook, showSunArcMoon
    }

    public init(
        showSunrise: Bool = true,
        showFeelsLike: Bool = true,
        showWind: Bool = true,
        showHumidity: Bool = true,
        showUv: Bool = true,
        showSunset: Bool = true,
        showWindGusts: Bool = true,
        showVisibility: Bool = true,
        showMoonPhase: Bool = true,
        showPollen: Bool = true,
        showSolarOutlook: Bool = true,
        showSunArcMoon: Bool = true
    ) {
        self.showSunrise = showSunrise
        self.showFeelsLike = showFeelsLike
        self.showWind = showWind
        self.showHumidity = showHumidity
        self.showUv = showUv
        self.showSunset = showSunset
        self.showWindGusts = showWindGusts
        self.showVisibility = showVisibility
        self.showMoonPhase = showMoonPhase
        self.showPollen = showPollen
        self.showSolarOutlook = showSolarOutlook
        self.showSunArcMoon = showSunArcMoon
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        showSunrise = try c.decodeIfPresent(Bool.self, forKey: .showSunrise) ?? true
        showFeelsLike = try c.decodeIfPresent(Bool.self, forKey: .showFeelsLike) ?? true
        showWind = try c.decodeIfPresent(Bool.self, forKey: .showWind) ?? true
        showHumidity = try c.decodeIfPresent(Bool.self, forKey: .showHumidity) ?? true
        showUv = try c.decodeIfPresent(Bool.self, forKey: .showUv) ?? true
        showSunset = try c.decodeIfPresent(Bool.self, forKey: .showSunset) ?? true
        showWindGusts = try c.decodeIfPresent(Bool.self, forKey: .showWindGusts) ?? true
        showVisibility = try c.decodeIfPresent(Bool.self, forKey: .showVisibility) ?? true
        let decodedSunArc = try c.decodeIfPresent(Bool.self, forKey: .showSunArcMoon) ?? true
        showMoonPhase = try c.decodeIfPresent(Bool.self, forKey: .showMoonPhase) ?? decodedSunArc
        showPollen = try c.decodeIfPresent(Bool.self, forKey: .showPollen) ?? true
        showSolarOutlook = try c.decodeIfPresent(Bool.self, forKey: .showSolarOutlook) ?? true
        showSunArcMoon = decodedSunArc
    }

    public var hasStripMetrics: Bool {
        showSunrise || showFeelsLike || showWind || showWindGusts ||
            showHumidity || showVisibility || showUv || showSunset || showMoonPhase
    }

    public var anyEnabled: Bool {
        hasStripMetrics || showPollen || showSolarOutlook || showSunArcMoon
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
    public let precipitationMm: Double
    public let cloudCoverPercent: Int
    public let isPast: Bool
    public let shortwaveRadiationWm2: Double

    public init(
        timeLabel: String,
        tempF: Double,
        weatherCode: Int,
        condition: String,
        precipProbPercent: Int,
        isNow: Bool,
        isoTimestamp: String = "",
        precipitationMm: Double = 0.0,
        cloudCoverPercent: Int = 0,
        isPast: Bool = false,
        shortwaveRadiationWm2: Double = 0.0
    ) {
        self.timeLabel = timeLabel
        self.tempF = tempF
        self.weatherCode = weatherCode
        self.condition = condition
        self.precipProbPercent = precipProbPercent
        self.isNow = isNow
        self.isoTimestamp = isoTimestamp
        self.precipitationMm = precipitationMm
        self.cloudCoverPercent = cloudCoverPercent
        self.isPast = isPast
        self.shortwaveRadiationWm2 = shortwaveRadiationWm2
    }

    public func formattedTime(use24Hour: Bool) -> String {
        if isNow { return "Now" }
        return formattedClockHour(use24Hour: use24Hour)
    }

    public func formattedClockHour(use24Hour: Bool) -> String {
        let parts = isoTimestamp.split(separator: "T")
        guard parts.count == 2, let hour = Int(parts[1].prefix(2)) else { return timeLabel }
        if use24Hour { return String(format: "%02d:00", hour) }
        let suffix = hour >= 12 ? "PM" : "AM"
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(h12) \(suffix)"
    }

    public func hourOfDay() -> Int {
        let parts = isoTimestamp.split(separator: "T")
        guard parts.count == 2, let hour = Int(parts[1].prefix(2)) else { return 0 }
        return min(23, max(0, hour))
    }

    public func shortAxisLabel(use24Hour: Bool) -> String {
        let h = hourOfDay()
        if use24Hour { return String(format: "%02d", h) }
        let h12 = h % 12 == 0 ? 12 : h % 12
        return "\(h12)\(h >= 12 ? "p" : "a")"
    }
}

public struct RegionalWeatherCell: Codable, Equatable, Identifiable {
    public var id: String { "\(row)_\(col)" }
    public let row: Int
    public let col: Int
    public let latitude: Double
    public let longitude: Double
    public let cloudCoverPercent: Int
    public let precipitationMm: Double
    public let windSpeedMph: Double
    public let windDirectionDeg: Int

    public init(
        row: Int,
        col: Int,
        latitude: Double,
        longitude: Double,
        cloudCoverPercent: Int,
        precipitationMm: Double,
        windSpeedMph: Double = 0.0,
        windDirectionDeg: Int = 0
    ) {
        self.row = row
        self.col = col
        self.latitude = latitude
        self.longitude = longitude
        self.cloudCoverPercent = cloudCoverPercent
        self.precipitationMm = precipitationMm
        self.windSpeedMph = windSpeedMph
        self.windDirectionDeg = windDirectionDeg
    }
}

public struct PositionedTileData: Equatable {
    public let zoom: Int
    public let tileX: Int
    public let tileY: Int
    public let data: Data
    /// Stable identity (source, epoch, zoom, x, y) used to reuse the decoded image across frames.
    public let cacheKey: String

    public init(zoom: Int, tileX: Int, tileY: Int, data: Data, cacheKey: String = "") {
        self.zoom = zoom
        self.tileX = tileX
        self.tileY = tileY
        self.data = data
        self.cacheKey = cacheKey
    }

    public static func == (lhs: PositionedTileData, rhs: PositionedTileData) -> Bool {
        // Comparing keys avoids byte-comparing tile payloads whenever SwiftUI diffs map state.
        if !lhs.cacheKey.isEmpty || !rhs.cacheKey.isEmpty {
            return lhs.cacheKey == rhs.cacheKey && lhs.tileX == rhs.tileX && lhs.tileY == rhs.tileY && lhs.zoom == rhs.zoom
        }
        return lhs.zoom == rhs.zoom && lhs.tileX == rhs.tileX && lhs.tileY == rhs.tileY && lhs.data == rhs.data
    }
}

public struct RadarTimelineFrame: Equatable {
    public let epochSec: Int
    public let baseUrl: String
    public let isNowcast: Bool

    public init(epochSec: Int, baseUrl: String, isNowcast: Bool = false) {
        self.epochSec = epochSec
        self.baseUrl = baseUrl
        self.isNowcast = isNowcast
    }
}

public struct PrecipitationMapData: Equatable {
    public let centerLat: Double
    public let centerLon: Double
    public let cityLat: Double
    public let cityLon: Double
    public let zoom: Int
    public let displayZoom: Double
    public let radarZoom: Int
    public let gridSize: Int
    public let cells: [RegionalWeatherCell]
    public let baseTiles: [PositionedTileData]
    public let labelTiles: [PositionedTileData]
    public let radarFrames: [RadarTimelineFrame]
    public let radarTilesByEpoch: [Int: [PositionedTileData]]
    public let radarTimestampSec: Int?
    public let isDarkStyle: Bool
    public let fetchedAt: Date

    public init(
        centerLat: Double,
        centerLon: Double,
        cityLat: Double? = nil,
        cityLon: Double? = nil,
        zoom: Int = 7,
        displayZoom: Double = HallstatDefaults.defaultMapZoom,
        radarZoom: Int = 7,
        gridSize: Int = 5,
        cells: [RegionalWeatherCell] = [],
        baseTiles: [PositionedTileData] = [],
        labelTiles: [PositionedTileData] = [],
        radarFrames: [RadarTimelineFrame] = [],
        radarTilesByEpoch: [Int: [PositionedTileData]] = [:],
        radarTimestampSec: Int? = nil,
        isDarkStyle: Bool = true,
        fetchedAt: Date = Date()
    ) {
        self.centerLat = centerLat
        self.centerLon = centerLon
        self.cityLat = cityLat ?? centerLat
        self.cityLon = cityLon ?? centerLon
        self.zoom = zoom
        self.displayZoom = displayZoom
        self.radarZoom = radarZoom
        self.gridSize = gridSize
        self.cells = cells
        self.baseTiles = baseTiles
        self.labelTiles = labelTiles
        self.radarFrames = radarFrames
        self.radarTilesByEpoch = radarTilesByEpoch
        self.radarTimestampSec = radarTimestampSec
        self.isDarkStyle = isDarkStyle
        self.fetchedAt = fetchedAt
    }
}

public enum WebMercatorProjection {
    public static func lonToTileX(_ lon: Double, zoom: Int) -> Double {
        let n = Double(1 << zoom)
        var wrapped = (lon + 180.0).truncatingRemainder(dividingBy: 360.0)
        if wrapped < 0 { wrapped += 360.0 }
        return (wrapped / 360.0) * n
    }

    public static func latToTileY(_ lat: Double, zoom: Int) -> Double {
        let n = Double(1 << zoom)
        let clamped = min(85.0, max(-85.0, lat))
        let rad = clamped * .pi / 180.0
        return (1.0 - log(tan(rad) + 1.0 / cos(rad)) / .pi) / 2.0 * n
    }

    public static func lonToWorldPx(_ lon: Double, displayZoom: Double) -> Double {
        let world = 256.0 * pow(2.0, displayZoom)
        var wrapped = (lon + 180.0).truncatingRemainder(dividingBy: 360.0)
        if wrapped < 0 { wrapped += 360.0 }
        return (wrapped / 360.0) * world
    }

    public static func latToWorldPx(_ lat: Double, displayZoom: Double) -> Double {
        let world = 256.0 * pow(2.0, displayZoom)
        let clamped = min(85.0, max(-85.0, lat))
        let rad = clamped * .pi / 180.0
        return ((1.0 - log(tan(rad) + 1.0 / cos(rad)) / .pi) * 0.5) * world
    }

    public static func worldPxToLon(_ wx: Double, displayZoom: Double) -> Double {
        let world = 256.0 * pow(2.0, displayZoom)
        var norm = (wx / world).truncatingRemainder(dividingBy: 1.0)
        if norm < 0 { norm += 1.0 }
        return norm * 360.0 - 180.0
    }

    public static func worldPxToLat(_ wy: Double, displayZoom: Double) -> Double {
        let world = 256.0 * pow(2.0, displayZoom)
        let norm = min(0.99, max(0.01, wy / world))
        let n = .pi - 2.0 * .pi * norm
        let sinhN = 0.5 * (exp(n) - exp(-n))
        let deg = atan(sinhN) * 180.0 / .pi
        return min(84.0, max(-84.0, deg))
    }

    public static func wrapTileX(_ tileX: Int, zoom: Int) -> Int {
        let n = 1 << zoom
        return ((tileX % n) + n) % n
    }

    public static func clampTileY(_ tileY: Int, zoom: Int) -> Int {
        let n = 1 << zoom
        return min(n - 1, max(0, tileY))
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
    public var currentPrecipMm: Double
    public var cloudCoverPercent: Int
    public var todayPrecipSumMm: Double
    public var todayPrecipProbMax: Int
    public var todayTimeline: [HourlyForecastItem]
    public var windDirectionDeg: Int
    public var windGustsMph: Double
    public var visibilityMeters: Double
    public var sunshineDurationSec: Double
    public var latitude: Double
    public var pollen: PollenSnapshot?
    public var isOfflineFallback: Bool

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
        utcOffsetSeconds: Int? = nil,
        currentPrecipMm: Double = 0.0,
        cloudCoverPercent: Int = 0,
        todayPrecipSumMm: Double = 0.0,
        todayPrecipProbMax: Int = 0,
        todayTimeline: [HourlyForecastItem] = [],
        windDirectionDeg: Int = 0,
        windGustsMph: Double = 0.0,
        visibilityMeters: Double = 16093.0,
        sunshineDurationSec: Double = 0.0,
        latitude: Double = 37.77,
        pollen: PollenSnapshot? = nil,
        isOfflineFallback: Bool = false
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
        self.currentPrecipMm = currentPrecipMm
        self.cloudCoverPercent = cloudCoverPercent
        self.todayPrecipSumMm = todayPrecipSumMm
        self.todayPrecipProbMax = todayPrecipProbMax
        self.todayTimeline = todayTimeline
        self.windDirectionDeg = windDirectionDeg
        self.windGustsMph = windGustsMph
        self.visibilityMeters = visibilityMeters
        self.sunshineDurationSec = sunshineDurationSec
        self.latitude = latitude
        self.pollen = pollen
        self.isOfflineFallback = isOfflineFallback
    }

    public func peakSolarWm2() -> Double {
        let timeline = todayTimeline.isEmpty ? hourlyRestOfDay : todayTimeline
        return timeline.map(\.shortwaveRadiationWm2).max() ?? 0.0
    }

    public func sunshineHours() -> Double {
        min(24.0, max(0.0, sunshineDurationSec / 3600.0))
    }

    public func solarOutlookSummary(use24Hour: Bool) -> String {
        let timeline = todayTimeline.isEmpty ? hourlyRestOfDay : todayTimeline
        let peakItem = timeline.max(by: { $0.shortwaveRadiationWm2 < $1.shortwaveRadiationWm2 })
        let peakW = Int((peakItem?.shortwaveRadiationWm2 ?? 0.0).rounded())
        let sunHrs = sunshineHours()
        let rating: String = {
            if peakW >= 550 || sunHrs >= 7.5 { return "Strong Solar" }
            if peakW >= 260 || sunHrs >= 3.8 { return "Moderate Solar" }
            return "Cloud-Limited Solar"
        }()
        let activeHours = timeline.filter { $0.shortwaveRadiationWm2 >= max(140.0, Double(peakW) * 0.42) }
        let windowClause: String
        if activeHours.count >= 2, let first = activeHours.first, let last = activeHours.last {
            windowClause = "\(first.formattedClockHour(use24Hour: use24Hour)) to \(last.formattedClockHour(use24Hour: use24Hour))"
        } else if let peakItem, peakW > 40 {
            windowClause = "Peak \(peakItem.formattedClockHour(use24Hour: use24Hour))"
        } else {
            windowClause = "Low irradiance"
        }
        let hrsClause = sunHrs > 0.05 ? String(format: "%.1fh sun • ", sunHrs) : ""
        let peakClause = peakW > 0 ? "Peak \(peakW) W/m² (\(windowClause))" : windowClause
        return "\(rating) • \(hrsClause)\(peakClause)"
    }

    public var willRainToday: Bool {
        if WmoWeatherCodes.isPrecipitationCode(weatherCode) { return true }
        if currentPrecipMm >= 0.05 || todayPrecipSumMm >= 0.10 { return true }
        if todayPrecipProbMax >= 35 { return true }
        if todayTimeline.contains(where: {
            $0.precipitationMm >= 0.05 ||
                $0.precipProbPercent >= 30 ||
                (!$0.isPast && WmoWeatherCodes.isPrecipitationCode($0.weatherCode))
        }) {
            return true
        }
        return hourlyRestOfDay.prefix(12).contains(where: {
            $0.precipitationMm >= 0.05 ||
                $0.precipProbPercent >= 35 ||
                WmoWeatherCodes.isPrecipitationCode($0.weatherCode)
        })
    }

    public func effectiveTodayPrecipMm() -> Double {
        let timelineSum = todayTimeline.reduce(0.0) { $0 + $1.precipitationMm }
        return max(todayPrecipSumMm, timelineSum)
    }

    public func maxTodayPrecipProb() -> Int {
        let tMax = todayTimeline.map(\.precipProbPercent).max() ?? 0
        let hMax = hourlyRestOfDay.prefix(12).map(\.precipProbPercent).max() ?? 0
        return max(todayPrecipProbMax, max(tMax, hMax))
    }

    public func precipitationWindowSummary(tempUnit: TempUnit, use24Hour: Bool) -> String {
        let timeline = todayTimeline.isEmpty ? Array(hourlyRestOfDay.prefix(18)) : todayTimeline
        if timeline.isEmpty {
            return "\(conditionLabel) • \(maxTodayPrecipProb())% precip chance"
        }
        let peakItem = timeline.max(by: { ($0.precipitationMm * 100.0 + Double($0.precipProbPercent)) < ($1.precipitationMm * 100.0 + Double($1.precipProbPercent)) })
        let peakMm = peakItem?.precipitationMm ?? 0.0
        let nowItem = timeline.first(where: \.isNow)
        let rainingRightNow = currentPrecipMm >= 0.05 ||
            WmoWeatherCodes.isPrecipitationCode(weatherCode) ||
            (nowItem != nil && (nowItem!.precipitationMm >= 0.05 || WmoWeatherCodes.isPrecipitationCode(nowItem!.weatherCode)))

        let upcomingWet = timeline.filter {
            !$0.isPast && ($0.precipitationMm >= 0.05 || $0.precipProbPercent >= 30 || WmoWeatherCodes.isPrecipitationCode($0.weatherCode))
        }

        if rainingRightNow {
            let peakClause: String
            if let peakItem, peakMm >= 0.05 {
                peakClause = "Peak \(tempUnit.formatPrecipRate(peakMm)) around \(peakItem.formattedClockHour(use24Hour: use24Hour))"
            } else {
                peakClause = "Up to \(maxTodayPrecipProb())% chance today"
            }
            return "Active precipitation now • \(peakClause)"
        } else if let firstWet = upcomingWet.first, let lastWet = upcomingWet.last {
            let fH = firstWet.formattedClockHour(use24Hour: use24Hour)
            let lH = lastWet.formattedClockHour(use24Hour: use24Hour)
            let winTxt = fH == lH ? "Expected around \(fH)" : "Expected \(fH) to \(lH)"
            let peakClause = peakMm >= 0.05 ? "Peak \(tempUnit.formatPrecipRate(peakMm))" : "\(maxTodayPrecipProb())% chance"
            return "\(winTxt) • \(peakClause)"
        } else {
            let total = effectiveTodayPrecipMm()
            if total >= 0.05 {
                return "Earlier precipitation tapering off • \(tempUnit.formatPrecip(total)) today"
            }
            let peakProb = maxTodayPrecipProb()
            return peakProb <= 0 ? "No precipitation expected today" : "Scattered rain chance (\(peakProb)% peak)"
        }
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
        let fmt = HallstatFormatterCache.formatter(
            format: use24Hour ? "HH:mm" : "h:mm a",
            timeZone: tz,
            localeId: "en_US_POSIX",
            uppercaseAmPm: true
        )
        let timeStr = fmt.string(from: now)
        let offsetSecs = resolvedOffsetSeconds(at: now)
        return "Current time: \(timeStr) (\(Self.formatUtcOffset(offsetSecs)))"
    }

    public func formattedLastRefreshed(at now: Date = Date(), use24Hour: Bool) -> String {
        let timeFmt = HallstatFormatterCache.formatter(
            format: use24Hour ? "HH:mm" : "h:mm a",
            timeZone: .current,
            localeId: "en_US_POSIX",
            uppercaseAmPm: true
        )
        let dateFmt = HallstatFormatterCache.formatter(format: "MMMM d, yyyy", timeZone: .current, localeId: "en_US")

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
        if Bundle.main.bundleIdentifier?.hasPrefix("com.medusko.hallstat") == true,
           let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String,
           !v.isEmpty,
           !v.contains("$(") {
            return v
        }
        return "1.0.1"
    }
    public static var buildNumber: Int {
        if Bundle.main.bundleIdentifier?.hasPrefix("com.medusko.hallstat") == true,
           let b = Bundle.main.infoDictionary?["CFBundleVersion"] as? String,
           let parsed = Int(b) {
            return parsed
        }
        return 10
    }

    public static let defaultLocations: [LocationSlot] = [
        LocationSlot(id: currentLocationId, isCurrentLocation: true, name: "Current Location", region: "Detecting...", latitude: 37.7749, longitude: -122.4194),
        LocationSlot(id: "custom_1", isCurrentLocation: false, name: "San Francisco", region: "California, US", latitude: 37.7749, longitude: -122.4194),
        LocationSlot(id: "custom_2", isCurrentLocation: false, name: "New York", region: "New York, US", latitude: 40.7128, longitude: -74.0060),
        LocationSlot(id: "custom_3", isCurrentLocation: false, name: "Tokyo", region: "Japan", latitude: 35.6762, longitude: 139.6503),
        LocationSlot(id: "custom_4", isCurrentLocation: false, name: "Hallstatt", region: "Upper Austria, AT", latitude: 47.5622, longitude: 13.6493)
    ]

    public static let defaultMapZoom: Double = 7.9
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

    public static func isPrecipitationCode(_ code: Int) -> Bool {
        (51...67).contains(code) || (71...77).contains(code) || (80...86).contains(code) || (95...99).contains(code)
    }

    public static func windFlowVector(fromDegrees: Int) -> (vx: Double, vy: Double) {
        let toDeg = ((fromDegrees % 360) + 360 + 180) % 360
        let rad = Double(toDeg) * .pi / 180.0
        return (sin(rad), -cos(rad))
    }
}

public enum FeelsLikeMood: String, CaseIterable, Equatable {
    case sunnyWarm
    case partlySunny
    case cloudyGray
    case rainySlate
    case snowyFrost
    case stormyDusk
    case nightClear
    case nightCloudy

    public var isDark: Bool {
        switch self {
        case .sunnyWarm, .partlySunny, .cloudyGray, .snowyFrost:
            return false
        case .rainySlate, .stormyDusk, .nightClear, .nightCloudy:
            return true
        }
    }

    public static func resolve(for weather: LocationWeather?, now: Date = Date()) -> FeelsLikeMood {
        guard let w = weather else { return .cloudyGray }
        let isDaytime: Bool = {
            guard !w.sunriseIso.isEmpty, !w.sunsetIso.isEmpty else { return true }
            return AstronomyHelper.daylightProgress(
                sunriseIso: w.sunriseIso,
                sunsetIso: w.sunsetIso,
                timeZone: w.resolvedTimeZone(),
                now: now
            ).isDaytime
        }()
        let code = w.weatherCode
        if (95...99).contains(code) { return .stormyDusk }
        if (71...77).contains(code) || (85...86).contains(code) { return .snowyFrost }
        if (51...67).contains(code) || (80...82).contains(code) { return .rainySlate }
        if !isDaytime {
            if code == 3 || code == 45 || code == 48 || w.cloudCoverPercent >= 65 {
                return .nightCloudy
            }
            return .nightClear
        }
        if code == 3 || code == 45 || code == 48 { return .cloudyGray }
        if code == 2 {
            if w.cloudCoverPercent >= 62 { return .cloudyGray }
            if w.cloudCoverPercent <= 28 { return .sunnyWarm }
            return .partlySunny
        }
        return .sunnyWarm
    }
}
