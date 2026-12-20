import SwiftUI
#if os(iOS)
import UIKit
#endif

public struct HallstatPalette {
    public let isDark: Bool
    public let isBlack: Bool

    public init(isDark: Bool, isBlack: Bool = false) {
        self.isDark = isDark || isBlack
        self.isBlack = isBlack
    }

    public var colorScheme: ColorScheme { isDark ? .dark : .light }
    public var background: Color {
        if isBlack { return Color.black }
        return isDark ? Color(hex: 0x101216) : Color(hex: 0xF6F1E8)
    }
    public var surface: Color {
        if isBlack { return Color.black }
        return isDark ? Color(hex: 0x191C23) : Color(hex: 0xFFFDF9)
    }
    public var surfaceVariant: Color {
        if isBlack { return Color(hex: 0x0D1016) }
        return isDark ? Color(hex: 0x222631) : Color(hex: 0xECE5D9)
    }
    public var border: Color {
        if isBlack { return Color(hex: 0x222631) }
        return isDark ? Color(hex: 0x2E3342) : Color(hex: 0xDCD4C6)
    }
    public var textPrimary: Color { isDark ? Color(hex: 0xF1F3F8) : Color(hex: 0x1E1A16) }
    public var textSecondary: Color { isDark ? Color(hex: 0x9EA3B2) : Color(hex: 0x6B6358) }
    public var accent: Color { isDark ? Color(hex: 0x60A5FA) : Color(hex: 0x2E6BD9) }
    public var tabSelectedBg: Color { Color(hex: 0x2563EB) }
    public var solar: Color { isDark ? Color(hex: 0xFBBF24) : Color(hex: 0xD97706) }
    public var battery: Color { isDark ? Color(hex: 0x10B981) : Color(hex: 0x059669) }
    public var house: Color { isDark ? Color(hex: 0x38BDF8) : Color(hex: 0x0284C7) }
    public var grid: Color { isDark ? Color(hex: 0xC084FC) : Color(hex: 0x7E22CE) }
    public var ev: Color { isDark ? Color(hex: 0x2DD4BF) : Color(hex: 0x0D9488) }
    public var danger: Color { Color(hex: 0xEF4444) }
    public var pillBg: Color {
        if isBlack { return Color(hex: 0x181D27) }
        return isDark ? Color(hex: 0x2B3242) : Color(hex: 0xE7DFD1)
    }
    public var pillBorder: Color {
        if isBlack { return Color(hex: 0x3B4559) }
        return isDark ? Color(hex: 0x475569) : Color(hex: 0xC5B9A5)
    }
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
    @State private var ignoredSafeEdges: Edge.Set = .bottom
    @State private var islandSide: Edge? = nil

    private let isPhoneIdiom: Bool = {
        #if os(iOS)
        return UIDevice.current.userInterfaceIdiom == .phone
        #else
        return false
        #endif
    }()

    public init(viewModel: HallstatViewModel) {
        self.viewModel = viewModel
    }

    private var palette: HallstatPalette {
        switch viewModel.themeMode {
        case .dark:
            return HallstatPalette(isDark: true, isBlack: false)
        case .black:
            return HallstatPalette(isDark: true, isBlack: true)
        case .light:
            return HallstatPalette(isDark: false, isBlack: false)
        case .system:
            return HallstatPalette(isDark: systemScheme == .dark, isBlack: false)
        }
    }

    private var fontScale: CGFloat {
        CGFloat(min(200, max(100, viewModel.fontScalePercent))) / 100.0
    }

    private func fs(_ phone: CGFloat, pad: CGFloat? = nil, maxScale: CGFloat = 2.0) -> CGFloat {
        let base = isPhoneIdiom ? phone : (pad ?? (phone * 1.18))
        return base * min(fontScale, maxScale)
    }

    private func syncSafeAreaEdges() {
        #if os(iOS)
        guard isPhoneIdiom else {
            ignoredSafeEdges = .bottom
            islandSide = nil
            return
        }
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let activeScene = scenes.first(where: { $0.activationState == .foregroundActive }) ?? scenes.first
        switch activeScene?.interfaceOrientation {
        case .landscapeRight:
            // Home indicator on right -> Dynamic Island (physical top) is on leading edge; preserve leading!
            ignoredSafeEdges = [.trailing, .bottom]
            islandSide = .leading
        case .landscapeLeft:
            // Home indicator on left -> Dynamic Island (physical top) is on trailing edge; preserve trailing!
            ignoredSafeEdges = [.leading, .bottom]
            islandSide = .trailing
        case .portrait:
            // Dynamic Island is at top; preserve top!
            ignoredSafeEdges = .bottom
            islandSide = .top
        default:
            ignoredSafeEdges = .bottom
            islandSide = nil
        }
        #endif
    }

    private func cycleTheme() {
        switch viewModel.themeMode {
        case .dark: viewModel.themeMode = .black
        case .black: viewModel.themeMode = .light
        case .light: viewModel.themeMode = .dark
        case .system: viewModel.themeMode = .black
        }
        viewModel.persistDisplayPrefs()
    }

    private var themeToggleIcon: String {
        switch viewModel.themeMode {
        case .dark: return "moon.stars.fill"
        case .black: return "sun.max.fill"
        case .light: return "moon.fill"
        case .system: return palette.isDark ? "moon.stars.fill" : "moon.fill"
        }
    }

