import SwiftUI

struct HallstatSettingsSheet: View {
    @ObservedObject var viewModel: HallstatViewModel
    let palette: HallstatPalette
    @Environment(\.dismiss) private var dismiss

    @State private var searchQuery = ""
    @FocusState private var isSearchFocused: Bool
    @State private var subnetPrefix = HallstatDefaults.defaultSubnetPrefix
    @State private var draftConfig = PowerwallConfig()
    @State private var showPowerwallGuide = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    settingsTabButton("Locations", tag: 0, icon: "mappin.and.ellipse")
                    settingsTabButton("Display & Feeds", tag: 1, icon: "slider.horizontal.3")
                    settingsTabButton("Powerwall & EV", tag: 2, icon: "bolt.fill")
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(palette.modalSurface)

                Rectangle()
                    .fill(palette.border)
                    .frame(height: 1)

                Group {
                    if viewModel.settingsTab == 0 {
                        locationsTab
                    } else if viewModel.settingsTab == 1 {
                        displayTab
                    } else {
                        powerwallTab
                    }
                }
                .scrollContentBackground(.hidden)
                .background(palette.background)
            }
            .background(palette.background)
            .navigationTitle("Hallstat Settings")
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        viewModel.persistDisplayPrefs()
                        dismiss()
                    }
                }
            }
            .onAppear {
                draftConfig = viewModel.powerwallConfig
            }
            .sheet(isPresented: $showPowerwallGuide) {
                PowerwallSetupGuideSheet(palette: palette)
                    .preferredColorScheme(palette.colorScheme)
            }
        }
        .preferredColorScheme(palette.colorScheme)
    }

    private func settingsTabButton(_ title: String, tag: Int, icon: String) -> some View {
        let selected = viewModel.settingsTab == tag
        return Button {
            viewModel.settingsTab = tag
        } label: {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 11, weight: .bold))
                Text(title)
                    .font(.system(size: 12.5, weight: .bold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            .foregroundColor(selected ? Color.white : palette.textPrimary)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 9)
            .padding(.horizontal, 8)
            .background(selected ? palette.tabSelectedBg : palette.pillBg)
            .overlay(
                RoundedRectangle(cornerRadius: 10)
                    .stroke(selected ? palette.tabSelectedBg : palette.pillBorder, lineWidth: selected ? 1.5 : 1)
            )
            .cornerRadius(10)
        }
        .buttonStyle(.plain)
    }

    private var locationsTab: some View {
        let canAddMore = viewModel.locations.count < HallstatDefaults.maxVisibleSlots
        return List {
            Section("Add a City (\(viewModel.locations.count)/\(HallstatDefaults.maxVisibleSlots))") {
                TextField(
                    canAddMore ? "Search Open-Meteo cities" : "Maximum \(HallstatDefaults.maxVisibleSlots) cities added",
                    text: $searchQuery
                )
                .focused($isSearchFocused)
                .autocorrectionDisabled()
                .disabled(!canAddMore)
                .task(id: searchQuery) {
                    let query = searchQuery
                    if query.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 {
                        try? await Task.sleep(nanoseconds: 300_000_000)
                        guard !Task.isCancelled else { return }
                    }
                    await viewModel.searchCities(query)
                }

                ForEach(viewModel.citySearchResults) { city in
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(city.name)
                                .font(.headline)
                                .foregroundColor(palette.textPrimary)
                            Text(city.subtitle)
                                .font(.caption)
                                .foregroundColor(palette.textSecondary)
                        }
                        Spacer(minLength: 8)
                        HStack(spacing: 4) {
                            Image(systemName: "plus.circle.fill")
                            Text("Add")
                        }
                        .font(.caption.bold())
                        .foregroundColor(palette.accent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.accent.opacity(0.14))
                        .clipShape(Capsule())
                    }
                    .padding(.vertical, 4)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        isSearchFocused = false
                        viewModel.addCity(city)
                        searchQuery = ""
                    }
                }

                Toggle("Remove Current Location (up to \(HallstatDefaults.maxVisibleSlots) custom cities)", isOn: Binding(
                    get: { viewModel.hideCurrentLocation },
                    set: { viewModel.setHideCurrentLocation($0) }
                ))
            }

            Section("Drag Tiles to Reorder") {
                ForEach(viewModel.locations) { slot in
                    HStack {
                        Image(systemName: "line.3.horizontal")
                            .foregroundColor(.secondary)
                        VStack(alignment: .leading) {
                            Text(slot.isCurrentLocation ? "\(slot.name) (Current)" : slot.name)
                                .font(.subheadline.bold())
                            Text(slot.isCurrentLocation ? "Automatic location" : slot.region)
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                        Spacer()
                        if !slot.isCurrentLocation {
                            Button {
                                viewModel.removeLocation(slot.id)
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .foregroundColor(.red)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .onMove { offsets, destination in
                    viewModel.moveLocations(fromOffsets: offsets, toOffset: destination)
                }
            }
        }
    }

    private var displayTab: some View {
        Form {
            Section("Text Scaling & Dashboard Font") {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 8) {
                        Text("Dashboard Font Scale")
                            .font(viewModel.appFont.font(size: 14, weight: .bold))
                        Spacer()
                        Button {
                            viewModel.fontScalePercent = HallstatStore.snapFontScale(viewModel.fontScalePercent - 5)
                        } label: {
                            Text("-5%")
                                .font(viewModel.appFont.font(size: 11.5, weight: .bold, tabularDigits: true))
                                .foregroundColor(palette.textPrimary)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(palette.pillBg)
                                .overlay(RoundedRectangle(cornerRadius: 7).stroke(palette.pillBorder, lineWidth: 1))
                                .cornerRadius(7)
                        }
                        .buttonStyle(.plain)
                        .disabled(viewModel.fontScalePercent <= 100)

                        Text("\(viewModel.fontScalePercent)%")
                            .font(viewModel.appFont.font(size: 14, weight: .black, tabularDigits: true))
                            .foregroundColor(palette.accent)
                            .frame(minWidth: 44, alignment: .center)

                        Button {
                            viewModel.fontScalePercent = HallstatStore.snapFontScale(viewModel.fontScalePercent + 5)
                        } label: {
                            Text("+5%")
                                .font(viewModel.appFont.font(size: 11.5, weight: .bold, tabularDigits: true))
                                .foregroundColor(palette.textPrimary)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(palette.pillBg)
                                .overlay(RoundedRectangle(cornerRadius: 7).stroke(palette.pillBorder, lineWidth: 1))
                                .cornerRadius(7)
                        }
                        .buttonStyle(.plain)
                        .disabled(viewModel.fontScalePercent >= 200)
                    }
                    Slider(
                        value: Binding(
                            get: { Double(viewModel.fontScalePercent) },
                            set: { newVal in
                                let snapped = HallstatStore.snapFontScale(Int(newVal.rounded()))
                                if viewModel.fontScalePercent != snapped {
                                    viewModel.fontScalePercent = snapped
                                }
                            }
                        ),
                        in: 100...200,
                        step: 5
                    )
                    .tint(palette.accent)

                    HStack(spacing: 6) {
                        ForEach([100, 125, 150, 175, 200], id: \.self) { pct in
                            let isCurrent = viewModel.fontScalePercent == pct
                            Button {
                                viewModel.fontScalePercent = pct
                            } label: {
                                Text("\(pct)%")
                                    .font(viewModel.appFont.font(size: 11.5, weight: .bold, tabularDigits: true))
                                    .foregroundColor(isCurrent ? Color.white : palette.textPrimary)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 6)
                                    .background(isCurrent ? palette.tabSelectedBg : palette.pillBg)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(isCurrent ? palette.tabSelectedBg : palette.pillBorder, lineWidth: 1)
                                    )
                                    .cornerRadius(8)
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Divider()
                        .padding(.vertical, 2)

                    Text("Dashboard Font")
                        .font(viewModel.appFont.font(size: 13.5, weight: .bold))

                    HStack(spacing: 6) {
                        ForEach(AppFont.allCases) { fontOption in
                            let isSelected = viewModel.appFont == fontOption
                            Button {
                                viewModel.appFont = fontOption
                            } label: {
                                Text(fontOption.label)
                                    .font(fontOption.font(size: 12, weight: .bold))
                                    .foregroundColor(isSelected ? Color.white : palette.textPrimary)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.75)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 7)
                                    .background(isSelected ? palette.tabSelectedBg : palette.pillBg)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(isSelected ? palette.tabSelectedBg : palette.pillBorder, lineWidth: 1)
                                    )
                                    .cornerRadius(8)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(.vertical, 4)
            }

            Section("Auto-Refresh Interval") {
                Picker("Refresh Every", selection: $viewModel.refreshInterval) {
                    ForEach(RefreshInterval.allCases) { interval in
                        Text(interval.label).tag(interval)
                    }
                }
                .onChange(of: viewModel.refreshInterval) { _, _ in
                    viewModel.persistDisplayPrefs()
                    viewModel.restartPolling()
                }
            }

            Section("Weather Detail Metrics") {
                Toggle("Sunrise", isOn: $viewModel.metricToggles.showSunrise)
                Toggle("Feels Like", isOn: $viewModel.metricToggles.showFeelsLike)
                Toggle("Wind", isOn: $viewModel.metricToggles.showWind)
                Toggle("Wind Gusts", isOn: $viewModel.metricToggles.showWindGusts)
                Toggle("Humidity", isOn: $viewModel.metricToggles.showHumidity)
                Toggle("Visibility", isOn: $viewModel.metricToggles.showVisibility)
                Toggle("UV Index", isOn: $viewModel.metricToggles.showUv)
                Toggle("Sunset", isOn: $viewModel.metricToggles.showSunset)
                Toggle("Moon Phase", isOn: $viewModel.metricToggles.showMoonPhase)
                Toggle("Pollen Badge", isOn: $viewModel.metricToggles.showPollen)
                Toggle("Solar Outlook", isOn: $viewModel.metricToggles.showSolarOutlook)
                Toggle("Daylight Arc", isOn: $viewModel.metricToggles.showSunArcMoon)
            }

            Section("Precipitation Map (Overlays & Zoom)") {
                Toggle("Show Precipitation Map", isOn: Binding(
                    get: { viewModel.showPrecipitationMap },
                    set: { viewModel.setShowPrecipitationMap($0) }
                ))
                Toggle("Leave Map Zoomed In", isOn: Binding(
                    get: { viewModel.leaveMapZoomedIn },
                    set: { viewModel.setLeaveMapZoomedIn($0) }
                ))
                Toggle("Cloud Coverage", isOn: $viewModel.showMapClouds)
                Toggle("Wind Overlay", isOn: $viewModel.showMapWind)
                Toggle("Radar Loop Scrubber", isOn: $viewModel.showRadarLoop)
            }

            Section("Appearance & Layout") {
                Picker("Theme", selection: $viewModel.themeMode) {
                    ForEach(ThemeMode.allCases) { mode in
                        Text(mode.rawValue).tag(mode)
                    }
                }
                Toggle("Full Screen Mode", isOn: $viewModel.isFullScreenMode)
                Toggle("Portrait Layout", isOn: $viewModel.isPortraitOverride)
            }

            Section("Clock, Units & Weather Feed") {
                Toggle("24-Hour Clock", isOn: $viewModel.use24HourTime)
                Picker("Units", selection: $viewModel.tempUnit) {
                    ForEach(TempUnit.allCases) { unit in
                        Text(unit.symbol).tag(unit)
                    }
                }
                Picker("Weather Feed", selection: $viewModel.weatherProvider) {
                    ForEach(WeatherFeedProvider.allCases) { feed in
                        Text(feed.label).tag(feed)
                    }
                }
            }

            Section {
                Toggle("Approximate Location Privacy (~1 km)", isOn: $viewModel.approximateLocationPrivacy)
                Toggle("IP-Based Current Location", isOn: $viewModel.allowIpFallback)
            } header: {
                Text("Privacy & Location")
            } footer: {
                Text("IP-based location is off by default. When on, Hallstat sends your public IP address to geojs.io (at most once per hour) to estimate your city. Off keeps the last saved current location.")
            }
        }
        .onChange(of: viewModel.metricToggles) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.showMapClouds) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.showMapWind) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.showRadarLoop) { _, _ in
            viewModel.persistDisplayPrefs()
            // Radar frame count depends on the loop setting, so refetch the map snapshot.
            viewModel.refreshActiveMapIfNeeded(force: false, systemIsDark: palette.isDark)
        }
        .onChange(of: viewModel.isFullScreenMode) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.use24HourTime) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.fontScalePercent) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.appFont) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.isPortraitOverride) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.themeMode) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.tempUnit) { _, _ in viewModel.persistDisplayPrefs() }
        .onChange(of: viewModel.weatherProvider) { _, _ in
            viewModel.persistDisplayPrefs()
            Task { await viewModel.refreshAll() }
        }
        .onChange(of: viewModel.approximateLocationPrivacy) { _, _ in viewModel.locationPrivacySettingsChanged() }
        .onChange(of: viewModel.allowIpFallback) { _, _ in viewModel.locationPrivacySettingsChanged() }
    }

    private var powerwallTab: some View {
        Form {
            Section {
                Button {
                    showPowerwallGuide = true
                } label: {
                    Label("Powerwall 2 & 3 Setup Guide", systemImage: "info.circle")
                        .font(.subheadline.bold())
                }
            }

            Section("LAN Auto-Discovery") {
                HStack {
                    TextField("Subnet Prefix", text: $subnetPrefix)
                    Button(viewModel.isScanningLan ? "Scanning..." : "Scan") {
                        Task { await viewModel.scanLan(subnetPrefix: subnetPrefix) }
                    }
                    .disabled(viewModel.isScanningLan)
                }
                if !viewModel.lanScanMessage.isEmpty {
                    Text(viewModel.lanScanMessage)
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                ForEach(viewModel.discoveredDevices) { dev in
                    Button {
                        if dev.kind == .powerwall {
                            draftConfig.gatewayHost = dev.ip
                            draftConfig.mode = .localGateway
                        } else {
                            draftConfig.wallConnectorHost = dev.ip
                            draftConfig.showWallCharger = true
                        }
                    } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(dev.title).font(.subheadline.bold())
                                Text(dev.detail).font(.caption).foregroundColor(.secondary)
                            }
                            Spacer()
                            Text("Use IP").font(.caption.bold())
                        }
                    }
                }
            }

            Section("Powerwall Connection") {
                Picker("Mode", selection: $draftConfig.mode) {
                    ForEach(PowerwallConnectionMode.allCases) { mode in
                        Text(mode.label).tag(mode)
                    }
                }
                if draftConfig.mode == .localGateway {
                    TextField("Gateway IP", text: $draftConfig.gatewayHost)
                    TextField("Tesla Email (optional)", text: $draftConfig.gatewayEmail)
                    SecureField("Customer Password (last 5 of sticker)", text: $draftConfig.gatewayPassword)
                } else if draftConfig.mode == .pypowerwallProxy {
                    TextField("Proxy Base URL", text: $draftConfig.proxyBaseUrl)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                    if !draftConfig.proxyBaseUrl.isEmpty,
                       let proxyError = HallstatEnergyParser.proxyBaseUrlError(draftConfig.proxyBaseUrl) {
                        Text(proxyError)
                            .font(.caption)
                            .foregroundColor(.red)
                    }
                }
            }

            Section("Tesla Wall Connector") {
                Toggle("Show Car Charger Widget", isOn: $draftConfig.showWallCharger)
                if draftConfig.showWallCharger {
                    TextField("Wall Connector IP", text: $draftConfig.wallConnectorHost)
                }
            }

            Section {
                Button("Save & Apply") {
                    viewModel.savePowerwallConfig(draftConfig)
                }
                Button("Test Connection") {
                    Task { await viewModel.testPowerwallConfig(draftConfig) }
                }
                Button("Clear Credentials", role: .destructive) {
                    viewModel.clearPowerwallCredentials()
                    draftConfig = viewModel.powerwallConfig
                }
                if !viewModel.powerwallTestMessage.isEmpty {
                    Text(viewModel.powerwallTestMessage)
                        .font(.caption)
                        .foregroundColor(viewModel.powerwallTestMessage.contains("failed") ? .red : .green)
                }
            }
        }
    }
}

