import SwiftUI

public struct HallstatPalette {
    public let isDark: Bool
    public var background: Color { isDark ? Color(hex: 0x101216) : Color(hex: 0xF6F1E8) }
    public var surface: Color { isDark ? Color(hex: 0x191C23) : Color(hex: 0xFFFDF9) }
    public var surfaceVariant: Color { isDark ? Color(hex: 0x222631) : Color(hex: 0xECE5D9) }
    public var border: Color { isDark ? Color(hex: 0x2E3342) : Color(hex: 0xDCD4C6) }
    public var textPrimary: Color { isDark ? Color(hex: 0xF1F3F8) : Color(hex: 0x1E1A16) }
    public var textSecondary: Color { isDark ? Color(hex: 0x9EA3B2) : Color(hex: 0x6B6358) }
    public var accent: Color { isDark ? Color(hex: 0x60A5FA) : Color(hex: 0x2E6BD9) }
    public var solar: Color { isDark ? Color(hex: 0xFBBF24) : Color(hex: 0xD97706) }
    public var battery: Color { isDark ? Color(hex: 0x10B981) : Color(hex: 0x059669) }
    public var house: Color { isDark ? Color(hex: 0x38BDF8) : Color(hex: 0x0284C7) }
    public var grid: Color { isDark ? Color(hex: 0xC084FC) : Color(hex: 0x7E22CE) }
    public var ev: Color { isDark ? Color(hex: 0x2DD4BF) : Color(hex: 0x0D9488) }
    public var danger: Color { Color(hex: 0xEF4444) }
    public var pillBg: Color { isDark ? Color(hex: 0x2B3242) : Color(hex: 0xE7DFD1) }
    public var pillBorder: Color { isDark ? Color(hex: 0x475569) : Color(hex: 0xC5B9A5) }
}

public extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0,
            opacity: alpha
        )
    }
}

public struct HallstatRootView: View {
    @ObservedObject var viewModel: HallstatViewModel
    @Environment(\.colorScheme) private var systemScheme
    @Environment(\.scenePhase) private var scenePhase

    public init(viewModel: HallstatViewModel) {
        self.viewModel = viewModel
    }

    private var palette: HallstatPalette {
        let dark: Bool
        switch viewModel.themeMode {
        case .dark: dark = true
        case .light: dark = false
        case .system: dark = systemScheme == .dark
        }
        return HallstatPalette(isDark: dark)
    }

