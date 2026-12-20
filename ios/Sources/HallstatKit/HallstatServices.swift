import Foundation
import Security

#if canImport(CryptoKit)
import CryptoKit
#endif

public enum HallstatWeatherParser {
    public static func parseGeocoding(data: Data) -> [GeocodedCity] {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let results = root["results"] as? [[String: Any]] else {
            return []
        }
        return results.compactMap { item in
            guard let name = item["name"] as? String, !name.isEmpty,
                  let lat = item["latitude"] as? Double,
                  let lon = item["longitude"] as? Double else {
                return nil
            }
            let region = (item["admin1"] as? String) ?? ""
            let country = (item["country_code"] as? String) ?? (item["country"] as? String) ?? ""
            return GeocodedCity(name: name, region: region, country: country, latitude: lat, longitude: lon)
        }
    }

    public static func parseOpenMeteo(locationId: String, data: Data) -> LocationWeather? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let current = root["current"] as? [String: Any] else {
            return nil
        }

        let tempF = (current["temperature_2m"] as? Double) ?? 64.0
        let feelsLikeF = (current["apparent_temperature"] as? Double) ?? tempF
        let humidity = (current["relative_humidity_2m"] as? Int) ?? Int((current["relative_humidity_2m"] as? Double) ?? 50)
        let weatherCode = (current["weather_code"] as? Int) ?? 2
        let windMph = (current["wind_speed_10m"] as? Double) ?? 0.0
        let windDeg = (current["wind_direction_10m"] as? Int) ?? Int((current["wind_direction_10m"] as? Double) ?? 0)
        let curTimeIso = (current["time"] as? String) ?? ""

        let daily = root["daily"] as? [String: Any]
        let dailyTimes = (daily?["time"] as? [String]) ?? []
        let dailyCodes = (daily?["weather_code"] as? [Int]) ?? []
        let dailyMax = (daily?["temperature_2m_max"] as? [Double]) ?? []
        let dailyMin = (daily?["temperature_2m_min"] as? [Double]) ?? []
        let dailyPrecip = (daily?["precipitation_probability_max"] as? [Int]) ?? []
        let dailyUv = (daily?["uv_index_max"] as? [Double]) ?? []
        let dailySunrise = (daily?["sunrise"] as? [String]) ?? []
        let dailySunset = (daily?["sunset"] as? [String]) ?? []

        let hourly = root["hourly"] as? [String: Any]
        let hourlyTimes = (hourly?["time"] as? [String]) ?? []
        let hourlyTemps = (hourly?["temperature_2m"] as? [Double]) ?? []
        let hourlyCodes = (hourly?["weather_code"] as? [Int]) ?? []
        let hourlyPrecip = (hourly?["precipitation_probability"] as? [Int]) ?? []

        let hourPrefix = String(curTimeIso.prefix(13))
        var startIdx = 0
        if !hourPrefix.isEmpty, let foundIdx = hourlyTimes.firstIndex(where: { $0.hasPrefix(hourPrefix) }) {
            startIdx = foundIdx
        }

        let endIdx = min(startIdx + 18, hourlyTimes.count)
        var hourlyItems: [HourlyForecastItem] = []
        if startIdx < endIdx {
            for i in startIdx..<endIdx {
                let code = i < hourlyCodes.count ? hourlyCodes[i] : weatherCode
                let temp = i < hourlyTemps.count ? hourlyTemps[i] : tempF
                let precip = i < hourlyPrecip.count ? hourlyPrecip[i] : 0
                let isNow = (i == startIdx)
                hourlyItems.append(
                    HourlyForecastItem(
                        timeLabel: isNow ? "Now" : formatHour(hourlyTimes[i]),
                        tempF: temp,
                        weatherCode: code,
                        condition: WmoWeatherCodes.shortLabel(for: code),
                        precipProbPercent: precip,
                        isNow: isNow,
                        isoTimestamp: hourlyTimes[i]
                    )
                )
            }
        }

        var dailyItems: [DailyForecastItem] = []
        let dayCount = min(7, dailyTimes.count)
        if dayCount > 1 {
            for i in 1..<dayCount {
                let code = i < dailyCodes.count ? dailyCodes[i] : weatherCode
                let lo = i < dailyMin.count ? dailyMin[i] : tempF - 5
                let hi = i < dailyMax.count ? dailyMax[i] : tempF + 5
                let precip = i < dailyPrecip.count ? dailyPrecip[i] : 0
                dailyItems.append(
                    DailyForecastItem(
                        dayLabel: formatDay(dailyTimes[i]),
                        dateLabel: dailyTimes[i],
                        weatherCode: code,
                        condition: WmoWeatherCodes.shortLabel(for: code),
                        lowF: lo,
                        highF: hi,
                        precipProbPercent: precip
                    )
                )
            }
        }

        let timezoneId = (root["timezone"] as? String) ?? ""
        let utcOffsetSeconds: Int? = (root["utc_offset_seconds"] as? Int)
            ?? (root["utc_offset_seconds"] as? Double).map { Int($0.rounded()) }

