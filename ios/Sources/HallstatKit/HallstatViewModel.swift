import Foundation
import SwiftUI

@MainActor
public final class HallstatViewModel: ObservableObject {
    @Published public var locations: [LocationSlot]
    @Published public var weatherById: [String: LocationWeather] = [:]
    @Published public var selectedLocationId: String = HallstatDefaults.currentLocationId
    @Published public var powerwallStats: PowerwallStats
    @Published public var wallConnectorStats: WallConnectorStats = WallConnectorStats()
    @Published public var powerwallConfig: PowerwallConfig
    @Published public var themeMode: ThemeMode
    @Published public var tempUnit: TempUnit
    @Published public var refreshInterval: RefreshInterval
    @Published public var weatherProvider: WeatherFeedProvider
    @Published public var metricToggles: WeatherMetricToggles
    @Published public var isFullScreenMode: Bool
    @Published public var isPortraitOverride: Bool
    @Published public var use24HourTime: Bool
    @Published public var hideCurrentLocation: Bool
    @Published public var fontScalePercent: Int
    @Published public var appFont: AppFont
    @Published public var allowIpFallback: Bool
    @Published public var approximateLocationPrivacy: Bool
    @Published public var showPrecipitationMap: Bool
    @Published public var showMapClouds: Bool
    @Published public var showMapWind: Bool
    @Published public var showRadarLoop: Bool
    @Published public var leaveMapZoomedIn: Bool
    @Published public var mapCenterLat: Double? = nil
    @Published public var mapCenterLon: Double? = nil
    @Published public var mapZoom: Double = HallstatDefaults.defaultMapZoom
    @Published public var idleReturnSeconds: Int

    @Published public var isRefreshing: Bool = false
    @Published public var showDrawer: Bool = false
    @Published public var showLocationsDrawer: Bool = false
    @Published public var activeMapData: PrecipitationMapData?
    @Published public var isLoadingMap: Bool = false
    @Published public var showSettings: Bool = false
    @Published public var settingsTab: Int = 0
    @Published public var showInfo: Bool = false
    @Published public var showHazards: Bool = false

    @Published public var citySearchResults: [GeocodedCity] = []
    @Published public var discoveredDevices: [DiscoveredTeslaDevice] = []
    @Published public var isScanningLan: Bool = false
    @Published public var lanScanMessage: String = ""
    @Published public var powerwallTestMessage: String = ""

    public let store: HallstatStore
    private let client: HallstatNetworkClient
    private var pollTask: Task<Void, Never>?
    private var idleTask: Task<Void, Never>?
    private var mapTask: Task<Void, Never>?
    private var mapViewportDebounceTask: Task<Void, Never>?
    private var mapZoomIdleTask: Task<Void, Never>?
    private var refreshInFlight = false
    private var pendingForcedRefresh = false
    private var weatherStale = true
    private var lastRefreshFinishedAt: Date?
    private var lastWeatherFetchAt: Date?

    public init(store: HallstatStore = HallstatStore(), client: HallstatNetworkClient? = nil) {
        self.store = store
        self.client = client ?? HallstatNetworkClient(store: store)
        self.locations = store.loadLocations()
        self.powerwallConfig = store.loadPowerwallConfig()
        self.powerwallStats = HallstatEnergyParser.buildDemoStats()
        self.themeMode = store.themeMode
        self.tempUnit = store.tempUnit
        self.refreshInterval = store.refreshInterval
        self.weatherProvider = store.weatherProvider
        self.metricToggles = store.metricToggles
        self.isFullScreenMode = store.isFullScreenMode
        self.isPortraitOverride = store.isPortraitOverride
        self.use24HourTime = store.use24HourTime
        self.hideCurrentLocation = store.hideCurrentLocation
        self.fontScalePercent = store.fontScalePercent
        self.appFont = store.appFont
        self.allowIpFallback = store.allowIpFallback
        self.approximateLocationPrivacy = store.approximateLocationPrivacy
        self.showPrecipitationMap = store.showPrecipitationMap
        self.showMapClouds = store.showMapClouds
        self.showMapWind = store.showMapWind
        self.showRadarLoop = store.showRadarLoop
        let keepZoom = store.leaveMapZoomedIn
        self.leaveMapZoomedIn = keepZoom
        self.mapZoom = keepZoom ? store.savedMapZoom : HallstatDefaults.defaultMapZoom
        self.idleReturnSeconds = store.idleReturnSeconds
    }