    private var nextThemeLabel: String {
        switch viewModel.themeMode {
        case .dark: return "Black Theme (OLED)"
        case .black: return "Light Theme"
        case .light: return "Dark Theme"
        case .system: return "Black Theme (OLED)"
        }
    }

    public var body: some View {
        ZStack {
            palette.background.ignoresSafeArea()

            GeometryReader { geo in
                let isPortrait = viewModel.isPortraitOverride || geo.size.height > geo.size.width
                let leadPad: CGFloat = isPhoneIdiom ? (islandSide == .leading ? 2 : 8) : 10
                let trailPad: CGFloat = isPhoneIdiom ? (islandSide == .trailing ? 2 : 8) : 10
                let bottomPad: CGFloat = isPhoneIdiom ? 6 : 10
                let usableWidth = max(280, geo.size.width - leadPad - trailPad)

                ZStack(alignment: .topTrailing) {
                    VStack(spacing: 0) {
                        if !viewModel.isFullScreenMode {
                            topBar(
                                isPortrait: isPortrait,
                                availableWidth: usableWidth,
                                leadPad: leadPad,
                                trailPad: trailPad
                            )
                            Rectangle().fill(palette.border).frame(height: 1)
                        }

                        if isPortrait {
                            portraitBody(
                                leadPad: leadPad,
                                trailPad: trailPad,
                                bottomPad: max(bottomPad, 10)
                            )
                        } else {
                            landscapeBody(
                                usableWidth: usableWidth,
                                topPad: 6,
                                leadPad: leadPad,
                                trailPad: trailPad,
                                bottomPad: bottomPad
                            )
                        }
                    }

                    if viewModel.isFullScreenMode {
                        if viewModel.showDrawer {
                            Color.black.opacity(0.45)
                                .ignoresSafeArea()
                                .onTapGesture { viewModel.showDrawer = false }
                            controlDrawer(maxHeight: max(180, geo.size.height - 16))
                                .padding(.top, 6)
                                .padding(.trailing, trailPad)
                        } else {
                            Button {
                                viewModel.showDrawer = true
                            } label: {
                                Image(systemName: "line.3.horizontal")
                                    .font(.system(size: isPhoneIdiom ? 13 : 15, weight: .bold))
                                    .foregroundColor(palette.textPrimary)
                                    .frame(width: isPhoneIdiom ? 28 : 32, height: isPhoneIdiom ? 24 : 28)
                                    .background(palette.surface.opacity(0.92))
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
                                    .cornerRadius(8)
                            }
                            .padding(.top, 6)
                            .padding(.trailing, trailPad)
                        }
                    }
                }
            }
            .ignoresSafeArea(.container, edges: ignoredSafeEdges)
        }
        .preferredColorScheme(palette.colorScheme)
        .sheet(isPresented: $viewModel.showSettings) {
            HallstatSettingsSheet(viewModel: viewModel, palette: palette)
                .preferredColorScheme(palette.colorScheme)
        }
        .sheet(isPresented: $viewModel.showInfo) {
            HallstatInfoSheet(palette: palette)
                .preferredColorScheme(palette.colorScheme)
        }
        .sheet(isPresented: $viewModel.showHazards) {
            HallstatHazardsSheet(
                location: viewModel.activeLocation,
                weather: viewModel.activeWeather,
                palette: palette
            )
            .preferredColorScheme(palette.colorScheme)
        }
        .onAppear {
            syncSafeAreaEdges()
            viewModel.start()
        }
        #if os(iOS)
        .onReceive(NotificationCenter.default.publisher(for: UIDevice.orientationDidChangeNotification)) { _ in
            DispatchQueue.main.async {
                syncSafeAreaEdges()
            }
        }
        #endif
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                syncSafeAreaEdges()
                viewModel.start()
            } else if phase == .background {
                viewModel.stopPolling()
            }
        }
    }

    // MARK: - Top Bar (Non-Fullscreen)

    private func topBar(
        isPortrait: Bool,
        availableWidth: CGFloat,
        leadPad: CGFloat,
        trailPad: CGFloat
    ) -> some View {
        let compact = isPortrait || availableWidth < 640
        let btnSize: CGFloat = compact ? 27 : 30
        let btnGap: CGFloat = compact ? 3.5 : 5

        return VStack(spacing: compact ? 3 : 4) {
            HStack(spacing: compact ? 5 : 8) {
                HStack(spacing: compact ? 5 : 8) {
                    Text("Hallstat")
                        .font(.system(size: compact ? 16 : 19, weight: .black))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)

                    Button {
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    } label: {
                        let modeColor = viewModel.powerwallStats.errorMessage != nil
                            ? palette.danger
                            : (viewModel.powerwallConfig.mode == .demo ? palette.solar : palette.battery)
                        HStack(spacing: 3.5) {
                            Circle().fill(modeColor).frame(width: 5.5, height: 5.5)
                            Text(viewModel.powerwallStats.errorMessage != nil ? "OFFLINE" : viewModel.powerwallConfig.mode.badgeLabel)
                                .font(.system(size: compact ? 8.5 : 9.5, weight: .bold))
                                .foregroundColor(modeColor)
                                .lineLimit(1)
                        }
                        .padding(.horizontal, compact ? 6 : 8)
                        .padding(.vertical, 3)
                        .background(modeColor.opacity(0.14))
                        .overlay(Capsule().stroke(modeColor.opacity(0.5), lineWidth: 1))
                        .clipShape(Capsule())
                    }
                    .fixedSize(horizontal: true, vertical: false)
                }

                Spacer(minLength: 4)

                if !isPortrait && availableWidth >= 520 {
                    HallstatClockView(
                        use24Hour: viewModel.use24HourTime,
                        timeSize: compact ? 17 : 21,
                        dateSize: compact ? 12 : 14,
                        palette: palette,
                        spacing: compact ? 6 : 8
                    )
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                    Spacer(minLength: 4)
                }

                HStack(spacing: btnGap) {
                    topPill(label: viewModel.tempUnit.symbol, size: btnSize, compact: compact) {
                        viewModel.tempUnit = viewModel.tempUnit == .fahrenheit ? .celsius : .fahrenheit
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("arrow.clockwise", size: btnSize) {
                        Task { await viewModel.refreshAll() }
                    }
                    topIcon("rectangle.portrait.rotate", size: btnSize) {
                        viewModel.isPortraitOverride.toggle()
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("arrow.up.left.and.arrow.down.right", size: btnSize) {
                        viewModel.isFullScreenMode = true
                        viewModel.persistDisplayPrefs()
                    }
                    topIcon("info.circle", size: btnSize) { viewModel.showInfo = true }
                    topIcon(themeToggleIcon, size: btnSize) {
                        cycleTheme()
                    }
                    topIcon("gearshape.fill", size: btnSize) {
                        viewModel.settingsTab = 1
                        viewModel.showSettings = true
                    }
                }
                .fixedSize(horizontal: true, vertical: false)
            }

            if isPortrait || availableWidth < 520 {
                HallstatClockView(
                    use24Hour: viewModel.use24HourTime,
                    timeSize: 20,
                    dateSize: 13.5,
                    palette: palette
                )
            }
        }
        .padding(.top, compact ? 5 : 6)
        .padding(.leading, leadPad)
        .padding(.trailing, trailPad)
        .padding(.bottom, compact ? 6 : 7)
        .background(palette.surface)
    }

    private func topPill(label: String, size: CGFloat, compact: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: compact ? 10.5 : 11.5, weight: .heavy))
                .foregroundColor(palette.accent)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
                .padding(.horizontal, compact ? 7 : 9)
                .frame(minWidth: compact ? 31 : 36, minHeight: size, maxHeight: size)
                .background(palette.surfaceVariant)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
                .cornerRadius(8)
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    private func topIcon(_ name: String, size: CGFloat, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name)
                .font(.system(size: size <= 27 ? 12 : 13, weight: .semibold))
                .foregroundColor(palette.textPrimary)
                .frame(width: size, height: size)
                .background(palette.surfaceVariant)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(palette.border, lineWidth: 1))
                .cornerRadius(8)
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    // MARK: - Full-Screen Control Drawer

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
                    drawerRow(nextThemeLabel, icon: themeToggleIcon) {
                        cycleTheme()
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
        .frame(width: 218)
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

    // MARK: - Landscape & Portrait Layouts

    private func landscapeBody(
        usableWidth: CGFloat,
        topPad: CGFloat,
        leadPad: CGFloat,
        trailPad: CGFloat,
        bottomPad: CGFloat
    ) -> some View {
        let colSpacing: CGFloat = isPhoneIdiom ? 7 : 10
        let sideFraction: CGFloat = isPhoneIdiom ? 0.268 : 0.275
        let sideW = max(isPhoneIdiom ? 172 : 230, (usableWidth - colSpacing * 2) * sideFraction)
        return HStack(alignment: .top, spacing: colSpacing) {
            locationsPillar
                .frame(width: sideW)
                .frame(maxHeight: .infinity, alignment: .top)
            centerWeatherPillar(isPortrait: false)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            powerwallPillar(isPortrait: false)
                .frame(width: sideW)
                .frame(maxHeight: .infinity, alignment: .top)
        }
        .padding(.top, topPad)
        .padding(.leading, leadPad)
        .padding(.trailing, trailPad)
        .padding(.bottom, bottomPad)
    }

    private func portraitBody(
        leadPad: CGFloat,
        trailPad: CGFloat,
        bottomPad: CGFloat
    ) -> some View {
        ScrollView {
            VStack(spacing: 10) {
                centerWeatherPillar(isPortrait: true)
                compactLocationsStrip
                powerwallPillar(isPortrait: true)
            }
            .padding(.top, 8)
            .padding(.leading, leadPad)
            .padding(.trailing, trailPad)
            .padding(.bottom, bottomPad)
        }
    }

    // MARK: - Left Pillar: Locations

    private var pillarHeaderHeight: CGFloat {
        viewModel.isFullScreenMode ? (isPhoneIdiom ? 24 : 28) : (isPhoneIdiom ? 20 : 24)
    }

    private var locationsPillar: some View {
        VStack(alignment: .leading, spacing: isPhoneIdiom ? 5 : 7) {
            HStack {
                Text("LOCATIONS")
                    .font(.system(size: fs(9.5, pad: 11, maxScale: 1.35), weight: .black))
                    .foregroundColor(palette.accent)
                    .lineLimit(1)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Edit") {
                        viewModel.settingsTab = 0
                        viewModel.showSettings = true
                    }
                }
            }
            .frame(minHeight: pillarHeaderHeight)

            GeometryReader { colGeo in
                let spacing: CGFloat = isPhoneIdiom ? 5 : 8
                let count = max(1, viewModel.locations.count)
                let naturalH = (colGeo.size.height - spacing * CGFloat(count - 1)) / CGFloat(count)
                let minCardH: CGFloat = (isPhoneIdiom ? 44 : 64) * min(fontScale, 1.55)
                let maxCardH: CGFloat = isPhoneIdiom ? 120 * fontScale : 220 * fontScale
                let targetH = min(maxCardH, max(minCardH, naturalH))
                let totalNeeded = targetH * CGFloat(count) + spacing * CGFloat(count - 1)
                let needsScroll = totalNeeded > colGeo.size.height + 1

                if needsScroll {
                    ScrollView(.vertical, showsIndicators: false) {
                        VStack(spacing: spacing) {
                            ForEach(viewModel.locations) { slot in
                                locationCard(slot, height: targetH)
                            }
                        }
                    }
                } else {
                    VStack(spacing: spacing) {
                        ForEach(viewModel.locations) { slot in
                            locationCard(slot, height: targetH)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                }
            }
        }
    }

    private var compactLocationsStrip: some View {
        VStack(spacing: 6) {
            HStack {
                Text("LOCATIONS")
                    .font(.system(size: fs(9.5, pad: 11, maxScale: 1.35), weight: .black))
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
                HStack(spacing: 7) {
                    ForEach(viewModel.locations) { slot in
                        let w = viewModel.weatherById[slot.id]
                        let selected = slot.id == viewModel.selectedLocationId
                        Button {
                            viewModel.onLocationTapped(slot.id)
                        } label: {
                            VStack(alignment: .leading, spacing: 5) {
                                HStack(spacing: 4) {
                                    Text(slot.name)
                                        .font(.system(size: fs(10.5, pad: 12, maxScale: 1.5), weight: .bold))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.8)
                                    if w?.hazards.isEmpty == false {
                                        Circle().fill(palette.solar).frame(width: 6, height: 6)
                                    }
                                }
                                HStack {
                                    Image(systemName: WmoWeatherCodes.sfSymbol(for: w?.weatherCode ?? 2))
                                        .foregroundColor(palette.solar)
                                        .font(.system(size: fs(12.5, pad: 14, maxScale: 1.4)))
                                    Spacer(minLength: 4)
                                    Text(w.map { viewModel.tempUnit.formatTemp($0.tempF) } ?? "--")
                                        .font(.system(size: fs(14, pad: 16, maxScale: 1.5), weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .fixedSize(horizontal: true, vertical: false)
                                }
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 6)
                            .frame(
                                width: (isPhoneIdiom ? 112 : 136) * min(fontScale, 1.4),
                                height: (isPhoneIdiom ? 56 : 66) * min(fontScale, 1.45)
                            )
                            .background(selected ? palette.accent.opacity(0.14) : palette.surface)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(selected ? palette.accent : palette.border, lineWidth: selected ? 1.5 : 1))
                            .cornerRadius(10)
                        }
                    }
                }
            }
        }
    }

    private func locationCard(_ slot: LocationSlot, height: CGFloat) -> some View {
        let w = viewModel.weatherById[slot.id]
        let selected = slot.id == viewModel.selectedLocationId
        let tagLabel = slot.isCurrentLocation
            ? "CURRENT"
            : slot.region.split(separator: ",").first.map { String($0).uppercased() } ?? slot.region.uppercased()

        return Button {
            viewModel.onLocationTapped(slot.id)
        } label: {
            HStack(spacing: 6) {
                VStack(alignment: .leading, spacing: isPhoneIdiom ? 2 : 4) {
                    HStack(spacing: 4) {
                        Text(tagLabel)
                            .font(.system(size: fs(7.5, pad: 9.5, maxScale: 1.4), weight: .bold))
                            .foregroundColor(selected || slot.isCurrentLocation ? palette.accent : palette.textSecondary)
                            .lineLimit(1)
                        if w?.hazards.isEmpty == false {
                            Circle().fill(palette.solar).frame(width: 6, height: 6)
                        }
                    }
                    Text(slot.name)
                        .font(.system(size: fs(11.5, pad: 15.5, maxScale: 1.6), weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
                Spacer(minLength: 4)
                if let w {
                    VStack(alignment: .trailing, spacing: isPhoneIdiom ? 1.5 : 3) {
                        HStack(spacing: 3.5) {
                            Image(systemName: WmoWeatherCodes.sfSymbol(for: w.weatherCode))
                                .foregroundColor(palette.solar)
                                .font(.system(size: fs(11.5, pad: 15, maxScale: 1.45)))
                            Text(viewModel.tempUnit.formatTemp(w.tempF))
                                .font(.system(size: fs(14.5, pad: 20, maxScale: 1.55), weight: .black))
                                .foregroundColor(palette.textPrimary)
                                .lineLimit(1)
                                .fixedSize(horizontal: true, vertical: false)
                        }
                        Text("H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                            .font(.system(size: fs(7.5, pad: 10, maxScale: 1.4), weight: .semibold))
                            .foregroundColor(palette.textSecondary)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                }
            }
            .padding(.horizontal, isPhoneIdiom ? 8 : 12)
            .padding(.vertical, isPhoneIdiom ? 5 : 8)
            .frame(maxWidth: .infinity, minHeight: height, maxHeight: height)
            .background(selected ? palette.accent.opacity(0.14) : palette.surface)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? palette.accent : palette.border, lineWidth: selected ? 1.5 : 1))
            .cornerRadius(12)
        }
    }

    // MARK: - Center Pillar: Weather

    private func centerWeatherPillar(isPortrait: Bool) -> some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: isPhoneIdiom ? 7 : 10) {
                if viewModel.isFullScreenMode {
                    HallstatClockView(
                        use24Hour: viewModel.use24HourTime,
                        timeSize: fs(18, pad: 23, maxScale: 1.5),
                        dateSize: fs(11.5, pad: 14.5, maxScale: 1.5),
                        palette: palette,
                        spacing: 8
                    )
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, 2)
                    Rectangle().fill(palette.border).frame(height: 1)
                }

                if let loc = viewModel.activeLocation, let w = viewModel.activeWeather {
                    Button {
                        viewModel.showHazards = true
                    } label: {
                        HStack(alignment: .center, spacing: 8) {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text(loc.name)
                                        .font(.system(size: fs(17.5, pad: 22, maxScale: 1.6), weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.72)
                                    if !w.hazards.isEmpty {
                                        Text("\(w.hazards.count) \(w.hazards.count == 1 ? "Hazard" : "Hazards")")
                                            .font(.system(size: fs(8, pad: 9.5, maxScale: 1.35), weight: .bold))
                                            .foregroundColor(palette.solar)
                                            .lineLimit(1)
                                            .fixedSize(horizontal: true, vertical: false)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(palette.solar.opacity(0.16))
                                            .clipShape(Capsule())
                                    }
                                }
                                HStack(spacing: 5) {
                                    Text("\(loc.isCurrentLocation ? "Current Location" : loc.region) | H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                                        .font(.system(size: fs(9.5, pad: 11, maxScale: 1.45)))
                                        .foregroundColor(palette.textSecondary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.78)
                                    if let aqi = w.airQuality {
                                        let aqiCol = Color(hex: aqi.severity.darkHex)
                                        Text("AQI \(aqi.usAqi)")
                                            .font(.system(size: fs(8, pad: 9.5, maxScale: 1.35), weight: .heavy))
                                            .foregroundColor(aqiCol)
                                            .lineLimit(1)
                                            .fixedSize(horizontal: true, vertical: false)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 1)
                                            .background(aqiCol.opacity(0.16))
                                            .overlay(Capsule().stroke(aqiCol.opacity(0.55), lineWidth: 1))
                                            .clipShape(Capsule())
                                    }
                                }
                            }
                            Spacer(minLength: 4)
                            HStack(spacing: 6) {
                                Image(systemName: WmoWeatherCodes.sfSymbol(for: w.weatherCode))
                                    .font(.system(size: fs(23, pad: 32, maxScale: 1.45)))
                                    .foregroundColor(palette.solar)
                                VStack(alignment: .trailing, spacing: 1) {
                                    Text(viewModel.tempUnit.formatTemp(w.tempF))
                                        .font(.system(size: fs(27, pad: 36, maxScale: 1.5), weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .fixedSize(horizontal: true, vertical: false)
                                    Text(w.conditionLabel)
                                        .font(.system(size: fs(9, pad: 10.5, maxScale: 1.4), weight: .semibold))
                                        .foregroundColor(palette.textSecondary)
                                        .lineLimit(1)
                                        .fixedSize(horizontal: true, vertical: false)
                                }
                            }
                        }
                    }

                    if viewModel.metricToggles.anyEnabled {
                        metricsGrid(w, isPortrait: isPortrait)
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        Text("REST OF DAY")
                            .font(.system(size: fs(8.5, pad: 9.5, maxScale: 1.35), weight: .black))
                            .foregroundColor(palette.accent)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: isPhoneIdiom ? 3.5 : 4.5) {
                                ForEach(w.hourlyRestOfDay) { hr in
                                    VStack(spacing: isPhoneIdiom ? 1.5 : 2.5) {
                                        Text(hr.formattedTime(use24Hour: viewModel.use24HourTime))
                                            .font(.system(size: fs(8, pad: 9.5, maxScale: 1.5), weight: hr.isNow ? .black : .semibold))
                                            .foregroundColor(hr.isNow ? palette.accent : palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.8)
                                        Image(systemName: WmoWeatherCodes.sfSymbol(for: hr.weatherCode))
                                            .foregroundColor(palette.solar)
                                            .font(.system(size: fs(13, pad: 15.5, maxScale: 1.45)))
                                        Text(viewModel.tempUnit.formatTemp(hr.tempF))
                                            .font(.system(size: fs(11.5, pad: 13.5, maxScale: 1.55), weight: .black))
                                            .foregroundColor(palette.textPrimary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.8)
                                        Text(hr.precipProbPercent > 0 ? "\(hr.precipProbPercent)%" : hr.condition)
                                            .font(.system(size: fs(7.5, pad: 8.5, maxScale: 1.45), weight: .semibold))
                                            .foregroundColor(hr.precipProbPercent >= 25 ? palette.accent : palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                    }
                                    .padding(.vertical, isPhoneIdiom ? 4.5 : 6)
                                    .padding(.horizontal, 2)
                                    .frame(width: (isPhoneIdiom ? 44 : 53) * min(fontScale, 1.6))
                                    .background(hr.isNow ? palette.accent.opacity(0.14) : palette.surfaceVariant)
                                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(hr.isNow ? palette.accent : palette.border, lineWidth: 1))
                                    .cornerRadius(8)
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        Text("NEXT DAYS")
                            .font(.system(size: fs(8.5, pad: 9.5, maxScale: 1.35), weight: .black))
                            .foregroundColor(palette.accent)
                        if isPortrait {
                            ScrollView {
                                dailyRows(w.dailyForecast)
                            }
                            .frame(height: 122 * min(fontScale, 1.45))
                        } else {
                            dailyRows(w.dailyForecast)
                        }
                    }
                } else {
                    ProgressView("Fetching live forecast...")
                        .frame(maxWidth: .infinity, minHeight: 160)
                }
            }
            .padding(isPhoneIdiom ? 9 : 12)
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
                        VStack(alignment: .leading, spacing: 5) {
                            if t.showSunrise { metricCell("Sunrise", sr) }
                            if t.showSunset { metricCell("Sunset", ss) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showFeelsLike || t.showHumidity {
                        VStack(alignment: .leading, spacing: 5) {
                            if t.showFeelsLike { metricCell("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF)) }
                            if t.showHumidity { metricCell("Humid", "\(w.humidityPercent)%") }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showWind || t.showUv {
                        VStack(alignment: .leading, spacing: 5) {
                            if t.showWind { metricCell("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)") }
                            if t.showUv { metricCell("UV", "\(Int(w.uvIndex.rounded()))") }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(.horizontal, 9)
                .padding(.vertical, 7)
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

        if fontScale <= 1.25 || items.count <= 3 {
            return AnyView(
                HStack(alignment: .top, spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.0) { idx, pair in
                        metricCell(pair.0, pair.1)
                        if idx < items.count - 1 {
                            Spacer(minLength: 4)
                        }
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 10)
                .padding(.vertical, isPhoneIdiom ? 6 : 8)
                .background(palette.surfaceVariant)
                .cornerRadius(10)
            )
        } else {
            let colCount = min(3, max(1, items.count))
            let cols = Array(repeating: GridItem(.flexible(), spacing: 8), count: colCount)
            return AnyView(
                LazyVGrid(columns: cols, alignment: .leading, spacing: 6) {
                    ForEach(items, id: \.0) { pair in
                        metricCell(pair.0, pair.1)
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 10)
                .padding(.vertical, isPhoneIdiom ? 6 : 8)
                .background(palette.surfaceVariant)
                .cornerRadius(10)
            )
        }
    }

    private func metricCell(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label)
                .font(.system(size: fs(8, pad: 9.5, maxScale: 1.55), weight: .bold))
                .foregroundColor(palette.textSecondary)
                .lineLimit(1)
            Text(value)
                .font(.system(size: fs(10, pad: 12.5, maxScale: 1.6), weight: .heavy))
                .foregroundColor(palette.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
    }

    private func dailyRows(_ days: [DailyForecastItem]) -> some View {
        let minAll = days.map(\.lowF).min() ?? 40
        let maxAll = days.map(\.highF).max() ?? 80
        let span = max(1, maxAll - minAll)
        return VStack(spacing: isPhoneIdiom ? 4 : 6) {
            ForEach(days) { d in
                HStack(spacing: isPhoneIdiom ? 6 : 8) {
                    Text(d.dayLabel)
                        .font(.system(size: fs(10.5, pad: 12, maxScale: 1.55), weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                        .frame(width: (isPhoneIdiom ? 34 : 44) * min(fontScale, 1.45), alignment: .leading)
                    Image(systemName: WmoWeatherCodes.sfSymbol(for: d.weatherCode))
                        .font(.system(size: fs(12, pad: 14.5, maxScale: 1.4)))
                        .foregroundColor(palette.solar)
                        .frame(width: (isPhoneIdiom ? 16 : 20) * min(fontScale, 1.35))
                    Text(viewModel.tempUnit.formatTemp(d.lowF))
                        .font(.system(size: fs(10, pad: 11.5, maxScale: 1.5), weight: .semibold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(width: (isPhoneIdiom ? 28 : 34) * min(fontScale, 1.45), alignment: .trailing)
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
                        .font(.system(size: fs(10.5, pad: 12, maxScale: 1.5), weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(width: (isPhoneIdiom ? 28 : 34) * min(fontScale, 1.45), alignment: .trailing)
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 10)
                .padding(.vertical, isPhoneIdiom ? 4.5 : 7)
                .background(palette.surfaceVariant)
                .cornerRadius(8)
            }
        }
    }

    // MARK: - Right Pillar: Powerwall & Wall Connector

    private func powerwallPillar(isPortrait: Bool) -> some View {
        let s = viewModel.powerwallStats
        let wc = viewModel.wallConnectorStats
        let valSize: CGFloat = isPortrait
            ? fs(21, pad: 26, maxScale: 1.6)
            : fs(16.5, pad: 23, maxScale: 1.6)
        let evColor = wc.isCharging ? palette.ev : (wc.vehicleConnected ? palette.solar : palette.textSecondary)
        let effV = s.voltageV ?? wc.gridVoltageV
        let effHz = s.frequencyHz ?? wc.gridHz
        let footer = (effV != nil && effHz != nil) ? String(format: "%.0fV %.0fHz", effV!, effHz!) : s.sourceLabel
        let spacing: CGFloat = isPhoneIdiom ? 5 : 7

        return VStack(alignment: .leading, spacing: spacing) {
            HStack {
                Text("POWERWALL")
                    .font(.system(size: fs(9.5, pad: 11, maxScale: 1.35), weight: .black))
                    .foregroundColor(palette.accent)
                    .lineLimit(1)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Setup") {
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    }
                }
            }
            .padding(.trailing, (viewModel.isFullScreenMode && !isPortrait) ? (isPhoneIdiom ? 32 : 36) : 0)
            .frame(minHeight: pillarHeaderHeight)

            if isPortrait {
                powerwallBatteryCard(s: s)
                powerwallTileRows(
                    s: s,
                    wc: wc,
                    evColor: evColor,
                    footer: footer,
                    valSize: valSize,
                    isPortrait: true,
                    rowHeight: (isPhoneIdiom ? 76 : 94) * min(fontScale, 1.55),
                    fillHeight: false,
                    spacing: spacing
                )
            } else {
                GeometryReader { pwGeo in
                    let estBatteryH: CGFloat = (isPhoneIdiom ? 62 : 78) * min(fontScale, 1.35)
                    let minTileH: CGFloat = (isPhoneIdiom ? 52 : 74) * min(fontScale, 1.5)
                    let naturalTileH = (pwGeo.size.height - estBatteryH - spacing * 3) / 3.0
                    let canFill = naturalTileH >= minTileH && s.errorMessage == nil

                    if canFill {
                        VStack(spacing: spacing) {
                            powerwallBatteryCard(s: s)
                            powerwallTileRows(
                                s: s,
                                wc: wc,
                                evColor: evColor,
                                footer: footer,
                                valSize: valSize,
                                isPortrait: false,
                                rowHeight: nil,
                                fillHeight: true,
                                spacing: spacing
                            )
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                    } else {
                        ScrollView(.vertical, showsIndicators: false) {
                            VStack(spacing: spacing) {
                                powerwallBatteryCard(s: s)
                                powerwallTileRows(
                                    s: s,
                                    wc: wc,
                                    evColor: evColor,
                                    footer: footer,
                                    valSize: valSize,
                                    isPortrait: false,
                                    rowHeight: minTileH,
                                    fillHeight: false,
                                    spacing: spacing
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private func powerwallBatteryCard(s: PowerwallStats) -> some View {
        VStack(alignment: .leading, spacing: isPhoneIdiom ? 4 : 6) {
            HStack(spacing: 4) {
                HStack(alignment: .firstTextBaseline, spacing: 4) {
                    Image(systemName: s.batteryFlowKw < -0.05 ? "battery.100.bolt" : "battery.100")
                        .font(.system(size: fs(12, pad: 16, maxScale: 1.25)))
                        .foregroundColor(palette.battery)
                    Text("\(Int(s.batteryPercent.rounded()))%")
                        .font(.system(size: fs(17.5, pad: 24, maxScale: 1.4), weight: .black))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                    if !isPhoneIdiom {
                        Text("Res \(Int(s.backupReservePercent.rounded()))%")
                            .font(.system(size: fs(8, pad: 10, maxScale: 1.3), weight: .medium))
                            .foregroundColor(palette.textSecondary)
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 4)
                Text(s.gridStatusLabel)
                    .font(.system(size: fs(7.5, pad: 9, maxScale: 1.2), weight: .bold))
                    .foregroundColor(s.gridConnected ? palette.battery : palette.danger)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                    .padding(.horizontal, isPhoneIdiom ? 6 : 7)
                    .padding(.vertical, 2)
                    .background((s.gridConnected ? palette.battery : palette.danger).opacity(0.14))
                    .clipShape(Capsule())
            }
            GeometryReader { barGeo in
                let fillW = barGeo.size.width * CGFloat(max(0, min(1, s.batteryPercent / 100)))
                let resX = barGeo.size.width * CGFloat(max(0.02, min(0.98, s.backupReservePercent / 100)))
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.surfaceVariant).frame(height: 6)
                    Capsule()
                        .fill(palette.battery)
                        .frame(width: fillW, height: 6)
                    Rectangle()
                        .fill(palette.textPrimary.opacity(0.75))
                        .frame(width: 2, height: 6)
                        .offset(x: resX - 1)
                }
            }
            .frame(height: 6)
            HStack(spacing: 4) {
                Text(s.errorMessage ?? s.activitySummary)
                    .font(.system(size: fs(8.5, pad: 10, maxScale: 1.35), weight: .semibold))
                    .foregroundColor(s.errorMessage != nil ? palette.danger : palette.textPrimary)
                    .lineLimit(s.errorMessage != nil ? 2 : 1)
                    .minimumScaleFactor(0.75)
                if isPhoneIdiom && s.errorMessage == nil {
                    Spacer(minLength: 4)
                    Text("Res \(Int(s.backupReservePercent.rounded()))%")
                        .font(.system(size: fs(7.5, pad: 9.5, maxScale: 1.25), weight: .semibold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                }
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 8 : 10)
        .padding(.vertical, isPhoneIdiom ? 6 : 9)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(palette.border, lineWidth: 1))
        .cornerRadius(12)
    }

    @ViewBuilder
    private func powerwallTileRows(
        s: PowerwallStats,
        wc: WallConnectorStats,
        evColor: Color,
        footer: String,
        valSize: CGFloat,
        isPortrait: Bool,
        rowHeight: CGFloat?,
        fillHeight: Bool,
        spacing: CGFloat
    ) -> some View {
        let batterySub = s.batteryFlowKw < -0.05 ? "Charging" : (s.batteryFlowKw > 0.05 ? "Discharging" : "Standby")
        let gridSub = s.gridFlowKw > 0.05 ? "Pulling" : (s.gridFlowKw < -0.05 ? "Exporting" : "Balanced")

        HStack(spacing: spacing) {
            flowTile("SOLAR", icon: "sun.max.fill", sub: s.solarPowerKw > 0.05 ? "Gen" : "Idle", val: String(format: "%.2f", s.solarPowerKw), unit: "kW", color: palette.solar, valSize: valSize, isPortrait: isPortrait)
            flowTile("BATTERY", icon: "bolt.fill", sub: batterySub, val: String(format: "%.2f", abs(s.batteryFlowKw)), unit: "kW", color: palette.battery, valSize: valSize, isPortrait: isPortrait)
        }
        .frame(height: rowHeight)
        .frame(maxHeight: fillHeight ? .infinity : nil)

        HStack(spacing: spacing) {
            flowTile("HOUSE", icon: "house.fill", sub: "Pulling", val: String(format: "%.2f", s.houseLoadKw), unit: "kW", color: palette.house, valSize: valSize, isPortrait: isPortrait)
            flowTile("GRID", icon: "bolt.horizontal.fill", sub: gridSub, val: String(format: "%.2f", abs(s.gridFlowKw)), unit: "kW", color: palette.grid, valSize: valSize, isPortrait: isPortrait)
        }
        .frame(height: rowHeight)
        .frame(maxHeight: fillHeight ? .infinity : nil)

        HStack(spacing: spacing) {
            if viewModel.powerwallConfig.showWallCharger {
                flowTile("CAR", icon: "ev.charger.fill", sub: wc.statusLabel, val: String(format: "%.2f", wc.powerKw), unit: "kW", color: evColor, valSize: valSize, isPortrait: isPortrait)
            }
            selfTile(percent: s.selfPoweredPercent, footer: footer, valSize: valSize, isPortrait: isPortrait)
        }
        .frame(height: rowHeight)
        .frame(maxHeight: fillHeight ? .infinity : nil)
    }

    private func flowTile(
        _ title: String,
        icon: String,
        sub: String,
        val: String,
        unit: String,
        color: Color,
        valSize: CGFloat,
        isPortrait: Bool
    ) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            VStack(alignment: .leading, spacing: 1.5) {
                HStack(spacing: 3) {
                    Text(title)
                        .font(.system(size: fs(isPortrait ? 9 : 8, pad: 10, maxScale: 1.45), weight: .black))
                        .foregroundColor(color)
                        .lineLimit(1)
                    Spacer(minLength: 2)
                    Image(systemName: icon)
                        .font(.system(size: fs(11, pad: 13.5, maxScale: 1.35)))
                        .foregroundColor(color)
                }
                Text(sub)
                    .font(.system(size: fs(isPortrait ? 8.5 : 7.5, pad: 9.5, maxScale: 1.4), weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            Spacer(minLength: 2)
            HStack(alignment: .lastTextBaseline, spacing: 2) {
                Spacer(minLength: 0)
                Text(val)
                    .font(.system(size: valSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.45)
                Text(unit)
                    .font(.system(size: fs(isPortrait ? 9 : 7.5, pad: 9.5, maxScale: 1.35), weight: .bold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 7 : 10)
        .padding(.vertical, isPhoneIdiom ? 5 : 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.border, lineWidth: 1))
        .cornerRadius(11)
    }

    private func selfTile(
        percent: Int,
        footer: String,
        valSize: CGFloat,
        isPortrait: Bool
    ) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            VStack(alignment: .leading, spacing: 2.5) {
                HStack(spacing: 3) {
                    Text("SELF")
                        .font(.system(size: fs(isPortrait ? 9 : 8, pad: 10, maxScale: 1.45), weight: .black))
                        .foregroundColor(palette.battery)
                        .lineLimit(1)
                    Spacer(minLength: 2)
                    Image(systemName: "shield.fill")
                        .font(.system(size: fs(11, pad: 13.5, maxScale: 1.35)))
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
                    .font(.system(size: fs(isPortrait ? 8 : 7.5, pad: 9, maxScale: 1.35), design: .monospaced))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            Spacer(minLength: 2)
            HStack(alignment: .lastTextBaseline, spacing: 0) {
                Spacer(minLength: 0)
                Text("\(percent)%")
                    .font(.system(size: valSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.battery)
                    .lineLimit(1)
                    .minimumScaleFactor(0.45)
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 7 : 10)
        .padding(.vertical, isPhoneIdiom ? 5 : 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(palette.surface)
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.border, lineWidth: 1))
        .cornerRadius(11)
    }

    private func headerPill(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 10, weight: .bold))
                .foregroundColor(palette.textPrimary)
                .lineLimit(1)
                .fixedSize(horizontal: true, vertical: false)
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
                    .lineLimit(1)
                Text(Self.dateFormatter.string(from: context.date))
                    .font(.system(size: dateSize, weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
            }
        }
    }
}