        return LocationWeather(
            locationId: locationId,
            tempF: tempF,
            feelsLikeF: feelsLikeF,
            highF: dailyMax.first ?? tempF + 5,
            lowF: dailyMin.first ?? tempF - 5,
            humidityPercent: humidity,
            windSpeedMph: windMph,
            windCardinal: WmoWeatherCodes.cardinal(from: windDeg),
            uvIndex: dailyUv.first ?? 0,
            weatherCode: weatherCode,
            conditionLabel: WmoWeatherCodes.label(for: weatherCode),
            sunrise: formatTime(dailySunrise.first ?? ""),
            sunset: formatTime(dailySunset.first ?? ""),
            sunriseIso: dailySunrise.first ?? "",
            sunsetIso: dailySunset.first ?? "",
            hourlyRestOfDay: hourlyItems,
            dailyForecast: dailyItems,
            hazards: [],
            airQuality: nil,
            updatedAt: Date(),
            timezoneId: timezoneId,
            utcOffsetSeconds: utcOffsetSeconds
        )
    }

    public static func parseNwsAlerts(data: Data) -> [WeatherHazard] {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let features = root["features"] as? [[String: Any]] else {
            return []
        }
        return features.enumerated().compactMap { idx, feature in
            guard let props = feature["properties"] as? [String: Any] else { return nil }
            let event = (props["event"] as? String) ?? "Weather Alert"
            let rawSev = ((props["severity"] as? String) ?? "Moderate").lowercased()
            let sev: HazardSeverity = {
                if rawSev.contains("extreme") { return .extreme }
                if rawSev.contains("severe") { return .severe }
                if rawSev.contains("moderate") { return .moderate }
                return .advisory
            }()
            return WeatherHazard(
                id: (props["id"] as? String) ?? "nws_\(idx)",
                event: event,
                severity: sev,
                headline: (props["headline"] as? String) ?? event,
                description: String(((props["description"] as? String) ?? "").prefix(2400)),
                instruction: String(((props["instruction"] as? String) ?? "").prefix(1200)),
                expires: String(((props["expires"] as? String) ?? "Active").prefix(16)).replacingOccurrences(of: "T", with: " "),
                source: "NOAA / NWS"
            )
        }
    }

    public static func parseAirQuality(data: Data) -> AirQualitySnapshot? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let cur = root["current"] as? [String: Any],
              let rawAqi = cur["us_aqi"] else {
            return nil
        }
        let aqi = (rawAqi as? Int) ?? Int((rawAqi as? Double) ?? 0)
        let pm25 = (cur["pm2_5"] as? Double) ?? 0.0
        let pm10 = (cur["pm10"] as? Double) ?? 0.0
        let cat: String = {
            if aqi <= 50 { return "Good" }
            if aqi <= 100 { return "Moderate" }
            if aqi <= 150 { return "Unhealthy for Sensitive" }
            if aqi <= 200 { return "Unhealthy" }
            return "Very Unhealthy"
        }()
        return AirQualitySnapshot(usAqi: aqi, pm25: pm25, pm10: pm10, categoryLabel: cat)
    }

    private static func formatHour(_ iso: String) -> String {
        let parts = iso.split(separator: "T")
        guard parts.count == 2, let hour = Int(parts[1].prefix(2)) else { return iso }
        let suffix = hour >= 12 ? "PM" : "AM"
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(h12) \(suffix)"
    }

    private static func formatTime(_ iso: String) -> String {
        let parts = iso.split(separator: "T")
        guard parts.count == 2 else { return "--" }
        let t = String(parts[1])
        guard let hour = Int(t.prefix(2)) else { return t }
        let minute = String(t.dropFirst(3).prefix(2))
        let suffix = hour >= 12 ? "PM" : "AM"
        let h12 = hour % 12 == 0 ? 12 : hour % 12
        return "\(h12):\(minute) \(suffix)"
    }

    private static let dayInputFormatter: DateFormatter = {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt
    }()

    private static let dayOutputFormatter: DateFormatter = {
        let out = DateFormatter()
        out.locale = Locale(identifier: "en_US")
        out.dateFormat = "EEE"
        return out
    }()

    private static func formatDay(_ dateStr: String) -> String {
        guard let date = dayInputFormatter.date(from: dateStr) else { return dateStr }
        return dayOutputFormatter.string(from: date)
    }
}