    public var activeLocation: LocationSlot? {
        locations.first(where: { $0.id == selectedLocationId }) ?? locations.first
    }

    public var activeWeather: LocationWeather? {
        weatherById[selectedLocationId] ?? weatherById[HallstatDefaults.currentLocationId]
    }

    /// Starts polling. A no-op when polling is already active (for example onAppear followed by scenePhase .active).
    public func start() {
        guard pollTask == nil else { return }
        startPollingLoop()
    }

    public func stopPolling() {
        pollTask?.cancel()
        pollTask = nil
        idleTask?.cancel()
        idleTask = nil
        mapZoomIdleTask?.cancel()
        mapZoomIdleTask = nil
    }

    public func restartPolling() {
        pollTask?.cancel()
        pollTask = nil
        startPollingLoop()
    }

    /// Weather, AQI, and alerts change slowly, so they refresh at most every 10 minutes unless forced.
    public static let weatherMinInterval: TimeInterval = 600
    /// When resuming, skip the immediate refresh if the last one finished this recently.
    public static let resumeRefreshGrace: TimeInterval = 30

    private var weatherInterval: TimeInterval {
        max(TimeInterval(refreshInterval.rawValue), Self.weatherMinInterval)
    }

    private func startPollingLoop() {
        pollTask = Task {
            while !Task.isCancelled {
                var delay = TimeInterval(refreshInterval.rawValue)
                if let last = lastRefreshFinishedAt,
                   Date().timeIntervalSince(last) < Self.resumeRefreshGrace {
                    delay = max(1, delay - Date().timeIntervalSince(last))
                } else if await !performRefresh(forceWeather: false) {
                    // Another refresh is in flight; check again shortly.
                    delay = 0.5
                }
                try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
            }
        }
    }

    /// Manual refresh: energy plus a forced weather update.
    public func refreshAll() async {
        await performRefresh(forceWeather: true)
    }

    /// Forces the next refresh pass to include weather (settings change, location add, and similar).
    public func markWeatherStale() {
        weatherStale = true
    }

    @discardableResult
    private func performRefresh(forceWeather: Bool) async -> Bool {
        if forceWeather { weatherStale = true }
        guard !refreshInFlight else {
            if forceWeather { pendingForcedRefresh = true }
            return false
        }
        refreshInFlight = true
        isRefreshing = true
        repeat {
            pendingForcedRefresh = false
            await runRefreshPass()
        } while pendingForcedRefresh && !Task.isCancelled
        refreshInFlight = false
        isRefreshing = false
        return true
    }

    private func runRefreshPass() async {
        let config = powerwallConfig
        let weatherDue = weatherStale
            || (lastWeatherFetchAt.map { Date().timeIntervalSince($0) >= weatherInterval } ?? true)

        async let pwResult = client.fetchPowerwall(config: config, store: store)
        async let wcResult = client.fetchWallConnector(config: config)
        if weatherDue {
            await refreshWeather()
        }
        let pw = await pwResult
        let wc = await wcResult

        // A cancelled pass (app backgrounded) must not publish offline results.
        guard !Task.isCancelled else { return }
        if config == powerwallConfig {
            // Publishing identical values still re-evaluates the whole dashboard, so skip no-op updates.
            if powerwallStats != pw { powerwallStats = pw }
            if wallConnectorStats != wc { wallConnectorStats = wc }
        }
        lastRefreshFinishedAt = Date()
    }

    private func refreshWeather() async {
        if !hideCurrentLocation {
            let currentFallback = locations.first(where: { $0.isCurrentLocation }) ?? HallstatDefaults.defaultLocations[0]
            let resolvedCurrent = await client.resolveCurrentLocation(
                allowIpFallback: allowIpFallback,
                approximatePrivacy: approximateLocationPrivacy,
                fallback: currentFallback
            )
            guard !Task.isCancelled else { return }
            if !hideCurrentLocation {
                let customs = locations.filter { !$0.isCurrentLocation }.prefix(HallstatDefaults.maxVisibleSlots - 1)
                updateLocations([resolvedCurrent] + Array(customs))
            }
        }

        let approx = approximateLocationPrivacy
        let groups = Dictionary(grouping: locations) {
            HallstatPrivacy.gridKey(lat: $0.latitude, lon: $0.longitude, approximate: approx)
        }
        var results: [String: LocationWeather] = [:]
        var failures = 0
        await withTaskGroup(of: ([String], LocationWeather?).self) { group in
            for (_, slots) in groups {
                guard let first = slots.first else { continue }
                let ids = slots.map(\.id)
                group.addTask { (ids, await self.client.fetchWeather(for: first, approximatePrivacy: approx)) }
            }
            for await (ids, weather) in group {
                if let weather {
                    for id in ids { results[id] = weather }
                } else {
                    failures += 1
                }
            }
        }
        guard !Task.isCancelled else { return }
        var hadFallbackOrFailure = failures > 0
        for (id, weather) in results {
            if weather.isOfflineFallback {
                hadFallbackOrFailure = true
                if let existing = weatherById[id], !existing.isOfflineFallback {
                    continue
                }
            }
            if weatherById[id] != weather { weatherById[id] = weather }
        }
        if !hadFallbackOrFailure {
            weatherStale = false
            lastWeatherFetchAt = Date()
        }
        refreshActiveMapIfNeeded(force: false)
    }

