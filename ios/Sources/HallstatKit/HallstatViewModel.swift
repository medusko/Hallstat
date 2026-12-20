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
    @Published public var allowIpFallback: Bool
    @Published public var approximateLocationPrivacy: Bool
    @Published public var idleReturnSeconds: Int

    @Published public var isRefreshing: Bool = false
    @Published public var showDrawer: Bool = false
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
        self.allowIpFallback = store.allowIpFallback
        self.approximateLocationPrivacy = store.approximateLocationPrivacy
        self.idleReturnSeconds = store.idleReturnSeconds
    }

    public var activeLocation: LocationSlot? {
        locations.first(where: { $0.id == selectedLocationId }) ?? locations.first
    }

    public var activeWeather: LocationWeather? {
        weatherById[selectedLocationId] ?? weatherById[HallstatDefaults.currentLocationId]
    }

    public func start() {
        restartPolling()
    }

    public func stopPolling() {
        pollTask?.cancel()
        pollTask = nil
        idleTask?.cancel()
        idleTask = nil
    }

    public func restartPolling() {
        pollTask?.cancel()
        pollTask = Task {
            while !Task.isCancelled {
                await refreshAll()
                try? await Task.sleep(nanoseconds: UInt64(refreshInterval.rawValue) * 1_000_000_000)
            }
        }
    }

    public func refreshAll() async {
        isRefreshing = true
        if !hideCurrentLocation {
            let currentFallback = locations.first(where: { $0.isCurrentLocation }) ?? HallstatDefaults.defaultLocations[0]
            let resolvedCurrent = await client.resolveCurrentLocation(
                allowIpFallback: allowIpFallback,
                approximatePrivacy: approximateLocationPrivacy,
                fallback: currentFallback
            )
            let customs = locations.filter { !$0.isCurrentLocation }.prefix(HallstatDefaults.maxVisibleSlots - 1)
            locations = [resolvedCurrent] + Array(customs)
            store.saveLocations(locations)
        }

        let approx = approximateLocationPrivacy
        let groups = Dictionary(grouping: locations) {
            HallstatPrivacy.gridKey(lat: $0.latitude, lon: $0.longitude, approximate: approx)
        }
        await withTaskGroup(of: ([String], LocationWeather?).self) { group in
            for (_, slots) in groups {
                guard let first = slots.first else { continue }
                let ids = slots.map(\.id)
                group.addTask { (ids, await self.client.fetchWeather(for: first, approximatePrivacy: approx)) }
            }
            for await (ids, weather) in group {
                if let weather {
                    for id in ids {
                        weatherById[id] = weather
                    }
                }
            }
        }
        powerwallStats = await client.fetchPowerwall(config: powerwallConfig, store: store)
        wallConnectorStats = await client.fetchWallConnector(config: powerwallConfig)
        isRefreshing = false
    }

    public func onLocationTapped(_ id: String) {
        if id == selectedLocationId {
            showHazards = true
            return
        }
        selectedLocationId = id
        resetIdleTimer()
    }

    private func resetIdleTimer() {
        idleTask?.cancel()
        guard idleReturnSeconds > 0, selectedLocationId != HallstatDefaults.currentLocationId else { return }
        let secs = idleReturnSeconds
        idleTask = Task {
            try? await Task.sleep(nanoseconds: UInt64(secs) * 1_000_000_000)
            guard !Task.isCancelled else { return }
            selectedLocationId = HallstatDefaults.currentLocationId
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
            locations = customs.isEmpty
                ? Array(HallstatDefaults.defaultLocations.filter { !$0.isCurrentLocation }.prefix(HallstatDefaults.maxVisibleSlots))
                : Array(customs.prefix(HallstatDefaults.maxVisibleSlots))
        } else {
            let cur = locations.first(where: { $0.isCurrentLocation }) ?? HallstatDefaults.defaultLocations[0]
            locations = [cur] + Array(customs.prefix(HallstatDefaults.maxVisibleSlots - 1))
        }
        if !locations.contains(where: { $0.id == selectedLocationId }), let first = locations.first {
            selectedLocationId = first.id
        }
        store.saveLocations(locations)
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
        locations.append(newSlot)
        store.saveLocations(locations)
        citySearchResults = []
        Task {
            if let weather = await client.fetchWeather(for: newSlot, approximatePrivacy: approximateLocationPrivacy) {
                weatherById[newSlot.id] = weather
            }
        }
    }

    public func removeLocation(_ id: String) {
        guard id != HallstatDefaults.currentLocationId else { return }
        locations.removeAll { $0.id == id }
        weatherById.removeValue(forKey: id)
        if selectedLocationId == id { selectedLocationId = HallstatDefaults.currentLocationId }
        store.saveLocations(locations)
    }

    public func searchCities(_ query: String) async {
        citySearchResults = await client.searchCities(query: query)
    }

    public func savePowerwallConfig(_ config: PowerwallConfig) {
        if powerwallConfig.gatewayHost != config.gatewayHost {
            store.setGatewayTlsPin("", for: "")
        }
        powerwallConfig = config
        store.cachedGatewayToken = ""
        store.savePowerwallConfig(config)
        Task {
            powerwallStats = await client.fetchPowerwall(config: config, store: store)
            wallConnectorStats = await client.fetchWallConnector(config: config)
        }
    }

    public func clearPowerwallCredentials() {
        store.clearPowerwallCredentials()
        powerwallConfig = store.loadPowerwallConfig()
        powerwallTestMessage = "Cleared saved password, token, and TLS pin."
        Task {
            powerwallStats = await client.fetchPowerwall(config: powerwallConfig, store: store)
            wallConnectorStats = await client.fetchWallConnector(config: powerwallConfig)
        }
    }

    public func testPowerwallConfig(_ config: PowerwallConfig) async {
        store.cachedGatewayToken = ""
        let pw = await client.fetchPowerwall(config: config, store: store)
        let wc = await client.fetchWallConnector(config: config)
        let pwTxt = pw.errorMessage != nil ? "Powerwall failed: \(pw.errorMessage!)" : "Powerwall OK (\(Int(pw.batteryPercent))% SoC)"
        let wcTxt = !config.showWallCharger ? "Wall Connector hidden" : (wc.isReachable ? "Wall Connector OK (\(wc.statusLabel))" : "Wall Connector unreachable")
        powerwallTestMessage = "\(pwTxt) | \(wcTxt)"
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
        store.allowIpFallback = allowIpFallback
        store.approximateLocationPrivacy = approximateLocationPrivacy
        store.idleReturnSeconds = idleReturnSeconds
    }
}
