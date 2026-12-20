import Foundation

#if canImport(CoreLocation)
import CoreLocation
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
            airQuality: nil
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
                description: String(((props["description"] as? String) ?? "").prefix(480)),
                instruction: String(((props["instruction"] as? String) ?? "").prefix(360)),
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

    private static func formatDay(_ dateStr: String) -> String {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "en_US_POSIX")
        fmt.dateFormat = "yyyy-MM-dd"
        guard let date = fmt.date(from: dateStr) else { return dateStr }
        let out = DateFormatter()
        out.locale = Locale(identifier: "en_US")
        out.dateFormat = "EEE"
        return out.string(from: date)
    }
}

public enum HallstatEnergyParser {
    public static func isPrivateLanHost(_ raw: String) -> Bool {
        let clean = raw.lowercased()
            .replacingOccurrences(of: "https://", with: "")
            .replacingOccurrences(of: "http://", with: "")
            .split(separator: "/").first.map(String.init) ?? ""
        let host = clean.split(separator: ":").first.map(String.init) ?? ""
        return host == "localhost"
            || host == "127.0.0.1"
            || host.hasPrefix("192.168.")
            || host.hasPrefix("10.")
            || host.hasSuffix(".local")
            || host.hasPrefix("172.16.")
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
    func urlSession(
        _ session: URLSession,
        didReceive challenge: URLAuthenticationChallenge,
        completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void
    ) {
        if challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
           let trust = challenge.protectionSpace.serverTrust,
           HallstatEnergyParser.isPrivateLanHost(challenge.protectionSpace.host) {
            completionHandler(.useCredential, URLCredential(trust: trust))
            return
        }
        completionHandler(.performDefaultHandling, nil)
    }
}

public final class HallstatNetworkClient {
    private let lanSession: URLSession
    private let wanSession: URLSession

    public init() {
        let lanCfg = URLSessionConfiguration.ephemeral
        lanCfg.timeoutIntervalForRequest = 4.5
        lanSession = URLSession(configuration: lanCfg, delegate: LanTrustDelegate(), delegateQueue: nil)

        let wanCfg = URLSessionConfiguration.default
        wanCfg.timeoutIntervalForRequest = 8.0
        wanSession = URLSession(configuration: wanCfg)
    }