    public func refreshActiveMapIfNeeded(force: Bool = false, systemIsDark: Bool = true) {
        mapTask?.cancel()
        guard let slot = activeLocation, let weather = activeWeather, showPrecipitationMap else {
            activeMapData = nil
            isLoadingMap = false
            return
        }
        let wantDark: Bool = {
            switch themeMode {
            case .dark, .black: return true
            case .light: return false
            case .feelsLike: return FeelsLikeMood.resolve(for: weather).isDark
            case .system: return systemIsDark
            }
        }()
        let approx = approximateLocationPrivacy
        let cLat = mapCenterLat
        let cLon = mapCenterLon
        let zoom = mapZoom
        let radarFrames = showRadarLoop ? 8 : 1
        if activeMapData == nil { isLoadingMap = true }
        mapTask = Task {
            let map = await client.fetchPrecipitationMapData(
                for: slot,
                isDarkStyle: wantDark,
                approximatePrivacy: approx,
                force: force,
                centerLatOverride: cLat,
                centerLonOverride: cLon,
                displayZoom: zoom,
                activeWeather: weather,
                radarFrameCount: radarFrames
            )
            guard !Task.isCancelled, activeLocation?.id == slot.id else { return }
            if activeMapData != map { activeMapData = map }
            if isLoadingMap { isLoadingMap = false }
        }
    }

    public func onMapViewportChanged(lat: Double, lon: Double, zoom: Double, systemIsDark: Bool = true) {
        let clampedLat = min(83.0, max(-83.0, lat))
        let clampedLon = min(180.0, max(-180.0, lon))
        let clampedZoom = min(10.0, max(4.0, zoom))
        mapCenterLat = clampedLat
        mapCenterLon = clampedLon
        mapZoom = clampedZoom
        if leaveMapZoomedIn {
            store.savedMapZoom = clampedZoom
        }
        resetIdleTimer()
        mapViewportDebounceTask?.cancel()
        mapViewportDebounceTask = Task {
            try? await Task.sleep(nanoseconds: 280_000_000)
            guard !Task.isCancelled else { return }
            refreshActiveMapIfNeeded(force: false, systemIsDark: systemIsDark)
        }
        mapZoomIdleTask?.cancel()
        if !leaveMapZoomedIn {
            let secs = idleReturnSeconds > 0 ? idleReturnSeconds : 60
            mapZoomIdleTask = Task {
                try? await Task.sleep(nanoseconds: UInt64(secs) * 1_000_000_000)
                guard !Task.isCancelled, !leaveMapZoomedIn else { return }
                mapCenterLat = nil
                mapCenterLon = nil
                mapZoom = HallstatDefaults.defaultMapZoom
                refreshActiveMapIfNeeded(force: false, systemIsDark: systemIsDark)
            }
        }
    }

    public func resetMapViewport(resetZoom: Bool = true, systemIsDark: Bool = true) {
        mapViewportDebounceTask?.cancel()
        mapZoomIdleTask?.cancel()
        mapCenterLat = nil
        mapCenterLon = nil
        if resetZoom {
            mapZoom = HallstatDefaults.defaultMapZoom
            if leaveMapZoomedIn {
                store.savedMapZoom = HallstatDefaults.defaultMapZoom
            }
        }
        refreshActiveMapIfNeeded(force: false, systemIsDark: systemIsDark)
    }

    public func setShowPrecipitationMap(_ enabled: Bool, systemIsDark: Bool = true) {
        showPrecipitationMap = enabled
        store.showPrecipitationMap = enabled
        refreshActiveMapIfNeeded(force: false, systemIsDark: systemIsDark)
    }