struct HallstatHazardsSheet: View {
    let location: LocationSlot?
    let weather: LocationWeather?
    let palette: HallstatPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                if let aqi = weather?.airQuality {
                    Section("Air Quality") {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(aqi.categoryLabel)
                                    .font(.system(size: 19, weight: .bold))
                                Text(String(format: "PM2.5: %.1f ug/m3 | PM10: %.1f ug/m3", aqi.pm25, aqi.pm10))
                                    .font(.system(size: 14.5))
                                    .foregroundColor(.secondary)
                            }
                            Spacer()
                            Text("AQI \(aqi.usAqi)")
                                .font(.system(size: 22, weight: .black))
                                .foregroundColor(Color(hex: palette.isDark ? aqi.severity.darkHex : aqi.severity.lightHex))
                        }
                        .padding(.vertical, 4)
                    }
                }

                if let pollen = weather?.pollen {
                    Section(pollen.isMeasured ? "Pollen & Allergens (CAMS)" : "Pollen & Allergens (Seasonal Est.)") {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("\(pollen.level.label) (Primary: \(pollen.dominantType))")
                                    .font(.system(size: 18, weight: .bold))
                                Text(pollen.summaryLine)
                                    .font(.system(size: 14))
                                    .foregroundColor(.secondary)
                            }
                            Spacer()
                            Text(pollen.badgeText)
                                .font(.system(size: 18, weight: .black))
                                .foregroundColor(Color(hex: palette.isDark ? pollen.level.darkHex : pollen.level.lightHex))
                        }
                        .padding(.vertical, 4)
                    }
                }

                Section("Weather Hazards") {
                    let hazards = weather?.hazards ?? []
                    if hazards.isEmpty {
                        Label("No active weather hazards reported.", systemImage: "checkmark.seal.fill")
                            .font(.system(size: 16.5, weight: .semibold))
                            .foregroundColor(palette.battery)
                            .padding(.vertical, 4)
                    } else {
                        ForEach(hazards) { hazard in
                            VStack(alignment: .leading, spacing: 8) {
                                HStack(alignment: .firstTextBaseline) {
                                    Text(hazard.event)
                                        .font(.system(size: 20, weight: .black))
                                    Spacer()
                                    Text(hazard.severity.label.uppercased())
                                        .font(.system(size: 12.5, weight: .heavy))
                                        .foregroundColor(hazard.severity >= .severe ? .red : .orange)
                                }
                                Text(hazard.headline)
                                    .font(.system(size: 16.5, weight: .semibold))
                                if !hazard.description.isEmpty {
                                    Text(hazard.description)
                                        .font(.system(size: 15.5))
                                        .foregroundColor(.secondary)
                                        .lineSpacing(3)
                                }
                                if !hazard.instruction.isEmpty {
                                    Text("Guidance: \(hazard.instruction)")
                                        .font(.system(size: 15.5, weight: .bold))
                                        .lineSpacing(3)
                                }
                            }
                            .padding(.vertical, 6)
                        }
                    }
                }
            }
            .navigationTitle("\(location?.name ?? "Location") Hazards")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { dismiss() }
                }
            }
        }
        .preferredColorScheme(palette.colorScheme)
    }
}

