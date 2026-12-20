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
        if isBlack { return Color(hex: 0x0E121A) }
        return isDark ? Color(hex: 0x222631) : Color(hex: 0xECE5D9)
    }
    public var border: Color {
        if isBlack { return Color(hex: 0x384152) }
        return isDark ? Color(hex: 0x2E3342) : Color(hex: 0xDCD4C6)
    }
    public var textPrimary: Color { isDark ? Color(hex: 0xF1F3F8) : Color(hex: 0x1E1A16) }
    public var textSecondary: Color { isDark ? Color(hex: 0x9EA3B2) : Color(hex: 0x6B6358) }
    public var sectionHeader: Color { isDark ? Color(hex: 0x94A3B8) : Color(hex: 0x736B5E) }
    public var accent: Color { isDark ? Color(hex: 0x60A5FA) : Color(hex: 0x2E6BD9) }
    public var tabSelectedBg: Color { Color(hex: 0x2563EB) }
    public var solar: Color { isDark ? Color(hex: 0xFBBF24) : Color(hex: 0xD97706) }
    public var cloud: Color { isDark ? Color(hex: 0xCBD5E1) : Color(hex: 0x64748B) }
    public var snow: Color { isDark ? Color(hex: 0xE0F2FE) : Color(hex: 0x0284C7) }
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
    public var cardBorderWidth: CGFloat { isBlack ? 1.25 : 1.0 }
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

/// Weather-condition color-coded SF Symbol icon matching Android's `weatherVisualForCode`.
struct HallstatWeatherIcon: View {
    let code: Int
    let size: CGFloat
    let palette: HallstatPalette

    var body: some View {
        switch code {
        case 0, 1:
            Image(systemName: "sun.max.fill")
                .font(.system(size: size))
                .foregroundStyle(palette.solar)
        case 2:
            Image(systemName: "cloud.sun.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.solar)
        case 3:
            Image(systemName: "cloud.fill")
                .font(.system(size: size))
                .foregroundStyle(palette.cloud)
        case 45, 48:
            Image(systemName: "cloud.fog.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.textSecondary)
        case 51, 53, 55, 56, 57:
            Image(systemName: "cloud.drizzle.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.accent)
        case 61, 63, 65, 66, 67, 80, 81, 82:
            Image(systemName: "cloud.rain.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.accent)
        case 71, 73, 75, 77, 85, 86:
            Image(systemName: "cloud.snow.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.snow)
        case 95, 96, 99:
            Image(systemName: "cloud.bolt.rain.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.solar)
        default:
            Image(systemName: "cloud.sun.fill")
                .symbolRenderingMode(.palette)
                .font(.system(size: size))
                .foregroundStyle(palette.cloud, palette.solar)
        }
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
        let base = isPhoneIdiom ? phone : (pad ?? (phone * 1.22))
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
            ignoredSafeEdges = [.trailing, .bottom]
            islandSide = .leading
        case .landscapeLeft:
            ignoredSafeEdges = [.leading, .bottom]
            islandSide = .trailing
        case .portrait:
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
                            HStack(spacing: 6) {
                                Button {
                                    Task { await viewModel.refreshAll() }
                                } label: {
                                    Group {
                                        if viewModel.isRefreshing {
                                            ProgressView()
                                                .controlSize(.small)
                                                .tint(palette.accent)
                                        } else {
                                            Image(systemName: "arrow.clockwise")
                                                .font(.system(size: isPhoneIdiom ? 12.5 : 14, weight: .bold))
                                                .foregroundColor(palette.textPrimary)
                                        }
                                    }
                                    .frame(width: isPhoneIdiom ? 28 : 32, height: isPhoneIdiom ? 24 : 28)
                                    .background(RoundedRectangle(cornerRadius: 8).fill(palette.surface.opacity(0.94)))
                                    .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
                                }

                                Button {
                                    viewModel.showDrawer = true
                                } label: {
                                    Image(systemName: "line.3.horizontal")
                                        .font(.system(size: isPhoneIdiom ? 13 : 15, weight: .bold))
                                        .foregroundColor(palette.textPrimary)
                                        .frame(width: isPhoneIdiom ? 28 : 32, height: isPhoneIdiom ? 24 : 28)
                                        .background(RoundedRectangle(cornerRadius: 8).fill(palette.surface.opacity(0.94)))
                                        .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
                                }
                            }
                            .padding(.top, 6)
                            .padding(.trailing, trailPad)
                        }
                    }
                }
            }
            .ignoresSafeArea(.container, edges: (viewModel.isFullScreenMode && !isPhoneIdiom) ? .all : ignoredSafeEdges)
        }
        #if os(iOS)
        .statusBarHidden(viewModel.isFullScreenMode)
        #endif
        .persistentSystemOverlays(viewModel.isFullScreenMode ? .hidden : .automatic)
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
                        .background(Capsule().fill(modeColor.opacity(0.14)))
                        .overlay(Capsule().strokeBorder(modeColor.opacity(0.5), lineWidth: 1))
                    }
                    .fixedSize(horizontal: true, vertical: false)
                }

                Spacer(minLength: 4)

