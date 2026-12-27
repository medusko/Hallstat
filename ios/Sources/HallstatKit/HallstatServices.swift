import Foundation
import Security
#if os(iOS)
import UIKit
#endif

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
        let windGustsMph = max(windMph, (current["wind_gusts_10m"] as? Double) ?? Double((current["wind_gusts_10m"] as? Int) ?? 0))
        let visibilityMeters = max(0.0, (current["visibility"] as? Double) ?? Double((current["visibility"] as? Int) ?? 16093))
        let windDeg = (current["wind_direction_10m"] as? Int) ?? Int((current["wind_direction_10m"] as? Double) ?? 0)
        let curTimeIso = (current["time"] as? String) ?? ""
        let curPrecipMm = max(0.0, (current["precipitation"] as? Double) ?? 0.0)
        let curCloudCover = min(100, max(0, (current["cloud_cover"] as? Int) ?? Int((current["cloud_cover"] as? Double) ?? 0)))

        let daily = root["daily"] as? [String: Any]
        let dailyTimes = (daily?["time"] as? [String]) ?? []
        let dailyCodes = (daily?["weather_code"] as? [Int]) ?? []
        let dailyMax = (daily?["temperature_2m_max"] as? [Double]) ?? []
        let dailyMin = (daily?["temperature_2m_min"] as? [Double]) ?? []
        let dailyPrecip = (daily?["precipitation_probability_max"] as? [Int]) ?? []
        let dailyPrecipSum = (daily?["precipitation_sum"] as? [Double]) ?? []
        let dailySunshine: [Double] = ((daily?["sunshine_duration"] as? [Any]) ?? []).map {
            ($0 as? Double) ?? Double(($0 as? Int) ?? 0)
        }
        let dailyUv = (daily?["uv_index_max"] as? [Double]) ?? []
        let dailySunrise = (daily?["sunrise"] as? [String]) ?? []
        let dailySunset = (daily?["sunset"] as? [String]) ?? []

        let hourly = root["hourly"] as? [String: Any]
        let hourlyTimes = (hourly?["time"] as? [String]) ?? []
        let hourlyTemps = (hourly?["temperature_2m"] as? [Double]) ?? []
        let hourlyCodes = (hourly?["weather_code"] as? [Int]) ?? []
        let hourlyPrecip = (hourly?["precipitation_probability"] as? [Int]) ?? []
        let hourlyPrecipMm: [Double] = ((hourly?["precipitation"] as? [Any]) ?? []).map {
            ($0 as? Double) ?? Double(($0 as? Int) ?? 0)
        }
        let hourlyCloud: [Int] = ((hourly?["cloud_cover"] as? [Any]) ?? []).map {
            ($0 as? Int) ?? Int(($0 as? Double) ?? 0)
        }
        let hourlySolar: [Double] = ((hourly?["shortwave_radiation"] as? [Any]) ?? []).map {
            ($0 as? Double) ?? Double(($0 as? Int) ?? 0)
        }

        let hourPrefix = String(curTimeIso.prefix(13))
        var startIdx = 0
        if !hourPrefix.isEmpty, let foundIdx = hourlyTimes.firstIndex(where: { $0.hasPrefix(hourPrefix) }) {
            startIdx = foundIdx
        }

        let todayPrefix = dailyTimes.first.flatMap { $0.count >= 10 ? $0 : nil } ?? String(curTimeIso.prefix(10))
        var todayTimelineItems: [HourlyForecastItem] = []
        for i in 0..<hourlyTimes.count {
            let iso = hourlyTimes[i]
            if !todayPrefix.isEmpty {
                if !iso.hasPrefix(todayPrefix) {
                    if !todayTimelineItems.isEmpty { break } else { continue }
                }
            } else if todayTimelineItems.count >= 24 {
                break
            }
            let code = i < hourlyCodes.count ? hourlyCodes[i] : weatherCode
            let temp = i < hourlyTemps.count ? hourlyTemps[i] : tempF
            let precip = i < hourlyPrecip.count ? hourlyPrecip[i] : 0
            let mm = i < hourlyPrecipMm.count ? max(0.0, hourlyPrecipMm[i]) : 0.0
            let cloud = i < hourlyCloud.count ? min(100, max(0, hourlyCloud[i])) : curCloudCover
            let solarWm2 = i < hourlySolar.count ? max(0.0, hourlySolar[i]) : 0.0
            let isNow = (i == startIdx)
            todayTimelineItems.append(
                HourlyForecastItem(
                    timeLabel: isNow ? "Now" : formatHour(iso),
                    tempF: temp,
                    weatherCode: code,
                    condition: WmoWeatherCodes.shortLabel(for: code),
                    precipProbPercent: precip,
                    isNow: isNow,
                    isoTimestamp: iso,
                    precipitationMm: mm,
                    cloudCoverPercent: cloud,
                    isPast: i < startIdx,
                    shortwaveRadiationWm2: solarWm2
                )
            )
        }

        let endIdx = min(startIdx + 18, hourlyTimes.count)
        var hourlyItems: [HourlyForecastItem] = []
        if startIdx < endIdx {
            for i in startIdx..<endIdx {
                let code = i < hourlyCodes.count ? hourlyCodes[i] : weatherCode
                let temp = i < hourlyTemps.count ? hourlyTemps[i] : tempF
                let precip = i < hourlyPrecip.count ? hourlyPrecip[i] : 0
                let mm = i < hourlyPrecipMm.count ? max(0.0, hourlyPrecipMm[i]) : 0.0
                let cloud = i < hourlyCloud.count ? min(100, max(0, hourlyCloud[i])) : curCloudCover
                let solarWm2 = i < hourlySolar.count ? max(0.0, hourlySolar[i]) : 0.0
                let isNow = (i == startIdx)
                hourlyItems.append(
                    HourlyForecastItem(
                        timeLabel: isNow ? "Now" : formatHour(hourlyTimes[i]),
                        tempF: temp,
                        weatherCode: code,
                        condition: WmoWeatherCodes.shortLabel(for: code),
                        precipProbPercent: precip,
                        isNow: isNow,
                        isoTimestamp: hourlyTimes[i],
                        precipitationMm: mm,
                        cloudCoverPercent: cloud,
                        isPast: false,
                        shortwaveRadiationWm2: solarWm2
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
            utcOffsetSeconds: utcOffsetSeconds,
            currentPrecipMm: curPrecipMm,
            cloudCoverPercent: curCloudCover,
            todayPrecipSumMm: max(0.0, dailyPrecipSum.first ?? 0.0),
            todayPrecipProbMax: dailyPrecip.first ?? 0,
            todayTimeline: todayTimelineItems,
            windDirectionDeg: ((windDeg % 360) + 360) % 360,
            windGustsMph: windGustsMph,
            visibilityMeters: visibilityMeters,
            sunshineDurationSec: max(0.0, dailySunshine.first ?? 0.0)
        )
    }

    public struct GridCoordSpec: Equatable {
        public let row: Int
        public let col: Int
        public let latitude: Double
        public let longitude: Double
    }

    public static func buildRegionalGridCoords(
        centerLat: Double,
        centerLon: Double,
        gridSize: Int = 5,
        approximatePrivacy: Bool = true,
        stepScale: Double = 1.0
    ) -> [GridCoordSpec] {
        let half = gridSize / 2
        let latStep = 1.0 * stepScale
        let lonStep = 1.25 * stepScale
        var out: [GridCoordSpec] = []
        out.reserveCapacity(gridSize * gridSize)
        for r in 0..<gridSize {
            let lat = min(84.0, max(-84.0, centerLat + Double(half - r) * latStep))
            for c in 0..<gridSize {
                var lon = centerLon + Double(c - half) * lonStep
                if lon > 180.0 { lon -= 360.0 }
                if lon < -180.0 { lon += 360.0 }
                out.append(
                    GridCoordSpec(
                        row: r,
                        col: c,
                        latitude: HallstatPrivacy.roundCoord(lat, approximate: approximatePrivacy),
                        longitude: HallstatPrivacy.roundCoord(lon, approximate: approximatePrivacy)
                    )
                )
            }
        }
        return out
    }

    public static func synthesizeRegionalCells(
        coords: [GridCoordSpec],
        weather: LocationWeather?
    ) -> [RegionalWeatherCell] {
        guard let weather else { return [] }
        let baseCloud = min(100, max(0, weather.cloudCoverPercent))
        let basePrecip = max(0.0, weather.currentPrecipMm)
        let baseWind = max(0.0, weather.windSpeedMph)
        let baseDir = ((weather.windDirectionDeg % 360) + 360) % 360
        return coords.map { spec in
            let dRow = spec.row - 2
            let dCol = spec.col - 2
            let cloudAdj = min(100, max(0, baseCloud + dRow * 3 - dCol * 2))
            let windAdj = max(0.0, baseWind * (1.0 + Double(dCol - dRow) * 0.04))
            let dirAdj = (((baseDir + dRow * 4 - dCol * 3) % 360) + 360) % 360
            return RegionalWeatherCell(
                row: spec.row,
                col: spec.col,
                latitude: spec.latitude,
                longitude: spec.longitude,
                cloudCoverPercent: cloudAdj,
                precipitationMm: basePrecip,
                windSpeedMph: windAdj,
                windDirectionDeg: dirAdj
            )
        }
    }

    public static func parseRegionalGrid(data: Data, coords: [GridCoordSpec]) -> [RegionalWeatherCell] {
        guard let parsed = try? JSONSerialization.jsonObject(with: data) else { return [] }
        let items: [[String: Any]]
        if let arr = parsed as? [[String: Any]] {
            items = arr
        } else if let single = parsed as? [String: Any] {
            items = [single]
        } else {
            return []
        }
        let count = min(items.count, coords.count)
        var cells: [RegionalWeatherCell] = []
        cells.reserveCapacity(count)
        for i in 0..<count {
            guard let cur = items[i]["current"] as? [String: Any] else { continue }
            let cloud = (cur["cloud_cover"] as? Int) ?? Int((cur["cloud_cover"] as? Double) ?? 0)
            let precip = (cur["precipitation"] as? Double) ?? Double((cur["precipitation"] as? Int) ?? 0)
            let windSpd = (cur["wind_speed_10m"] as? Double) ?? Double((cur["wind_speed_10m"] as? Int) ?? 0)
            let windDir = (cur["wind_direction_10m"] as? Int) ?? Int((cur["wind_direction_10m"] as? Double) ?? 0)
            let spec = coords[i]
            cells.append(
                RegionalWeatherCell(
                    row: spec.row,
                    col: spec.col,
                    latitude: spec.latitude,
                    longitude: spec.longitude,
                    cloudCoverPercent: min(100, max(0, cloud)),
                    precipitationMm: max(0.0, precip),
                    windSpeedMph: max(0.0, windSpd),
                    windDirectionDeg: ((windDir % 360) + 360) % 360
                )
            )
        }
        return cells
    }

    public static func parseRainViewerTimelineFrames(data: Data) -> [RadarTimelineFrame] {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let radar = root["radar"] as? [String: Any] else {
            return []
        }
        let rawHost = ((root["host"] as? String) ?? "https://tilecache.rainviewer.com")
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard rawHost.hasPrefix("https://") else { return [] }

        var frames: [RadarTimelineFrame] = []
        if let past = radar["past"] as? [[String: Any]] {
            for item in past {
                guard let path = item["path"] as? String, !path.isEmpty else { continue }
                let t = (item["time"] as? Int) ?? Int((item["time"] as? Double) ?? 0)
                if t > 0 {
                    frames.append(RadarTimelineFrame(epochSec: t, baseUrl: "\(rawHost)\(path)", isNowcast: false))
                }
            }
        }
        if let nowcast = radar["nowcast"] as? [[String: Any]] {
            for item in nowcast.prefix(2) {
                guard let path = item["path"] as? String, !path.isEmpty else { continue }
                let t = (item["time"] as? Int) ?? Int((item["time"] as? Double) ?? 0)
                if t > 0 {
                    frames.append(RadarTimelineFrame(epochSec: t, baseUrl: "\(rawHost)\(path)", isNowcast: true))
                }
            }
        }
        return frames
    }

    public static func parseRainViewerRadarFrame(data: Data) -> (baseUrl: String, epochSec: Int)? {
        let frames = parseRainViewerTimelineFrames(data: data)
        guard let latestPast = frames.last(where: { !$0.isNowcast }) ?? frames.last else {
            return nil
        }
        return (latestPast.baseUrl, latestPast.epochSec)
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

    public static func parsePollenFromAirQualityOrEstimate(
        data: Data?,
        latitude: Double,
        weather: LocationWeather,
        now: Date = Date()
    ) -> PollenSnapshot {
        var cur: [String: Any]? = nil
        if let data,
           let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            cur = root["current"] as? [String: Any]
        }
        func readNullable(_ key: String) -> Double? {
            guard let raw = cur?[key], !(raw is NSNull) else { return nil }
            if let d = raw as? Double, !d.isNaN { return d }
            if let i = raw as? Int { return Double(i) }
            return nil
        }
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = weather.resolvedTimeZone()
        let doy = cal.ordinality(of: .day, in: .year, for: now) ?? 120
        return PollenSnapshot.fromMeasuredOrEstimate(
            alder: readNullable("alder_pollen"),
            birch: readNullable("birch_pollen"),
            grass: readNullable("grass_pollen"),
            mugwort: readNullable("mugwort_pollen"),
            olive: readNullable("olive_pollen"),
            ragweed: readNullable("ragweed_pollen"),
            latitude: latitude,
            dayOfYear: doy,
            tempF: weather.tempF,
            humidityPercent: weather.humidityPercent,
            windSpeedMph: weather.windSpeedMph,
            precipMm: weather.currentPrecipMm,
            weatherCode: weather.weatherCode
        )
    }

    public static func parseTimezoneFromAirQuality(data: Data?) -> (timezoneId: String, utcOffsetSeconds: Int?) {
        guard let data,
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return ("", nil)
        }
        let tz = (root["timezone"] as? String) ?? ""
        let off = (root["utc_offset_seconds"] as? Int)
            ?? (root["utc_offset_seconds"] as? Double).map { Int($0.rounded()) }
        return (tz, off)
    }

    public static func metSymbolToWmoCode(_ symbol: String) -> Int {
        let base = symbol.lowercased().split(separator: "_").first.map(String.init) ?? symbol.lowercased()
        if base.contains("thunder") { return 95 }
        switch base {
        case "clearsky": return 0
        case "fair": return 1
        case "partlycloudy": return 2
        case "cloudy": return 3
        case "fog": return 45
        case "heavysnow", "heavysnowshowers": return 75
        case "lightsnow", "lightsnowshowers": return 71
        case "heavyrain": return 65
        case "heavyrainshowers": return 82
        case "lightrainshowers", "rainshowers": return 80
        case "lightrain": return 61
        default:
            if base.contains("sleet") { return 67 }
            if base.contains("snow") { return 73 }
            if base.contains("rain") { return 63 }
            return 2
        }
    }

    public static func parseMetNorway(
        locationId: String,
        data: Data,
        latitude: Double,
        longitude: Double,
        timezoneIdHint: String = "",
        utcOffsetHint: Int? = nil,
        now: Date = Date()
    ) -> LocationWeather? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let props = root["properties"] as? [String: Any],
              let timeseries = props["timeseries"] as? [[String: Any]],
              !timeseries.isEmpty else {
            return nil
        }

        let estOffsetSec = utcOffsetHint ?? (min(14, max(-12, Int((longitude / 15.0).rounded()))) * 3600)
        let tz: TimeZone = (!timezoneIdHint.isEmpty ? TimeZone(identifier: timezoneIdHint) : nil)
            ?? TimeZone(secondsFromGMT: min(64800, max(-64800, estOffsetSec)))
            ?? .gmt
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = tz
        let resolvedOffsetSec = utcOffsetHint ?? tz.secondsFromGMT(for: now)

        let localDateFmt = DateFormatter()
        localDateFmt.locale = Locale(identifier: "en_US_POSIX")
        localDateFmt.timeZone = tz
        localDateFmt.dateFormat = "yyyy-MM-dd"

        let todayDateStr = localDateFmt.string(from: now)
        let dayOfYear = cal.ordinality(of: .day, in: .year, for: now) ?? 355
        let curHour = cal.component(.hour, from: now)

        let (srMins, ssMins) = AstronomyHelper.estimateSunriseSunsetMinutes(
            latitude: latitude,
            longitude: longitude,
            dayOfYear: dayOfYear,
            utcOffsetSeconds: resolvedOffsetSec
        )
        let sunriseIso = String(format: "%@T%02d:%02d", todayDateStr, srMins / 60, srMins % 60)
        let sunsetIso = String(format: "%@T%02d:%02d", todayDateStr, ssMins / 60, ssMins % 60)

        let isoBasic = ISO8601DateFormatter()
        isoBasic.formatOptions = [.withInternetDateTime]
        let isoFrac = ISO8601DateFormatter()
        isoFrac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]

        func readNum(_ dict: [String: Any]?, _ key: String) -> Double? {
            guard let raw = dict?[key], !(raw is NSNull) else { return nil }
            if let d = raw as? Double, !d.isNaN { return d }
            if let i = raw as? Int { return Double(i) }
            return nil
        }

        struct MetPoint {
            let date: Date
            let dateStr: String
            let hour: Int
            let dayOfYear: Int
            let tempF: Double
            let feelsF: Double
            let humidity: Int
            let windMph: Double
            let windGustMph: Double
            let windDeg: Int
            let cloudPct: Int
            let fogPct: Double
            let uvClear: Double
            let precipMm: Double
            let precipProb: Int
            let wmoCode: Int
            let min6hF: Double?
            let max6hF: Double?
        }

        var points: [MetPoint] = []
        points.reserveCapacity(timeseries.count)
        for entry in timeseries {
            guard let timeStr = entry["time"] as? String,
                  let dt = isoBasic.date(from: timeStr) ?? isoFrac.date(from: timeStr),
                  let dataObj = entry["data"] as? [String: Any],
                  let instant = dataObj["instant"] as? [String: Any],
                  let details = instant["details"] as? [String: Any] else {
                continue
            }

            let tempC = readNum(details, "air_temperature") ?? 15.0
            let tempF = tempC * 9.0 / 5.0 + 32.0
            let feelsF = readNum(details, "apparent_air_temperature").map { $0 * 9.0 / 5.0 + 32.0 } ?? tempF
            let hum = min(100, max(0, Int((readNum(details, "relative_humidity") ?? 55.0).rounded())))
            let windMs = max(0.0, readNum(details, "wind_speed") ?? 0.0)
            let windMph = windMs * 2.23694
            let gustMph: Double = {
                if let gMs = readNum(details, "wind_speed_of_gust"), gMs > 0 {
                    return max(windMph, gMs * 2.23694)
                }
                return windMph * 1.42
            }()
            let windDeg = ((Int((readNum(details, "wind_from_direction") ?? 0.0).rounded()) % 360) + 360) % 360
            let cloudPct = min(100, max(0, Int((readNum(details, "cloud_area_fraction") ?? 25.0).rounded())))
            let fogPct = min(100.0, max(0.0, readNum(details, "fog_area_fraction") ?? 0.0))
            let uvClear = max(0.0, readNum(details, "ultraviolet_index_clear_sky") ?? 0.0)

            let n1 = dataObj["next_1_hours"] as? [String: Any]
            let n6 = dataObj["next_6_hours"] as? [String: Any]
            let n12 = dataObj["next_12_hours"] as? [String: Any]
            let sym = ((n1?["summary"] as? [String: Any])?["symbol_code"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? ((n6?["summary"] as? [String: Any])?["symbol_code"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? ((n12?["summary"] as? [String: Any])?["symbol_code"] as? String)
                ?? "partlycloudy_day"
            let wmoCode = metSymbolToWmoCode(sym)

            let n1Det = n1?["details"] as? [String: Any]
            let n6Det = n6?["details"] as? [String: Any]
            let precipMm: Double = {
                if let p1 = readNum(n1Det, "precipitation_amount") { return max(0.0, p1) }
                if let p6 = readNum(n6Det, "precipitation_amount") { return max(0.0, p6 / 6.0) }
                return 0.0
            }()
            let explicitProb = readNum(n1Det, "probability_of_precipitation")
                ?? readNum(n6Det, "probability_of_precipitation")
            let precipProb: Int = {
                if let ep = explicitProb { return min(100, max(0, Int(ep.rounded()))) }
                if precipMm >= 2.5 { return 90 }
                if precipMm >= 0.8 { return 75 }
                if precipMm >= 0.15 { return 55 }
                if precipMm > 0.01 || WmoWeatherCodes.isPrecipitationCode(wmoCode) { return 38 }
                return 0
            }()
            let min6hF = readNum(n6Det, "air_temperature_min").map { $0 * 9.0 / 5.0 + 32.0 }
            let max6hF = readNum(n6Det, "air_temperature_max").map { $0 * 9.0 / 5.0 + 32.0 }

            points.append(
                MetPoint(
                    date: dt,
                    dateStr: localDateFmt.string(from: dt),
                    hour: cal.component(.hour, from: dt),
                    dayOfYear: cal.ordinality(of: .day, in: .year, for: dt) ?? dayOfYear,
                    tempF: tempF,
                    feelsF: feelsF,
                    humidity: hum,
                    windMph: windMph,
                    windGustMph: gustMph,
                    windDeg: windDeg,
                    cloudPct: cloudPct,
                    fogPct: fogPct,
                    uvClear: uvClear,
                    precipMm: precipMm,
                    precipProb: precipProb,
                    wmoCode: wmoCode,
                    min6hF: min6hF,
                    max6hF: max6hF
                )
            )
        }

        guard !points.isEmpty else { return nil }
        let threshold = now.addingTimeInterval(-3500.0)
        let startIdx = points.firstIndex(where: { $0.date >= threshold }) ?? 0
        let cur = points[startIdx]

        var hourlyItems: [HourlyForecastItem] = []
        for i in startIdx..<min(startIdx + 18, points.count) {
            let p = points[i]
            let isoLocal = String(format: "%@T%02d:00", p.dateStr, p.hour)
            let solWm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                latitude: latitude,
                longitude: longitude,
                dayOfYear: p.dayOfYear,
                utcOffsetSeconds: resolvedOffsetSec,
                localMinutesOfDay: Double(p.hour) * 60.0 - 30.0,
                cloudCoverPercent: p.cloudPct
            )
            let isNow = (i == startIdx)
            hourlyItems.append(
                HourlyForecastItem(
                    timeLabel: isNow ? "Now" : formatHour(isoLocal),
                    tempF: p.tempF,
                    weatherCode: p.wmoCode,
                    condition: WmoWeatherCodes.shortLabel(for: p.wmoCode),
                    precipProbPercent: p.precipProb,
                    isNow: isNow,
                    isoTimestamp: isoLocal,
                    precipitationMm: p.precipMm,
                    cloudCoverPercent: p.cloudPct,
                    isPast: false,
                    shortwaveRadiationWm2: solWm2
                )
            )
        }

        var todayByHour: [Int: MetPoint] = [:]
        for p in points where p.dateStr == todayDateStr {
            todayByHour[p.hour] = p
        }
        var todayTimeline: [HourlyForecastItem] = []
        todayTimeline.reserveCapacity(24)
        var sunshineSec = 0.0
        for hr in 0...23 {
            let p = todayByHour[hr]
            let cloud = p?.cloudPct ?? cur.cloudPct
            let code = p?.wmoCode ?? cur.wmoCode
            let tF = p?.tempF ?? cur.tempF
            let mm = p?.precipMm ?? 0.0
            let prob = p?.precipProb ?? 0
            let isoLocal = String(format: "%@T%02d:00", todayDateStr, hr)
            let solWm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                latitude: latitude,
                longitude: longitude,
                dayOfYear: dayOfYear,
                utcOffsetSeconds: resolvedOffsetSec,
                localMinutesOfDay: Double(hr) * 60.0 - 30.0,
                cloudCoverPercent: cloud
            )
            if solWm2 >= 120.0 {
                sunshineSec += 3600.0 * min(1.0, max(0.15, 1.0 - (Double(cloud) / 100.0) * 0.78))
            }
            let isNow = (hr == curHour)
            todayTimeline.append(
                HourlyForecastItem(
                    timeLabel: isNow ? "Now" : formatHour(isoLocal),
                    tempF: tF,
                    weatherCode: code,
                    condition: WmoWeatherCodes.shortLabel(for: code),
                    precipProbPercent: prob,
                    isNow: isNow,
                    isoTimestamp: isoLocal,
                    precipitationMm: mm,
                    cloudCoverPercent: cloud,
                    isPast: hr < curHour,
                    shortwaveRadiationWm2: solWm2
                )
            )
        }

        let todayPts = points.filter { $0.dateStr == todayDateStr }
        let effTodayPts = todayPts.isEmpty ? [cur] : todayPts
        let todayHigh = max(
            effTodayPts.map(\.tempF).max() ?? cur.tempF,
            effTodayPts.compactMap(\.max6hF).max() ?? cur.tempF
        )
        let todayLow = min(
            effTodayPts.map(\.tempF).min() ?? cur.tempF,
            effTodayPts.compactMap(\.min6hF).min() ?? cur.tempF
        )
        let todayUv = effTodayPts.map { pt -> Double in
            let cf = Double(pt.cloudPct) / 100.0
            return max(0.0, pt.uvClear * (1.0 - 0.65 * cf * cf))
        }.max() ?? 0.0
        let todayPrecipSum = todayTimeline.reduce(0.0) { $0 + $1.precipitationMm }
        let todayPrecipProbMax = todayTimeline.map(\.precipProbPercent).max() ?? cur.precipProb

        let visibilityMeters: Double = {
            if cur.fogPct >= 50.0 { return 1200.0 }
            if cur.fogPct >= 20.0 { return 4800.0 }
            if cur.precipMm >= 4.0 { return 6400.0 }
            if cur.precipMm >= 0.8 { return 11200.0 }
            return 16093.0
        }()

        let futureGrouped = Dictionary(grouping: points.filter { $0.dateStr > todayDateStr }, by: \.dateStr)
        let futureDates = futureGrouped.keys.sorted().prefix(6)
        var dailyItems: [DailyForecastItem] = []
        for dStr in futureDates {
            guard let dayPts = futureGrouped[dStr], !dayPts.isEmpty else { continue }
            let rawHi = dayPts.map(\.tempF).max() ?? cur.tempF
            let rawLo = dayPts.map(\.tempF).min() ?? cur.tempF
            let hi = max(rawHi, dayPts.compactMap(\.max6hF).max() ?? rawHi)
            let lo = min(rawLo, dayPts.compactMap(\.min6hF).min() ?? rawLo)
            let middayPt = dayPts.min(by: { abs($0.hour - 13) < abs($1.hour - 13) }) ?? dayPts[0]
            let wetPt = dayPts
                .filter { WmoWeatherCodes.isPrecipitationCode($0.wmoCode) }
                .max(by: { $0.wmoCode < $1.wmoCode })
            let domCode = wetPt?.wmoCode ?? middayPt.wmoCode
            let maxProb = dayPts.map(\.precipProb).max() ?? 0
            dailyItems.append(
                DailyForecastItem(
                    dayLabel: formatDay(dStr),
                    dateLabel: dStr,
                    weatherCode: domCode,
                    condition: WmoWeatherCodes.shortLabel(for: domCode),
                    lowF: lo,
                    highF: hi,
                    precipProbPercent: maxProb
                )
            )
        }

        return LocationWeather(
            locationId: locationId,
            tempF: cur.tempF,
            feelsLikeF: cur.feelsF,
            highF: todayHigh,
            lowF: todayLow,
            humidityPercent: cur.humidity,
            windSpeedMph: cur.windMph,
            windCardinal: WmoWeatherCodes.cardinal(from: cur.windDeg),
            uvIndex: todayUv,
            weatherCode: cur.wmoCode,
            conditionLabel: WmoWeatherCodes.label(for: cur.wmoCode),
            sunrise: formatTime(sunriseIso),
            sunset: formatTime(sunsetIso),
            sunriseIso: sunriseIso,
            sunsetIso: sunsetIso,
            hourlyRestOfDay: hourlyItems,
            dailyForecast: dailyItems,
            hazards: [],
            airQuality: nil,
            updatedAt: now,
            timezoneId: timezoneIdHint,
            utcOffsetSeconds: resolvedOffsetSec,
            currentPrecipMm: cur.precipMm,
            cloudCoverPercent: cur.cloudPct,
            todayPrecipSumMm: todayPrecipSum,
            todayPrecipProbMax: todayPrecipProbMax,
            todayTimeline: todayTimeline,
            windDirectionDeg: cur.windDeg,
            windGustsMph: cur.windGustMph,
            visibilityMeters: visibilityMeters,
            sunshineDurationSec: sunshineSec,
            latitude: latitude,
            pollen: nil,
            isOfflineFallback: false
        )
    }

    public static func buildAstronomicalOfflineFallback(
        locationId: String,
        latitude: Double,
        longitude: Double,
        now: Date = Date()
    ) -> LocationWeather {
        let estOffsetSec = min(14, max(-12, Int((longitude / 15.0).rounded()))) * 3600
        let tz = TimeZone(secondsFromGMT: estOffsetSec) ?? .gmt
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = tz
        let localDateFmt = DateFormatter()
        localDateFmt.locale = Locale(identifier: "en_US_POSIX")
        localDateFmt.timeZone = tz
        localDateFmt.dateFormat = "yyyy-MM-dd"
        let dateStr = localDateFmt.string(from: now)
        let doy = cal.ordinality(of: .day, in: .year, for: now) ?? 355
        let curHr = cal.component(.hour, from: now)
        let (srMins, ssMins) = AstronomyHelper.estimateSunriseSunsetMinutes(
            latitude: latitude,
            longitude: longitude,
            dayOfYear: doy,
            utcOffsetSeconds: estOffsetSec
        )
        let srIso = String(format: "%@T%02d:%02d", dateStr, srMins / 60, srMins % 60)
        let ssIso = String(format: "%@T%02d:%02d", dateStr, ssMins / 60, ssMins % 60)
        let timeline: [HourlyForecastItem] = (0...23).map { hr in
            let iso = String(format: "%@T%02d:00", dateStr, hr)
            let wm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                latitude: latitude,
                longitude: longitude,
                dayOfYear: doy,
                utcOffsetSeconds: estOffsetSec,
                localMinutesOfDay: Double(hr) * 60.0 - 30.0,
                cloudCoverPercent: 25
            )
            return HourlyForecastItem(
                timeLabel: hr == curHr ? "Now" : formatHour(iso),
                tempF: 62.0,
                weatherCode: 2,
                condition: "Cloudy",
                precipProbPercent: 0,
                isNow: hr == curHr,
                isoTimestamp: iso,
                precipitationMm: 0.0,
                cloudCoverPercent: 25,
                isPast: hr < curHr,
                shortwaveRadiationWm2: wm2
            )
        }
        return LocationWeather(
            locationId: locationId,
            tempF: 62.0,
            feelsLikeF: 61.0,
            highF: 67.0,
            lowF: 48.0,
            humidityPercent: 58,
            windSpeedMph: 7.0,
            windCardinal: "NW",
            uvIndex: 3.0,
            weatherCode: 2,
            conditionLabel: "Offline",
            sunrise: formatTime(srIso),
            sunset: formatTime(ssIso),
            sunriseIso: srIso,
            sunsetIso: ssIso,
            hourlyRestOfDay: [],
            dailyForecast: [],
            hazards: [],
            airQuality: nil,
            updatedAt: now,
            timezoneId: "",
            utcOffsetSeconds: estOffsetSec,
            todayTimeline: timeline,
            sunshineDurationSec: Double(max(0, ssMins - srMins)) * 45.0,
            latitude: latitude,
            pollen: nil,
            isOfflineFallback: true
        )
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
        fmt.timeZone = TimeZone(secondsFromGMT: 0)
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt
    }()

    private static let dayOutputFormatter: DateFormatter = {
        let out = DateFormatter()
        out.locale = Locale(identifier: "en_US")
        out.timeZone = TimeZone(secondsFromGMT: 0)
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

    private struct RadarTimelineCacheEntry {
        let frames: [RadarTimelineFrame]
        let fetchedAt: Date
    }
    private struct MapSnapshotCacheEntry {
        let data: PrecipitationMapData
        let fetchedAt: Date
    }
    private let mapCacheLock = NSLock()
    private var radarTimelineCache: RadarTimelineCacheEntry?
    /// Raw tile bytes, bounded by count and bytes (previously up to 360 entries with no byte ceiling).
    private let tileDataCache = HallstatLRUCache<Data>(maxEntries: 240, maxTotalCost: 8 * 1024 * 1024)
    /// Recent map snapshots (previously up to 24, each pinning its own copy of every tile).
    private let mapSnapshotCache = HallstatLRUCache<MapSnapshotCacheEntry>(maxEntries: 4, maxTotalCost: 24 * 1024 * 1024)
    private static let mapCacheTtl: TimeInterval = 600
    private static let maxTileBytes = 256 * 1024
    #if os(iOS)
    private var memoryWarningObserver: NSObjectProtocol?
    #endif

    private let weatherStateLock = NSLock()
    private var openMeteoCooldownUntil: Date = .distantPast
    private var lastGoodWeatherByGrid: [String: LocationWeather] = [:]
    private static let openMeteoCooldownSec: TimeInterval = 15 * 60
    private static let userAgentHeader = "HallstatApple/1.0-rc.6 (https://medusko.com; support@medusko.com)"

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

        #if os(iOS)
        memoryWarningObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didReceiveMemoryWarningNotification,
            object: nil,
            queue: nil
        ) { [weak self] _ in
            self?.purgeMapCaches()
        }
        #endif
    }

    deinit {
        #if os(iOS)
        if let memoryWarningObserver { NotificationCenter.default.removeObserver(memoryWarningObserver) }
        #endif
    }

    /// Drops every cached map tile, snapshot, and decoded image. Called on memory warnings.
    public func purgeMapCaches() {
        tileDataCache.removeAll()
        mapSnapshotCache.removeAll()
        HallstatTileImageCache.shared.removeAll()
    }

    var tileDataCacheCount: Int { tileDataCache.count }
    var mapSnapshotCacheCount: Int { mapSnapshotCache.count }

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

    private func readOpenMeteoCooldown() -> Date {
        weatherStateLock.lock()
        defer { weatherStateLock.unlock() }
        return openMeteoCooldownUntil
    }

    private func markOpenMeteoRateLimited() {
        weatherStateLock.lock()
        defer { weatherStateLock.unlock() }
        openMeteoCooldownUntil = Date().addingTimeInterval(Self.openMeteoCooldownSec)
    }

    private func readLastGoodWeather(gridKey: String, locationId: String) -> LocationWeather? {
        weatherStateLock.lock()
        defer { weatherStateLock.unlock() }
        guard let cached = lastGoodWeatherByGrid[gridKey] else { return nil }
        if cached.locationId == locationId { return cached }
        return LocationWeather(
            locationId: locationId,
            tempF: cached.tempF,
            feelsLikeF: cached.feelsLikeF,
            highF: cached.highF,
            lowF: cached.lowF,
            humidityPercent: cached.humidityPercent,
            windSpeedMph: cached.windSpeedMph,
            windCardinal: cached.windCardinal,
            uvIndex: cached.uvIndex,
            weatherCode: cached.weatherCode,
            conditionLabel: cached.conditionLabel,
            sunrise: cached.sunrise,
            sunset: cached.sunset,
            sunriseIso: cached.sunriseIso,
            sunsetIso: cached.sunsetIso,
            hourlyRestOfDay: cached.hourlyRestOfDay,
            dailyForecast: cached.dailyForecast,
            hazards: cached.hazards,
            airQuality: cached.airQuality,
            updatedAt: cached.updatedAt,
            timezoneId: cached.timezoneId,
            utcOffsetSeconds: cached.utcOffsetSeconds,
            currentPrecipMm: cached.currentPrecipMm,
            cloudCoverPercent: cached.cloudCoverPercent,
            todayPrecipSumMm: cached.todayPrecipSumMm,
            todayPrecipProbMax: cached.todayPrecipProbMax,
            todayTimeline: cached.todayTimeline,
            windDirectionDeg: cached.windDirectionDeg,
            windGustsMph: cached.windGustsMph,
            visibilityMeters: cached.visibilityMeters,
            sunshineDurationSec: cached.sunshineDurationSec,
            latitude: cached.latitude,
            pollen: cached.pollen,
            isOfflineFallback: false
        )
    }

    private func writeLastGoodWeather(gridKey: String, weather: LocationWeather) {
        weatherStateLock.lock()
        defer { weatherStateLock.unlock() }
        lastGoodWeatherByGrid[gridKey] = weather
    }

    private func fetchMetNorwayWeather(
        locationId: String,
        latStr: String,
        lonStr: String,
        latitude: Double,
        longitude: Double,
        timezoneIdHint: String,
        utcOffsetHint: Int?
    ) async -> LocationWeather? {
        guard let url = URL(string: "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=\(latStr)&lon=\(lonStr)") else {
            return nil
        }
        var req = URLRequest(url: url)
        req.setValue(Self.userAgentHeader, forHTTPHeaderField: "User-Agent")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        guard let (data, resp) = try? await wanSession.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200 else {
            return nil
        }
        return HallstatWeatherParser.parseMetNorway(
            locationId: locationId,
            data: data,
            latitude: latitude,
            longitude: longitude,
            timezoneIdHint: timezoneIdHint,
            utcOffsetHint: utcOffsetHint
        )
    }

    public func fetchWeather(for slot: LocationSlot, approximatePrivacy: Bool = true) async -> LocationWeather? {
        let latStr = HallstatPrivacy.formatCoord(slot.latitude, approximate: approximatePrivacy)
        let lonStr = HallstatPrivacy.formatCoord(slot.longitude, approximate: approximatePrivacy)
        let safeLat = HallstatPrivacy.roundCoord(slot.latitude, approximate: approximatePrivacy)
        let safeLon = HallstatPrivacy.roundCoord(slot.longitude, approximate: approximatePrivacy)
        let gridKey = HallstatPrivacy.gridKey(lat: safeLat, lon: safeLon, approximate: approximatePrivacy)
        let inUs = safeLat >= 18 && safeLat <= 72 && safeLon >= -172 && safeLon <= -64

        let forecastUrl = URL(
            string: "https://api.open-meteo.com/v1/forecast?latitude=\(latStr)&longitude=\(lonStr)&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,precipitation,cloud_cover&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cloud_cover,shortwave_radiation&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,precipitation_sum,sunshine_duration&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=mm&timezone=auto&forecast_days=8"
        )

        let skipOpenMeteo = Date() < readOpenMeteoCooldown()
        async let forecastPair: (Data, URLResponse)? = {
            guard !skipOpenMeteo, let forecastUrl else { return nil }
            var req = URLRequest(url: forecastUrl)
            req.setValue(Self.userAgentHeader, forHTTPHeaderField: "User-Agent")
            return try? await wanSession.data(for: req)
        }()
        async let alertsResult: [WeatherHazard] = {
            guard inUs, let alertUrl = URL(string: "https://api.weather.gov/alerts/active?point=\(latStr),\(lonStr)") else {
                return []
            }
            var req = URLRequest(url: alertUrl)
            req.setValue(Self.userAgentHeader, forHTTPHeaderField: "User-Agent")
            guard let (aData, aResp) = try? await wanSession.data(for: req),
                  (aResp as? HTTPURLResponse)?.statusCode == 200 else {
                return []
            }
            return HallstatWeatherParser.parseNwsAlerts(data: aData)
        }()
        async let rawAqiData: Data? = {
            guard let aqiUrl = URL(string: "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=\(latStr)&longitude=\(lonStr)&current=us_aqi,pm2_5,pm10,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen&timezone=auto"),
                  let (qData, qResp) = try? await wanSession.data(from: aqiUrl),
                  (qResp as? HTTPURLResponse)?.statusCode == 200 else {
                return nil
            }
            return qData
        }()

        let aqiData = await rawAqiData
        let (aqiTzId, aqiUtcOffset) = HallstatWeatherParser.parseTimezoneFromAirQuality(data: aqiData)

        var baseWeather: LocationWeather? = nil
        if let (data, resp) = await forecastPair {
            let status = (resp as? HTTPURLResponse)?.statusCode ?? 0
            if status == 429 {
                markOpenMeteoRateLimited()
            } else if status == 200 {
                baseWeather = HallstatWeatherParser.parseOpenMeteo(locationId: slot.id, data: data)
            }
        }

        if baseWeather == nil {
            baseWeather = await fetchMetNorwayWeather(
                locationId: slot.id,
                latStr: latStr,
                lonStr: lonStr,
                latitude: safeLat,
                longitude: safeLon,
                timezoneIdHint: aqiTzId,
                utcOffsetHint: aqiUtcOffset
            )
        }

        guard var parsed = baseWeather else {
            return readLastGoodWeather(gridKey: gridKey, locationId: slot.id)
                ?? HallstatWeatherParser.buildAstronomicalOfflineFallback(
                    locationId: slot.id,
                    latitude: safeLat,
                    longitude: safeLon
                )
        }

        parsed.latitude = safeLat
        parsed.hazards.append(contentsOf: await alertsResult)
        if let aqiData, let aqi = HallstatWeatherParser.parseAirQuality(data: aqiData) {
            parsed.airQuality = aqi
            if aqi.usAqi > 100 && !parsed.hazards.contains(where: { $0.event.localizedCaseInsensitiveContains("Air Quality") }) {
                parsed.hazards.append(
                    WeatherHazard(
                        id: "aqi_\(slot.id)",
                        event: "Air Quality Advisory",
                        severity: aqi.usAqi >= 151 ? .severe : .advisory,
                        headline: "US AQI \(aqi.usAqi) (\(aqi.categoryLabel))",
                        description: String(format: "Current fine particulate level (PM2.5) is %.1f ug/m3.", aqi.pm25),
                        instruction: "Reduce prolonged or heavy outdoor exertion if sensitive to air pollution.",
                        expires: "Current reading",
                        source: "Air Quality Feed"
                    )
                )
            }
        }
        parsed.pollen = HallstatWeatherParser.parsePollenFromAirQualityOrEstimate(
            data: aqiData,
            latitude: safeLat,
            weather: parsed
        )
        writeLastGoodWeather(gridKey: gridKey, weather: parsed)
        return parsed
    }

    public func fetchPrecipitationMapData(
        for slot: LocationSlot,
        isDarkStyle: Bool,
        approximatePrivacy: Bool = true,
        force: Bool = false,
        centerLatOverride: Double? = nil,
        centerLonOverride: Double? = nil,
        displayZoom: Double = HallstatDefaults.defaultMapZoom,
        activeWeather: LocationWeather? = nil,
        radarFrameCount: Int = 8
    ) async -> PrecipitationMapData {
        let frameLimit = min(8, max(1, radarFrameCount))
        let cityLat = HallstatPrivacy.roundCoord(slot.latitude, approximate: approximatePrivacy)
        let cityLon = HallstatPrivacy.roundCoord(slot.longitude, approximate: approximatePrivacy)
        let viewLat = min(83.0, max(-83.0, HallstatPrivacy.roundCoord(centerLatOverride ?? slot.latitude, approximate: approximatePrivacy)))
        let viewLon = min(180.0, max(-180.0, HallstatPrivacy.roundCoord(centerLonOverride ?? slot.longitude, approximate: approximatePrivacy)))
        let clampedZoom = min(10.0, max(4.0, displayZoom))
        let baseZoom = min(10, max(4, Int(floor(clampedZoom))))
        let radarZoom = min(7, baseZoom)
        let zoomBucket = Int((clampedZoom * 10.0).rounded())
        let snapKey = "\(HallstatPrivacy.gridKey(lat: viewLat, lon: viewLon, approximate: approximatePrivacy))_\(zoomBucket)_\(isDarkStyle ? "dark" : "light")_f\(frameLimit)"

        if !force, let cached = readCachedMapSnapshot(key: snapKey) {
            return cached
        }

        let gridSize = 5
        let stepScale = min(3.0, max(0.20, 64.0 / Double(1 << baseZoom)))
        let gridCoords = HallstatWeatherParser.buildRegionalGridCoords(
            centerLat: viewLat,
            centerLon: viewLon,
            gridSize: gridSize,
            approximatePrivacy: approximatePrivacy,
            stepScale: stepScale
        )
        let refWeather = activeWeather
            ?? readLastGoodWeather(
                gridKey: HallstatPrivacy.gridKey(lat: cityLat, lon: cityLon, approximate: approximatePrivacy),
                locationId: slot.id
            )
        let synthesizedCells = HallstatWeatherParser.synthesizeRegionalCells(coords: gridCoords, weather: refWeather)

        async let radarTimeline = fetchRadarTimelineFrames(force: force)

        let centerBaseTx = Int(floor(WebMercatorProjection.lonToTileX(viewLon, zoom: baseZoom)))
        let centerBaseTy = Int(floor(WebMercatorProjection.latToTileY(viewLat, zoom: baseZoom)))
        var baseOffsets: [(Int, Int)] = []
        for dy in -1...1 {
            for dx in -1...1 {
                baseOffsets.append((dx, dy))
            }
        }

        let baseTiles: [PositionedTileData] = await withTaskGroup(of: PositionedTileData?.self) { group in
            for (dx, dy) in baseOffsets {
                let tx = WebMercatorProjection.wrapTileX(centerBaseTx + dx, zoom: baseZoom)
                let ty = WebMercatorProjection.clampTileY(centerBaseTy + dy, zoom: baseZoom)
                group.addTask {
                    if isDarkStyle {
                        let primaryUrl = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/\(baseZoom)/\(ty)/\(tx)"
                        let fallbackUrl = "https://tile.openstreetmap.org/\(baseZoom)/\(tx)/\(ty).png"
                        let pKey = "esri_dark:\(baseZoom):\(tx):\(ty)"
                        if let d = await self.fetchCachedTileData(cacheKey: pKey, urlStr: primaryUrl) {
                            return PositionedTileData(zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, data: d, cacheKey: pKey)
                        }
                        let fKey = "osm:\(baseZoom):\(tx):\(ty)"
                        if let fb = await self.fetchCachedTileData(cacheKey: fKey, urlStr: fallbackUrl) {
                            return PositionedTileData(zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, data: fb, cacheKey: fKey)
                        }
                        return nil
                    } else {
                        let primaryUrl = "https://tile.openstreetmap.org/\(baseZoom)/\(tx)/\(ty).png"
                        let fallbackUrl = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/\(baseZoom)/\(ty)/\(tx)"
                        let pKey = "osm:\(baseZoom):\(tx):\(ty)"
                        if let d = await self.fetchCachedTileData(cacheKey: pKey, urlStr: primaryUrl) {
                            return PositionedTileData(zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, data: d, cacheKey: pKey)
                        }
                        let fKey = "esri_light:\(baseZoom):\(tx):\(ty)"
                        if let fb = await self.fetchCachedTileData(cacheKey: fKey, urlStr: fallbackUrl) {
                            return PositionedTileData(zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, data: fb, cacheKey: fKey)
                        }
                        return nil
                    }
                }
            }
            var collected: [PositionedTileData] = []
            for await item in group {
                if let item { collected.append(item) }
            }
            return collected
        }

        let labelTiles: [PositionedTileData]
        if isDarkStyle {
            labelTiles = await withTaskGroup(of: PositionedTileData?.self) { group in
                for (dx, dy) in baseOffsets {
                    let tx = WebMercatorProjection.wrapTileX(centerBaseTx + dx, zoom: baseZoom)
                    let ty = WebMercatorProjection.clampTileY(centerBaseTy + dy, zoom: baseZoom)
                    let urlStr = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/\(baseZoom)/\(ty)/\(tx)"
                    group.addTask {
                        let rKey = "esri_ref:\(baseZoom):\(tx):\(ty)"
                        guard let d = await self.fetchCachedTileData(cacheKey: rKey, urlStr: urlStr) else { return nil }
                        return PositionedTileData(zoom: baseZoom, tileX: centerBaseTx + dx, tileY: ty, data: d, cacheKey: rKey)
                    }
                }
                var collected: [PositionedTileData] = []
                for await item in group {
                    if let item { collected.append(item) }
                }
                return collected
            }
        } else {
            labelTiles = []
        }

        let allFrames = await radarTimeline
        // With the radar loop off only the latest observed frame is shown, so fetch only that one
        // (9 tile requests instead of 72 every refresh).
        let selectedFrames: [RadarTimelineFrame] = {
            if frameLimit <= 1 {
                if let latest = allFrames.last(where: { !$0.isNowcast }) ?? allFrames.last { return [latest] }
                return []
            }
            return Array(allFrames.suffix(frameLimit))
        }()
        let centerRadTx = Int(floor(WebMercatorProjection.lonToTileX(viewLon, zoom: radarZoom)))
        let centerRadTy = Int(floor(WebMercatorProjection.latToTileY(viewLat, zoom: radarZoom)))
        let radRadius = 1
        var radOffsets: [(Int, Int)] = []
        for dy in -radRadius...radRadius {
            for dx in -radRadius...radRadius {
                radOffsets.append((dx, dy))
            }
        }

        var radarByEpoch: [Int: [PositionedTileData]] = [:]
        if !selectedFrames.isEmpty {
            let pairs = await withTaskGroup(of: (Int, PositionedTileData)?.self) { group in
                for frame in selectedFrames {
                    for (dx, dy) in radOffsets {
                        let tx = WebMercatorProjection.wrapTileX(centerRadTx + dx, zoom: radarZoom)
                        let ty = WebMercatorProjection.clampTileY(centerRadTy + dy, zoom: radarZoom)
                        let key = "radar:\(frame.epochSec):\(radarZoom):\(tx):\(ty)"
                        let urlStr = "\(frame.baseUrl)/256/\(radarZoom)/\(tx)/\(ty)/2/1_1.png"
                        group.addTask {
                            guard let d = await self.fetchCachedTileData(cacheKey: key, urlStr: urlStr) else { return nil }
                            return (frame.epochSec, PositionedTileData(zoom: radarZoom, tileX: centerRadTx + dx, tileY: ty, data: d, cacheKey: key))
                        }
                    }
                }
                var out: [(Int, PositionedTileData)] = []
                for await item in group {
                    if let item { out.append(item) }
                }
                return out
            }
            for (epoch, tile) in pairs {
                radarByEpoch[epoch, default: []].append(tile)
            }
        }

        let latestPast = selectedFrames.last(where: { !$0.isNowcast }) ?? selectedFrames.last
        let snap = PrecipitationMapData(
            centerLat: viewLat,
            centerLon: viewLon,
            cityLat: cityLat,
            cityLon: cityLon,
            zoom: baseZoom,
            displayZoom: clampedZoom,
            radarZoom: radarZoom,
            gridSize: gridSize,
            cells: synthesizedCells,
            baseTiles: baseTiles,
            labelTiles: labelTiles,
            radarFrames: selectedFrames,
            radarTilesByEpoch: radarByEpoch,
            radarTimestampSec: latestPast?.epochSec,
            isDarkStyle: isDarkStyle,
            fetchedAt: Date()
        )
        writeCachedMapSnapshot(key: snapKey, data: snap)
        return snap
    }

    private func readCachedMapSnapshot(key: String) -> PrecipitationMapData? {
        guard let entry = mapSnapshotCache.value(forKey: key) else { return nil }
        guard Date().timeIntervalSince(entry.fetchedAt) < Self.mapCacheTtl else {
            mapSnapshotCache.removeValue(forKey: key)
            return nil
        }
        return entry.data
    }

    private func writeCachedMapSnapshot(key: String, data: PrecipitationMapData) {
        let tileBytes = (data.baseTiles + data.labelTiles + data.radarTilesByEpoch.values.flatMap { $0 })
            .reduce(0) { $0 + $1.data.count }
        mapSnapshotCache.setValue(MapSnapshotCacheEntry(data: data, fetchedAt: data.fetchedAt), forKey: key, cost: tileBytes)
    }

    private func readRadarTimelineCache() -> RadarTimelineCacheEntry? {
        mapCacheLock.lock()
        defer { mapCacheLock.unlock() }
        return radarTimelineCache
    }

    private func writeRadarTimelineCache(_ entry: RadarTimelineCacheEntry) {
        mapCacheLock.lock()
        defer { mapCacheLock.unlock() }
        radarTimelineCache = entry
    }

    private func readTileDataCache(key: String) -> Data? {
        tileDataCache.value(forKey: key)
    }

    private func writeTileDataCache(key: String, data: Data) {
        tileDataCache.setValue(data, forKey: key, cost: data.count)
    }

    private func fetchRadarTimelineFrames(force: Bool) async -> [RadarTimelineFrame] {
        let cached = readRadarTimelineCache()
        if !force, let cached, Date().timeIntervalSince(cached.fetchedAt) < Self.mapCacheTtl {
            return cached.frames
        }
        guard let url = URL(string: "https://api.rainviewer.com/public/weather-maps.json"),
              let (data, resp) = try? await wanSession.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200 else {
            return cached?.frames ?? []
        }
        let frames = HallstatWeatherParser.parseRainViewerTimelineFrames(data: data)
        guard !frames.isEmpty else { return cached?.frames ?? [] }
        writeRadarTimelineCache(RadarTimelineCacheEntry(frames: frames, fetchedAt: Date()))
        return frames
    }

    private func fetchCachedTileData(cacheKey: String, urlStr: String) async -> Data? {
        if let existing = readTileDataCache(key: cacheKey) {
            return existing
        }

        guard let url = URL(string: urlStr) else { return nil }
        var req = URLRequest(url: url)
        req.setValue(Self.userAgentHeader, forHTTPHeaderField: "User-Agent")
        guard let (data, resp) = try? await wanSession.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              !data.isEmpty,
              data.count <= Self.maxTileBytes else {
            return nil
        }
        writeTileDataCache(key: cacheKey, data: data)
        return data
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