public enum HallstatEnergyParser {
    public static func normalizeHost(_ raw: String) -> String {
        let stripped = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "https://", with: "")
            .replacingOccurrences(of: "http://", with: "")
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if stripped.contains(where: { $0 == "@" || $0 == "\\" || $0 == "?" || $0 == "#" || $0.isWhitespace }) {
            return ""
        }
        return stripped
    }

    public static func isPrivateLanHost(_ raw: String) -> Bool {
        let cleanRaw = normalizeHost(raw)
        guard !cleanRaw.isEmpty else { return false }
        let hostPort = (cleanRaw.split(separator: "/").first.map(String.init) ?? "").lowercased()
        let host: String
        if hostPort.contains(":") {
            let comps = hostPort.split(separator: ":", maxSplits: 1)
            guard comps.count == 2,
                  let port = Int(comps[1]),
                  (1...65535).contains(port) else {
                return false
            }
            host = String(comps[0])
        } else {
            host = hostPort
        }
        if host == "localhost" { return true }
        if host.hasSuffix(".local"), host.count > 6 {
            let validChars = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyz0123456789-.")
            if host.unicodeScalars.allSatisfy({ validChars.contains($0) }) {
                return true
            }
        }
        let parts = host.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count == 4 else { return false }
        var octets: [Int] = []
        for part in parts {
            guard !part.isEmpty, part.allSatisfy({ $0.isASCII && $0.isNumber }),
                  let n = Int(part), (0...255).contains(n) else {
                return false
            }
            octets.append(n)
        }
        let a = octets[0]
        let b = octets[1]
        return a == 127 || a == 10 || (a == 192 && b == 168) || (a == 172 && (16...31).contains(b))
    }

    public static func normalizePrivateSubnetPrefix(_ raw: String) -> String? {
        let cleaned = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "/24", with: "")
            .trimmingCharacters(in: CharacterSet(charactersIn: "."))
        let parts = cleaned.split(separator: ".", omittingEmptySubsequences: false)
        let prefixParts: ArraySlice<Substring>
        if parts.count == 4 {
            prefixParts = parts.prefix(3)
        } else if parts.count == 3 {
            prefixParts = parts[...]
        } else {
            return nil
        }
        var octets: [Int] = []
        for part in prefixParts {
            guard !part.isEmpty, part.allSatisfy({ $0.isASCII && $0.isNumber }),
                  let n = Int(part), (0...255).contains(n) else {
                return nil
            }
            octets.append(n)
        }
        let a = octets[0]
        let b = octets[1]
        guard a == 10 || (a == 192 && b == 168) || (a == 172 && (16...31).contains(b)) else {
            return nil
        }
        return "\(octets[0]).\(octets[1]).\(octets[2])"
    }

    /// Returns a user-facing error when the proxy base URL is unsafe or malformed, or nil when it is acceptable.
    /// Rules: http or https only; no embedded credentials, query, or fragment; plain http only for private LAN hosts.
    public static func proxyBaseUrlError(_ raw: String) -> String? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "Enter the proxy base URL in Settings." }
        guard let comps = URLComponents(string: trimmed),
              let scheme = comps.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else {
            return "Proxy URL must start with http:// or https://."
        }
        guard let host = comps.host, !host.isEmpty else {
            return "Proxy URL is missing a host."
        }
        if host.contains(where: { $0 == "@" || $0 == "\\" || $0.isWhitespace }) {
            return "Proxy URL host is invalid."
        }
        guard comps.user == nil, comps.password == nil else {
            return "Proxy URL must not contain a username or password."
        }
        guard comps.query == nil, comps.fragment == nil else {
            return "Proxy URL must not contain a query string or fragment."
        }
        if let port = comps.port, !(1...65535).contains(port) {
            return "Proxy URL port is out of range."
        }
        if scheme == "http" && !isPrivateLanHost(host) {
            return "Plain http:// is only allowed for private LAN hosts. Use https:// for remote proxies."
        }
        return nil
    }

    /// Normalized proxy base URL (no trailing slash), or nil when `proxyBaseUrlError` reports a problem.
    public static func validatedProxyBaseUrl(_ raw: String) -> URL? {
        guard proxyBaseUrlError(raw) == nil,
              var comps = URLComponents(string: raw.trimmingCharacters(in: .whitespacesAndNewlines)) else {
            return nil
        }
        comps.scheme = comps.scheme?.lowercased()
        comps.host = comps.host?.lowercased()
        var path = comps.path
        while path.hasSuffix("/") { path.removeLast() }
        comps.path = path
        return comps.url
    }

    public static func parsePowerwall(
        soeData: Data,
        aggregatesData: Data,
        gridData: Data? = nil,
        operationData: Data? = nil,
        mode: PowerwallConnectionMode = .localGateway,
        sourceLabel: String = "Powerwall LAN"
    ) -> PowerwallStats? {
        guard let soe = try? JSONSerialization.jsonObject(with: soeData) as? [String: Any],
              let pct = soe["percentage"] as? Double,
              let agg = try? JSONSerialization.jsonObject(with: aggregatesData) as? [String: Any] else {
            return nil
        }

        let site = agg["site"] as? [String: Any]
        let battery = agg["battery"] as? [String: Any]
        let load = agg["load"] as? [String: Any]
        let solar = agg["solar"] as? [String: Any]

        let gridKw = ((site?["instant_power"] as? Double) ?? 0.0) / 1000.0
        let batteryKw = ((battery?["instant_power"] as? Double) ?? 0.0) / 1000.0
        let houseKw = max(0.0, ((load?["instant_power"] as? Double) ?? 0.0) / 1000.0)
        let solarKw = max(0.0, ((solar?["instant_power"] as? Double) ?? 0.0) / 1000.0)
        let voltage = site?["instant_average_voltage"] as? Double
        let freq = site?["frequency"] as? Double

        var gridConnected = true
        if let gridData,
           let gObj = try? JSONSerialization.jsonObject(with: gridData) as? [String: Any],
           let str = gObj["grid_status"] as? String {
            gridConnected = !str.lowercased().contains("island")
        }

        var reserve = 20.0
        if let operationData,
           let oObj = try? JSONSerialization.jsonObject(with: operationData) as? [String: Any],
           let r = oObj["backup_reserve_percent"] as? Double {
            reserve = min(100.0, max(0.0, r))
        }

        let (state, summary): (PowerwallActivityState, String) = {
            if !gridConnected { return (.offGridBackup, "Running on backup power") }
            if batteryKw < -0.10 && solarKw > 0.20 {
                return (.chargingFromSolar, String(format: "Charging from solar (+%.2f kW)", abs(batteryKw)))
            }
            if batteryKw < -0.10 {
                return (.chargingFromGrid, String(format: "Charging from grid (+%.2f kW)", abs(batteryKw)))
            }
            if batteryKw > 0.10 {
                return (.poweringHome, String(format: "Discharging to home (%.2f kW)", batteryKw))
            }
            if gridKw < -0.10 {
                return (.exportingSolar, String(format: "Exporting excess solar (%.2f kW)", abs(gridKw)))
            }
            return (.standby, "Holding reserve on standby")
        }()

        let selfPowered = houseKw > 0.05
            ? Int(min(100.0, max(0.0, ((1.0 - max(0.0, gridKw) / houseKw) * 100.0).rounded())))
            : 100

        return PowerwallStats(
            batteryPercent: min(100.0, max(0.0, pct)),
            backupReservePercent: reserve,
            activityState: state,
            activitySummary: summary,
            houseLoadKw: houseKw,
            solarPowerKw: solarKw,
            batteryFlowKw: batteryKw,
            gridFlowKw: gridKw,
            gridConnected: gridConnected,
            gridStatusLabel: gridConnected ? "Grid Connected" : "Off-Grid Islanded",
            voltageV: voltage,
            frequencyHz: freq,
            selfPoweredPercent: selfPowered,
            modeUsed: mode,
            sourceLabel: sourceLabel,
            errorMessage: nil
        )
    }

    public static func parseWallConnectorVitals(data: Data, host: String) -> WallConnectorStats? {
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              (obj["vehicle_connected"] != nil || obj["grid_v"] != nil) else {
            return nil
        }
        let connected = (obj["vehicle_connected"] as? Bool) ?? false
        let closed = (obj["contactor_closed"] as? Bool) ?? false
        let amps = max(0.0, (obj["vehicle_current_a"] as? Double) ?? 0.0)
        let gridV = obj["grid_v"] as? Double
        let gridHz = obj["grid_hz"] as? Double
        let powerKw = (connected && (closed || amps > 0.1) && gridV != nil)
            ? (amps * (gridV ?? 0.0)) / 1000.0
            : 0.0
        let charging = connected && (closed || powerKw > 0.05)
        let status: String = {
            if charging { return "Charging (\(Int(amps.rounded()))A)" }
            if connected { return "Plugged In" }
            return "Unplugged"
        }()
        return WallConnectorStats(
            isEnabled: true,
            host: host,
            isReachable: true,
            vehicleConnected: connected,
            isCharging: charging,
            powerKw: powerKw,
            currentAmps: amps,
            gridVoltageV: gridV,
            gridHz: gridHz,
            statusLabel: status
        )
    }

    public static func buildDemoStats(now: Date = Date()) -> PowerwallStats {
        let cal = Calendar.current
        let comps = cal.dateComponents([.hour, .minute], from: now)
        let hour = Double(comps.hour ?? 12) + Double(comps.minute ?? 0) / 60.0
        let ripple = sin(now.timeIntervalSince1970 / 6.0) * 0.14
        let solarRaw = (hour >= 6.5 && hour <= 18.5)
            ? sin(((hour - 6.5) / 12.0) * .pi) * 5.6
            : 0.0
        let solarKw = max(0.0, solarRaw + ripple * 0.5)
        let houseKw = max(0.65, 1.85 + sin(hour * 0.55) * 0.65 + ripple)
        let balance = solarKw - houseKw
        let batteryKw: Double
        let gridKw: Double
        let pct: Double
        if balance >= 0 {
            let cap = min(3.6, balance * 0.72)
            batteryKw = -cap
            gridKw = -(balance - cap)
            pct = min(96.0, max(30.0, 58.0 + max(0.0, hour - 6.5) * 3.8))
        } else {
            let deficit = -balance
            batteryKw = min(3.2, deficit * 0.92)
            gridKw = max(0.0, deficit - batteryKw)
            pct = hour >= 18.0
                ? min(88.0, max(28.0, 86.0 - (hour - 18.0) * 4.5))
                : min(58.0, max(26.0, 52.0 - max(0.0, 6.5 - hour) * 2.5))
        }
        let selfPowered = houseKw > 0.05
            ? Int(min(100.0, max(0.0, ((1.0 - max(0.0, gridKw) / houseKw) * 100.0).rounded())))
            : 100
        let state: PowerwallActivityState = batteryKw < -0.10 ? .chargingFromSolar : (batteryKw > 0.10 ? .poweringHome : .standby)
        let summary = batteryKw < -0.10
            ? String(format: "Charging from solar (+%.2f kW)", abs(batteryKw))
            : String(format: "Discharging to home (%.2f kW)", abs(batteryKw))

        return PowerwallStats(
            batteryPercent: pct,
            backupReservePercent: 20.0,
            activityState: state,
            activitySummary: summary,
            houseLoadKw: houseKw,
            solarPowerKw: solarKw,
            batteryFlowKw: batteryKw,
            gridFlowKw: gridKw,
            gridConnected: true,
            gridStatusLabel: "Grid Connected",
            voltageV: 241.0 + ripple,
            frequencyHz: 60.0,
            selfPoweredPercent: selfPowered,
            modeUsed: .demo,
            sourceLabel: "Simulated Powerwall",
            errorMessage: nil
        )
    }
}