                if !isPortrait && availableWidth >= 520 {
                    HallstatClockView(
                        use24Hour: viewModel.use24HourTime,
                        timeSize: compact ? 18.7 : 23.1,
                        dateSize: compact ? 13.2 : 15.4,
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
                    timeSize: 22.0,
                    dateSize: 14.85,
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
                .background(RoundedRectangle(cornerRadius: 8).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    private func topIcon(_ name: String, size: CGFloat, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name)
                .font(.system(size: size <= 27 ? 12 : 13, weight: .semibold))
                .foregroundColor(palette.textPrimary)
                .frame(width: size, height: size)
                .background(RoundedRectangle(cornerRadius: 8).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
        .background(RoundedRectangle(cornerRadius: 14).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
            .background(RoundedRectangle(cornerRadius: 8).fill(palette.surfaceVariant))
            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
        // Trim another ~5% off the side pillars so Center Weather gets ~60% on iPad (~53.6% on iPhone).
        let colSpacing: CGFloat = isPhoneIdiom ? 7 : 10
        let sideFraction: CGFloat = isPhoneIdiom ? 0.232 : 0.198
        let sideW = max(isPhoneIdiom ? 152 : 172, (usableWidth - colSpacing * 2) * sideFraction)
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

    private func sectionHeaderTitle(_ text: String) -> some View {
        Text(text)
            .font(.system(size: fs(8.5, pad: 9.5, maxScale: 1.25), weight: .semibold))
            .tracking(0.6)
            .foregroundColor(palette.sectionHeader)
            .lineLimit(1)
    }

    private var locationsPillar: some View {
        VStack(alignment: .leading, spacing: isPhoneIdiom ? 5 : 7) {
            HStack {
                sectionHeaderTitle("LOCATIONS")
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
                let visibleSlots = min(5, count)
                let naturalH = (colGeo.size.height - spacing * CGFloat(visibleSlots - 1)) / CGFloat(visibleSlots)
                let minCardH: CGFloat = (isPhoneIdiom ? 50 : 78) * min(fontScale, 1.8)
                let maxCardH: CGFloat = isPhoneIdiom ? 130 * fontScale : 245 * fontScale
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
                sectionHeaderTitle("LOCATIONS")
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
                                        .font(.system(size: fs(10.5, pad: 13), weight: .bold))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)
                                        .minimumScaleFactor(0.75)
                                    if w?.hazards.isEmpty == false {
                                        Circle().fill(palette.solar).frame(width: 6, height: 6)
                                    }
                                }
                                HStack {
                                    HallstatWeatherIcon(
                                        code: w?.weatherCode ?? 2,
                                        size: fs(13, pad: 16),
                                        palette: palette
                                    )
                                    Spacer(minLength: 4)
                                    Text(w.map { viewModel.tempUnit.formatTemp($0.tempF) } ?? "--")
                                        .font(.system(size: fs(14, pad: 18), weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.7)
                                }
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 6)
                            .frame(
                                width: (isPhoneIdiom ? 116 : 148) * min(fontScale, 1.75),
                                height: (isPhoneIdiom ? 64 : 78) * min(fontScale, 1.75)
                            )
                            .background(RoundedRectangle(cornerRadius: 10).fill(selected ? palette.accent.opacity(0.15) : palette.surface))
                            .overlay(
                                RoundedRectangle(cornerRadius: 10)
                                    .strokeBorder(selected ? palette.accent : palette.border, lineWidth: selected ? 1.6 : palette.cardBorderWidth)
                            )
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
            HStack(alignment: .center, spacing: isPhoneIdiom ? 6 : 8) {
                VStack(alignment: .leading, spacing: isPhoneIdiom ? 2 : 5) {
                    HStack(spacing: 4) {
                        Text(tagLabel)
                            .font(.system(size: fs(7.5, pad: 10.5), weight: .bold))
                            .foregroundColor(selected || slot.isCurrentLocation ? palette.accent : palette.textSecondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                        if w?.hazards.isEmpty == false {
                            Circle().fill(palette.solar).frame(width: 6, height: 6)
                        }
                    }
                    Text(slot.name)
                        .font(.system(size: fs(11.5, pad: 14.5), weight: .black))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .minimumScaleFactor(0.72)
                }
                Spacer(minLength: 4)
                if let w {
                    VStack(alignment: .trailing, spacing: isPhoneIdiom ? 1.5 : 3) {
                        HStack(spacing: isPhoneIdiom ? 3.5 : 4) {
                            HallstatWeatherIcon(
                                code: w.weatherCode,
                                size: fs(11.5, pad: 15),
                                palette: palette
                            )
                            Text(viewModel.tempUnit.formatTemp(w.tempF))
                                .font(.system(size: fs(14.5, pad: 19), weight: .black))
                                .foregroundColor(palette.textPrimary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.65)
                        }
                        Text("H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                            .font(.system(size: fs(7.5, pad: 10), weight: .semibold))
                            .foregroundColor(palette.textSecondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                    }
                }
            }
            .padding(.horizontal, isPhoneIdiom ? 8 : 10)
            .padding(.vertical, isPhoneIdiom ? 5 : 8)
            .frame(maxWidth: .infinity, minHeight: height, maxHeight: height, alignment: .center)
            .background(RoundedRectangle(cornerRadius: 12).fill(selected ? palette.accent.opacity(0.15) : palette.surface))
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .strokeBorder(selected ? palette.accent : palette.border, lineWidth: selected ? 1.6 : palette.cardBorderWidth)
            )
        }
    }

    // MARK: - Center Pillar: Weather

    private func centerWeatherPillar(isPortrait: Bool) -> some View {
        VStack(spacing: 0) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: isPhoneIdiom ? 6 : 8.5) {
                    if viewModel.isFullScreenMode {
                        HallstatClockView(
                            use24Hour: viewModel.use24HourTime,
                            timeSize: fs(19.8, pad: 28.6),
                            dateSize: fs(12.65, pad: 17.6),
                            palette: palette,
                            spacing: 9
                        )
                        .frame(maxWidth: .infinity)
                        .padding(.bottom, 2)
                        Rectangle().fill(palette.border).frame(height: 1)
                    }

                    if let loc = viewModel.activeLocation, let w = viewModel.activeWeather {
                        let refWeather = viewModel.weatherById[HallstatDefaults.currentLocationId]
                        Button {
                            viewModel.showHazards = true
                        } label: {
                            HStack(alignment: .center, spacing: 8) {
                                VStack(alignment: .leading, spacing: isPhoneIdiom ? 2 : 4) {
                                    HStack(alignment: .firstTextBaseline, spacing: 7) {
                                        Text(loc.name)
                                            .font(.system(size: fs(17.5, pad: 26), weight: .black))
                                            .foregroundColor(palette.textPrimary)
                                            .lineLimit(2)
                                            .multilineTextAlignment(.leading)
                                            .minimumScaleFactor(0.72)
                                        if !w.hazards.isEmpty {
                                            Text("\(w.hazards.count) \(w.hazards.count == 1 ? "Hazard" : "Hazards")")
                                                .font(.system(size: fs(8, pad: 11), weight: .bold))
                                                .foregroundColor(palette.solar)
                                                .lineLimit(1)
                                                .minimumScaleFactor(0.75)
                                                .padding(.horizontal, 7)
                                                .padding(.vertical, 2.5)
                                                .background(Capsule().fill(palette.solar.opacity(0.16)))
                                                .overlay(Capsule().strokeBorder(palette.solar.opacity(0.45), lineWidth: 1))
                                        }
                                    }
                                    HStack(spacing: 6) {
                                        Text("\(loc.isCurrentLocation ? "Current Location" : loc.region) | H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                                            .font(.system(size: fs(9.5, pad: 13), weight: .medium))
                                            .foregroundColor(palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.72)
                                        if let aqi = w.airQuality {
                                            let aqiCol = Color(hex: aqi.severity.darkHex)
                                            Text("AQI \(aqi.usAqi)")
                                                .font(.system(size: fs(8, pad: 10.5), weight: .heavy))
                                                .foregroundColor(aqiCol)
                                                .lineLimit(1)
                                                .minimumScaleFactor(0.75)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 1.5)
                                                .background(Capsule().fill(aqiCol.opacity(0.16)))
                                                .overlay(Capsule().strokeBorder(aqiCol.opacity(0.55), lineWidth: 1))
                                        }
                                    }
                                    if !loc.isCurrentLocation {
                                        TimelineView(.everyMinute) { ctx in
                                            if !w.isSameTimeZone(as: refWeather, at: ctx.date) {
                                                Text(w.formattedCurrentTimeWithUtc(at: ctx.date, use24Hour: viewModel.use24HourTime))
                                                    .font(.system(size: fs(9, pad: 12), weight: .semibold))
                                                    .foregroundColor(palette.accent)
                                                    .lineLimit(1)
                                                    .minimumScaleFactor(0.75)
                                            }
                                        }
                                    }
                                }
                            Spacer(minLength: 6)
                            HStack(spacing: isPhoneIdiom ? 6 : 10) {
                                HallstatWeatherIcon(
                                    code: w.weatherCode,
                                    size: fs(23, pad: 36),
                                    palette: palette
                                )
                                VStack(alignment: .trailing, spacing: 1) {
                                    Text(viewModel.tempUnit.formatTemp(w.tempF))
                                        .font(.system(size: fs(27, pad: 42), weight: .black))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.65)
                                    Text(w.conditionLabel)
                                        .font(.system(size: fs(9, pad: 12), weight: .semibold))
                                        .foregroundColor(palette.textSecondary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.75)
                                }
                            }
                            .layoutPriority(1)
                        }
                    }

                    if viewModel.metricToggles.anyEnabled {
                        metricsGrid(w, isPortrait: isPortrait)
                    }

                    VStack(alignment: .leading, spacing: isPhoneIdiom ? 4 : 6) {
                        Text("REST OF DAY")
                            .font(.system(size: fs(8.5, pad: 10, maxScale: 1.4), weight: .bold))
                            .tracking(0.5)
                            .foregroundColor(palette.sectionHeader)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: isPhoneIdiom ? 3.5 : 5.5) {
                                ForEach(w.hourlyRestOfDay) { hr in
                                    VStack(spacing: isPhoneIdiom ? 1.5 : 3.5) {
                                        Text(hr.formattedTime(use24Hour: viewModel.use24HourTime))
                                            .font(.system(size: fs(8, pad: 10.5), weight: hr.isNow ? .black : .semibold))
                                            .foregroundColor(hr.isNow ? palette.accent : palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                        HallstatWeatherIcon(
                                            code: hr.weatherCode,
                                            size: fs(13, pad: 18),
                                            palette: palette
                                        )
                                        Text(viewModel.tempUnit.formatTemp(hr.tempF))
                                            .font(.system(size: fs(11.5, pad: 15.5), weight: .black))
                                            .foregroundColor(palette.textPrimary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                        Text(hr.precipProbPercent > 0 ? "\(hr.precipProbPercent)%" : hr.condition)
                                            .font(.system(size: fs(7.5, pad: 9.5), weight: .semibold))
                                            .foregroundColor(hr.precipProbPercent >= 25 ? palette.accent : palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.7)
                                    }
                                    .padding(.vertical, isPhoneIdiom ? 4.5 : 7)
                                    .padding(.horizontal, 3)
                                    .frame(width: (isPhoneIdiom ? 44 : 60) * min(fontScale, 1.85))
                                    .background(RoundedRectangle(cornerRadius: 9).fill(hr.isNow ? palette.accent.opacity(0.15) : palette.surfaceVariant))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 9)
                                            .strokeBorder(hr.isNow ? palette.accent : palette.border, lineWidth: hr.isNow ? 1.4 : palette.cardBorderWidth)
                                    )
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: isPhoneIdiom ? 4 : 6) {
                        Text("NEXT DAYS")
                            .font(.system(size: fs(8.5, pad: 10, maxScale: 1.4), weight: .bold))
                            .tracking(0.5)
                            .foregroundColor(palette.sectionHeader)
                        if isPortrait {
                            ScrollView {
                                dailyRows(w.dailyForecast)
                            }
                            .frame(height: (isPhoneIdiom ? 122 : 165) * min(fontScale, 1.65))
                        } else {
                            dailyRows(w.dailyForecast)
                        }
                    }
                } else {
                    ProgressView("Fetching live forecast...")
                        .frame(maxWidth: .infinity, minHeight: 160)
                }
            }
            .padding(.horizontal, isPhoneIdiom ? 9 : 11)
            .padding(.top, isPhoneIdiom ? 8 : 10)
            .padding(.bottom, 4)
            }

            if let w = viewModel.activeWeather {
                TimelineView(.everyMinute) { ctx in
                    let stale = w.isRefreshStale(at: ctx.date)
                    Text(w.formattedLastRefreshed(at: ctx.date, use24Hour: viewModel.use24HourTime))
                        .font(.system(size: fs(8.5, pad: 10.5, maxScale: 1.35), weight: stale ? .semibold : .light))
                        .foregroundColor(stale ? palette.danger : palette.textSecondary.opacity(0.85))
                        .lineLimit(1)
                        .minimumScaleFactor(0.72)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.horizontal, 10)
                        .padding(.top, 3)
                        .padding(.bottom, isPhoneIdiom ? 5 : 8)
                }
            }
        }
        .background(RoundedRectangle(cornerRadius: 14).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
                            if t.showSunrise { metricCell("Sunrise", sr, centered: false) }
                            if t.showSunset { metricCell("Sunset", ss, centered: false) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showFeelsLike || t.showHumidity {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showFeelsLike { metricCell("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF), centered: false) }
                            if t.showHumidity { metricCell("Humid", "\(w.humidityPercent)%", centered: false) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showWind || t.showUv {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showWind { metricCell("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)", centered: false) }
                            if t.showUv { metricCell("UV", "\(Int(w.uvIndex.rounded()))", centered: false) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 9 : 14)
                .padding(.vertical, isPhoneIdiom ? 7 : 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            )
        }

        var items: [(String, String)] = []
        if t.showSunrise { items.append(("Sunrise", sr)) }
        if t.showFeelsLike { items.append(("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF))) }
        if t.showWind { items.append(("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)")) }
        if t.showHumidity { items.append(("Humid", "\(w.humidityPercent)%")) }
        if t.showUv { items.append(("UV", "\(Int(w.uvIndex.rounded()))")) }
        if t.showSunset { items.append(("Sunset", ss)) }

        let centerCells = !isPhoneIdiom
        if fontScale <= (isPhoneIdiom ? 1.25 : 1.5) || items.count <= 3 {
            return AnyView(
                HStack(alignment: .center, spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.0) { idx, pair in
                        metricCell(pair.0, pair.1, centered: centerCells)
                        if idx < items.count - 1 {
                            Spacer(minLength: 4)
                        }
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 14)
                .padding(.vertical, isPhoneIdiom ? 6 : 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            )
        } else {
            let colCount = min(3, max(1, items.count))
            let cols = Array(repeating: GridItem(.flexible(), spacing: 10), count: colCount)
            return AnyView(
                LazyVGrid(columns: cols, alignment: centerCells ? .center : .leading, spacing: 8) {
                    ForEach(items, id: \.0) { pair in
                        metricCell(pair.0, pair.1, centered: centerCells)
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 14)
                .padding(.vertical, isPhoneIdiom ? 6 : 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            )
        }
    }

    private func metricCell(_ label: String, _ value: String, centered: Bool) -> some View {
        VStack(alignment: centered ? .center : .leading, spacing: 1.5) {
            Text(label)
                .font(.system(size: fs(8, pad: 10.5), weight: .bold))
                .foregroundColor(palette.textSecondary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
            Text(value)
                .font(.system(size: fs(10, pad: 14.5), weight: .heavy))
                .foregroundColor(palette.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
        }
    }

    private func dailyRows(_ days: [DailyForecastItem]) -> some View {
        let minAll = days.map(\.lowF).min() ?? 40
        let maxAll = days.map(\.highF).max() ?? 80
        let span = max(1, maxAll - minAll)
        return VStack(spacing: isPhoneIdiom ? 4 : 5.5) {
            ForEach(days) { d in
                HStack(spacing: isPhoneIdiom ? 6 : 10) {
                    Text(d.dayLabel)
                        .font(.system(size: fs(10.5, pad: 14), weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                        .frame(width: (isPhoneIdiom ? 34 : 50) * min(fontScale, 1.75), alignment: .leading)
                    HallstatWeatherIcon(
                        code: d.weatherCode,
                        size: fs(12, pad: 17),
                        palette: palette
                    )
                    .frame(width: (isPhoneIdiom ? 16 : 24) * min(fontScale, 1.65))
                    Text(viewModel.tempUnit.formatTemp(d.lowF))
                        .font(.system(size: fs(10, pad: 13.5), weight: .semibold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(width: (isPhoneIdiom ? 28 : 40) * min(fontScale, 1.75), alignment: .trailing)
                    GeometryReader { barGeo in
                        let start = CGFloat(max(0, min(0.9, (d.lowF - minAll) / span)))
                        let width = CGFloat(max(0.08, min(1.0 - Double(start), (d.highF - d.lowF) / span)))
                        let barH: CGFloat = isPhoneIdiom ? 6 : 7.5
                        ZStack(alignment: .leading) {
                            Capsule().fill(palette.border).frame(height: barH)
                            Capsule()
                                .fill(LinearGradient(colors: [palette.house, palette.solar], startPoint: .leading, endPoint: .trailing))
                                .frame(width: barGeo.size.width * width, height: barH)
                                .offset(x: barGeo.size.width * start)
                        }
                    }
                    .frame(height: isPhoneIdiom ? 6 : 7.5)
                    Text(viewModel.tempUnit.formatTemp(d.highF))
                        .font(.system(size: fs(10.5, pad: 14), weight: .black))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(width: (isPhoneIdiom ? 28 : 40) * min(fontScale, 1.75), alignment: .trailing)
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 12)
                .padding(.vertical, isPhoneIdiom ? 4.5 : 6.5)
                .background(RoundedRectangle(cornerRadius: 9).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            }
        }
    }

    // MARK: - Right Pillar: Powerwall & Wall Connector

    private func powerwallPillar(isPortrait: Bool) -> some View {
        let s = viewModel.powerwallStats
        let wc = viewModel.wallConnectorStats
        let valSize: CGFloat = isPortrait
            ? fs(21, pad: 24)
            : fs(16.5, pad: 19)
        let evColor = wc.isCharging ? palette.ev : (wc.vehicleConnected ? palette.solar : palette.textSecondary)
        let effV = s.voltageV ?? wc.gridVoltageV
        let effHz = s.frequencyHz ?? wc.gridHz
        let footer = (effV != nil && effHz != nil) ? String(format: "%.0fV %.0fHz", effV!, effHz!) : s.sourceLabel
        let spacing: CGFloat = isPhoneIdiom ? 5 : 8

        return VStack(alignment: .leading, spacing: spacing) {
            HStack {
                sectionHeaderTitle("POWERWALL")
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Setup") {
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    }
                }
            }
            .padding(.trailing, (viewModel.isFullScreenMode && !isPortrait) ? (isPhoneIdiom ? 66 : 74) : 0)
            .frame(minHeight: pillarHeaderHeight)

            if isPortrait {
                powerwallBatteryCard(s: s, wc: wc)
                powerwallTileRows(
                    s: s,
                    wc: wc,
                    evColor: evColor,
                    footer: footer,
                    valSize: valSize,
                    isPortrait: true,
                    rowHeight: (isPhoneIdiom ? 76 : 104) * min(fontScale, 1.8),
                    fillHeight: false,
                    spacing: spacing
                )
            } else {
                GeometryReader { pwGeo in
                    let estBatteryH: CGFloat = (isPhoneIdiom ? 148 : 258) * min(fontScale, 1.32)
                    let minTileH: CGFloat = (isPhoneIdiom ? 42 : 56) * min(fontScale, 1.55)
                    let naturalTileH = (pwGeo.size.height - estBatteryH - spacing * 3) / 3.0
                    let canFill = naturalTileH >= minTileH && s.errorMessage == nil

                    if canFill {
                        VStack(spacing: spacing) {
                            powerwallBatteryCard(s: s, wc: wc)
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
                                powerwallBatteryCard(s: s, wc: wc)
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

    private func powerwallBatteryCard(s: PowerwallStats, wc: WallConnectorStats) -> some View {
        let heroGraphicH: CGFloat = (isPhoneIdiom ? 66 : 125) * min(fontScale, 1.25)
        let explanation = s.detailedFlowExplanation(
            wallConnector: wc,
            showWallCharger: viewModel.powerwallConfig.showWallCharger
        )
        return VStack(alignment: .leading, spacing: isPhoneIdiom ? 4.5 : 6.5) {
            HStack(alignment: .center, spacing: 4) {
                Text(s.gridStatusLabel)
                    .font(.system(size: fs(7.5, pad: 9, maxScale: 1.3), weight: .bold))
                    .foregroundColor(s.gridConnected ? palette.battery : palette.danger)
                    .lineLimit(1)
                    .minimumScaleFactor(0.65)
                    .padding(.horizontal, isPhoneIdiom ? 6 : 7)
                    .padding(.vertical, 2)
                    .background(Capsule().fill((s.gridConnected ? palette.battery : palette.danger).opacity(0.14)))
                    .overlay(Capsule().strokeBorder((s.gridConnected ? palette.battery : palette.danger).opacity(0.45), lineWidth: 1))
                Spacer(minLength: 4)
                if s.errorMessage == nil {
                    Text("Res \(Int(s.backupReservePercent.rounded()))%")
                        .font(.system(size: fs(7.5, pad: 9.5, maxScale: 1.35), weight: .semibold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
            }

            HStack(alignment: .firstTextBaseline, spacing: isPhoneIdiom ? 5 : 7) {
                Image(systemName: s.batteryFlowKw < -0.05 ? "battery.100.bolt" : "battery.100")
                    .font(.system(size: fs(20, pad: 27, maxScale: 1.45)))
                    .foregroundColor(palette.battery)
                Text("\(Int(s.batteryPercent.rounded()))%")
                    .font(.system(size: fs(38, pad: 47, maxScale: 1.55), weight: .black))
                    .foregroundColor(palette.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.55)
            }
            .frame(maxWidth: .infinity, alignment: .center)

            GeometryReader { barGeo in
                let fillW = barGeo.size.width * CGFloat(max(0, min(1, s.batteryPercent / 100)))
                let resX = barGeo.size.width * CGFloat(max(0.02, min(0.98, s.backupReservePercent / 100)))
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.surfaceVariant).frame(height: 7)
                    Capsule()
                        .fill(palette.battery)
                        .frame(width: fillW, height: 7)
                    Rectangle()
                        .fill(palette.textPrimary.opacity(0.8))
                        .frame(width: 2, height: 7)
                        .offset(x: resX - 1)
                }
            }
            .frame(height: 7)

            HallstatEnergyFlowGraphic(
                stats: s,
                wallConnector: wc,
                showWallCharger: viewModel.powerwallConfig.showWallCharger,
                palette: palette
            )
            .frame(height: heroGraphicH)
            .frame(maxWidth: .infinity)

            HStack(alignment: .top, spacing: 5) {
                Circle()
                    .fill(s.errorMessage != nil ? palette.danger : palette.battery)
                    .frame(width: 5.5, height: 5.5)
                    .padding(.top, 4)
                Text(explanation)
                    .font(.system(size: fs(8, pad: 9.8, maxScale: 1.35), weight: .semibold))
                    .foregroundColor(s.errorMessage != nil ? palette.danger : palette.textPrimary)
                    .lineLimit(3)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .minimumScaleFactor(0.72)
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 8 : 10)
        .padding(.vertical, isPhoneIdiom ? 6 : 9)
        .background(RoundedRectangle(cornerRadius: 12).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
        let centerValue = !isPhoneIdiom
        return VStack(alignment: .leading, spacing: 2) {
            VStack(alignment: .leading, spacing: 1.5) {
                HStack(spacing: 3) {
                    Text(title)
                        .font(.system(size: fs(isPortrait ? 9 : 8, pad: 10.5, maxScale: 1.65), weight: .black))
                        .foregroundColor(color)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                    Spacer(minLength: 2)
                    Image(systemName: icon)
                        .font(.system(size: fs(11, pad: 14, maxScale: 1.55)))
                        .foregroundColor(color)
                }
                Text(sub)
                    .font(.system(size: fs(isPortrait ? 8.5 : 7.5, pad: 10, maxScale: 1.65), weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }

            if centerValue {
                Spacer(minLength: 2)
                HStack(alignment: .lastTextBaseline, spacing: 2) {
                    Text(val)
                        .font(.system(size: valSize, weight: .black, design: .monospaced))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.42)
                    Text(unit)
                        .font(.system(size: fs(9, pad: 10.5, maxScale: 1.5), weight: .bold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                .frame(maxWidth: .infinity, alignment: .center)
                Spacer(minLength: 2)
            } else {
                Spacer(minLength: 2)
                HStack(alignment: .lastTextBaseline, spacing: 2) {
                    Spacer(minLength: 0)
                    Text(val)
                        .font(.system(size: valSize, weight: .black, design: .monospaced))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.42)
                    Text(unit)
                        .font(.system(size: fs(isPortrait ? 9 : 7.5, pad: 10, maxScale: 1.5), weight: .bold))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                }
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 7 : 6)
        .padding(.vertical, isPhoneIdiom ? 5 : 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(RoundedRectangle(cornerRadius: 11).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 11).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
    }

    private func selfTile(
        percent: Int,
        footer: String,
        valSize: CGFloat,
        isPortrait: Bool
    ) -> some View {
        let centerValue = !isPhoneIdiom
        return VStack(alignment: .leading, spacing: 2) {
            VStack(alignment: .leading, spacing: 2.5) {
                HStack(spacing: 3) {
                    Text("SELF")
                        .font(.system(size: fs(isPortrait ? 9 : 8, pad: 10.5, maxScale: 1.65), weight: .black))
                        .foregroundColor(palette.battery)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                    Spacer(minLength: 2)
                    Image(systemName: "shield.fill")
                        .font(.system(size: fs(11, pad: 14, maxScale: 1.55)))
                        .foregroundColor(palette.battery)
                }
                GeometryReader { barGeo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(palette.surfaceVariant).frame(height: 4.5)
                        Capsule()
                            .fill(palette.battery)
                            .frame(width: barGeo.size.width * CGFloat(max(0, min(100, percent))) / 100, height: 4.5)
                    }
                }
                .frame(height: 4.5)
                Text(footer)
                    .font(.system(size: fs(isPortrait ? 8 : 7.5, pad: 9.5, maxScale: 1.55), design: .monospaced))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }

            if centerValue {
                Spacer(minLength: 2)
                Text("\(percent)%")
                    .font(.system(size: valSize, weight: .black, design: .monospaced))
                    .foregroundColor(palette.battery)
                    .lineLimit(1)
                    .minimumScaleFactor(0.38)
                    .frame(maxWidth: .infinity, alignment: .center)
                Spacer(minLength: 2)
            } else {
                Spacer(minLength: 2)
                HStack(alignment: .lastTextBaseline, spacing: 0) {
                    Spacer(minLength: 0)
                    Text("\(percent)%")
                        .font(.system(size: valSize, weight: .black, design: .monospaced))
                        .foregroundColor(palette.battery)
                        .lineLimit(1)
                        .minimumScaleFactor(0.42)
                }
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 7 : 6)
        .padding(.vertical, isPhoneIdiom ? 5 : 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(RoundedRectangle(cornerRadius: 11).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 11).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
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
                .background(RoundedRectangle(cornerRadius: 7).fill(palette.pillBg))
                .overlay(RoundedRectangle(cornerRadius: 7).strokeBorder(palette.pillBorder, lineWidth: 1))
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
                    .minimumScaleFactor(0.75)
                Text(Self.dateFormatter.string(from: context.date))
                    .font(.system(size: dateSize, weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
        }
    }
}

/// Animated architectural Smart Home + Solar Roof + Powerwall + EV + Grid neon power-flow visualization.
struct HallstatEnergyFlowGraphic: View {
    let stats: PowerwallStats
    let wallConnector: WallConnectorStats
    let showWallCharger: Bool
    let palette: HallstatPalette

    private var hasAnyActiveFlow: Bool {
        stats.errorMessage == nil && (
            stats.solarPowerKw > 0.05 ||
            stats.houseLoadKw > 0.05 ||
            abs(stats.batteryFlowKw) > 0.05 ||
            abs(stats.gridFlowKw) > 0.05 ||
            (showWallCharger && wallConnector.isCharging)
        )
    }

    private static func pointAlongPolyline(_ pts: [CGPoint], progress rawT: CGFloat) -> CGPoint {
        guard pts.count >= 2 else { return pts.first ?? .zero }
        let t = max(0, min(1, rawT))
        var segLengths: [CGFloat] = []
        var total: CGFloat = 0
        for i in 0..<(pts.count - 1) {
            let len = hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
            segLengths.append(len)
            total += len
        }
        guard total > 0.001 else { return pts[0] }
        let target = total * t
        var acc: CGFloat = 0
        for i in 0..<segLengths.count {
            let len = segLengths[i]
            if acc + len >= target || i == segLengths.count - 1 {
                let localT = len > 0.001 ? (target - acc) / len : 0
                return CGPoint(
                    x: pts[i].x + (pts[i + 1].x - pts[i].x) * localT,
                    y: pts[i].y + (pts[i + 1].y - pts[i].y) * localT
                )
            }
            acc += len
        }
        return pts.last!
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 24.0, paused: !hasAnyActiveFlow)) { timeline in
            let sec = timeline.date.timeIntervalSinceReferenceDate
            let phase = CGFloat((sec.truncatingRemainder(dividingBy: 1.6)) / 1.6)
            let pulse = CGFloat(0.5 + 0.5 * sin(sec * 3.4))

            Canvas { ctx, size in
                let w = size.width
                let h = size.height
                guard w > 40, h > 30 else { return }

                let solarActive = stats.errorMessage == nil && stats.solarPowerKw > 0.05
                let houseActive = stats.errorMessage == nil && stats.houseLoadKw > 0.05
                let pwCharging = stats.errorMessage == nil && stats.batteryFlowKw < -0.05
                let pwDischarging = stats.errorMessage == nil && stats.batteryFlowKw > 0.05
                let gridPulling = stats.errorMessage == nil && stats.gridFlowKw > 0.05
                let gridExporting = stats.errorMessage == nil && stats.gridFlowKw < -0.05
                let evCharging = showWallCharger && wallConnector.isCharging
                let evPlugged = showWallCharger && wallConnector.vehicleConnected

                let dimLine = palette.border.opacity(0.65)
                let houseFill = palette.isDark ? Color(hex: 0x1A2130) : Color(hex: 0xE6DFD2)
                let roofIdleFill = palette.isDark ? Color(hex: 0x242D40) : Color(hex: 0xD7CEBE)

                // Pulsing Sun glow in sky when solar is generating
                if solarActive {
                    let sunCenter = CGPoint(x: w * 0.67, y: h * 0.17)
                    let glowR: CGFloat = 16 + pulse * 5
                    let sunGlow = CGRect(x: sunCenter.x - glowR, y: sunCenter.y - glowR, width: glowR * 2, height: glowR * 2)
                    ctx.fill(
                        Path(ellipseIn: sunGlow),
                        with: .radialGradient(
                            Gradient(colors: [palette.solar.opacity(0.45 + Double(pulse) * 0.2), palette.solar.opacity(0.0)]),
                            center: sunCenter,
                            startRadius: 2,
                            endRadius: glowR
                        )
                    )
                    ctx.fill(Path(ellipseIn: CGRect(x: sunCenter.x - 5, y: sunCenter.y - 5, width: 10, height: 10)), with: .color(palette.solar))
                }

                let groundY = h * 0.85
                let garageL = w * 0.10
                let houseL = w * 0.29
                let houseR = w * 0.67
                let eaveY = h * 0.44
                let ridgeY = h * 0.17

                var ground = Path()
                ground.move(to: CGPoint(x: w * 0.04, y: groundY))
                ground.addLine(to: CGPoint(x: w * 0.96, y: groundY))
                ctx.stroke(ground, with: .color(palette.border.opacity(0.45)), lineWidth: 1)

                // Attached Garage bay on left
                let garageRect = CGRect(x: garageL, y: h * 0.52, width: houseL - garageL + 2, height: groundY - h * 0.52)
                ctx.fill(Path(garageRect), with: .color(houseFill.opacity(0.9)))
                ctx.stroke(Path(garageRect), with: .color(palette.border), lineWidth: 1)

                var garageRoof = Path()
                garageRoof.move(to: CGPoint(x: garageL - 3, y: h * 0.52))
                garageRoof.addLine(to: CGPoint(x: houseL + 2, y: h * 0.39))
                garageRoof.addLine(to: CGPoint(x: houseL + 2, y: h * 0.52))
                garageRoof.closeSubpath()
                ctx.fill(garageRoof, with: .color(roofIdleFill))
                ctx.stroke(garageRoof, with: .color(palette.border), lineWidth: 1)

                if showWallCharger {
                    let carColor = evCharging ? palette.ev : (evPlugged ? palette.solar : palette.textSecondary.opacity(0.5))
                    let carH: CGFloat = max(8, (groundY - h * 0.52) * 0.30)
                    let carBody = CGRect(x: garageL + 4, y: groundY - carH - 2, width: max(12, (houseL - garageL) - 8), height: carH)
                    ctx.fill(Path(roundedRect: carBody, cornerRadius: 3), with: .color(carColor.opacity(evCharging ? (0.30 + Double(pulse) * 0.18) : 0.2)))
                    ctx.stroke(Path(roundedRect: carBody, cornerRadius: 3), with: .color(carColor), lineWidth: 1.2)
                }

                // Main House body
                let houseRect = CGRect(x: houseL, y: eaveY, width: houseR - houseL, height: groundY - eaveY)
                ctx.fill(Path(houseRect), with: .color(houseFill))
                ctx.stroke(Path(houseRect), with: .color(palette.border), lineWidth: 1.15)

                // Home illuminated window
                let winW = max(11, (houseR - houseL) * 0.24)
                let winH = max(10, (groundY - eaveY) * 0.34)
                let winRect = CGRect(x: houseL + (houseR - houseL) * 0.18, y: eaveY + (groundY - eaveY) * 0.26, width: winW, height: winH)
                let winCol = houseActive ? palette.house : palette.textSecondary.opacity(0.35)
                ctx.fill(Path(roundedRect: winRect, cornerRadius: 2.5), with: .color(winCol.opacity(houseActive ? (0.28 + Double(pulse) * 0.12) : 0.12)))
                ctx.stroke(Path(roundedRect: winRect, cornerRadius: 2.5), with: .color(winCol), lineWidth: 1.2)

                // Pitched Solar Roof
                var roof = Path()
                let roofPeakX = (houseL + houseR) * 0.50
                roof.move(to: CGPoint(x: houseL - 5, y: eaveY))
                roof.addLine(to: CGPoint(x: roofPeakX, y: ridgeY))
                roof.addLine(to: CGPoint(x: houseR + 5, y: eaveY))
                roof.closeSubpath()
                ctx.fill(roof, with: .color(solarActive ? palette.solar.opacity(0.20 + Double(pulse) * 0.10) : roofIdleFill))
                ctx.stroke(roof, with: .color(solarActive ? palette.solar : palette.border), lineWidth: solarActive ? 1.5 : 1.15)

                var panelLines = Path()
                let midRoofY = (ridgeY + eaveY) * 0.52
                panelLines.move(to: CGPoint(x: (houseL - 3 + roofPeakX) * 0.5, y: midRoofY))
                panelLines.addLine(to: CGPoint(x: (houseR + 3 + roofPeakX) * 0.5, y: midRoofY))
                panelLines.move(to: CGPoint(x: roofPeakX, y: ridgeY + 2))
                panelLines.addLine(to: CGPoint(x: roofPeakX, y: eaveY))
                ctx.stroke(panelLines, with: .color(solarActive ? palette.solar.opacity(0.78) : palette.border.opacity(0.6)), lineWidth: 0.95)

                // Wall-mounted Powerwall unit on right side of house
                let pwW: CGFloat = 10.5
                let pwH: CGFloat = max(20, (groundY - eaveY) * 0.60)
                let pwRect = CGRect(x: houseR - pwW - 6, y: groundY - pwH - 2, width: pwW, height: pwH)
                ctx.fill(Path(roundedRect: pwRect, cornerRadius: 2.5), with: .color(palette.isDark ? Color(hex: 0x263042) : Color.white))
                ctx.stroke(Path(roundedRect: pwRect, cornerRadius: 2.5), with: .color(palette.battery.opacity(0.9)), lineWidth: 1.2)
                let socFrac = CGFloat(max(0.08, min(1.0, stats.batteryPercent / 100.0)))
                let ledH = (pwH - 4) * socFrac
                let ledRect = CGRect(x: pwRect.maxX - 3.0, y: pwRect.maxY - 2 - ledH, width: 1.8, height: ledH)
                ctx.fill(Path(roundedRect: ledRect, cornerRadius: 0.9), with: .color(palette.battery.opacity(pwCharging ? (0.65 + Double(pulse) * 0.35) : 1.0)))

                // Utility Grid Pylon on far right
                let gridX = w * 0.89
                let poleTopY = h * 0.31
                let gridCol = !stats.gridConnected ? palette.danger : ((gridPulling || gridExporting) ? palette.grid : palette.textSecondary.opacity(0.55))
                var pylon = Path()
                pylon.move(to: CGPoint(x: gridX, y: groundY))
                pylon.addLine(to: CGPoint(x: gridX, y: poleTopY))
                pylon.move(to: CGPoint(x: gridX - 8, y: poleTopY + 5))
                pylon.addLine(to: CGPoint(x: gridX + 8, y: poleTopY + 5))
                pylon.move(to: CGPoint(x: gridX - 5.5, y: poleTopY + 12))
                pylon.addLine(to: CGPoint(x: gridX + 5.5, y: poleTopY + 12))
                ctx.stroke(pylon, with: .color(gridCol), lineWidth: 1.4)

                let hub = CGPoint(x: houseL + (houseR - houseL) * 0.56, y: eaveY + (groundY - eaveY) * 0.48)
                let solarNode = CGPoint(x: roofPeakX, y: (ridgeY + eaveY) * 0.55)
                let homeNode = CGPoint(x: winRect.midX, y: winRect.midY)
                let pwNode = CGPoint(x: pwRect.minX, y: pwRect.midY)
                let evNode = CGPoint(x: garageRect.midX, y: groundY - 7)
                let gridNode = CGPoint(x: gridX, y: groundY - 8)

                func drawAnimatedConduit(_ rawPts: [CGPoint], active: Bool, color: Color, reverseFlow: Bool = false) {
                    guard rawPts.count >= 2 else { return }
                    var path = Path()
                    path.move(to: rawPts[0])
                    for pt in rawPts.dropFirst() {
                        path.addLine(to: pt)
                    }

                    if active {
                        ctx.stroke(path, with: .color(color.opacity(0.30)), style: StrokeStyle(lineWidth: 4.8, lineCap: .round, lineJoin: .round))
                        ctx.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: 1.9, lineCap: .round, lineJoin: .round))

                        let flowPts = reverseFlow ? Array(rawPts.reversed()) : rawPts
                        for idx in 0..<2 {
                            let t = (phase + CGFloat(idx) * 0.5).truncatingRemainder(dividingBy: 1.0)
                            let orb = Self.pointAlongPolyline(flowPts, progress: t)
                            ctx.fill(Path(ellipseIn: CGRect(x: orb.x - 4.5, y: orb.y - 4.5, width: 9, height: 9)), with: .color(color.opacity(0.35)))
                            ctx.fill(Path(ellipseIn: CGRect(x: orb.x - 2.3, y: orb.y - 2.3, width: 4.6, height: 4.6)), with: .color(Color.white.opacity(0.92)))
                        }
                    } else {
                        ctx.stroke(path, with: .color(dimLine), style: StrokeStyle(lineWidth: 1.0, lineCap: .round, dash: [2.8, 2.8]))
                    }
                }

                // 1. Solar Roof -> Hub
                drawAnimatedConduit([solarNode, CGPoint(x: hub.x, y: solarNode.y), hub], active: solarActive, color: palette.solar)
                // 2. Hub -> Home Window
                drawAnimatedConduit([hub, homeNode], active: houseActive, color: palette.house)
                // 3. Hub <-> Powerwall
                drawAnimatedConduit([hub, pwNode], active: pwCharging || pwDischarging, color: palette.battery, reverseFlow: pwDischarging)
                // 4. Hub -> EV Charger
                if showWallCharger {
                    if evCharging {
                        drawAnimatedConduit([hub, CGPoint(x: houseL, y: hub.y), evNode], active: true, color: palette.ev)
                    } else if evPlugged {
                        var plugPath = Path()
                        plugPath.move(to: hub)
                        plugPath.addLine(to: CGPoint(x: houseL, y: hub.y))
                        plugPath.addLine(to: evNode)
                        ctx.stroke(plugPath, with: .color(palette.solar.opacity(0.6)), style: StrokeStyle(lineWidth: 1.4, lineCap: .round))
                    } else {
                        drawAnimatedConduit([hub, CGPoint(x: houseL, y: hub.y), evNode], active: false, color: palette.ev)
                    }
                }
                // 5. Hub <-> Grid Pylon
                let gridFlowColor = gridExporting ? palette.battery : palette.grid
                drawAnimatedConduit(
                    [hub, CGPoint(x: houseR + 4, y: gridNode.y), gridNode],
                    active: stats.gridConnected && (gridPulling || gridExporting),
                    color: gridFlowColor,
                    reverseFlow: gridPulling
                )

                // Hub center dot
                ctx.fill(Path(ellipseIn: CGRect(x: hub.x - 3.0, y: hub.y - 3.0, width: 6.0, height: 6.0)), with: .color(palette.textPrimary))
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 2)
        .background(RoundedRectangle(cornerRadius: 9).fill(palette.surfaceVariant.opacity(palette.isBlack ? 0.85 : 0.55)))
        .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(palette.border.opacity(0.8), lineWidth: 1))
    }
}