    public func resolveCurrentLocation(allowIpFallback: Bool, fallback: LocationSlot) async -> LocationSlot {
        if allowIpFallback, let url = URL(string: "https://get.geojs.io/v1/ip/geo.json") {
            if let (data, resp) = try? await wanSession.data(from: url),
               (resp as? HTTPURLResponse)?.statusCode == 200,
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let lat = Double((obj["latitude"] as? String) ?? ""),
               let lon = Double((obj["longitude"] as? String) ?? "") {
                let city = (obj["city"] as? String) ?? "Current Location"
                let region = [(obj["region"] as? String) ?? "", (obj["country_code"] as? String) ?? ""]
                    .filter { !$0.isEmpty }.joined(separator: ", ")
                return LocationSlot(
                    id: HallstatDefaults.currentLocationId,
                    isCurrentLocation: true,
                    name: city,
                    region: region.isEmpty ? "IP Location" : region,
                    latitude: lat,
                    longitude: lon
                )
            }
        }
        return fallback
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

    public func fetchWeather(for slot: LocationSlot) async -> LocationWeather? {
        let urlStr = String(
            format: "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=8",
            slot.latitude,
            slot.longitude
        )
        guard let url = URL(string: urlStr),
              let (data, resp) = try? await wanSession.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              var parsed = HallstatWeatherParser.parseOpenMeteo(locationId: slot.id, data: data) else {
            return nil
        }

        if slot.latitude >= 18 && slot.latitude <= 72 && slot.longitude >= -172 && slot.longitude <= -64,
           let alertUrl = URL(string: String(format: "https://api.weather.gov/alerts/active?point=%.4f,%.4f", slot.latitude, slot.longitude)) {
            var req = URLRequest(url: alertUrl)
            req.setValue("HallstatApple/1.0-beta.3 (https://medusko.com; support@medusko.com)", forHTTPHeaderField: "User-Agent")
            if let (aData, aResp) = try? await wanSession.data(for: req),
               (aResp as? HTTPURLResponse)?.statusCode == 200 {
                parsed.hazards.append(contentsOf: HallstatWeatherParser.parseNwsAlerts(data: aData))
            }
        }

        if let aqiUrl = URL(string: String(format: "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=us_aqi,pm2_5,pm10", slot.latitude, slot.longitude)),
           let (qData, qResp) = try? await wanSession.data(from: aqiUrl),
           (qResp as? HTTPURLResponse)?.statusCode == 200 {
            parsed.airQuality = HallstatWeatherParser.parseAirQuality(data: qData)
        }
        return parsed
    }

    public func fetchPowerwall(config: PowerwallConfig, store: HallstatStore) async -> PowerwallStats {
        switch config.mode {
        case .demo:
            return HallstatEnergyParser.buildDemoStats()
        case .pypowerwallProxy:
            let base = config.proxyBaseUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
            guard !base.isEmpty,
                  let soeUrl = URL(string: "\(base)/soe"),
                  let aggUrl = URL(string: "\(base)/aggregates"),
                  let (soeData, _) = try? await lanSession.data(from: soeUrl),
                  let (aggData, _) = try? await lanSession.data(from: aggUrl),
                  let stats = HallstatEnergyParser.parsePowerwall(
                    soeData: soeData,
                    aggregatesData: aggData,
                    mode: .pypowerwallProxy,
                    sourceLabel: "Proxy"
                  ) else {
                return offlineStats(mode: .pypowerwallProxy, source: base, msg: "Unable to reach proxy at \(base).")
            }
            return stats
        case .localGateway:
            let host = config.gatewayHost
                .replacingOccurrences(of: "https://", with: "")
                .replacingOccurrences(of: "http://", with: "")
                .trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
            guard !host.isEmpty else {
                return offlineStats(mode: .localGateway, source: "Not configured", msg: "Enter Powerwall Gateway IP in Settings.")
            }
            var token = store.cachedGatewayToken
            var loginStatus = 0
            if token.isEmpty && !config.gatewayPassword.isEmpty,
               let loginUrl = URL(string: "https://\(host)/api/login/Basic") {
                let trimmed = config.gatewayPassword.trimmingCharacters(in: .whitespacesAndNewlines)
                let candidates = trimmed.count > 5 ? [trimmed, String(trimmed.suffix(5))] : [trimmed]
                for cand in candidates {
                    var req = URLRequest(url: loginUrl)
                    req.httpMethod = "POST"
                    req.setValue("application/json", forHTTPHeaderField: "Content-Type")
                    let body: [String: Any] = [
                        "username": "customer",
                        "password": cand,
                        "email": config.gatewayEmail.isEmpty ? "owner@local.lan" : config.gatewayEmail,
                        "force_sm_off": false
                    ]
                    req.httpBody = try? JSONSerialization.data(withJSONObject: body)
                    if let (lData, lResp) = try? await lanSession.data(for: req) {
                        loginStatus = (lResp as? HTTPURLResponse)?.statusCode ?? 0
                        if (200...299).contains(loginStatus),
                           let lObj = try? JSONSerialization.jsonObject(with: lData) as? [String: Any],
                           let newToken = lObj["token"] as? String, !newToken.isEmpty {
                            token = newToken
                            store.cachedGatewayToken = newToken
                            break
                        }
                        if loginStatus != 401 { break }
                    }
                }
            }
            guard let soeUrl = URL(string: "https://\(host)/api/system_status/soe"),
                  let aggUrl = URL(string: "https://\(host)/api/meters/aggregates") else {
                return offlineStats(mode: .localGateway, source: host, msg: "Invalid Gateway URL.")
            }
            var sReq = URLRequest(url: soeUrl)
            var aReq = URLRequest(url: aggUrl)
            if !token.isEmpty {
                sReq.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
                aReq.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
                sReq.setValue("AuthCookie=\(token)", forHTTPHeaderField: "Cookie")
                aReq.setValue("AuthCookie=\(token)", forHTTPHeaderField: "Cookie")
            }
            guard let (sData, sResp) = try? await lanSession.data(for: sReq) else {
                return offlineStats(mode: .localGateway, source: host, msg: "No HTTPS response from \(host):443.")
            }
            let sCode = (sResp as? HTTPURLResponse)?.statusCode ?? 0
            if sCode != 200 {
                let diag: String
                if config.gatewayPassword.isEmpty && (sCode == 401 || sCode == 403) {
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
            guard let (aData, aResp) = try? await lanSession.data(for: aReq),
                  (aResp as? HTTPURLResponse)?.statusCode == 200,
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

    public func fetchWallConnector(config: PowerwallConfig) async -> WallConnectorStats {
        let host = config.wallConnectorHost
            .replacingOccurrences(of: "https://", with: "")
            .replacingOccurrences(of: "http://", with: "")
            .trimmingCharacters(in: CharacterSet(charactersIn: "/ "))
        guard config.showWallCharger else {
            return WallConnectorStats(isEnabled: false, host: host, statusLabel: "Disabled")
        }
        guard !host.isEmpty,
              let url = URL(string: "http://\(host)/api/1/vitals"),
              let (data, resp) = try? await lanSession.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              let parsed = HallstatEnergyParser.parseWallConnectorVitals(data: data, host: host) else {
            return WallConnectorStats(isEnabled: true, host: host, isReachable: false, statusLabel: "Offline")
        }
        return parsed
    }

    public func discoverTeslaDevices(subnetPrefix: String) async -> [DiscoveredTeslaDevice] {
        let cleaned = subnetPrefix.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "/24", with: "")
            .trimmingCharacters(in: CharacterSet(charactersIn: "."))
        let parts = cleaned.split(separator: ".")
        let prefix = parts.count == 4 ? parts.prefix(3).joined(separator: ".") : cleaned
        guard prefix.split(separator: ".").count == 3 else { return [] }

        return await withTaskGroup(of: DiscoveredTeslaDevice?.self) { group in
            for i in 1...254 {
                let ip = "\(prefix).\(i)"
                group.addTask { [weak self] in
                    guard let self else { return nil }
                    if let wcUrl = URL(string: "http://\(ip)/api/1/version"),
                       let (data, resp) = try? await self.lanSession.data(from: wcUrl),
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
                       let (_, resp) = try? await self.lanSession.data(from: dinUrl),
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