final class LanTrustDelegate: NSObject, URLSessionDelegate {
    private let pinStore: HallstatStore?
    private let enforcePinning: Bool
    private let allowPublicSystemTrust: Bool
    private let lock = NSLock()
    private var mismatchByKey: [String: String] = [:]

    /// - Parameters:
    ///   - pinStore: Store holding the host-keyed TLS pin map. Required when `enforcePinning` is true.
    ///   - enforcePinning: Trust-on-first-use pinning for self-signed private LAN certificates.
    ///   - allowPublicSystemTrust: Public hosts fall back to normal system trust evaluation
    ///     (used for https proxies on the internet). When false, public hosts are refused.
    init(pinStore: HallstatStore?, enforcePinning: Bool, allowPublicSystemTrust: Bool = false) {
        self.pinStore = pinStore
        self.enforcePinning = enforcePinning && pinStore != nil
        self.allowPublicSystemTrust = allowPublicSystemTrust
    }

    static func pinKey(for url: URL) -> String {
        HallstatStore.tlsPinKey(host: url.host ?? "", port: url.port ?? 443)
    }

    func clearMismatchMessage(for key: String) {
        lock.lock()
        defer { lock.unlock() }
        mismatchByKey.removeValue(forKey: key.lowercased())
    }

    func consumeMismatchMessage(for key: String) -> String? {
        lock.lock()
        defer { lock.unlock() }
        return mismatchByKey.removeValue(forKey: key.lowercased())
    }

