import Foundation
import Security

public final class HallstatStore {
    private let defaults: UserDefaults
    private let secure: HallstatSecureStorage
    private let pinLock = NSLock()
    private var didMigrateLegacySecrets = false

    static let pinMapAccount = "pw_tls_pins"
    static let legacyPinHostAccount = "pw_tls_pin_host"
    static let legacyPinAccount = "pw_tls_pin"
    static let legacyTokenAccount = "pw_token"
    static let tokenAccountPrefix = "pw_token:"
    static let passwordAccount = "pw_password"

    public init(
        defaults: UserDefaults = .standard,
        secureStorage: HallstatSecureStorage = HallstatKeychainStorage(service: "com.medusko.hallstat.vault")
    ) {
        self.defaults = defaults
        self.secure = secureStorage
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

    public var use24HourTime: Bool {
        get { defaults.bool(forKey: "use_24_hour_time") }
        set { defaults.set(newValue, forKey: "use_24_hour_time") }
    }

    public var hideCurrentLocation: Bool {
        get { defaults.bool(forKey: "hide_current_location") }
        set { defaults.set(newValue, forKey: "hide_current_location") }
    }

    public var fontScalePercent: Int {
        get {
            let raw = defaults.object(forKey: "font_scale_percent") == nil ? 100 : defaults.integer(forKey: "font_scale_percent")
            return Self.snapFontScale(raw)
        }
        set { defaults.set(Self.snapFontScale(newValue), forKey: "font_scale_percent") }
    }

    public static func snapFontScale(_ percent: Int) -> Int {
        let snapped = ((percent + 2) / 5) * 5
        return min(200, max(100, snapped))
    }

    public var appFont: AppFont {
        get { AppFont(rawValue: defaults.string(forKey: "app_font") ?? "") ?? .sans }
        set { defaults.set(newValue.rawValue, forKey: "app_font") }
    }

    public var allowIpFallback: Bool {
        get {
            // IP geolocation sends the public IP to a third party, so it is opt-in.
            if defaults.object(forKey: "allow_ip_fallback") == nil { return false }
            return defaults.bool(forKey: "allow_ip_fallback")
        }
        set { defaults.set(newValue, forKey: "allow_ip_fallback") }
    }

    public var approximateLocationPrivacy: Bool {
        get {
            if defaults.object(forKey: "approx_location_privacy") == nil { return true }
            return defaults.bool(forKey: "approx_location_privacy")
        }
        set { defaults.set(newValue, forKey: "approx_location_privacy") }
    }

    public var showPrecipitationMap: Bool {
        get {
            if defaults.object(forKey: "show_precipitation_map") == nil { return true }
            return defaults.bool(forKey: "show_precipitation_map")
        }
        set { defaults.set(newValue, forKey: "show_precipitation_map") }
    }

    public var showMapClouds: Bool {
        get {
            if defaults.object(forKey: "show_map_clouds") == nil { return true }
            return defaults.bool(forKey: "show_map_clouds")
        }
        set { defaults.set(newValue, forKey: "show_map_clouds") }
    }

    public var showMapWind: Bool {
        get {
            if defaults.object(forKey: "show_map_wind") == nil { return false }
            return defaults.bool(forKey: "show_map_wind")
        }
        set { defaults.set(newValue, forKey: "show_map_wind") }
    }

    public var showRadarLoop: Bool {
        get {
            if defaults.object(forKey: "show_radar_loop") == nil { return true }
            return defaults.bool(forKey: "show_radar_loop")
        }
        set { defaults.set(newValue, forKey: "show_radar_loop") }
    }

    public var leaveMapZoomedIn: Bool {
        get {
            if defaults.object(forKey: "leave_map_zoomed_in") == nil { return true }
            return defaults.bool(forKey: "leave_map_zoomed_in")
        }
        set { defaults.set(newValue, forKey: "leave_map_zoomed_in") }
    }

    public var savedMapZoom: Double {
        get {
            if defaults.object(forKey: "saved_map_zoom") == nil { return HallstatDefaults.defaultMapZoom }
            let raw = defaults.double(forKey: "saved_map_zoom")
            return raw.isNaN ? HallstatDefaults.defaultMapZoom : min(10.0, max(4.0, raw))
        }
        set {
            defaults.set(min(10.0, max(4.0, newValue)), forKey: "saved_map_zoom")
        }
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
            return normalizeLocations(HallstatDefaults.defaultLocations, hideCurrent: hideCurrentLocation)
        }
        return normalizeLocations(decoded, hideCurrent: hideCurrentLocation)
    }