struct PowerwallSetupGuideSheet: View {
    let palette: HallstatPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Powerwall 2 / Backup Gateway 2") {
                    guideRow("Mode & IP", "Select Local Gateway HTTPS (PW2/+). Tap Scan or enter your Gateway IP.")
                    guideRow("Password Location", "Open the hinged white Backup Gateway 2 door by hand (no tools, no exposed wiring). Read the QR sticker inside the door and enter the last 5 characters (or the full sticker password).")
                    guideRow("Security", "Hallstat pins the Gateway TLS certificate fingerprint on first connect (TOFU) and stores credentials in Apple Keychain.")
                }

                Section("Powerwall 3 (Direct Sticker Password)") {
                    guideRow("Safety Notice", "Do not unscrew the Powerwall 3 front cover yourself. Removing it exposes energized internal hardware.")
                    guideRow("Password Location", "Check your installer handover packet or commissioning PDF for a duplicate peel-off QR sticker (TeslaPW_xxxxxx), or request it from your installer or Tesla Powerwall Support via the Tesla App (Support menu) with your serial number.")
                    guideRow("Leader Unit & Firmware", "If Scan finds multiple units, test each IP because only the Leader accepts login. Newer Powerwall 3 firmware can block direct LAN REST reads (HTTP 403 or 404); if so, use Proxy mode below.")
                }

                Section("Powerwall 3 via Proxy (Recommended)") {
                    guideRow("Install pypowerwall", "Run pypowerwall on an always-on computer or Raspberry Pi (pip install pypowerwall, then pypowerwall setup) with your Tesla account login.")
                    guideRow("Configure Hallstat", "Select pypowerwall / Proxy (PW3) and enter http://<host-ip>:8675 (LAN-only http://; use https:// for remote proxies).")
                }

                Section("Wall Connector & Troubleshooting") {
                    guideRow("Gen 3 Wall Connector", "No password is required. Run Scan or enter its local IP to read live charging status from /api/1/vitals.")
                    guideRow("HTTP 401 / 429", "HTTP 401 means the password was rejected (use the sticker password, not your Tesla account password) or you targeted a Follower IP. On HTTP 429, wait 60 seconds before retrying.")
                    guideRow("TLS Pin Mismatch", "If you replace your Gateway or reset its certificate, tap Clear Credentials and reconnect.")
                }

                Section("Links") {
                    Link("pypowerwall Setup", destination: URL(string: "https://github.com/jasonacox/pypowerwall")!)
                    Link("Tesla Powerwall Support", destination: URL(string: "https://www.tesla.com/support/energy/powerwall")!)
                }
            }
            .navigationTitle("Powerwall Setup Guide")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { dismiss() }
                }
            }
        }
    }

    private func guideRow(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title).font(.subheadline.bold())
            Text(detail).font(.caption).foregroundColor(.secondary)
        }
    }
}