    /// Consumes any pending mismatch message regardless of host.
    func consumeMismatchMessage() -> String? {
        lock.lock()
        defer { lock.unlock() }
        guard let key = mismatchByKey.keys.first else { return nil }
        return mismatchByKey.removeValue(forKey: key)
    }

    private func recordMismatch(_ message: String, for key: String) {
        lock.lock()
        defer { lock.unlock() }
        mismatchByKey[key.lowercased()] = message
    }

    func urlSession(
        _ session: URLSession,
        didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        guard challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              let trust = challenge.protectionSpace.serverTrust else {
            completionHandler(.performDefaultHandling, nil)
            return
        }
        let host = challenge.protectionSpace.host.lowercased()
        guard HallstatEnergyParser.isPrivateLanHost(host) else {
            // Self-signed certificates are only accepted on the private LAN.
            completionHandler(allowPublicSystemTrust ? .performDefaultHandling : .cancelAuthenticationChallenge, nil)
            return
        }

        if enforcePinning {
            #if canImport(CryptoKit)
            guard let store = pinStore else {
                completionHandler(.cancelAuthenticationChallenge, nil)
                return
            }
            let chain = (SecTrustCopyCertificateChain(trust) as? [SecCertificate]) ?? []
            guard let leaf = chain.first else {
                completionHandler(.cancelAuthenticationChallenge, nil)
                return
            }
            let derData = SecCertificateCopyData(leaf) as Data
            let fingerprint = SHA256.hash(data: derData).map { String(format: "%02x", $0) }.joined()
            let key = HallstatStore.tlsPinKey(host: host, port: challenge.protectionSpace.port)
            switch store.pinTlsIfAbsent(fingerprint, for: key) {
            case .pinned, .matched:
                break
            case .mismatch:
                recordMismatch(
                    "TLS certificate changed for \(key). Tap Clear Credentials in Settings if you replaced this device.",
                    for: key
                )
                completionHandler(.cancelAuthenticationChallenge, nil)
                return
            case .failed:
                recordMismatch("Unable to save the TLS pin for \(key) to the Keychain.", for: key)
                completionHandler(.cancelAuthenticationChallenge, nil)
                return
            }
            #else
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
            #endif
        }

        completionHandler(.useCredential, URLCredential(trust: trust))
    }
}

public final class HallstatNetworkClient {
    private let lanSession: URLSession
    private let lanScanSession: URLSession
    private let lanDelegate: LanTrustDelegate
    private let wanSession: URLSession

    public static let ipLocationCacheTtl: TimeInterval = 3600
    private struct IpLocationCacheEntry {
        let latitude: Double
        let longitude: Double
        let city: String
        let region: String
        let fetchedAt: Date
    }
    private let ipCacheLock = NSLock()
    private var ipLocationCache: IpLocationCacheEntry?

    private static func privateConfiguration(_ base: URLSessionConfiguration, timeout: TimeInterval) -> URLSessionConfiguration {
        base.timeoutIntervalForRequest = timeout
        base.timeoutIntervalForResource = max(timeout * 2.0, 10.0)
        base.urlCache = nil
        base.httpCookieStorage = nil
        base.requestCachePolicy = .reloadIgnoringLocalCacheData
        return base
    }

    public init(store: HallstatStore? = nil) {
        let lanCfg = Self.privateConfiguration(.ephemeral, timeout: 4.5)
        lanDelegate = LanTrustDelegate(pinStore: store, enforcePinning: store != nil, allowPublicSystemTrust: true)
        lanSession = URLSession(configuration: lanCfg, delegate: lanDelegate, delegateQueue: nil)

        let scanCfg = Self.privateConfiguration(.ephemeral, timeout: 1.5)
        lanScanSession = URLSession(
            configuration: scanCfg,
            delegate: LanTrustDelegate(pinStore: nil, enforcePinning: false, allowPublicSystemTrust: false),
            delegateQueue: nil
        )

        let wanCfg = Self.privateConfiguration(.ephemeral, timeout: 8.0)
        wanCfg.httpShouldSetCookies = false
        wanSession = URLSession(configuration: wanCfg)
    }