    private func normalizeLocations(_ raw: [LocationSlot], hideCurrent: Bool) -> [LocationSlot] {
        let customs = raw.filter { !$0.isCurrentLocation }
        if hideCurrent {
            return customs.isEmpty
                ? Array(HallstatDefaults.defaultLocations.filter { !$0.isCurrentLocation }.prefix(HallstatDefaults.maxVisibleSlots))
                : Array(customs.prefix(HallstatDefaults.maxVisibleSlots))
        }
        let current = raw.first(where: { $0.isCurrentLocation }) ?? HallstatDefaults.defaultLocations[0]
        return [current] + Array(customs.prefix(HallstatDefaults.maxVisibleSlots - 1))
    }

    public func saveLocations(_ locations: [LocationSlot]) {
        let sanitized = hideCurrentLocation ? locations.filter { !$0.isCurrentLocation } : locations
        guard let encoded = try? JSONEncoder().encode(sanitized) else { return }
        if defaults.data(forKey: "ordered_locations") != encoded {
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
            gatewayPassword: secure.read(account: Self.passwordAccount) ?? "",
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
        secure.write(account: Self.passwordAccount, value: config.gatewayPassword)
    }

    // MARK: Gateway tokens (keyed per host)

    /// Token cached for the currently saved Gateway host. Prefer the host-keyed accessors.
    public var cachedGatewayToken: String {
        get { cachedGatewayToken(for: savedGatewayHost) }
        set { setCachedGatewayToken(newValue, for: savedGatewayHost) }
    }

    public func cachedGatewayToken(for host: String) -> String {
        migrateLegacySecretsIfNeeded()
        guard let account = Self.tokenAccount(for: host) else { return "" }
        return secure.read(account: account) ?? ""
    }

    public func setCachedGatewayToken(_ token: String, for host: String) {
        migrateLegacySecretsIfNeeded()
        guard let account = Self.tokenAccount(for: host) else { return }
        secure.write(account: account, value: token)
    }

    static func tokenAccount(for host: String) -> String? {
        let normalized = HallstatEnergyParser.normalizeHost(host).lowercased()
        guard !normalized.isEmpty else { return nil }
        return tokenAccountPrefix + normalized
    }

    private var savedGatewayHost: String {
        let saved = defaults.string(forKey: "pw_host") ?? ""
        return saved.isEmpty ? HallstatDefaults.defaultPowerwallHost : saved
    }

    // MARK: TLS pins (host-keyed map in the Keychain)

    public enum TlsPinResult: Equatable {
        /// No pin existed, so the fingerprint was stored (trust on first use).
        case pinned
        /// The fingerprint matches the stored pin.
        case matched
        /// A different pin is stored for this host. The connection must fail.
        case mismatch
        /// The pin could not be persisted.
        case failed
    }

    /// Pin map key: lowercased host, plus ":port" for anything other than the default HTTPS port.
    public static func tlsPinKey(host: String, port: Int = 443) -> String {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !h.isEmpty else { return "" }
        if port <= 0 || port == 443 { return h }
        return "\(h):\(port)"
    }

    private static func normalizePinKey(_ raw: String) -> String {
        raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    public func tlsPins() -> [String: String] {
        migrateLegacySecretsIfNeeded()
        pinLock.lock()
        defer { pinLock.unlock() }
        return loadPinMapLocked()
    }

    public func gatewayTlsPin(for host: String) -> String {
        let key = Self.normalizePinKey(host)
        guard !key.isEmpty else { return "" }
        return tlsPins()[key] ?? ""
    }

    /// Explicitly sets or replaces a pin (user-driven). An empty pin removes the host entry;
    /// an empty host clears every pin. The trust delegate never calls this; it uses `pinTlsIfAbsent`.
    public func setGatewayTlsPin(_ pin: String, for host: String) {
        migrateLegacySecretsIfNeeded()
        let key = Self.normalizePinKey(host)
        pinLock.lock()
        defer { pinLock.unlock() }
        if key.isEmpty {
            secure.delete(account: Self.pinMapAccount)
            return
        }
        var map = loadPinMapLocked()
        if pin.isEmpty {
            map.removeValue(forKey: key)
        } else {
            map[key] = pin.lowercased()
        }
        _ = savePinMapLocked(map)
    }

    /// Atomically stores the fingerprint for `key` if no pin exists yet. Never overwrites an existing pin.
    @discardableResult
    public func pinTlsIfAbsent(_ fingerprint: String, for key: String) -> TlsPinResult {
        migrateLegacySecretsIfNeeded()
        let k = Self.normalizePinKey(key)
        let fp = fingerprint.lowercased()
        guard !k.isEmpty, !fp.isEmpty else { return .failed }
        pinLock.lock()
        defer { pinLock.unlock() }
        var map = loadPinMapLocked()
        if let existing = map[k], !existing.isEmpty {
            return existing == fp ? .matched : .mismatch
        }
        map[k] = fp
        return savePinMapLocked(map) ? .pinned : .failed
    }

    public func clearAllTlsPins() {
        pinLock.lock()
        defer { pinLock.unlock() }
        secure.delete(account: Self.pinMapAccount)
        secure.delete(account: Self.legacyPinAccount)
        secure.delete(account: Self.legacyPinHostAccount)
    }

    private func loadPinMapLocked() -> [String: String] {
        guard let raw = secure.read(account: Self.pinMapAccount),
              let data = raw.data(using: .utf8),
              let map = try? JSONDecoder().decode([String: String].self, from: data) else {
            return [:]
        }
        return map
    }

    private func savePinMapLocked(_ map: [String: String]) -> Bool {
        if map.isEmpty {
            return secure.delete(account: Self.pinMapAccount)
        }
        guard let data = try? JSONEncoder().encode(map),
              let json = String(data: data, encoding: .utf8) else {
            return false
        }
        return secure.write(account: Self.pinMapAccount, value: json)
    }

    /// Moves the legacy single-host pin into the map and drops the legacy unscoped token.
    private func migrateLegacySecretsIfNeeded() {
        pinLock.lock()
        defer { pinLock.unlock() }
        guard !didMigrateLegacySecrets else { return }
        didMigrateLegacySecrets = true
        let legacyHost = Self.normalizePinKey(secure.read(account: Self.legacyPinHostAccount) ?? "")
        let legacyPin = (secure.read(account: Self.legacyPinAccount) ?? "").lowercased()
        if !legacyHost.isEmpty, !legacyPin.isEmpty {
            var map = loadPinMapLocked()
            if map[legacyHost] == nil {
                map[legacyHost] = legacyPin
            }
            if savePinMapLocked(map) {
                secure.delete(account: Self.legacyPinAccount)
                secure.delete(account: Self.legacyPinHostAccount)
            }
        } else if !legacyHost.isEmpty || !legacyPin.isEmpty {
            secure.delete(account: Self.legacyPinAccount)
            secure.delete(account: Self.legacyPinHostAccount)
        }
        // The legacy token was not bound to a host, so it cannot be migrated safely.
        secure.delete(account: Self.legacyTokenAccount)
    }

    // MARK: Credential wipe

    public func clearPowerwallCredentials() {
        secure.delete(account: Self.passwordAccount)
        secure.delete(account: Self.legacyTokenAccount)
        for account in secure.allAccounts() where account.hasPrefix(Self.tokenAccountPrefix) {
            secure.delete(account: account)
        }
        clearAllTlsPins()
        defaults.set(PowerwallConnectionMode.demo.rawValue, forKey: "pw_mode")
        defaults.removeObject(forKey: "pw_email")
    }
}

// MARK: - Secure storage

public protocol HallstatSecureStorage: AnyObject {
    func read(account: String) -> String?
    /// Writes the value; an empty value deletes the item. Returns false on failure.
    @discardableResult func write(account: String, value: String) -> Bool
    /// Returns true when the item was deleted or did not exist.
    @discardableResult func delete(account: String) -> Bool
    func allAccounts() -> [String]
}

public final class HallstatKeychainStorage: HallstatSecureStorage {
    private let service: String

    public init(service: String) {
        self.service = service
    }

    private func baseQuery(account: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
    }

    public func read(account: String) -> String? {
        var query = baseQuery(account: account)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    @discardableResult
    public func write(account: String, value: String) -> Bool {
        guard !value.isEmpty else { return delete(account: account) }
        let query = baseQuery(account: account)
        let attributes: [String: Any] = [
            kSecValueData as String: Data(value.utf8),
            kSecAttrAccessible as String: kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        ]
        var status = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
        if status == errSecItemNotFound {
            var addQuery = query
            addQuery.merge(attributes) { _, new in new }
            status = SecItemAdd(addQuery as CFDictionary, nil)
        }
        return status == errSecSuccess
    }

    @discardableResult
    public func delete(account: String) -> Bool {
        let status = SecItemDelete(baseQuery(account: account) as CFDictionary)
        return status == errSecSuccess || status == errSecItemNotFound
    }

    public func allAccounts() -> [String] {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecReturnAttributes as String: true,
            kSecMatchLimit as String: kSecMatchLimitAll
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let items = result as? [[String: Any]] else { return [] }
        return items.compactMap { $0[kSecAttrAccount as String] as? String }
    }
}

/// Process-local secure storage for tests and previews. Nothing is persisted.
public final class HallstatInMemorySecureStorage: HallstatSecureStorage {
    private let lock = NSLock()
    private var items: [String: String] = [:]

    public init(seed: [String: String] = [:]) {
        items = seed
    }

    public func read(account: String) -> String? {
        lock.lock()
        defer { lock.unlock() }
        return items[account]
    }

    @discardableResult
    public func write(account: String, value: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if value.isEmpty {
            items.removeValue(forKey: account)
        } else {
            items[account] = value
        }
        return true
    }

    @discardableResult
    public func delete(account: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        items.removeValue(forKey: account)
        return true
    }

    public func allAccounts() -> [String] {
        lock.lock()
        defer { lock.unlock() }
        return Array(items.keys)
    }
}