    public var body: some View {
        GeometryReader { geo in
            let isPortrait = viewModel.isPortraitOverride || geo.size.height > geo.size.width
            ZStack(alignment: .topTrailing) {
                palette.background.ignoresSafeArea()

                VStack(spacing: 0) {
                    if !viewModel.isFullScreenMode {
                        topBar(isPortrait: isPortrait)
                        Rectangle().fill(palette.border).frame(height: 1)
                    }

                    if isPortrait {
                        portraitBody
                    } else {
                        landscapeBody(totalWidth: geo.size.width - 20)
                    }
                }

                if viewModel.isFullScreenMode {
                    if viewModel.showDrawer {
                        Color.black.opacity(0.45)
                            .ignoresSafeArea()
                            .onTapGesture { viewModel.showDrawer = false }
                        controlDrawer(maxHeight: max(180, geo.size.height - 24))
                            .padding(.top, 10)
                            .padding(.trailing, 12)
                    } else {
                        Button {
                            viewModel.showDrawer = true
                        } label: {
                            Image(systemName: "line.3.horizontal")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundColor(palette.textPrimary)
                                .frame(width: 34, height: 34)
                                .background(palette.surface.opacity(0.9))
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.border, lineWidth: 1))
                                .cornerRadius(9)
                        }
                        .padding(.top, 10)
                        .padding(.trailing, 12)
                    }
                }
            }
        }
        .sheet(isPresented: $viewModel.showSettings) {
            HallstatSettingsSheet(viewModel: viewModel, palette: palette)
        }
        .sheet(isPresented: $viewModel.showInfo) {
            HallstatInfoSheet(palette: palette)
        }
        .sheet(isPresented: $viewModel.showHazards) {
            HallstatHazardsSheet(
                location: viewModel.activeLocation,
                weather: viewModel.activeWeather,
                palette: palette
            )
        }
        .onAppear {
            viewModel.start()
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                viewModel.start()
            } else if phase == .background {
                viewModel.stopPolling()
            }
        }
    }

    private func topBar(isPortrait: Bool) -> some View {
        VStack(spacing: 4) {
            HStack(spacing: 8) {
                Text("Hallstat")
                    .font(.system(size: 19, weight: .black))
                    .foregroundColor(palette.textPrimary)

                Button {
                    viewModel.settingsTab = 2
                    viewModel.showSettings = true
                } label: {
                    let modeColor = viewModel.powerwallStats.errorMessage != nil
                        ? palette.danger
                        : (viewModel.powerwallConfig.mode == .demo ? palette.solar : palette.battery)
                    HStack(spacing: 4) {
                        Circle().fill(modeColor).frame(width: 6, height: 6)
                        Text(viewModel.powerwallStats.errorMessage != nil ? "OFFLINE" : viewModel.powerwallConfig.mode.badgeLabel)
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundColor(modeColor)
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(modeColor.opacity(0.14))
                    .overlay(Capsule().stroke(modeColor.opacity(0.5), lineWidth: 1))
                    .clipShape(Capsule())
                }

                Spacer()

                if !isPortrait {
                    HallstatClockView(
                        use24Hour: viewModel.use24HourTime,
                        timeSize: 21,
                        dateSize: 14,
                        palette: palette
                    )
                    Spacer()
                }

                HStack(spacing: 5) {
                    topPill(label: viewModel.tempUnit.symbol) {
                        viewModel.tempUnit = viewModel.tempUnit == .fahrenheit ? .celsius : .fahrenheit
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("arrow.clockwise") {
                        Task { await viewModel.refreshAll() }
                    }
                    topIcon("rectangle.portrait.rotate") {
                        viewModel.isPortraitOverride.toggle()
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("arrow.up.left.and.arrow.down.right") {
                        viewModel.isFullScreenMode = true
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("info.circle") { viewModel.showInfo = true }
                    topIcon(palette.isDark ? "sun.max.fill" : "moon.fill") {
                        viewModel.themeMode = palette.isDark ? .light : .dark
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("gearshape.fill") {
                        viewModel.settingsTab = 1
                        viewModel.showSettings = true
                    }
                }
            }

            if isPortrait {
                HallstatClockView(
                    use24Hour: viewModel.use24HourTime,
                    timeSize: 22,
                    dateSize: 14.5,
                    palette: palette
                )
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(palette.surface)
    }

    private func topPill(label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(palette.accent)
                .padding(.horizontal, 8)
                .frame(height: 30)
                .background(palette.surfaceVariant)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
                .cornerRadius(8)
        }
    }

    private func topIcon(_ name: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name)
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(palette.textPrimary)
                .frame(width: 30, height: 30)
                .background(palette.surfaceVariant)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
                .cornerRadius(8)
        }
    }

    private func controlDrawer(maxHeight: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("CONTROLS")
                    .font(.system(size: 10, weight: .black))
                    .foregroundColor(palette.accent)
                Spacer()
                Button { viewModel.showDrawer = false } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(palette.textSecondary)
                }
            }
            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 6) {
                    drawerRow("Exit Full Screen", icon: "arrow.down.right.and.arrow.up.left") {
                        viewModel.isFullScreenMode = false
                        viewModel.showDrawer = false
                        viewModel.persistDisplayPrefs()
                    }
                    drawerRow("Units (\(viewModel.tempUnit.symbol))", icon: "thermometer") {
                        viewModel.tempUnit = viewModel.tempUnit == .fahrenheit ? .celsius : .fahrenheit
                        viewModel.persistDisplayPrefs()
                    }
                    drawerRow("Refresh Now", icon: "arrow.clockwise") {
                        viewModel.showDrawer = false
                        Task { await viewModel.refreshAll() }
                    }
                    drawerRow("Flip Orientation", icon: "rectangle.portrait.rotate") {
                        viewModel.isPortraitOverride.toggle()
                        viewModel.showDrawer = false
                        viewModel.persistDisplayPrefs()
                    }
                    drawerRow(palette.isDark ? "Light Theme" : "Dark Theme", icon: palette.isDark ? "sun.max.fill" : "moon.fill") {
                        viewModel.themeMode = palette.isDark ? .light : .dark
                        viewModel.persistDisplayPrefs()
                    }
                    drawerRow("Locations", icon: "mappin.and.ellipse") {
                        viewModel.showDrawer = false
                        viewModel.settingsTab = 0
                        viewModel.showSettings = true
                    }
                    drawerRow("Powerwall & EV", icon: "bolt.fill") {
                        viewModel.showDrawer = false
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    }
                    drawerRow("About", icon: "info.circle") {
                        viewModel.showDrawer = false
                        viewModel.showInfo = true
                    }
                    drawerRow("Settings", icon: "gearshape.fill") {
                        viewModel.showDrawer = false
                        viewModel.settingsTab = 1
                        viewModel.showSettings = true
                    }
                }
            }
        }
        .padding(12)
        .frame(width: 215)
        .frame(maxHeight: maxHeight)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(palette.border, lineWidth: 1))
        .cornerRadius(14)
    }

    private func drawerRow(_ label: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .foregroundColor(palette.accent)
                    .frame(width: 16)
                Text(label)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(palette.textPrimary)
                Spacer()
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 7)
            .background(palette.surfaceVariant)
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
            .cornerRadius(8)
        }
    }

    private func landscapeBody(totalWidth: CGFloat) -> some View {
        let sideW = max(180, (totalWidth - 20) * 0.26)
        return HStack(spacing: 10) {
            locationsPillar
                .frame(width: sideW)
            centerWeatherPillar(isPortrait: false)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            powerwallPillar(isPortrait: false)
                .frame(width: sideW)
        }
        .padding(10)
    }

    private var portraitBody: some View {
        ScrollView {
            VStack(spacing: 12) {
                centerWeatherPillar(isPortrait: true)
                compactLocationsStrip
                powerwallPillar(isPortrait: true)
            }
            .padding(12)
        }
    }

    private var locationsPillar: some View {
        VStack(spacing: 6) {
            HStack {
                Text("LOCATIONS")
                    .font(.system(size: 10.5, weight: .black))
                    .foregroundColor(palette.accent)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Edit") {
                        viewModel.settingsTab = 0
                        viewModel.showSettings = true
                    }
                }
            }
            ScrollView {
                VStack(spacing: 6) {
                    ForEach(viewModel.locations) { slot in
                        locationCard(slot)
                    }
                }
            }
        }
    }

    private var compactLocationsStrip: some View {
        VStack(spacing: 6) {
            HStack {
                Text("LOCATIONS")
                    .font(.system(size: 10.5, weight: .black))
                    .foregroundColor(palette.accent)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Edit") {
                        viewModel.settingsTab = 0
                        viewModel.showSettings = true
                    }
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(viewModel.locations) { slot in
                        let w = viewModel.weatherById[slot.id]
                        let selected = slot.id == viewModel.selectedLocationId
                        Button {
                            viewModel.onLocationTapped(slot.id)
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack(spacing: 4) {
                                    Text(slot.name)
                                        .font(.system(size: 11, weight: .bold))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                    if (w?.hazards.isEmpty == false) {
                                        Circle().fill(palette.solar).frame(width: 6, height: 6)
                                    }
                                }
                                HStack {
                                    Image(systemName: WmoWeatherCodes.sfSymbol(for: w?.weatherCode ?? 2))
                                        .foregroundColor(palette.solar)
                                        .font(.system(size: 13))
                                    Spacer()
                                    Text(w.map { viewModel.tempUnit.formatTemp($0.tempF) } ?? "--")
                                        .font(.system(size: 15, weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                }
                            }
                            .padding(8)
                            .frame(width: 116, height: 58)
                            .background(selected ? palette.accent.opacity(0.14) : palette.surface)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(selected ? palette.accent : palette.border, lineWidth: selected ? 1.5 : 1))
                            .cornerRadius(10)
                        }
                    }
                }
            }
        }
    }

    private func locationCard(_ slot: LocationSlot) -> some View {
        let w = viewModel.weatherById[slot.id]
        let selected = slot.id == viewModel.selectedLocationId
        return Button {
            viewModel.onLocationTapped(slot.id)
        } label: {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 4) {
                        Text(slot.isCurrentLocation ? "CURRENT" : slot.region.uppercased())
                            .font(.system(size: 8.5, weight: .bold))
                            .foregroundColor(selected || slot.isCurrentLocation ? palette.accent : palette.textSecondary)
                            .lineLimit(1)
                        if (w?.hazards.isEmpty == false) {
                            Circle().fill(palette.solar).frame(width: 6, height: 6)
                        }
                    }
                    Text(slot.name)
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                }
                Spacer()
                if let w {
                    VStack(alignment: .trailing, spacing: 2) {
                        HStack(spacing: 4) {
                            Image(systemName: WmoWeatherCodes.sfSymbol(for: w.weatherCode))
                                .foregroundColor(palette.solar)
                                .font(.system(size: 13))
                            Text(viewModel.tempUnit.formatTemp(w.tempF))
                                .font(.system(size: 16.5, weight: .black))
                                .foregroundColor(palette.textPrimary)
                        }
                        Text("H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                            .font(.system(size: 8.5, weight: .medium))
                            .foregroundColor(palette.textSecondary)
                    }
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 9)
            .background(selected ? palette.accent.opacity(0.14) : palette.surface)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? palette.accent : palette.border, lineWidth: selected ? 1.5 : 1))
            .cornerRadius(12)
        }
    }

    private func centerWeatherPillar(isPortrait: Bool) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                if viewModel.isFullScreenMode {
                    HallstatClockView(
                        use24Hour: viewModel.use24HourTime,
                        timeSize: 23,
                        dateSize: 14.5,
                        palette: palette,
                        spacing: 10
                    )
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, 4)
                    Rectangle().fill(palette.border).frame(height: 1)
                }

                if let loc = viewModel.activeLocation, let w = viewModel.activeWeather {
                    Button {
                        viewModel.showHazards = true
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 7) {
                                    Text(loc.name)
                                        .font(.system(size: 21, weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                    if !w.hazards.isEmpty {
                                        Text("\(w.hazards.count) \(w.hazards.count == 1 ? "Hazard" : "Hazards")")
                                            .font(.system(size: 9, weight: .bold))
                                            .foregroundColor(palette.solar)
                                            .padding(.horizontal, 7)
                                            .padding(.vertical, 2)
                                            .background(palette.solar.opacity(0.16))
                                            .clipShape(Capsule())
                                    }
                                }
                                HStack(spacing: 6) {
                                    Text("\(loc.isCurrentLocation ? "Current Location" : loc.region) | H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                                        .font(.system(size: 10.5))
                                        .foregroundColor(palette.textSecondary)
                                        .lineLimit(1)
                                    if let aqi = w.airQuality {
                                        let aqiCol = Color(hex: aqi.severity.darkHex)
                                        Text("AQI \(aqi.usAqi)")
                                            .font(.system(size: 9, weight: .heavy))
                                            .foregroundColor(aqiCol)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 1)
                                            .background(aqiCol.opacity(0.16))
                                            .overlay(Capsule().stroke(aqiCol.opacity(0.55), lineWidth: 1))
                                            .clipShape(Capsule())
                                    }
                                }
                            }
                            Spacer()
                            HStack(spacing: 8) {
                                Image(systemName: WmoWeatherCodes.sfSymbol(for: w.weatherCode))
                                    .font(.system(size: 30))
                                    .foregroundColor(palette.solar)
                                VStack(alignment: .trailing) {
                                    Text(viewModel.tempUnit.formatTemp(w.tempF))
                                        .font(.system(size: 34, weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                    Text(w.conditionLabel)
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundColor(palette.textSecondary)
                                }
                            }
                        }
                    }

                    if viewModel.metricToggles.anyEnabled {
                        metricsGrid(w, isPortrait: isPortrait)
                    }

                    Text("REST OF DAY")
                        .font(.system(size: 9.5, weight: .black))
                        .foregroundColor(palette.accent)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 4) {
                            ForEach(w.hourlyRestOfDay) { hr in
                                VStack(spacing: 2) {
                                    Text(hr.formattedTime(use24Hour: viewModel.use24HourTime))
                                        .font(.system(size: 9, weight: hr.isNow ? .black : .semibold))
                                        .foregroundColor(hr.isNow ? palette.accent : palette.textSecondary)
                                        .lineLimit(1)
                                    Image(systemName: WmoWeatherCodes.sfSymbol(for: hr.weatherCode))
                                        .foregroundColor(palette.solar)
                                        .font(.system(size: 15))
                                    Text(viewModel.tempUnit.formatTemp(hr.tempF))
                                        .font(.system(size: 13, weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                    Text(hr.precipProbPercent > 0 ? "\(hr.precipProbPercent)%" : hr.condition)
                                        .font(.system(size: 8, weight: .semibold))
                                        .foregroundColor(hr.precipProbPercent >= 25 ? palette.accent : palette.textSecondary)
                                        .lineLimit(1)
                                }
                                .padding(.vertical, 6)
                                .frame(width: 51)
                                .background(hr.isNow ? palette.accent.opacity(0.14) : palette.surfaceVariant)
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(hr.isNow ? palette.accent : palette.border, lineWidth: 1))
                                .cornerRadius(9)
                            }
                        }
                    }

                    Text("NEXT DAYS")
                        .font(.system(size: 9.5, weight: .black))
                        .foregroundColor(palette.accent)
                    if isPortrait {
                        ScrollView {
                            dailyRows(w.dailyForecast)
                        }
                        .frame(height: 122)
                    } else {
                        dailyRows(w.dailyForecast)
                    }
                } else {
                    ProgressView("Fetching live forecast...")
                        .frame(maxWidth: .infinity, minHeight: 160)
                }
            }
            .padding(12)
        }
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(palette.border, lineWidth: 1))
        .cornerRadius(14)
    }

    private func metricsGrid(_ w: LocationWeather, isPortrait: Bool) -> some View {
        let t = viewModel.metricToggles
        let sr = w.formattedSunrise(use24Hour: viewModel.use24HourTime)
        let ss = w.formattedSunset(use24Hour: viewModel.use24HourTime)
        if isPortrait {
            return AnyView(
                HStack(alignment: .top, spacing: 8) {
                    if t.showSunrise || t.showSunset {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showSunrise { metricCell("Sunrise", sr) }
                            if t.showSunset { metricCell("Sunset", ss) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showFeelsLike || t.showHumidity {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showFeelsLike { metricCell("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF)) }
                            if t.showHumidity { metricCell("Humid", "\(w.humidityPercent)%") }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showWind || t.showUv {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showWind { metricCell("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)") }
                            if t.showUv { metricCell("UV", "\(Int(w.uvIndex.rounded()))") }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(10)
                .background(palette.surfaceVariant)
                .cornerRadius(10)
            )
        }
        var items: [(String, String)] = []
        if t.showSunrise { items.append(("Sunrise", sr)) }
        if t.showFeelsLike { items.append(("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF))) }
        if t.showWind { items.append(("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)")) }
        if t.showHumidity { items.append(("Humid", "\(w.humidityPercent)%")) }
        if t.showUv { items.append(("UV", "\(Int(w.uvIndex.rounded()))")) }
        if t.showSunset { items.append(("Sunset", ss)) }
        let cols = Array(repeating: GridItem(.flexible(), spacing: 8), count: max(1, items.count))
        return AnyView(
            LazyVGrid(columns: cols, alignment: .leading, spacing: 8) {
                ForEach(items, id: \.0) { pair in
                    metricCell(pair.0, pair.1)
                }
            }
            .padding(10)
            .background(palette.surfaceVariant)
            .cornerRadius(10)
        )
    }

    private func metricCell(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label)
                .font(.system(size: 9.5, weight: .bold))
                .foregroundColor(palette.textSecondary)
                .lineLimit(1)
            Text(value)
                .font(.system(size: 12.5, weight: .heavy))
                .foregroundColor(palette.textPrimary)
                .lineLimit(1)
        }
    }

    private func dailyRows(_ days: [DailyForecastItem]) -> some View {
        let minAll = days.map(\.lowF).min() ?? 40
        let maxAll = days.map(\.highF).max() ?? 80
        let span = max(1, maxAll - minAll)
        return VStack(spacing: 5) {
            ForEach(days) { d in
                HStack(spacing: 8) {
                    Text(d.dayLabel)
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .frame(width: 44, alignment: .leading)
                    Image(systemName: WmoWeatherCodes.sfSymbol(for: d.weatherCode))
                        .foregroundColor(palette.solar)
                        .frame(width: 18)
                    Text(viewModel.tempUnit.formatTemp(d.lowF))
                        .font(.system(size: 11, weight: .medium))
                        .foregroundColor(palette.textSecondary)
                        .frame(width: 28, alignment: .trailing)
                    GeometryReader { barGeo in
                        let start = CGFloat(max(0, min(0.9, (d.lowF - minAll) / span)))
                        let width = CGFloat(max(0.08, min(1.0 - Double(start), (d.highF - d.lowF) / span)))
                        ZStack(alignment: .leading) {
                            Capsule().fill(palette.border).frame(height: 6)
                            Capsule()
                                .fill(LinearGradient(colors: [palette.house, palette.solar], startPoint: .leading, endPoint: .trailing))
                                .frame(width: barGeo.size.width * width, height: 6)
                                .offset(x: barGeo.size.width * start)
                        }
                    }
                    .frame(height: 6)
                    Text(viewModel.tempUnit.formatTemp(d.highF))
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .frame(width: 28, alignment: .trailing)
                }
                .padding(.horizontal, 9)
                .padding(.vertical, 6)
                .background(palette.surfaceVariant)
                .cornerRadius(8)
            }
        }
    }

    private func powerwallPillar(isPortrait: Bool) -> some View {
        let s = viewModel.powerwallStats
        let wc = viewModel.wallConnectorStats
        let valSize: CGFloat = isPortrait ? 24 : 20
        let evColor = wc.isCharging ? palette.ev : (wc.vehicleConnected ? palette.solar : palette.textSecondary)
        let effV = s.voltageV ?? wc.gridVoltageV
        let effHz = s.frequencyHz ?? wc.gridHz
        let footer = (effV != nil && effHz != nil) ? String(format: "%.0fV %.0fHz", effV!, effHz!) : s.sourceLabel

        return VStack(spacing: 6) {
            HStack {
                Text("POWERWALL")
                    .font(.system(size: 10.5, weight: .black))
                    .foregroundColor(palette.accent)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Setup") {
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    }
                }
            }

            VStack(alignment: .leading, spacing: 5) {
                HStack {
                    HStack(spacing: 6) {
                        Image(systemName: s.batteryFlowKw < -0.05 ? "battery.100.bolt" : "battery.100")
                            .foregroundColor(palette.battery)
                        Text("\(Int(s.batteryPercent.rounded()))%")
                            .font(.system(size: 22, weight: .black))
                            .foregroundColor(palette.textPrimary)
                        Text("Res \(Int(s.backupReservePercent.rounded()))%")
                            .font(.system(size: 9))
                            .foregroundColor(palette.textSecondary)
                    }
                    Spacer()
                    Text(s.gridStatusLabel)
                        .font(.system(size: 8.5, weight: .bold))
                        .foregroundColor(s.gridConnected ? palette.battery : palette.danger)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background((s.gridConnected ? palette.battery : palette.danger).opacity(0.14))
                        .clipShape(Capsule())
                }
                GeometryReader { barGeo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(palette.surfaceVariant).frame(height: 7)
                        Capsule()
                            .fill(palette.battery)
                            .frame(width: barGeo.size.width * CGFloat(max(0, min(1, s.batteryPercent / 100))), height: 7)
                    }
                }
                .frame(height: 7)
                Text(s.errorMessage ?? s.activitySummary)
                    .font(.system(size: 9.5, weight: .semibold))
                    .foregroundColor(s.errorMessage != nil ? palette.danger : palette.textPrimary)
                    .lineLimit(1)
            }
            .padding(9)
            .background(palette.surface)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(palette.border, lineWidth: 1))
            .cornerRadius(12)

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6)], spacing: 6) {
                flowTile("SOLAR", icon: "sun.max.fill", sub: s.solarPowerKw > 0.05 ? "Gen" : "Idle", val: String(format: "%.2f", s.solarPowerKw), unit: "kW", color: palette.solar, valSize: valSize, isPortrait: isPortrait)
                flowTile("BATTERY", icon: "bolt.fill", sub: s.batteryFlowKw < -0.05 ? "Charging" : (s.batteryFlowKw > 0.05 ? "Discharging" : "Standby"), val: String(format: "%.2f", abs(s.batteryFlowKw)), unit: "kW", color: palette.battery, valSize: valSize, isPortrait: isPortrait)
                flowTile("HOUSE", icon: "house.fill", sub: "Pulling", val: String(format: "%.2f", s.houseLoadKw), unit: "kW", color: palette.house, valSize: valSize, isPortrait: isPortrait)
                flowTile("GRID", icon: "bolt.horizontal.fill", sub: s.gridFlowKw > 0.05 ? "Pulling" : (s.gridFlowKw < -0.05 ? "Exporting" : "Balanced"), val: String(format: "%.2f", abs(s.gridFlowKw)), unit: "kW", color: palette.grid, valSize: valSize, isPortrait: isPortrait)
                if viewModel.powerwallConfig.showWallCharger {
                    flowTile("CAR", icon: "ev.charger.fill", sub: wc.statusLabel, val: String(format: "%.2f", wc.powerKw), unit: "kW", color: evColor, valSize: valSize, isPortrait: isPortrait)
                }
                selfTile(percent: s.selfPoweredPercent, footer: footer, valSize: valSize, isPortrait: isPortrait)
            }
        }
    }

    private func flowTile(_ title: String, icon: String, sub: String, val: String, unit: String, color: Color, valSize: CGFloat, isPortrait: Bool) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text(title)
                        .font(.system(size: isPortrait ? 9.5 : 8.5, weight: .black))
                        .foregroundColor(color)
                    Spacer()
                    Image(systemName: icon)
                        .font(.system(size: 12))
                        .foregroundColor(color)
                }
                Text(sub)
                    .font(.system(size: isPortrait ? 9.5 : 8.5, weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
            }
            HStack(alignment: .lastTextBaseline, spacing: 2) {
                Spacer()
                Text(val)
                    .font(.system(size: valSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.textPrimary)
                Text(unit)
                    .font(.system(size: isPortrait ? 9.5 : 8.5, weight: .bold))
                    .foregroundColor(palette.textSecondary)
            }
        }
        .padding(.horizontal, 9)
        .padding(.vertical, 8)
        .frame(minHeight: isPortrait ? 90 : 78)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.border, lineWidth: 1))
        .cornerRadius(11)
    }

    private func selfTile(percent: Int, footer: String, valSize: CGFloat, isPortrait: Bool) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text("SELF")
                        .font(.system(size: isPortrait ? 9.5 : 8.5, weight: .black))
                        .foregroundColor(palette.battery)
                    Spacer()
                    Image(systemName: "shield.fill")
                        .font(.system(size: 12))
                        .foregroundColor(palette.battery)
                }
                GeometryReader { barGeo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(palette.surfaceVariant).frame(height: 4)
                        Capsule()
                            .fill(palette.battery)
                            .frame(width: barGeo.size.width * CGFloat(max(0, min(100, percent))) / 100, height: 4)
                    }
                }
                .frame(height: 4)
                Text(footer)
                    .font(.system(size: isPortrait ? 8.5 : 8, design: .monospaced))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
            }
            HStack(alignment: .lastTextBaseline) {
                Spacer()
                Text("\(percent)%")
                    .font(.system(size: valSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.battery)
            }
        }
        .padding(.horizontal, 9)
        .padding(.vertical, 8)
        .frame(minHeight: isPortrait ? 90 : 78)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.border, lineWidth: 1))
        .cornerRadius(11)
    }

    private func headerPill(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 10, weight: .bold))
                .foregroundColor(palette.textPrimary)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(palette.pillBg)
                .overlay(RoundedRectangle(cornerRadius: 7).stroke(palette.pillBorder, lineWidth: 1))
                .cornerRadius(7)
        }
    }
}

/// Minute-accurate clock that re-renders only itself, using cached formatters.
struct HallstatClockView: View {
    let use24Hour: Bool
    let timeSize: CGFloat
    let dateSize: CGFloat
    let palette: HallstatPalette
    var spacing: CGFloat = 8

    private static let time12Formatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "h:mm a"
        return f
    }()

    private static let time24Formatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f
    }()

    private static let dateFormatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "EEE, MMM d"
        return f
    }()

    var body: some View {
        TimelineView(.everyMinute) { context in
            HStack(spacing: spacing) {
                Text((use24Hour ? Self.time24Formatter : Self.time12Formatter).string(from: context.date))
                    .font(.system(size: timeSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.textPrimary)
                Text(Self.dateFormatter.string(from: context.date))
                    .font(.system(size: dateSize, weight: .semibold))
                    .foregroundColor(palette.textSecondary)
            }
        }
    }
}