struct HallstatInfoSheet: View {
    let palette: HallstatPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("About Hallstat") {
                    Text("Three-pillar hallway dashboard for multi-location weather forecasts, hazards, air quality, Tesla Powerwall telemetry, and Gen 3 Wall Connector EV status. Zero ads and zero tracking.")
                        .font(.subheadline)
                    Text("Version \(HallstatDefaults.versionName) (Build \(HallstatDefaults.buildNumber))")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }

                Section("Links & Resources") {
                    Link("Live Web App", destination: URL(string: "https://medusko.github.io/Hallstat/")!)
                    Link("Source Code", destination: URL(string: "https://github.com/medusko/Hallstat")!)
                    Link("Changelog", destination: URL(string: "https://github.com/medusko/Hallstat/blob/main/CHANGELOG.md")!)
                    Link("Releases", destination: URL(string: "https://github.com/medusko/Hallstat/releases")!)
                    Link("Issue Tracker", destination: URL(string: "https://github.com/medusko/Hallstat/issues")!)
                    Link("Privacy Policy", destination: URL(string: "https://medusko.github.io/privacy/#hallstat")!)
                    Link("Sponsor", destination: URL(string: "https://github.com/sponsors/Zlatty")!)
                }

                Section("Contact") {
                    Link("medusko.com", destination: URL(string: "https://medusko.com")!)
                    Link("support@medusko.com", destination: URL(string: "mailto:support@medusko.com")!)
                    Link("privacy@medusko.com", destination: URL(string: "mailto:privacy@medusko.com")!)
                }
            }
            .navigationTitle("About")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { dismiss() }
                }
            }
        }
    }
}