    public func setLeaveMapZoomedIn(_ enabled: Bool, systemIsDark: Bool = true) {
        mapZoomIdleTask?.cancel()
        leaveMapZoomedIn = enabled
        store.leaveMapZoomedIn = enabled
        if enabled {
            store.savedMapZoom = mapZoom
        } else {
            store.savedMapZoom = HallstatDefaults.defaultMapZoom
            mapCenterLat = nil
            mapCenterLon = nil
            mapZoom = HallstatDefaults.defaultMapZoom
            refreshActiveMapIfNeeded(force: false, systemIsDark: systemIsDark)
        }
    }

    /// Publishes and persists locations only when they actually changed.
    private func updateLocations(_ newValue: [LocationSlot]) {
        guard newValue != locations else { return }
        locations = newValue
        store.saveLocations(newValue)
    }

    public func onLocationTapped(_ id: String) {
        showLocationsDrawer = false
        if id == selectedLocationId {
            showHazards = true
            return
        }
        selectedLocationId = id
        mapZoomIdleTask?.cancel()
        mapCenterLat = nil
        mapCenterLon = nil
        activeMapData = nil
        if !leaveMapZoomedIn {
            mapZoom = HallstatDefaults.defaultMapZoom
        }
        resetIdleTimer()
        refreshActiveMapIfNeeded(force: false)
    }

    private func resetIdleTimer() {
        idleTask?.cancel()
        guard idleReturnSeconds > 0, selectedLocationId != HallstatDefaults.currentLocationId else { return }
        let secs = idleReturnSeconds
        idleTask = Task {
            try? await Task.sleep(nanoseconds: UInt64(secs) * 1_000_000_000)
            guard !Task.isCancelled else { return }
            selectedLocationId = HallstatDefaults.currentLocationId
            mapCenterLat = nil
            mapCenterLon = nil
            activeMapData = nil
            if !leaveMapZoomedIn {
                mapZoom = HallstatDefaults.defaultMapZoom
            }
            refreshActiveMapIfNeeded(force: false)
        }
    }

    public func moveLocations(fromOffsets: IndexSet, toOffset: Int) {
        let hasPinnedCurrent = locations.first?.isCurrentLocation == true
        if hasPinnedCurrent && (fromOffsets.contains(0) || toOffset == 0) {
            return
        }
        locations.move(fromOffsets: fromOffsets, toOffset: toOffset)
        if hasPinnedCurrent, let curIdx = locations.firstIndex(where: { $0.isCurrentLocation }), curIdx != 0 {
            let cur = locations.remove(at: curIdx)
            locations.insert(cur, at: 0)
        }
        store.saveLocations(locations)
    }

    public func setHideCurrentLocation(_ hide: Bool) {
        hideCurrentLocation = hide
        store.hideCurrentLocation = hide
        let customs = locations.filter { !$0.isCurrentLocation }
        if hide {
            updateLocations(customs.isEmpty
                ? Array(HallstatDefaults.defaultLocations.filter { !$0.isCurrentLocation }.prefix(HallstatDefaults.maxVisibleSlots))
                : Array(customs.prefix(HallstatDefaults.maxVisibleSlots)))
        } else {
            let cur = locations.first(where: { $0.isCurrentLocation }) ?? HallstatDefaults.defaultLocations[0]
            updateLocations([cur] + Array(customs.prefix(HallstatDefaults.maxVisibleSlots - 1)))
        }
        if !locations.contains(where: { $0.id == selectedLocationId }), let first = locations.first {
            selectedLocationId = first.id
        }
        if !hide {
            Task { await refreshAll() }
        }
    }

    public func addCity(_ city: GeocodedCity) {
        guard locations.count < HallstatDefaults.maxVisibleSlots else { return }
        let newSlot = LocationSlot(
            id: "custom_\(Int(Date().timeIntervalSince1970 * 1000))",
            isCurrentLocation: false,
            name: city.name,
            region: city.subtitle,
            latitude: city.latitude,
            longitude: city.longitude
        )
        updateLocations(locations + [newSlot])
        citySearchResults = []
        Task {
            if let weather = await client.fetchWeather(for: newSlot, approximatePrivacy: approximateLocationPrivacy) {
                weatherById[newSlot.id] = weather
            }
        }
    }

    public func removeLocation(_ id: String) {
        guard id != HallstatDefaults.currentLocationId,
              locations.contains(where: { $0.id == id }) else { return }
        updateLocations(locations.filter { $0.id != id })
        weatherById.removeValue(forKey: id)
        if selectedLocationId == id { selectedLocationId = HallstatDefaults.currentLocationId }
    }