    public func clearIpLocationCache() {
        writeIpLocationCache(nil)
    }

    private func readIpLocationCache() -> IpLocationCacheEntry? {
        ipCacheLock.lock()
        defer { ipCacheLock.unlock() }
        return ipLocationCache
    }

    private func writeIpLocationCache(_ entry: IpLocationCacheEntry?) {
        ipCacheLock.lock()
        defer { ipCacheLock.unlock() }
        ipLocationCache = entry
    }

    /// Resolves the "current location" slot. When IP fallback is enabled, the public IP is sent to
    /// geojs.io at most once per `ipLocationCacheTtl`; results are cached in memory only.
    public func resolveCurrentLocation(
        allowIpFallback: Bool,
        approximatePrivacy: Bool = true,
        fallback: LocationSlot
    ) async -> LocationSlot {
        guard allowIpFallback else {
            clearIpLocationCache()
            return fallback
        }
        var entry = readIpLocationCache()
        if let cached = entry, Date().timeIntervalSince(cached.fetchedAt) >= Self.ipLocationCacheTtl {
            entry = nil
        }
        if entry == nil,
           let url = URL(string: "https://get.geojs.io/v1/ip/geo.json"),
           let (data, resp) = try? await wanSession.data(from: url),
           (resp as? HTTPURLResponse)?.statusCode == 200,
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let rawLat = Double((obj["latitude"] as? String) ?? ""),
           let rawLon = Double((obj["longitude"] as? String) ?? "") {
            let region = [(obj["region"] as? String) ?? "", (obj["country_code"] as? String) ?? ""]
                .filter { !$0.isEmpty }.joined(separator: ", ")
            let fresh = IpLocationCacheEntry(
                latitude: rawLat,
                longitude: rawLon,
                city: (obj["city"] as? String) ?? "Current Location",
                region: region,
                fetchedAt: Date()
            )
            writeIpLocationCache(fresh)
            entry = fresh
        }
        guard let resolved = entry else { return fallback }
        return LocationSlot(
            id: HallstatDefaults.currentLocationId,
            isCurrentLocation: true,
            name: resolved.city,
            region: resolved.region.isEmpty ? "IP Location" : resolved.region,
            latitude: HallstatPrivacy.roundCoord(resolved.latitude, approximate: approximatePrivacy),
            longitude: HallstatPrivacy.roundCoord(resolved.longitude, approximate: approximatePrivacy)
        )
    }

