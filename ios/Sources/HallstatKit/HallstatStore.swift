import Foundation
import Security

public final class HallstatStore {
    private let defaults: UserDefaults
    private let serviceName = "com.medusko.hallstat.vault"

    public init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    public var themeMode: ThemeMode {
        get { ThemeMode(rawValue: defaults.string(forKey: "theme_mode") ?? "") ?? .dark }
        set { defaults.set(newValue.rawValue, forKey: "theme_mode") }
    }

    public var tempUnit: TempUnit {
        get { TempUnit(rawValue: defaults.string(forKey: "temp_unit") ?? "") ?? .fahrenheit }
        set { defaults.set(newValue.rawValue, forKey: "temp_unit") }
    }

    public var refreshInterval: RefreshInterval {
        get { RefreshInterval(rawValue: defaults.integer(forKey: "refresh_interval")) ?? .oneMinute }
        set { defaults.set(newValue.rawValue, forKey: "refresh_interval") }
    }

    public var weatherProvider: WeatherFeedProvider {
        get { WeatherFeedProvider(rawValue: defaults.string(forKey: "weather_provider") ?? "") ?? .openMeteo }
        set { defaults.set(newValue.rawValue, forKey: "weather_provider") }
    }

    public var isFullScreenMode: Bool {
        get { defaults.bool(forKey: "full_screen_mode") }
        set { defaults.set(newValue, forKey: "full_screen_mode") }
    }

    public var isPortraitOverride: Bool {
        get { defaults.bool(forKey: "portrait_override") }
        set { defaults.set(newValue, forKey: "portrait_override") }
    }

    public var allowIpFallback: Bool {
        get {
            if defaults.object(forKey: "allow_ip_fallback") == nil { return true }
            return defaults.bool(forKey: "allow_ip_fallback")
        }
        set { defaults.set(newValue, forKey: "allow_ip_fallback") }
    }

    public var idleReturnSeconds: Int {
        get {
            if defaults.object(forKey: "idle_return_seconds") == nil { return 60 }
            return defaults.integer(forKey: "idle_return_seconds")
        }
        set { defaults.set(max(0, newValue), forKey: "idle_return_seconds") }
    }

    public var metricToggles: WeatherMetricToggles {
        get {
            guard let data = defaults.data(forKey: "metric_toggles"),
                  let decoded = try? JSONDecoder().decode(WeatherMetricToggles.self, from: data) else {
                return WeatherMetricToggles()
            }
            return decoded
        }
        set {
            if let encoded = try? JSONEncoder().encode(newValue) {
                defaults.set(encoded, forKey: "metric_toggles")
            }
        }
    }

    public func loadLocations() -> [LocationSlot] {
        guard let data = defaults.data(forKey: "ordered_locations"),
              let decoded = try? JSONDecoder().decode([LocationSlot].self, from: data),
              !decoded.isEmpty else {
            return HallstatDefaults.defaultLocations
        }
        if decoded.contains(where: { $0.isCurrentLocation }) {
            return decoded
        }
        return [HallstatDefaults.defaultLocations[0]] + decoded
    }

    public func saveLocations(_ locations: [LocationSlot]) {
        if let encoded = try? JSONEncoder().encode(locations) {
            defaults.set(encoded, forKey: "ordered_locations")
        }
    }

    public func loadPowerwallConfig() -> PowerwallConfig {
        let mode = PowerwallConnectionMode(rawValue: defaults.string(forKey: "pw_mode") ?? "") ?? .demo
        let savedHost = defaults.string(forKey: "pw_host") ?? ""
        let savedWall = defaults.string(forKey: "wall_connector_host") ?? ""
        let showWall = defaults.object(forKey: "show_wall_charger") == nil ? true : defaults.bool(forKey: "show_wall_charger")
        return PowerwallConfig(
            mode: mode,
            gatewayHost: savedHost.isEmpty ? HallstatDefaults.defaultPowerwallHost : savedHost,
            gatewayEmail: defaults.string(forKey: "pw_email") ?? "",
            gatewayPassword: readKeychain(account: "pw_password") ?? "",
            proxyBaseUrl: defaults.string(forKey: "pw_proxy_url") ?? "",
            showWallCharger: showWall,
            wallConnectorHost: savedWall.isEmpty ? HallstatDefaults.defaultWallConnectorHost : savedWall
        )
    }

    public func savePowerwallConfig(_ config: PowerwallConfig) {
        defaults.set(config.mode.rawValue, forKey: "pw_mode")
        defaults.set(config.gatewayHost.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "pw_host")
        defaults.set(config.gatewayEmail.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "pw_email")
        defaults.set(config.proxyBaseUrl.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "pw_proxy_url")
        defaults.set(config.showWallCharger, forKey: "show_wall_charger")
        defaults.set(config.wallConnectorHost.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "wall_connector_host")
        saveKeychain(account: "pw_password", value: config.gatewayPassword)
    }

    public var cachedGatewayToken: String {
        get { readKeychain(account: "pw_token") ?? "" }
        set { saveKeychain(account: "pw_token", value: newValue) }
    }

    private func saveKeychain(account: String, value: String) {
        let data = Data(value.utf8)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: serviceName,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        guard !value.isEmpty else { return }
        var addQuery = query
        addQuery[kSecValueData as String] = data
        SecItemAdd(addQuery as CFDictionary, nil)
    }

    private func readKeychain(account: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: serviceName,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
}