    /// Runs a city search. Callers debounce; stale (cancelled) searches never publish results.
    public func searchCities(_ query: String) async {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 2 else {
            citySearchResults = []
            return
        }
        let results = await client.searchCities(query: trimmed)
        guard !Task.isCancelled else { return }
        citySearchResults = results
    }

    public func savePowerwallConfig(_ config: PowerwallConfig) {
        let previous = powerwallConfig
        powerwallConfig = config
        store.savePowerwallConfig(config)
        let hostChanged = HallstatEnergyParser.normalizeHost(previous.gatewayHost).lowercased()
            != HallstatEnergyParser.normalizeHost(config.gatewayHost).lowercased()
        if hostChanged || previous.gatewayPassword != config.gatewayPassword || previous.gatewayEmail != config.gatewayEmail {
            // Credentials changed: force a fresh login. TLS pins stay keyed per host and are kept.
            store.setCachedGatewayToken("", for: config.gatewayHost)
            if hostChanged {
                store.setCachedGatewayToken("", for: previous.gatewayHost)
            }
        }
        refreshEnergyNow()
    }

    public func clearPowerwallCredentials() {
        store.clearPowerwallCredentials()
        powerwallConfig = store.loadPowerwallConfig()
        powerwallTestMessage = "Cleared saved password, tokens, and TLS pins."
        refreshEnergyNow()
    }

    private func refreshEnergyNow() {
        let config = powerwallConfig
        Task {
            async let pw = client.fetchPowerwall(config: config, store: store)
            async let wc = client.fetchWallConnector(config: config)
            let pwStats = await pw
            let wcStats = await wc
            guard config == powerwallConfig else { return }
            powerwallStats = pwStats
            wallConnectorStats = wcStats
        }
    }

    /// Tests a draft configuration without reading or persisting any cached Gateway token.
    public func testPowerwallConfig(_ config: PowerwallConfig) async {
        async let pwResult = client.fetchPowerwall(config: config, store: store, persistToken: false)
        async let wcResult = client.fetchWallConnector(config: config)
        let pw = await pwResult
        let wc = await wcResult
        let pwTxt = pw.errorMessage.map { "Powerwall failed: \($0)" } ?? "Powerwall OK (\(Int(pw.batteryPercent))% SoC)"
        let wcTxt = !config.showWallCharger ? "Wall Connector hidden" : (wc.isReachable ? "Wall Connector OK (\(wc.statusLabel))" : "Wall Connector unreachable")
        powerwallTestMessage = "\(pwTxt) | \(wcTxt)"
    }

    /// Location privacy settings changed: persist, drop cached IP location if disabled, and refetch weather.
    public func locationPrivacySettingsChanged() {
        persistDisplayPrefs()
        if !allowIpFallback {
            client.clearIpLocationCache()
        }
        Task { await refreshAll() }
    }

    public func scanLan(subnetPrefix: String) async {
        isScanningLan = true
        lanScanMessage = "Scanning \(subnetPrefix).0/24..."
        discoveredDevices = await client.discoverTeslaDevices(subnetPrefix: subnetPrefix)
        lanScanMessage = discoveredDevices.isEmpty
            ? "No Tesla devices responded on \(subnetPrefix).0/24."
            : "Found \(discoveredDevices.count) Tesla device(s). Tap to apply."
        isScanningLan = false
    }

    public func persistDisplayPrefs() {
        store.themeMode = themeMode
        store.tempUnit = tempUnit
        store.refreshInterval = refreshInterval
        store.weatherProvider = weatherProvider
        store.metricToggles = metricToggles
        store.isFullScreenMode = isFullScreenMode
        store.isPortraitOverride = isPortraitOverride
        store.use24HourTime = use24HourTime
        store.hideCurrentLocation = hideCurrentLocation
        store.fontScalePercent = HallstatStore.snapFontScale(fontScalePercent)
        store.appFont = appFont
        store.allowIpFallback = allowIpFallback
        store.approximateLocationPrivacy = approximateLocationPrivacy
        store.showPrecipitationMap = showPrecipitationMap
        store.showMapClouds = showMapClouds
        store.showMapWind = showMapWind
        store.showRadarLoop = showRadarLoop
        store.leaveMapZoomedIn = leaveMapZoomedIn
        store.idleReturnSeconds = idleReturnSeconds
    }
}