    public func searchCities(query: String) async -> [GeocodedCity] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 2,
              let encoded = trimmed.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://geocoding-api.open-meteo.com/v1/search?name=\(encoded)&count=6&language=en&format=json"),
              let (data, resp) = try? await wanSession.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200 else {
            return []
        }
        return HallstatWeatherParser.parseGeocoding(data: data)
    }

    public func fetchWeather(for slot: LocationSlot, approximatePrivacy: Bool = true) async -> LocationWeather? {
        let latStr = HallstatPrivacy.formatCoord(slot.latitude, approximate: approximatePrivacy)
        let lonStr = HallstatPrivacy.formatCoord(slot.longitude, approximate: approximatePrivacy)
        let safeLat = HallstatPrivacy.roundCoord(slot.latitude, approximate: approximatePrivacy)
        let safeLon = HallstatPrivacy.roundCoord(slot.longitude, approximate: approximatePrivacy)
        let inUs = safeLat >= 18 && safeLat <= 72 && safeLon >= -172 && safeLon <= -64

        guard let forecastUrl = URL(
            string: "https://api.open-meteo.com/v1/forecast?latitude=\(latStr)&longitude=\(lonStr)&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=8"
        ) else {
            return nil
        }

        async let forecastPair = try? wanSession.data(from: forecastUrl)
        async let alertsResult: [WeatherHazard] = {
            guard inUs, let alertUrl = URL(string: "https://api.weather.gov/alerts/active?point=\(latStr),\(lonStr)") else {
                return []
            }
            var req = URLRequest(url: alertUrl)
            req.setValue("HallstatApple/1.0-beta.3 (https://medusko.com; support@medusko.com)", forHTTPHeaderField: "User-Agent")
            guard let (aData, aResp) = try? await wanSession.data(for: req),
                  (aResp as? HTTPURLResponse)?.statusCode == 200 else {
                return []
            }
            return HallstatWeatherParser.parseNwsAlerts(data: aData)
        }()
        async let aqiResult: AirQualitySnapshot? = {
            guard let aqiUrl = URL(string: "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=\(latStr)&longitude=\(lonStr)&current=us_aqi,pm2_5,pm10"),
                  let (qData, qResp) = try? await wanSession.data(from: aqiUrl),
                  (qResp as? HTTPURLResponse)?.statusCode == 200 else {
                return nil
            }
            return HallstatWeatherParser.parseAirQuality(data: qData)
        }()

        guard let (data, resp) = await forecastPair,
              (resp as? HTTPURLResponse)?.statusCode == 200,
              var parsed = HallstatWeatherParser.parseOpenMeteo(locationId: slot.id, data: data) else {
            return nil
        }
        parsed.hazards.append(contentsOf: await alertsResult)
        parsed.airQuality = await aqiResult
        return parsed
    }

    /// Fetches Powerwall telemetry.
    /// - Parameter persistToken: When false (Test Connection), the cached token is neither read nor written,
    ///   so a draft host never leaks a token into the saved configuration.
    public func fetchPowerwall(config: PowerwallConfig, store: HallstatStore, persistToken: Bool = true) async -> PowerwallStats {
        switch config.mode {
        case .demo:
            return HallstatEnergyParser.buildDemoStats()
        case .pypowerwallProxy:
            guard let base = HallstatEnergyParser.validatedProxyBaseUrl(config.proxyBaseUrl) else {
                let msg = HallstatEnergyParser.proxyBaseUrlError(config.proxyBaseUrl) ?? "Invalid proxy URL."
                return offlineStats(mode: .pypowerwallProxy, source: "Blocked", msg: msg)
            }
            let label = base.absoluteString
            let pinKey = LanTrustDelegate.pinKey(for: base)
            let isTls = base.scheme == "https"
            if isTls { lanDelegate.clearMismatchMessage(for: pinKey) }
            let soeUrl = base.appendingPathComponent("soe")
            let aggUrl = base.appendingPathComponent("aggregates")
            async let soePair = try? lanSession.data(from: soeUrl)
            async let aggPair = try? lanSession.data(from: aggUrl)
            let soeResult = await soePair
            let aggResult = await aggPair
            guard let (soeData, soeResp) = soeResult,
                  (soeResp as? HTTPURLResponse)?.statusCode == 200,
                  let (aggData, aggResp) = aggResult,
                  (aggResp as? HTTPURLResponse)?.statusCode == 200,
                  let stats = HallstatEnergyParser.parsePowerwall(
                    soeData: soeData,
                    aggregatesData: aggData,
                    mode: .pypowerwallProxy,
                    sourceLabel: "Proxy"
                  ) else {
                let mismatch = isTls ? lanDelegate.consumeMismatchMessage(for: pinKey) : nil
                return offlineStats(mode: .pypowerwallProxy, source: label, msg: mismatch ?? "Unable to reach proxy at \(label).")
            }
            return stats
        case .localGateway:
            let host = HallstatEnergyParser.normalizeHost(config.gatewayHost)
            guard !host.isEmpty else {
                return offlineStats(mode: .localGateway, source: "Not configured", msg: "Enter Powerwall Gateway IP in Settings.")
            }
            guard HallstatEnergyParser.isPrivateLanHost(host) else {
                return offlineStats(mode: .localGateway, source: "Blocked", msg: "Direct Gateway mode only connects to private LAN IPv4 or .local hostnames.")
            }
            guard let soeUrl = URL(string: "https://\(host)/api/system_status/soe"),
                  let aggUrl = URL(string: "https://\(host)/api/meters/aggregates"),
                  let loginUrl = URL(string: "https://\(host)/api/login/Basic") else {
                return offlineStats(mode: .localGateway, source: host, msg: "Invalid Gateway URL.")
            }
            let pinKey = LanTrustDelegate.pinKey(for: soeUrl)
            lanDelegate.clearMismatchMessage(for: pinKey)
            let password = config.gatewayPassword.trimmingCharacters(in: .whitespacesAndNewlines)

            var token = persistToken ? store.cachedGatewayToken(for: host) : ""
            let usedCachedToken = !token.isEmpty
            var loginStatus = 0
            if token.isEmpty && !password.isEmpty {
                (token, loginStatus) = await gatewayLogin(url: loginUrl, password: password, email: config.gatewayEmail)
                if persistToken && !token.isEmpty {
                    store.setCachedGatewayToken(token, for: host)
                }
            }

            var soeResult = await authorizedGet(soeUrl, token: token)
            if usedCachedToken, let code = soeResult?.status, code == 401 || code == 403 {
                // The cached token was rejected: drop it and retry login once.
                store.setCachedGatewayToken("", for: host)
                token = ""
                if !password.isEmpty {
                    (token, loginStatus) = await gatewayLogin(url: loginUrl, password: password, email: config.gatewayEmail)
                    if !token.isEmpty {
                        store.setCachedGatewayToken(token, for: host)
                        soeResult = await authorizedGet(soeUrl, token: token)
                    }
                }
            }

            guard let (sData, sCode) = soeResult else {
                let msg = lanDelegate.consumeMismatchMessage(for: pinKey) ?? "No HTTPS response from \(host)."
                return offlineStats(mode: .localGateway, source: host, msg: msg)
            }
            if sCode != 200 {
                let diag: String
                if password.isEmpty && (sCode == 401 || sCode == 403) {
                    diag = "Gateway \(host) is online (HTTP \(sCode)); enter last 5 chars of leader Powerwall 3 QR sticker."
                } else if loginStatus == 401 {
                    diag = "Gateway \(host) rejected password (HTTP 401). Check last 5 chars of internal QR sticker and test both LAN IPs."
                } else if sCode == 403 && !token.isEmpty {
                    diag = "Powerwall 3 at \(host) blocks home-LAN REST reads (HTTP 403). Use pypowerwall v1r Proxy mode."
                } else {
                    diag = "Gateway \(host) returned HTTP \(sCode)."
                }
                return offlineStats(mode: .localGateway, source: host, msg: diag)
            }
            guard let (aData, aCode) = await authorizedGet(aggUrl, token: token),
                  aCode == 200,
                  let parsed = HallstatEnergyParser.parsePowerwall(
                    soeData: sData,
                    aggregatesData: aData,
                    mode: .localGateway,
                    sourceLabel: "Gateway \(host)"
                  ) else {
                return offlineStats(mode: .localGateway, source: host, msg: "Unable to parse Powerwall data from \(host).")
            }
            return parsed
        }
    }

    private func gatewayLogin(url: URL, password: String, email: String) async -> (token: String, status: Int) {
        let candidates = password.count > 5 ? [password, String(password.suffix(5))] : [password]
        var status = 0
        for cand in candidates {
            var req = URLRequest(url: url)
            req.httpMethod = "POST"
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            let body: [String: Any] = [
                "username": "customer",
                "password": cand,
                "email": email.isEmpty ? "owner@local.lan" : email,
                "force_sm_off": false
            ]
            req.httpBody = try? JSONSerialization.data(withJSONObject: body)
            guard let (data, resp) = try? await lanSession.data(for: req) else { break }
            status = (resp as? HTTPURLResponse)?.statusCode ?? 0
            if (200...299).contains(status),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let newToken = obj["token"] as? String, !newToken.isEmpty {
                return (newToken, status)
            }
            if status != 401 { break }
        }
        return ("", status)
    }

    private func authorizedGet(_ url: URL, token: String) async -> (data: Data, status: Int)? {
        var req = URLRequest(url: url)
        if !token.isEmpty {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            req.setValue("AuthCookie=\(token)", forHTTPHeaderField: "Cookie")
        }
        guard let (data, resp) = try? await lanSession.data(for: req) else { return nil }
        return (data, (resp as? HTTPURLResponse)?.statusCode ?? 0)
    }

    public func fetchWallConnector(config: PowerwallConfig) async -> WallConnectorStats {
        let host = HallstatEnergyParser.normalizeHost(config.wallConnectorHost)
        guard config.showWallCharger else {
            return WallConnectorStats(isEnabled: false, host: host, statusLabel: "Disabled")
        }
        guard !host.isEmpty, HallstatEnergyParser.isPrivateLanHost(host),
              let url = URL(string: "http://\(host)/api/1/vitals"),
              let (data, resp) = try? await lanSession.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              let parsed = HallstatEnergyParser.parseWallConnectorVitals(data: data, host: host) else {
            return WallConnectorStats(isEnabled: true, host: host, isReachable: false, statusLabel: "Offline")
        }
        return parsed
    }

    public func discoverTeslaDevices(subnetPrefix: String) async -> [DiscoveredTeslaDevice] {
        guard let prefix = HallstatEnergyParser.normalizePrivateSubnetPrefix(subnetPrefix) else { return [] }

        return await withTaskGroup(of: DiscoveredTeslaDevice?.self) { group in
            for i in 1...254 {
                let ip = "\(prefix).\(i)"
                group.addTask { [weak self] in
                    guard let self else { return nil }
                    if let wcUrl = URL(string: "http://\(ip)/api/1/version"),
                       let (data, resp) = try? await self.lanScanSession.data(from: wcUrl),
                       (resp as? HTTPURLResponse)?.statusCode == 200,
                       let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                       let serial = obj["serial_number"] as? String, !serial.isEmpty {
                        return DiscoveredTeslaDevice(
                            ip: ip,
                            kind: .wallConnector,
                            title: "Tesla Wall Connector (\(ip))",
                            detail: "SN \(serial)"
                        )
                    }
                    if let dinUrl = URL(string: "https://\(ip)/tedapi/din"),
                       let (_, resp) = try? await self.lanScanSession.data(from: dinUrl),
                       let code = (resp as? HTTPURLResponse)?.statusCode,
                       (code == 403 || code == 401 || code == 200) {
                        return DiscoveredTeslaDevice(
                            ip: ip,
                            kind: .powerwall,
                            title: "Tesla Powerwall (\(ip))",
                            detail: "Responded on /tedapi/din (HTTP \(code))"
                        )
                    }
                    return nil
                }
            }
            var found: [DiscoveredTeslaDevice] = []
            for await item in group {
                if let item { found.append(item) }
            }
            return found.sorted { ($0.kind == .powerwall ? 0 : 1, $0.ip) < ($1.kind == .powerwall ? 0 : 1, $1.ip) }
        }
    }

    private func offlineStats(mode: PowerwallConnectionMode, source: String, msg: String) -> PowerwallStats {
        PowerwallStats(
            batteryPercent: 0,
            backupReservePercent: 20,
            activityState: .standby,
            activitySummary: "Disconnected",
            houseLoadKw: 0,
            solarPowerKw: 0,
            batteryFlowKw: 0,
            gridFlowKw: 0,
            gridConnected: false,
            gridStatusLabel: "Offline",
            voltageV: nil,
            frequencyHz: nil,
            selfPoweredPercent: 0,
            modeUsed: mode,
            sourceLabel: source,
            errorMessage: msg
        )
    }
}
