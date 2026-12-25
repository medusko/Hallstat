import SwiftUI
import CoreText
#if os(iOS)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

public enum HallstatFontRegistry {
    private static let registered: Bool = {
        let fontNames = [
            "Poppins-Regular",
            "Poppins-SemiBold",
            "Poppins-Bold",
            "Poppins-Black"
        ]
        for name in fontNames {
            if let url = Bundle.module.url(forResource: name, withExtension: "ttf") {
                CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
            }
        }
        return true
    }()

    public static func ensureRegistered() {
        _ = registered
    }
}

public extension AppFont {
    func font(size: CGFloat, weight: Font.Weight = .regular, tabularDigits: Bool = false) -> Font {
        HallstatFontRegistry.ensureRegistered()
        let base: Font
        switch self {
        case .sans:
            base = .system(size: size, weight: weight, design: .default)
        case .poppins:
            let psName: String
            switch weight {
            case .black, .heavy:
                psName = "Poppins-Black"
            case .bold:
                psName = "Poppins-Bold"
            case .semibold, .medium:
                psName = "Poppins-SemiBold"
            default:
                psName = "Poppins-Regular"
            }
            base = .custom(psName, fixedSize: size)
        case .courier:
            let isBold = (weight == .semibold || weight == .bold || weight == .heavy || weight == .black)
            base = .custom(isBold ? "CourierNewPS-BoldMT" : "CourierNewPSMT", fixedSize: size)
        case .mono:
            base = .system(size: size, weight: weight, design: .monospaced)
        case .serif:
            base = .system(size: size, weight: weight, design: .serif)
        }
        return tabularDigits ? base.monospacedDigit() : base
    }
}

public struct HallstatPalette {
    public let isDark: Bool
    public let isBlack: Bool
    public let feelsLikeMood: FeelsLikeMood?
    public let feelsLikeTempF: Double?

    public init(isDark: Bool, isBlack: Bool = false) {
        self.isDark = isDark || isBlack
        self.isBlack = isBlack
        self.feelsLikeMood = nil
        self.feelsLikeTempF = nil
    }

    public init(feelsLikeMood: FeelsLikeMood, feelsLikeTempF: Double? = nil) {
        self.isDark = feelsLikeMood.isDark
        self.isBlack = false
        self.feelsLikeMood = feelsLikeMood
        self.feelsLikeTempF = feelsLikeTempF
    }

    public static func feelsLike(for weather: LocationWeather?, now: Date = Date()) -> HallstatPalette {
        HallstatPalette(
            feelsLikeMood: FeelsLikeMood.resolve(for: weather, now: now),
            feelsLikeTempF: weather?.feelsLikeF
        )
    }

    public var colorScheme: ColorScheme { isDark ? .dark : .light }

    public var skyTop: Color {
        guard let mood = feelsLikeMood else { return background }
        switch mood {
        case .sunnyWarm:
            return (feelsLikeTempF ?? 74.0) >= 84.0 ? Color(hex: 0xF4BC3C) : Color(hex: 0xF6CB52)
        case .partlySunny: return Color(hex: 0xF2D680)
        case .cloudyGray: return Color(hex: 0xA6B1BE)
        case .rainySlate: return Color(hex: 0x1C2C3E)
        case .snowyFrost: return Color(hex: 0xC4DDF2)
        case .stormyDusk: return Color(hex: 0x161A28)
        case .nightClear: return Color(hex: 0x0E1628)
        case .nightCloudy: return Color(hex: 0x232931)
        }
    }

    public var skyMid: Color {
        guard let mood = feelsLikeMood else { return background }
        switch mood {
        case .sunnyWarm:
            return (feelsLikeTempF ?? 74.0) >= 84.0 ? Color(hex: 0xFAD974) : Color(hex: 0xFCE38A)
        case .partlySunny: return Color(hex: 0xE5E3DA)
        case .cloudyGray: return Color(hex: 0xBAC4CF)
        case .rainySlate: return Color(hex: 0x283E54)
        case .snowyFrost: return Color(hex: 0xDCEBF8)
        case .stormyDusk: return Color(hex: 0x24233A)
        case .nightClear: return Color(hex: 0x18253E)
        case .nightCloudy: return Color(hex: 0x303843)
        }
    }

    public var skyBottom: Color {
        guard let mood = feelsLikeMood else { return background }
        switch mood {
        case .sunnyWarm: return Color(hex: 0xFFF2BE)
        case .partlySunny: return Color(hex: 0xD1DAE4)
        case .cloudyGray: return Color(hex: 0xCDD5DE)
        case .rainySlate: return Color(hex: 0x192737)
        case .snowyFrost: return Color(hex: 0xEEF6FC)
        case .stormyDusk: return Color(hex: 0x192131)
        case .nightClear: return Color(hex: 0x111B2E)
        case .nightCloudy: return Color(hex: 0x20262E)
        }
    }

    public var orbPrimary: Color {
        guard let mood = feelsLikeMood else { return Color.clear }
        switch mood {
        case .sunnyWarm: return Color(hex: 0xFFAE00, alpha: 0.56)
        case .partlySunny: return Color(hex: 0xFBBF24, alpha: 0.50)
        case .cloudyGray: return Color(hex: 0x8A97A6, alpha: 0.58)
        case .rainySlate: return Color(hex: 0x3B5A7A, alpha: 0.52)
        case .snowyFrost: return Color(hex: 0x9AC2E6, alpha: 0.52)
        case .stormyDusk: return Color(hex: 0x3E335E, alpha: 0.52)
        case .nightClear: return Color(hex: 0x324D7A, alpha: 0.46)
        case .nightCloudy: return Color(hex: 0x4B5666, alpha: 0.50)
        }
    }

    public var orbSecondary: Color {
        guard let mood = feelsLikeMood else { return Color.clear }
        switch mood {
        case .sunnyWarm: return Color(hex: 0xFFFBEB, alpha: 0.72)
        case .partlySunny: return Color(hex: 0xAAB7C6, alpha: 0.55)
        case .cloudyGray: return Color(hex: 0xDFE5EC, alpha: 0.66)
        case .rainySlate: return Color(hex: 0x4B6D8E, alpha: 0.42)
        case .snowyFrost: return Color(hex: 0xFFFFFF, alpha: 0.74)
        case .stormyDusk: return Color(hex: 0x28384F, alpha: 0.48)
        case .nightClear: return Color(hex: 0x1E3252, alpha: 0.44)
        case .nightCloudy: return Color(hex: 0x3B4553, alpha: 0.46)
        }
    }

    public var orbTertiary: Color {
        guard let mood = feelsLikeMood else { return Color.clear }
        switch mood {
        case .sunnyWarm: return Color(hex: 0xF59E0B, alpha: 0.36)
        case .partlySunny: return Color(hex: 0xF8FAFC, alpha: 0.68)
        case .cloudyGray: return Color(hex: 0x97A4B3, alpha: 0.52)
        case .rainySlate: return Color(hex: 0x121D2A, alpha: 0.58)
        case .snowyFrost: return Color(hex: 0xB4D3EE, alpha: 0.50)
        case .stormyDusk: return Color(hex: 0xD97706, alpha: 0.18)
        case .nightClear: return Color(hex: 0x475569, alpha: 0.30)
        case .nightCloudy: return Color(hex: 0x181D24, alpha: 0.50)
        }
    }

    public var background: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return skyMid
            case .partlySunny: return Color(hex: 0xE2E1DA)
            case .cloudyGray: return Color(hex: 0xBAC4CF)
            case .rainySlate: return Color(hex: 0x233649)
            case .snowyFrost: return Color(hex: 0xD8E9F7)
            case .stormyDusk: return Color(hex: 0x1D2032)
            case .nightClear: return Color(hex: 0x141F35)
            case .nightCloudy: return Color(hex: 0x29303A)
            }
        }
        if isBlack { return Color.black }
        return isDark ? Color(hex: 0x101216) : Color(hex: 0xF6F1E8)
    }

    public var surface: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0xFFFDF4, alpha: 0.78)
            case .partlySunny: return Color(hex: 0xFCFBF8, alpha: 0.78)
            case .cloudyGray: return Color(hex: 0xF1F4F8, alpha: 0.76)
            case .rainySlate: return Color(hex: 0x111D2A, alpha: 0.74)
            case .snowyFrost: return Color(hex: 0xF7FBFF, alpha: 0.78)
            case .stormyDusk: return Color(hex: 0x131724, alpha: 0.76)
            case .nightClear: return Color(hex: 0x0F1728, alpha: 0.75)
            case .nightCloudy: return Color(hex: 0x171C23, alpha: 0.75)
            }
        }
        if isBlack { return Color.black }
        return isDark ? Color(hex: 0x191C23) : Color(hex: 0xFFFDF9)
    }

    public var modalSurface: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0xFFFDF4, alpha: 0.96)
            case .partlySunny: return Color(hex: 0xFCFBF8, alpha: 0.96)
            case .cloudyGray: return Color(hex: 0xF1F4F8, alpha: 0.96)
            case .rainySlate: return Color(hex: 0x111D2A, alpha: 0.96)
            case .snowyFrost: return Color(hex: 0xF7FBFF, alpha: 0.96)
            case .stormyDusk: return Color(hex: 0x131724, alpha: 0.96)
            case .nightClear: return Color(hex: 0x0F1728, alpha: 0.96)
            case .nightCloudy: return Color(hex: 0x171C23, alpha: 0.96)
            }
        }
        return surface
    }

    public var surfaceVariant: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0xF5E5B3, alpha: 0.80)
            case .partlySunny: return Color(hex: 0xE3E7ED, alpha: 0.82)
            case .cloudyGray: return Color(hex: 0xD6DDE6, alpha: 0.82)
            case .rainySlate: return Color(hex: 0x1B2D41, alpha: 0.78)
            case .snowyFrost: return Color(hex: 0xDCEAF7, alpha: 0.82)
            case .stormyDusk: return Color(hex: 0x1F2538, alpha: 0.80)
            case .nightClear: return Color(hex: 0x1A2740, alpha: 0.78)
            case .nightCloudy: return Color(hex: 0x232A34, alpha: 0.78)
            }
        }
        if isBlack { return Color(hex: 0x0E121A) }
        return isDark ? Color(hex: 0x222631) : Color(hex: 0xECE5D9)
    }

    public var border: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0xD2B870)
            case .partlySunny: return Color(hex: 0xB5C0CD)
            case .cloudyGray: return Color(hex: 0x9CA8B7)
            case .rainySlate: return Color(hex: 0x3D5673)
            case .snowyFrost: return Color(hex: 0xA2C0DC)
            case .stormyDusk: return Color(hex: 0x434C6B)
            case .nightClear: return Color(hex: 0x35496B)
            case .nightCloudy: return Color(hex: 0x434E5E)
            }
        }
        if isBlack { return Color(hex: 0x384152) }
        return isDark ? Color(hex: 0x2E3342) : Color(hex: 0xDCD4C6)
    }

    public var textPrimary: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0x1E170B)
            case .partlySunny: return Color(hex: 0x151C24)
            case .cloudyGray: return Color(hex: 0x111822)
            case .rainySlate: return Color(hex: 0xF3F7FC)
            case .snowyFrost: return Color(hex: 0x0F1D2E)
            case .stormyDusk: return Color(hex: 0xF5F7FC)
            case .nightClear: return Color(hex: 0xF1F5F9)
            case .nightCloudy: return Color(hex: 0xF3F6FA)
            }
        }
        return isDark ? Color(hex: 0xF1F3F8) : Color(hex: 0x1E1A16)
    }

    public var textSecondary: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm: return Color(hex: 0x4E3D20)
            case .partlySunny: return Color(hex: 0x3A4656)
            case .cloudyGray: return Color(hex: 0x2D3846)
            case .rainySlate: return Color(hex: 0xBBD0E4)
            case .snowyFrost: return Color(hex: 0x334B63)
            case .stormyDusk: return Color(hex: 0xBDC5DC)
            case .nightClear: return Color(hex: 0xB6C5DA)
            case .nightCloudy: return Color(hex: 0xBCC5D1)
            }
        }
        return isDark ? Color(hex: 0x9EA3B2) : Color(hex: 0x6B6358)
    }

    public var sectionHeader: Color {
        if feelsLikeMood != nil { return textSecondary }
        return isDark ? Color(hex: 0x94A3B8) : Color(hex: 0x736B5E)
    }

    public var accent: Color {
        if let mood = feelsLikeMood {
            switch mood {
            case .sunnyWarm, .partlySunny, .cloudyGray, .snowyFrost:
                return Color(hex: 0x1D4ED8)
            case .rainySlate, .nightClear:
                return Color(hex: 0x7DD3FC)
            case .stormyDusk, .nightCloudy:
                return Color(hex: 0x93C5FD)
            }
        }
        return isDark ? Color(hex: 0x60A5FA) : Color(hex: 0x2E6BD9)
    }

    public var tabSelectedBg: Color { Color(hex: 0x2563EB) }
    public var solar: Color { isDark ? Color(hex: 0xFBBF24) : Color(hex: 0xB45309) }
    public var cloud: Color { isDark ? Color(hex: 0xCBD5E1) : Color(hex: 0x64748B) }
    public var snow: Color { isDark ? Color(hex: 0xE0F2FE) : Color(hex: 0x0369A1) }
    public var battery: Color { isDark ? Color(hex: 0x10B981) : Color(hex: 0x047857) }
    public var house: Color { isDark ? Color(hex: 0x38BDF8) : Color(hex: 0x0369A1) }
    public var grid: Color { isDark ? Color(hex: 0xC084FC) : Color(hex: 0x7E22CE) }
    public var ev: Color { isDark ? Color(hex: 0x2DD4BF) : Color(hex: 0x0F766E) }
    public var danger: Color { Color(hex: 0xEF4444) }
    public var pillBg: Color {
        if feelsLikeMood != nil { return modalSurface.opacity(0.86) }
        if isBlack { return Color(hex: 0x181D27) }
        return isDark ? Color(hex: 0x2B3242) : Color(hex: 0xE7DFD1)
    }
    public var pillBorder: Color {
        if feelsLikeMood != nil { return border }
        if isBlack { return Color(hex: 0x3B4559) }
        return isDark ? Color(hex: 0x475569) : Color(hex: 0xC5B9A5)
    }
    public var cardBorderWidth: CGFloat { isBlack ? 1.25 : 1.0 }
}

private struct FeelsLikeBlurredBackdropView: View {
    let palette: HallstatPalette

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [palette.skyTop, palette.skyMid, palette.skyBottom],
                startPoint: .top,
                endPoint: .bottom
            )

            Canvas { ctx, size in
                let w = size.width
                let h = size.height
                guard w > 10, h > 10 else { return }
                let maxDim = max(w, h)

                let blobs: [(CGPoint, CGFloat, Color)] = [
                    (CGPoint(x: w * 0.80, y: h * 0.16), maxDim * 0.56, palette.orbPrimary),
                    (CGPoint(x: w * 0.18, y: h * 0.24), maxDim * 0.62, palette.orbTertiary),
                    (CGPoint(x: w * 0.50, y: h * 0.62), maxDim * 0.68, palette.orbSecondary),
                    (CGPoint(x: w * 0.15, y: h * 0.86), maxDim * 0.50, palette.orbPrimary.opacity(0.65))
                ]

                for (center, radius, color) in blobs {
                    let rect = CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2)
                    ctx.fill(
                        Path(ellipseIn: rect),
                        with: .radialGradient(
                            Gradient(colors: [color, color.opacity(0)]),
                            center: center,
                            startRadius: 2,
                            endRadius: radius
                        )
                    )
                }
            }
            .blur(radius: 52)
        }
        .clipped()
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
        case .feelsLike:
            return HallstatPalette.feelsLike(for: viewModel.activeWeather)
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

    private func uiFont(_ size: CGFloat, weight: Font.Weight = .regular, tabular: Bool = false) -> Font {
        viewModel.appFont.font(size: size, weight: weight, tabularDigits: tabular)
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
        case .light: viewModel.themeMode = .feelsLike
        case .feelsLike: viewModel.themeMode = .dark
        case .system: viewModel.themeMode = .feelsLike
        }
        viewModel.persistDisplayPrefs()
        viewModel.refreshActiveMapIfNeeded(force: false, systemIsDark: systemScheme == .dark)
    }

    private var themeToggleIcon: String {
        switch viewModel.themeMode {
        case .dark: return "moon.stars.fill"
        case .black: return "sun.max.fill"
        case .light: return "cloud.sun.fill"
        case .feelsLike: return "moon.fill"
        case .system: return palette.isDark ? "moon.stars.fill" : "cloud.sun.fill"
        }
    }

    private var nextThemeLabel: String {
        switch viewModel.themeMode {
        case .dark: return "Black Theme (OLED)"
        case .black: return "Light Theme"
        case .light: return "Feels Like Theme"
        case .feelsLike: return "Dark Theme"
        case .system: return "Feels Like Theme"
        }
    }

    public var body: some View {
        ZStack {
            Group {
                if palette.feelsLikeMood != nil {
                    FeelsLikeBlurredBackdropView(palette: palette)
                } else {
                    palette.background
                }
            }
            .ignoresSafeArea()
            .animation(.easeInOut(duration: 0.55), value: palette.feelsLikeMood)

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
                            ZStack(alignment: .leading) {
                                portraitBody(
                                    leadPad: max(8, leadPad),
                                    trailPad: trailPad,
                                    bottomPad: max(bottomPad, 10)
                                )
                                citiesDrawerPullTab
                                    .opacity(0.60)
                                citiesDrawerOverlay(maxHeight: geo.size.height)
                            }
                        } else {
                            ZStack(alignment: .leading) {
                                landscapeBody(
                                    usableWidth: usableWidth,
                                    topPad: 6,
                                    leadPad: max(0, leadPad - 6),
                                    trailPad: trailPad,
                                    bottomPad: bottomPad
                                )
                                citiesDrawerOverlay(maxHeight: geo.size.height)
                            }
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
                        .font(uiFont(compact ? 16 : 19, weight: .black))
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
                                .font(uiFont(compact ? 8.5 : 9.5, weight: .bold))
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
                        appFont: viewModel.appFont,
                        spacing: compact ? 6 : 8,
                        timeZone: viewModel.activeWeather?.resolvedTimeZone() ?? .current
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
                    palette: palette,
                    appFont: viewModel.appFont,
                    timeZone: viewModel.activeWeather?.resolvedTimeZone() ?? .current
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
                .font(uiFont(compact ? 10.5 : 11.5, weight: .heavy))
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
                    .font(uiFont(10, weight: .black))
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
        .background(RoundedRectangle(cornerRadius: 14).fill(palette.modalSurface))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
    }

    private func drawerRow(_ label: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .foregroundColor(palette.accent)
                    .frame(width: 16)
                Text(label)
                    .font(uiFont(12, weight: .semibold))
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
        let colSpacing: CGFloat = isPhoneIdiom ? 7 : 10
        let sideFraction: CGFloat = isPhoneIdiom ? 0.24 : 0.215
        let sideW = max(isPhoneIdiom ? 154 : 182, (usableWidth - colSpacing * 2 - 22) * sideFraction)
        return ZStack(alignment: .leading) {
            HStack(alignment: .top, spacing: colSpacing) {
                weatherWorkspacePillar(colSpacing: colSpacing)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                powerwallPillar(isPortrait: false)
                    .frame(width: sideW)
                    .frame(maxHeight: .infinity, alignment: .top)
            }
            .padding(.top, topPad)
            .padding(.leading, max(6, leadPad))
            .padding(.trailing, trailPad)
            .padding(.bottom, bottomPad)

            citiesDrawerPullTab
                .opacity(0.60)
        }
    }

    private func portraitBody(
        leadPad: CGFloat,
        trailPad: CGFloat,
        bottomPad: CGFloat
    ) -> some View {
        ScrollView {
            VStack(spacing: 10) {
                centerWeatherPillar(isPortrait: true, twoColumnDaily: false)
                if let w = viewModel.activeWeather, (w.willRainToday || viewModel.showPrecipitationMap) {
                    precipitationTimelineCard(w)
                    precipitationWeatherMapCard(w)
                        .frame(height: isPhoneIdiom ? 216 : 264)
                }
                powerwallPillar(isPortrait: true)
            }
            .padding(.top, 8)
            .padding(.leading, leadPad)
            .padding(.trailing, trailPad)
            .padding(.bottom, bottomPad)
        }
    }

    // MARK: - Left Side Drawer: Cities

    private var citiesDrawerPullTab: some View {
        let hasAnyHazard = viewModel.locations.contains { loc in
            viewModel.weatherById[loc.id]?.hazards.isEmpty == false
        }
        return Button {
            withAnimation(.easeOut(duration: 0.2)) {
                viewModel.showDrawer = false
                viewModel.showLocationsDrawer = true
            }
        } label: {
            VStack(spacing: 5) {
                Image(systemName: "mappin.and.ellipse")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(palette.accent)
                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .black))
                    .foregroundColor(palette.textPrimary)
                if hasAnyHazard {
                    Circle()
                        .fill(palette.solar)
                        .frame(width: 5.5, height: 5.5)
                }
            }
            .frame(width: 19, height: isPhoneIdiom ? 72 : 84)
            .background(
                UnevenRoundedRectangle(
                    topLeadingRadius: 0,
                    bottomLeadingRadius: 0,
                    bottomTrailingRadius: 11,
                    topTrailingRadius: 11
                )
                .fill(palette.surface)
            )
            .overlay(
                UnevenRoundedRectangle(
                    topLeadingRadius: 0,
                    bottomLeadingRadius: 0,
                    bottomTrailingRadius: 11,
                    topTrailingRadius: 11
                )
                .strokeBorder(palette.border, lineWidth: palette.cardBorderWidth)
            )
        }
        .frame(maxHeight: .infinity, alignment: .center)
        .simultaneousGesture(
            DragGesture(minimumDistance: 14)
                .onEnded { val in
                    if val.translation.width > 16 {
                        withAnimation(.easeOut(duration: 0.2)) {
                            viewModel.showDrawer = false
                            viewModel.showLocationsDrawer = true
                        }
                    }
                }
        )
    }

    @ViewBuilder
    private func citiesDrawerOverlay(maxHeight: CGFloat) -> some View {
        if viewModel.showLocationsDrawer {
            ZStack(alignment: .leading) {
                Color.black.opacity(0.48)
                    .ignoresSafeArea()
                    .onTapGesture {
                        withAnimation(.easeOut(duration: 0.18)) {
                            viewModel.showLocationsDrawer = false
                        }
                    }

                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 6) {
                        Image(systemName: "mappin.and.ellipse")
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundColor(palette.accent)
                        Text("CITIES")
                            .font(uiFont(10.5, weight: .black))
                            .tracking(0.8)
                            .foregroundColor(palette.accent)
                        Spacer()
                        headerPill("Edit") {
                            viewModel.showLocationsDrawer = false
                            viewModel.settingsTab = 0
                            viewModel.showSettings = true
                        }
                        Button {
                            withAnimation(.easeOut(duration: 0.18)) {
                                viewModel.showLocationsDrawer = false
                            }
                        } label: {
                            Image(systemName: "chevron.left")
                                .font(.system(size: 12, weight: .black))
                                .foregroundColor(palette.textPrimary)
                                .frame(width: 26, height: 26)
                                .background(RoundedRectangle(cornerRadius: 7).fill(palette.surfaceVariant))
                                .overlay(RoundedRectangle(cornerRadius: 7).strokeBorder(palette.border, lineWidth: 1))
                        }
                    }

                    locationsPillarContent
                }
                .padding(10)
                .frame(width: (isPhoneIdiom ? 248 : 284) * min(fontScale, 1.22))
                .frame(maxHeight: maxHeight)
                .background(
                    UnevenRoundedRectangle(
                        topLeadingRadius: 0,
                        bottomLeadingRadius: 0,
                        bottomTrailingRadius: 16,
                        topTrailingRadius: 16
                    )
                    .fill(palette.modalSurface)
                )
                .overlay(
                    UnevenRoundedRectangle(
                        topLeadingRadius: 0,
                        bottomLeadingRadius: 0,
                        bottomTrailingRadius: 16,
                        topTrailingRadius: 16
                    )
                    .strokeBorder(palette.border, lineWidth: palette.cardBorderWidth)
                )
                .transition(.move(edge: .leading))
            }
            .zIndex(50)
        }
    }

    private var pillarHeaderHeight: CGFloat {
        viewModel.isFullScreenMode ? (isPhoneIdiom ? 24 : 28) : (isPhoneIdiom ? 20 : 24)
    }

    private func sectionHeaderTitle(_ text: String) -> some View {
        Text(text)
            .font(uiFont(fs(8.5, pad: 9.5, maxScale: 1.25), weight: .bold))
            .tracking(0.6)
            .foregroundColor(palette.sectionHeader)
            .lineLimit(1)
    }

    private var locationsPillarContent: some View {
        GeometryReader { colGeo in
            let spacing: CGFloat = isPhoneIdiom ? 4 : 6
            let count = max(1, viewModel.locations.count)
            let visibleSlots = min(8, count)
            let naturalH = (colGeo.size.height - spacing * CGFloat(visibleSlots - 1)) / CGFloat(visibleSlots)
            let minCardH: CGFloat = (isPhoneIdiom ? 46 : 56) * min(fontScale, 1.45)
            let maxCardH: CGFloat = (isPhoneIdiom ? 66 : 78) * min(fontScale, 1.35)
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
                            .font(uiFont(fs(7.5, pad: 10.5), weight: .bold))
                            .foregroundColor(selected || slot.isCurrentLocation ? palette.accent : palette.textSecondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                        if w?.hazards.isEmpty == false {
                            Circle().fill(palette.solar).frame(width: 6, height: 6)
                        }
                    }
                    Text(slot.name)
                        .font(uiFont(fs(11.5, pad: 14.5), weight: .black))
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
                                .font(uiFont(fs(14.5, pad: 19), weight: .black, tabular: true))
                                .foregroundColor(palette.textPrimary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.65)
                        }
                        Text("H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                            .font(uiFont(fs(7.5, pad: 10), weight: .semibold, tabular: true))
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

    // MARK: - Left-of-Powerwall Weather Workspace (Forecast + Rain Timeline + Cloud/Rain Map)

    @ViewBuilder
    private func weatherWorkspacePillar(colSpacing: CGFloat) -> some View {
        if let w = viewModel.activeWeather, (w.willRainToday || viewModel.showPrecipitationMap) {
            GeometryReader { wsGeo in
                let leftW = max(200, (wsGeo.size.width - colSpacing) * 0.53)
                let wideEnoughForFullTwoCol = leftW >= 680 * min(fontScale, 1.25)
                HStack(alignment: .top, spacing: colSpacing) {
                    centerWeatherPillar(
                        isPortrait: false,
                        twoColumnDaily: wideEnoughForFullTwoCol,
                        compactDaily: false
                    )
                    .frame(width: leftW)
                    .frame(maxHeight: .infinity, alignment: .top)

                    VStack(spacing: colSpacing) {
                        precipitationTimelineCard(w)
                        precipitationWeatherMapCard(w)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                }
            }
        } else {
            GeometryReader { dryGeo in
                let canTwoCol = dryGeo.size.width >= 610 * min(fontScale, 1.30)
                centerWeatherPillar(
                    isPortrait: false,
                    twoColumnDaily: canTwoCol,
                    compactDaily: false
                )
                .frame(width: dryGeo.size.width, height: dryGeo.size.height, alignment: .top)
            }
        }
    }

    private func centerWeatherPillar(isPortrait: Bool, twoColumnDaily: Bool, compactDaily: Bool = false) -> some View {
        VStack(spacing: 0) {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(alignment: .leading, spacing: isPhoneIdiom ? 6 : 8.5) {
                    if viewModel.isFullScreenMode {
                        HallstatClockView(
                            use24Hour: viewModel.use24HourTime,
                            timeSize: fs(19.8, pad: 28.6),
                            dateSize: fs(12.65, pad: 17.6),
                            palette: palette,
                            appFont: viewModel.appFont,
                            spacing: 9,
                            timeZone: viewModel.activeWeather?.resolvedTimeZone() ?? .current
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
                                            .font(uiFont(fs(17.5, pad: 26), weight: .black))
                                            .foregroundColor(palette.textPrimary)
                                            .lineLimit(2)
                                            .multilineTextAlignment(.leading)
                                            .minimumScaleFactor(0.72)
                                        if !w.hazards.isEmpty {
                                            Text("\(w.hazards.count) \(w.hazards.count == 1 ? "Hazard" : "Hazards")")
                                                .font(uiFont(fs(8, pad: 11), weight: .bold))
                                                .foregroundColor(palette.solar)
                                                .lineLimit(1)
                                                .minimumScaleFactor(0.75)
                                                .padding(.horizontal, 7)
                                                .padding(.vertical, 2.5)
                                                .background(Capsule().fill(palette.solar.opacity(0.16)))
                                                .overlay(Capsule().strokeBorder(palette.solar.opacity(0.45), lineWidth: 1))
                                        }
                                    }
                                    HStack(spacing: 5) {
                                        let locSub = loc.isCurrentLocation
                                            ? ((w.airQuality != nil && viewModel.metricToggles.showPollen && w.pollen != nil) ? "Current" : "Current Location")
                                            : loc.region
                                        Text("\(locSub) | H:\(viewModel.tempUnit.formatTemp(w.highF)) L:\(viewModel.tempUnit.formatTemp(w.lowF))")
                                            .font(uiFont(fs(9.5, pad: 13), weight: .medium))
                                            .foregroundColor(palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.72)
                                        if let aqi = w.airQuality {
                                            let aqiCol = Color(hex: palette.isDark ? aqi.severity.darkHex : aqi.severity.lightHex)
                                            Text("AQI \(aqi.usAqi)")
                                                .font(uiFont(fs(8, pad: 10.5), weight: .heavy, tabular: true))
                                                .foregroundColor(aqiCol)
                                                .lineLimit(1)
                                                .minimumScaleFactor(0.75)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 1.5)
                                                .background(Capsule().fill(aqiCol.opacity(0.16)))
                                                .overlay(Capsule().strokeBorder(aqiCol.opacity(0.55), lineWidth: 1))
                                        }
                                        if viewModel.metricToggles.showPollen, let pollen = w.pollen {
                                            let pCol = Color(hex: palette.isDark ? pollen.level.darkHex : pollen.level.lightHex)
                                            Text(pollen.badgeText)
                                                .font(uiFont(fs(8, pad: 10.5), weight: .heavy, tabular: true))
                                                .foregroundColor(pCol)
                                                .lineLimit(1)
                                                .minimumScaleFactor(0.75)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 1.5)
                                                .background(Capsule().fill(pCol.opacity(0.16)))
                                                .overlay(Capsule().strokeBorder(pCol.opacity(0.55), lineWidth: 1))
                                        }
                                    }
                                    if !loc.isCurrentLocation {
                                        TimelineView(.everyMinute) { ctx in
                                            if !w.isSameTimeZone(as: refWeather, at: ctx.date) {
                                                Text(w.formattedCurrentTimeWithUtc(at: ctx.date, use24Hour: viewModel.use24HourTime))
                                                    .font(uiFont(fs(9, pad: 12), weight: .semibold, tabular: true))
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
                                        .font(uiFont(fs(27, pad: 42), weight: .black, tabular: true))
                                        .foregroundColor(palette.textPrimary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.65)
                                    Text(w.conditionLabel)
                                        .font(uiFont(fs(9, pad: 12), weight: .semibold))
                                        .foregroundColor(palette.textSecondary)
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.75)
                                }
                            }
                            .layoutPriority(1)
                        }
                    }

                    if viewModel.metricToggles.hasStripMetrics {
                        metricsGrid(w, isPortrait: isPortrait)
                    }

                    VStack(alignment: .leading, spacing: isPhoneIdiom ? 4 : 6) {
                        Text("REST OF DAY")
                            .font(uiFont(fs(8.5, pad: 10, maxScale: 1.4), weight: .bold))
                            .tracking(0.5)
                            .foregroundColor(palette.sectionHeader)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: isPhoneIdiom ? 3.5 : 5.5) {
                                ForEach(w.hourlyRestOfDay) { hr in
                                    VStack(spacing: isPhoneIdiom ? 1.5 : 3.5) {
                                        Text(hr.formattedTime(use24Hour: viewModel.use24HourTime))
                                            .font(uiFont(fs(8, pad: 10.5), weight: hr.isNow ? .black : .semibold, tabular: true))
                                            .foregroundColor(hr.isNow ? palette.accent : palette.textSecondary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                        HallstatWeatherIcon(
                                            code: hr.weatherCode,
                                            size: fs(13, pad: 18),
                                            palette: palette
                                        )
                                        .frame(height: fs(15, pad: 20, maxScale: 1.45))
                                        Text(viewModel.tempUnit.formatTemp(hr.tempF))
                                            .font(uiFont(fs(11.5, pad: 15.5), weight: .black, tabular: true))
                                            .foregroundColor(palette.textPrimary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                        Text(hr.precipProbPercent > 0 ? "\(hr.precipProbPercent)%" : hr.condition)
                                            .font(uiFont(fs(7.5, pad: 9.5), weight: .semibold, tabular: true))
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
                            .font(uiFont(fs(8.5, pad: 10, maxScale: 1.4), weight: .bold))
                            .tracking(0.5)
                            .foregroundColor(palette.sectionHeader)
                        if isPortrait {
                            ScrollView {
                                dailyRows(w.dailyForecast)
                            }
                            .frame(height: (isPhoneIdiom ? 122 : 165) * min(fontScale, 1.65))
                        } else if twoColumnDaily && w.dailyForecast.count >= 4 {
                            let half = (w.dailyForecast.count + 1) / 2
                            let leftDays = Array(w.dailyForecast.prefix(half))
                            let rightDays = Array(w.dailyForecast.dropFirst(half))
                            let minAll = w.dailyForecast.map(\.lowF).min() ?? 40
                            let maxAll = w.dailyForecast.map(\.highF).max() ?? 80
                            let span = max(1, maxAll - minAll)
                            HStack(alignment: .top, spacing: compactDaily ? 5 : (isPhoneIdiom ? 6 : 9)) {
                                dailyRowsSubset(leftDays, minAll: minAll, span: span, compact: compactDaily)
                                    .frame(maxWidth: .infinity, alignment: .top)
                                dailyRowsSubset(rightDays, minAll: minAll, span: span, compact: compactDaily)
                                    .frame(maxWidth: .infinity, alignment: .top)
                            }
                        } else {
                            dailyRows(w.dailyForecast)
                        }
                    }
                } else {
                    ProgressView("Fetching live forecast...")
                        .font(uiFont(13, weight: .medium))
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
                        .font(uiFont(fs(8.5, pad: 10.5, maxScale: 1.35), weight: stale ? .semibold : .light, tabular: true))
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
        let moon = AstronomyHelper.moonPhase()

        if isPortrait {
            return AnyView(
                HStack(alignment: .top, spacing: 8) {
                    if t.showSunrise || t.showSunset || t.showUv {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showSunrise { metricCell("Sunrise", sr, centered: false) }
                            if t.showSunset { metricCell("Sunset", ss, centered: false) }
                            if t.showUv { metricCell("UV", "\(Int(w.uvIndex.rounded()))", centered: false) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showFeelsLike || t.showHumidity || t.showVisibility {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showFeelsLike { metricCell("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF), centered: false) }
                            if t.showHumidity { metricCell("Humid", "\(w.humidityPercent)%", centered: false) }
                            if t.showVisibility { metricCell("Visib", viewModel.tempUnit.formatVisibility(w.visibilityMeters), centered: false) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if t.showWind || t.showWindGusts || t.showMoonPhase {
                        VStack(alignment: .leading, spacing: 6) {
                            if t.showWind { metricCell("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)", centered: false) }
                            if t.showWindGusts { metricCell("Gusts", viewModel.tempUnit.formatWind(w.windGustsMph), centered: false) }
                            if t.showMoonPhase { metricCell("Moon", moon.compactMetricLabel, centered: false, moonPhase: moon) }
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

        var items: [(String, String, MoonPhaseInfo?)] = []
        if t.showSunrise { items.append(("Sunrise", sr, nil)) }
        if t.showFeelsLike { items.append(("Feels", viewModel.tempUnit.formatTemp(w.feelsLikeF), nil)) }
        if t.showWind { items.append(("Wind", "\(viewModel.tempUnit.formatWind(w.windSpeedMph)) \(w.windCardinal)", nil)) }
        if t.showWindGusts { items.append(("Gusts", viewModel.tempUnit.formatWind(w.windGustsMph), nil)) }
        if t.showHumidity { items.append(("Humid", "\(w.humidityPercent)%", nil)) }
        if t.showVisibility { items.append(("Visib", viewModel.tempUnit.formatVisibility(w.visibilityMeters), nil)) }
        if t.showUv { items.append(("UV", "\(Int(w.uvIndex.rounded()))", nil)) }
        if t.showSunset { items.append(("Sunset", ss, nil)) }
        if t.showMoonPhase { items.append(("Moon", moon.compactMetricLabel, moon)) }

        let centerCells = !isPhoneIdiom
        if (fontScale <= (isPhoneIdiom ? 1.15 : 1.4) && items.count <= 6) || items.count <= 3 {
            return AnyView(
                HStack(alignment: .center, spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.0) { idx, item in
                        metricCell(item.0, item.1, centered: centerCells, moonPhase: item.2)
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
            let colCount = min(5, max(2, (items.count + 1) / 2))
            let cols = Array(repeating: GridItem(.flexible(), spacing: 8), count: colCount)
            return AnyView(
                LazyVGrid(columns: cols, alignment: centerCells ? .center : .leading, spacing: 7) {
                    ForEach(items, id: \.0) { item in
                        metricCell(item.0, item.1, centered: centerCells, moonPhase: item.2)
                    }
                }
                .padding(.horizontal, isPhoneIdiom ? 8 : 14)
                .padding(.vertical, isPhoneIdiom ? 6 : 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            )
        }
    }

    private func metricCell(_ label: String, _ value: String, centered: Bool, moonPhase: MoonPhaseInfo? = nil) -> some View {
        HStack(spacing: 4) {
            if let moon = moonPhase {
                Canvas { ctx, size in
                    let r = min(size.width, size.height) * 0.44
                    let c = CGPoint(x: size.width * 0.5, y: size.height * 0.5)
                    let darkSide = palette.isDark ? Color(hex: 0x1E293B) : Color(hex: 0xCBD5E1)
                    let litSide = palette.isDark ? Color(hex: 0xF8FAFC) : Color(hex: 0xF59E0B)
                    ctx.fill(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)), with: .color(darkSide))

                    let phase = moon.phaseFraction
                    let waxing = phase <= 0.5
                    let k = cos(phase * 2.0 * .pi)
                    var moonPath = Path()
                    let steps = 18
                    for i in 0...steps {
                        let theta = -.pi / 2.0 + (.pi * Double(i) / Double(steps))
                        let dy = CGFloat(sin(theta)) * r
                        let dxOuter = CGFloat(cos(theta)) * r * (waxing ? 1 : -1)
                        let pt = CGPoint(x: c.x + dxOuter, y: c.y + dy)
                        if i == 0 { moonPath.move(to: pt) } else { moonPath.addLine(to: pt) }
                    }
                    for i in stride(from: steps, through: 0, by: -1) {
                        let theta = -.pi / 2.0 + (.pi * Double(i) / Double(steps))
                        let dy = CGFloat(sin(theta)) * r
                        let dxTerm = CGFloat(cos(theta) * k) * r * (waxing ? 1 : -1)
                        moonPath.addLine(to: CGPoint(x: c.x + dxTerm, y: c.y + dy))
                    }
                    moonPath.closeSubpath()
                    ctx.fill(moonPath, with: .color(litSide))
                    ctx.stroke(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)), with: .color(palette.border), lineWidth: 1)
                }
                .frame(width: 12, height: 12)
            }
            VStack(alignment: centered ? .center : .leading, spacing: 1.5) {
                Text(label)
                    .font(uiFont(fs(8, pad: 10.5), weight: .bold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Text(value)
                    .font(uiFont(fs(10, pad: 14.5), weight: .heavy, tabular: true))
                    .foregroundColor(palette.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
        }
    }

    private func dailyRows(_ days: [DailyForecastItem]) -> some View {
        let minAll = days.map(\.lowF).min() ?? 40
        let maxAll = days.map(\.highF).max() ?? 80
        let span = max(1, maxAll - minAll)
        return dailyRowsSubset(days, minAll: minAll, span: span, compact: false)
    }

    private func dailyRowsSubset(_ days: [DailyForecastItem], minAll: Double, span: Double, compact: Bool = false) -> some View {
        let slotScale = min(fontScale, compact ? 1.18 : 1.35)
        let rowSpacing: CGFloat = compact ? 3.5 : (isPhoneIdiom ? 4 : 6)
        let hSpacing: CGFloat = compact ? 4.5 : (isPhoneIdiom ? 6 : 9)
        let dayW: CGFloat = (compact ? 29 : (isPhoneIdiom ? 34 : 46)) * slotScale
        let iconSlotW: CGFloat = (compact ? 33 : (isPhoneIdiom ? 40 : 54)) * slotScale
        let tempW: CGFloat = (compact ? 25 : (isPhoneIdiom ? 28 : 37)) * slotScale
        let rowMinH: CGFloat = (compact ? 25 : (isPhoneIdiom ? 28 : 36)) * min(fontScale, 1.45)

        return VStack(spacing: rowSpacing) {
            ForEach(days) { d in
                HStack(spacing: hSpacing) {
                    Text(d.dayLabel)
                        .font(uiFont(fs(compact ? 9.5 : 10.5, pad: 13.5), weight: .bold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.72)
                        .frame(width: dayW, alignment: .leading)

                    HStack(spacing: compact ? 2 : 3.5) {
                        HallstatWeatherIcon(
                            code: d.weatherCode,
                            size: fs(compact ? 11 : 12, pad: 16, maxScale: 1.4),
                            palette: palette
                        )
                        .frame(width: fs(compact ? 13 : 15, pad: 19, maxScale: 1.4), height: fs(compact ? 13 : 15, pad: 19, maxScale: 1.4))
                        if d.precipProbPercent > 0 {
                            Text("\(d.precipProbPercent)%")
                                .font(uiFont(fs(compact ? 7.5 : 8, pad: 10.5, maxScale: 1.35), weight: .bold, tabular: true))
                                .foregroundColor(palette.accent)
                                .lineLimit(1)
                                .minimumScaleFactor(0.7)
                        }
                    }
                    .frame(width: iconSlotW, alignment: .leading)

                    Text(viewModel.tempUnit.formatTemp(d.lowF))
                        .font(uiFont(fs(compact ? 9.5 : 10, pad: 13), weight: .semibold, tabular: true))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(width: tempW, alignment: .trailing)

                    GeometryReader { barGeo in
                        let start = CGFloat(max(0, min(0.9, (d.lowF - minAll) / span)))
                        let width = CGFloat(max(0.10, min(1.0 - Double(start), (d.highF - d.lowF) / span)))
                        let barH: CGFloat = compact ? 5.5 : (isPhoneIdiom ? 6 : 7.5)
                        ZStack(alignment: .leading) {
                            Capsule().fill(palette.border).frame(height: barH)
                            Capsule()
                                .fill(LinearGradient(colors: [palette.house, palette.solar], startPoint: .leading, endPoint: .trailing))
                                .frame(width: max(6, barGeo.size.width * width), height: barH)
                                .offset(x: barGeo.size.width * start)
                        }
                        .frame(maxHeight: .infinity, alignment: .center)
                    }
                    .frame(minWidth: 56, maxWidth: .infinity)
                    .frame(height: compact ? 8 : (isPhoneIdiom ? 8 : 10))

                    Text(viewModel.tempUnit.formatTemp(d.highF))
                        .font(uiFont(fs(compact ? 9.5 : 10.5, pad: 13.5), weight: .black, tabular: true))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(width: tempW, alignment: .trailing)
                }
                .padding(.horizontal, compact ? 6 : (isPhoneIdiom ? 8 : 11))
                .padding(.vertical, compact ? 3.5 : (isPhoneIdiom ? 4.5 : 6))
                .frame(minHeight: rowMinH)
                .background(RoundedRectangle(cornerRadius: 9).fill(palette.surfaceVariant))
                .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(palette.border.opacity(0.65), lineWidth: 1))
            }
        }
    }

    // MARK: - Right Pillar: Solar Outlook (with Daylight Arc) + Powerwall & Wall Connector

    private func powerwallPillar(isPortrait: Bool) -> some View {
        let s = viewModel.powerwallStats
        let wc = viewModel.wallConnectorStats
        let w = viewModel.activeWeather
        let t = viewModel.metricToggles
        let showSolarWidget = w != nil && (t.showSolarOutlook || t.showSunArcMoon)
        let valSize: CGFloat = isPortrait
            ? fs(21, pad: 24)
            : fs(16.5, pad: 19)
        let evColor = wc.isCharging ? palette.ev : (wc.vehicleConnected ? palette.solar : palette.textSecondary)
        let effV = s.voltageV ?? wc.gridVoltageV
        let effHz = s.frequencyHz ?? wc.gridHz
        let footer = (effV != nil && effHz != nil) ? String(format: "%.0fV %.0fHz", effV!, effHz!) : s.sourceLabel
        let spacing: CGFloat = isPhoneIdiom ? 5 : 8

        @ViewBuilder
        func solarSectionView() -> some View {
            if showSolarWidget, let w {
                HStack(spacing: 4) {
                    Image(systemName: "sun.max.fill")
                        .font(.system(size: fs(9.5, pad: 10.5, maxScale: 1.25), weight: .bold))
                        .foregroundColor(palette.solar)
                    Text(t.showSolarOutlook ? "SOLAR OUTLOOK" : "DAYLIGHT ARC")
                        .font(uiFont(fs(9.0, pad: 9.8, maxScale: 1.25), weight: .black))
                        .tracking(0.7)
                        .foregroundColor(palette.solar)
                        .lineLimit(1)
                    Spacer()
                }
                .padding(.trailing, (viewModel.isFullScreenMode && !isPortrait) ? (isPhoneIdiom ? 66 : 74) : 0)
                .frame(minHeight: viewModel.isFullScreenMode && !isPortrait ? pillarHeaderHeight : 16)

                solarOutlookCard(w)
            }
        }

        @ViewBuilder
        func powerwallHeaderView() -> some View {
            HStack(spacing: 4) {
                Image(systemName: "bolt.fill")
                    .font(.system(size: fs(9.5, pad: 10.5, maxScale: 1.25), weight: .bold))
                    .foregroundColor(palette.battery)
                Text("POWERWALL")
                    .font(uiFont(fs(9.0, pad: 9.8, maxScale: 1.25), weight: .black))
                    .tracking(0.7)
                    .foregroundColor(palette.battery)
                    .lineLimit(1)
                Spacer()
                if !viewModel.isFullScreenMode {
                    headerPill("Setup") {
                        viewModel.settingsTab = 2
                        viewModel.showSettings = true
                    }
                }
            }
            .padding(.trailing, (!showSolarWidget && viewModel.isFullScreenMode && !isPortrait) ? (isPhoneIdiom ? 66 : 74) : 0)
            .frame(minHeight: (!showSolarWidget && viewModel.isFullScreenMode && !isPortrait) ? pillarHeaderHeight : 18)
        }

        return VStack(alignment: .leading, spacing: spacing) {
            if isPortrait {
                solarSectionView()
                powerwallHeaderView()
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
                    let estSolarH: CGFloat = showSolarWidget
                        ? (isPhoneIdiom ? 98 : 110) * min(fontScale, 1.25)
                        : 0
                    let estBatteryH: CGFloat = (isPhoneIdiom ? 168 : 278) * min(fontScale, 1.32) + estSolarH
                    let minTileH: CGFloat = (isPhoneIdiom ? 42 : 56) * min(fontScale, 1.55)
                    let naturalTileH = (pwGeo.size.height - estBatteryH - spacing * 4) / 3.0
                    let canFill = naturalTileH >= minTileH && s.errorMessage == nil

                    if canFill {
                        VStack(alignment: .leading, spacing: spacing) {
                            solarSectionView()
                            powerwallHeaderView()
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
                            VStack(alignment: .leading, spacing: spacing) {
                                solarSectionView()
                                powerwallHeaderView()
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
                    .font(uiFont(fs(7.5, pad: 9, maxScale: 1.3), weight: .bold))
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
                        .font(uiFont(fs(7.5, pad: 9.5, maxScale: 1.35), weight: .semibold, tabular: true))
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
                    .font(uiFont(fs(38, pad: 47, maxScale: 1.55), weight: .black, tabular: true))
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
                    .font(uiFont(fs(8, pad: 9.8, maxScale: 1.35), weight: .semibold))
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
                        .font(uiFont(fs(isPortrait ? 9 : 8, pad: 10.5, maxScale: 1.65), weight: .black))
                        .foregroundColor(color)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                    Spacer(minLength: 2)
                    Image(systemName: icon)
                        .font(.system(size: fs(11, pad: 14, maxScale: 1.55)))
                        .foregroundColor(color)
                }
                Text(sub)
                    .font(uiFont(fs(isPortrait ? 8.5 : 7.5, pad: 10, maxScale: 1.65), weight: .semibold))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }

            if centerValue {
                Spacer(minLength: 2)
                HStack(alignment: .lastTextBaseline, spacing: 2) {
                    Text(val)
                        .font(uiFont(valSize, weight: .black, tabular: true))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.42)
                    Text(unit)
                        .font(uiFont(fs(9, pad: 10.5, maxScale: 1.5), weight: .bold))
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
                        .font(uiFont(valSize, weight: .black, tabular: true))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.42)
                    Text(unit)
                        .font(uiFont(fs(isPortrait ? 9 : 7.5, pad: 10, maxScale: 1.5), weight: .bold))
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
                        .font(uiFont(fs(isPortrait ? 9 : 8, pad: 10.5, maxScale: 1.65), weight: .black))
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
                    .font(uiFont(fs(isPortrait ? 8 : 7.5, pad: 9.5, maxScale: 1.55), weight: .medium, tabular: true))
                    .foregroundColor(palette.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }

            if centerValue {
                Spacer(minLength: 2)
                Text("\(percent)%")
                    .font(uiFont(valSize, weight: .black, tabular: true))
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
                        .font(uiFont(valSize, weight: .black, tabular: true))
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
                .font(uiFont(10, weight: .bold))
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
    var appFont: AppFont = .sans
    var spacing: CGFloat = 8
    var timeZone: TimeZone = .current

    private func formattedTime(_ date: Date) -> String {
        let f = DateFormatter()
        f.timeZone = timeZone
        f.dateFormat = use24Hour ? "HH:mm" : "h:mm a"
        return f.string(from: date)
    }

    private func formattedDate(_ date: Date) -> String {
        let f = DateFormatter()
        f.timeZone = timeZone
        f.dateFormat = "EEE, MMM d"
        return f.string(from: date)
    }

    var body: some View {
        TimelineView(.everyMinute) { context in
            HStack(spacing: spacing) {
                Text(formattedTime(context.date))
                    .font(appFont.font(size: timeSize, weight: .black, tabularDigits: true))
                    .foregroundColor(palette.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Text(formattedDate(context.date))
                    .font(appFont.font(size: dateSize, weight: .semibold))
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

                let dimLine = palette.border.opacity(0.55)
                let houseFill = palette.isDark ? Color(hex: 0x1A2130) : Color(hex: 0xE6DFD2)
                let roofIdleFill = palette.isDark ? Color(hex: 0x242D40) : Color(hex: 0xD7CEBE)
                let pwBodyFill = palette.isDark ? Color(hex: 0x263042) : Color.white

                // Vector Sun & Rays above Solar Array when solar is generating
                if solarActive {
                    let sunCenter = CGPoint(x: w * 0.72, y: h * 0.16)
                    let glowR: CGFloat = 15 + pulse * 5
                    let sunGlow = CGRect(x: sunCenter.x - glowR, y: sunCenter.y - glowR, width: glowR * 2, height: glowR * 2)
                    ctx.fill(
                        Path(ellipseIn: sunGlow),
                        with: .radialGradient(
                            Gradient(colors: [palette.solar.opacity(0.44 + Double(pulse) * 0.18), palette.solar.opacity(0.0)]),
                            center: sunCenter,
                            startRadius: 2,
                            endRadius: glowR
                        )
                    )
                    var rays = Path()
                    for ray in 0..<8 {
                        let ang = Double(ray) * (.pi / 4.0)
                        let r0: CGFloat = 6.2
                        let r1: CGFloat = 9.4 + pulse * 1.4
                        rays.move(to: CGPoint(x: sunCenter.x + CGFloat(cos(ang)) * r0, y: sunCenter.y + CGFloat(sin(ang)) * r0))
                        rays.addLine(to: CGPoint(x: sunCenter.x + CGFloat(cos(ang)) * r1, y: sunCenter.y + CGFloat(sin(ang)) * r1))
                    }
                    ctx.stroke(rays, with: .color(palette.solar.opacity(0.88)), style: StrokeStyle(lineWidth: 1.25, lineCap: .round))
                    ctx.fill(Path(ellipseIn: CGRect(x: sunCenter.x - 4.4, y: sunCenter.y - 4.4, width: 8.8, height: 8.8)), with: .color(palette.solar))
                }

                let groundY = h * 0.86
                let garageL = w * 0.05
                let houseL = w * 0.30
                let houseR = w * 0.69
                let eaveY = h * 0.44
                let ridgeY = h * 0.18

                var ground = Path()
                ground.move(to: CGPoint(x: w * 0.03, y: groundY))
                ground.addLine(to: CGPoint(x: w * 0.97, y: groundY))
                ctx.stroke(ground, with: .color(palette.border.opacity(0.55)), lineWidth: 1.1)

                // 1. Attached Left Garage + Wall Connector + Vector Side-Profile Generic Car
                let garageTop = h * 0.50
                let garageRect = CGRect(x: garageL, y: garageTop, width: houseL - garageL + 2, height: groundY - garageTop)
                ctx.fill(Path(roundedRect: garageRect, cornerRadius: 2), with: .color(houseFill.opacity(0.92)))
                ctx.stroke(Path(roundedRect: garageRect, cornerRadius: 2), with: .color(palette.border), lineWidth: 1.1)

                var garageRoof = Path()
                garageRoof.move(to: CGPoint(x: garageL - 3, y: garageTop))
                garageRoof.addLine(to: CGPoint(x: houseL + 2, y: h * 0.39))
                garageRoof.addLine(to: CGPoint(x: houseL + 2, y: garageTop))
                garageRoof.closeSubpath()
                ctx.fill(garageRoof, with: .color(roofIdleFill))
                ctx.stroke(garageRoof, with: .color(palette.border), lineWidth: 1.1)

                let chargerCenter = CGPoint(x: houseL - 3.5, y: garageTop + (groundY - garageTop) * 0.42)
                if showWallCharger {
                    let carCol = evCharging ? palette.ev : (evPlugged ? palette.solar : palette.textSecondary.opacity(0.62))
                    let chargerBox = CGRect(x: chargerCenter.x - 2.0, y: chargerCenter.y - 4.0, width: 4.0, height: 8.0)
                    ctx.fill(Path(roundedRect: chargerBox, cornerRadius: 1.4), with: .color(pwBodyFill))
                    ctx.stroke(Path(roundedRect: chargerBox, cornerRadius: 1.4), with: .color(carCol), lineWidth: 1.0)

                    let carL = garageL + 3.5
                    let carR = max(carL + 16, houseL - 6.8)
                    let carSpan = carR - carL
                    let wheelR = min(4.2, max(2.1, carSpan * 0.115))
                    let wheelY = groundY - wheelR - 0.6
                    let bodyBottom = wheelY - wheelR * 0.15
                    let beltY = bodyBottom - (groundY - garageTop) * 0.25
                    let roofY = beltY - (groundY - garageTop) * 0.22

                    var carBody = Path()
                    carBody.move(to: CGPoint(x: carL, y: bodyBottom))
                    carBody.addLine(to: CGPoint(x: carL, y: beltY + 1.8))
                    carBody.addQuadCurve(to: CGPoint(x: carL + carSpan * 0.22, y: beltY - 0.4), control: CGPoint(x: carL + carSpan * 0.04, y: beltY))
                    carBody.addLine(to: CGPoint(x: carL + carSpan * 0.36, y: roofY))
                    carBody.addLine(to: CGPoint(x: carL + carSpan * 0.73, y: roofY))
                    carBody.addLine(to: CGPoint(x: carL + carSpan * 0.88, y: beltY - 0.3))
                    carBody.addQuadCurve(to: CGPoint(x: carR, y: beltY + 2.0), control: CGPoint(x: carR, y: beltY))
                    carBody.addLine(to: CGPoint(x: carR, y: bodyBottom))
                    carBody.closeSubpath()

                    ctx.fill(carBody, with: .color(carCol.opacity(evCharging ? (0.30 + Double(pulse) * 0.15) : 0.18)))
                    ctx.stroke(carBody, with: .color(carCol), style: StrokeStyle(lineWidth: 1.25, lineJoin: .round))

                    var cabinGlass = Path()
                    cabinGlass.move(to: CGPoint(x: carL + carSpan * 0.27, y: beltY - 0.6))
                    cabinGlass.addLine(to: CGPoint(x: carL + carSpan * 0.38, y: roofY + 1.4))
                    cabinGlass.addLine(to: CGPoint(x: carL + carSpan * 0.70, y: roofY + 1.4))
                    cabinGlass.addLine(to: CGPoint(x: carL + carSpan * 0.81, y: beltY - 0.6))
                    cabinGlass.closeSubpath()
                    ctx.fill(cabinGlass, with: .color((palette.isDark ? Color(hex: 0x0F172A) : Color.white).opacity(0.75)))

                    var pillar = Path()
                    pillar.move(to: CGPoint(x: carL + carSpan * 0.55, y: roofY + 1.4))
                    pillar.addLine(to: CGPoint(x: carL + carSpan * 0.55, y: beltY - 0.6))
                    ctx.stroke(pillar, with: .color(carCol.opacity(0.75)), lineWidth: 0.9)

                    // Headlight accent
                    ctx.fill(
                        Path(ellipseIn: CGRect(x: carL + 0.6, y: beltY + 0.8, width: 2.2, height: 2.2)),
                        with: .color(evCharging ? .white : palette.solar.opacity(0.85))
                    )

                    // Front & Rear Wheels with Alloy Hubs
                    let tireFill = palette.isDark ? Color(hex: 0x0B1120) : Color(hex: 0x1E293B)
                    for wx in [carL + carSpan * 0.22, carL + carSpan * 0.78] {
                        let wRect = CGRect(x: wx - wheelR, y: wheelY - wheelR, width: wheelR * 2, height: wheelR * 2)
                        ctx.fill(Path(ellipseIn: wRect), with: .color(tireFill))
                        ctx.stroke(Path(ellipseIn: wRect), with: .color(carCol), lineWidth: 1.1)
                        let hubR = wheelR * 0.42
                        ctx.fill(
                            Path(ellipseIn: CGRect(x: wx - hubR, y: wheelY - hubR, width: hubR * 2, height: hubR * 2)),
                            with: .color(palette.textPrimary.opacity(0.82))
                        )
                    }

                    if evPlugged || evCharging {
                        let portPos = CGPoint(x: carR - 1.2, y: beltY + 1.0)
                        var cable = Path()
                        cable.move(to: CGPoint(x: chargerCenter.x - 1.8, y: chargerCenter.y + 2.4))
                        cable.addQuadCurve(
                            to: portPos,
                            control: CGPoint(x: (chargerCenter.x + portPos.x) * 0.5, y: max(chargerCenter.y, portPos.y) + 4.8)
                        )
                        ctx.stroke(cable, with: .color(evCharging ? palette.ev : palette.solar), style: StrokeStyle(lineWidth: 1.15, lineCap: .round))
                    }
                }

                // 2. Modern Main House Body
                let houseW = houseR - houseL
                let houseRect = CGRect(x: houseL, y: eaveY, width: houseW, height: groundY - eaveY)
                ctx.fill(Path(houseRect), with: .color(houseFill))
                ctx.stroke(Path(houseRect), with: .color(palette.border), lineWidth: 1.2)

                // 3. Sleek Powerwall Monolith on LEFT side of House (separated from right-side Grid entry!)
                let pwW: CGFloat = 10.5
                let pwH: CGFloat = max(18, (groundY - eaveY) * 0.62)
                let pwRect = CGRect(x: houseL + 5.5, y: groundY - pwH - 2, width: pwW, height: pwH)
                ctx.fill(Path(roundedRect: pwRect, cornerRadius: 2.5), with: .color(pwBodyFill))
                ctx.stroke(Path(roundedRect: pwRect, cornerRadius: 2.5), with: .color(palette.battery.opacity(0.9)), lineWidth: 1.25)
                let socFrac = CGFloat(max(0.08, min(1.0, stats.batteryPercent / 100.0)))
                let ledH = (pwH - 4) * socFrac
                let ledRect = CGRect(x: pwRect.maxX - 3.0, y: pwRect.maxY - 2 - ledH, width: 1.8, height: ledH)
                ctx.fill(Path(roundedRect: ledRect, cornerRadius: 0.9), with: .color(palette.battery.opacity(pwCharging ? (0.65 + Double(pulse) * 0.35) : 1.0)))

                // 4. Two-Pane Illuminated Living Room Window on RIGHT side of House
                let winW = max(13, houseW * 0.34)
                let winH = max(10, (groundY - eaveY) * 0.38)
                let winRect = CGRect(x: houseL + houseW * 0.48, y: eaveY + (groundY - eaveY) * 0.25, width: winW, height: winH)
                let winCol = houseActive ? palette.house : palette.textSecondary.opacity(0.38)
                ctx.fill(Path(roundedRect: winRect, cornerRadius: 3), with: .color(winCol.opacity(houseActive ? (0.28 + Double(pulse) * 0.12) : 0.10)))
                ctx.stroke(Path(roundedRect: winRect, cornerRadius: 3), with: .color(winCol), lineWidth: 1.2)
                var mullions = Path()
                mullions.move(to: CGPoint(x: winRect.midX, y: winRect.minY + 1))
                mullions.addLine(to: CGPoint(x: winRect.midX, y: winRect.maxY - 1))
                mullions.move(to: CGPoint(x: winRect.minX + 1, y: winRect.midY))
                mullions.addLine(to: CGPoint(x: winRect.maxX - 1, y: winRect.midY))
                ctx.stroke(mullions, with: .color(winCol.opacity(0.65)), lineWidth: 0.9)

                // 5. Overhanging Pitched Solar Array Roof with Multi-Cell PV Grid
                var roof = Path()
                let roofPeakX = (houseL + houseR) * 0.50
                roof.move(to: CGPoint(x: houseL - 5.5, y: eaveY))
                roof.addLine(to: CGPoint(x: roofPeakX, y: ridgeY))
                roof.addLine(to: CGPoint(x: houseR + 5.5, y: eaveY))
                roof.closeSubpath()
                ctx.fill(roof, with: .color(solarActive ? palette.solar.opacity(0.22 + Double(pulse) * 0.10) : roofIdleFill))
                ctx.stroke(roof, with: .color(solarActive ? palette.solar : palette.border), style: StrokeStyle(lineWidth: solarActive ? 1.6 : 1.2, lineJoin: .round))

                var panelLines = Path()
                for frac in [0.36, 0.68] {
                    let py = ridgeY + (eaveY - ridgeY) * frac
                    let halfSpan = (houseW * 0.5 + 5.0) * frac
                    panelLines.move(to: CGPoint(x: roofPeakX - halfSpan + 1.5, y: py))
                    panelLines.addLine(to: CGPoint(x: roofPeakX + halfSpan - 1.5, y: py))
                }
                panelLines.move(to: CGPoint(x: roofPeakX, y: ridgeY + 2))
                panelLines.addLine(to: CGPoint(x: roofPeakX, y: eaveY))
                ctx.stroke(panelLines, with: .color(solarActive ? palette.solar.opacity(0.76) : palette.border.opacity(0.55)), lineWidth: 0.9)

                // 6. Tapered Steel Lattice Utility Transmission Tower on Far Right
                let gridX = w * 0.89
                let towerTopY = h * 0.27
                let baseHalf: CGFloat = 6.8
                let topHalf: CGFloat = 2.6
                let gridCol = !stats.gridConnected ? palette.danger : ((gridPulling || gridExporting) ? palette.grid : palette.textSecondary.opacity(0.62))
                var tower = Path()
                tower.move(to: CGPoint(x: gridX - baseHalf, y: groundY))
                tower.addLine(to: CGPoint(x: gridX - topHalf, y: towerTopY))
                tower.addLine(to: CGPoint(x: gridX, y: towerTopY - 4))
                tower.addLine(to: CGPoint(x: gridX + topHalf, y: towerTopY))
                tower.addLine(to: CGPoint(x: gridX + baseHalf, y: groundY))
                // X-bracing & dual cross-arms
                let midTowerY = (groundY + towerTopY) * 0.54
                tower.move(to: CGPoint(x: gridX - baseHalf * 0.85, y: groundY - 2))
                tower.addLine(to: CGPoint(x: gridX + topHalf * 1.45, y: midTowerY))
                tower.move(to: CGPoint(x: gridX + baseHalf * 0.85, y: groundY - 2))
                tower.addLine(to: CGPoint(x: gridX - topHalf * 1.45, y: midTowerY))
                tower.move(to: CGPoint(x: gridX - 9, y: towerTopY + 5))
                tower.addLine(to: CGPoint(x: gridX + 9, y: towerTopY + 5))
                tower.move(to: CGPoint(x: gridX - 6.5, y: towerTopY + 12))
                tower.addLine(to: CGPoint(x: gridX + 6.5, y: towerTopY + 12))
                ctx.stroke(tower, with: .color(gridCol), style: StrokeStyle(lineWidth: 1.3, lineCap: .round, lineJoin: .round))

                // 7. Physically Accurate Direct Conduits (Grid -> House goes STRAIGHT to House, never through Battery!)
                let homeNode = CGPoint(x: winRect.midX, y: winRect.midY)
                let pwTopNode = CGPoint(x: pwRect.midX, y: pwRect.minY)
                let pwRightNode = CGPoint(x: pwRect.maxX, y: pwRect.midY)
                let pwBottomNode = CGPoint(x: pwRect.midX, y: pwRect.maxY)
                let solarHouseEntry = CGPoint(x: homeNode.x, y: eaveY - 1.5)
                let solarPwEntry = CGPoint(x: pwTopNode.x, y: eaveY - 1.5)
                let gridConnectNode = CGPoint(x: gridX - 6, y: homeNode.y)

                func drawDirectConduit(_ pts: [CGPoint], active: Bool, color: Color, drawIdle: Bool = true) {
                    guard pts.count >= 2 else { return }
                    var path = Path()
                    path.move(to: pts[0])
                    for pt in pts.dropFirst() {
                        path.addLine(to: pt)
                    }
                    if active {
                        ctx.stroke(path, with: .color(color.opacity(0.28)), style: StrokeStyle(lineWidth: 4.8, lineCap: .round, lineJoin: .round))
                        ctx.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: 1.9, lineCap: .round, lineJoin: .round))
                        for idx in 0..<2 {
                            let t = (phase + CGFloat(idx) * 0.5).truncatingRemainder(dividingBy: 1.0)
                            let orb = Self.pointAlongPolyline(pts, progress: t)
                            ctx.fill(Path(ellipseIn: CGRect(x: orb.x - 4.4, y: orb.y - 4.4, width: 8.8, height: 8.8)), with: .color(color.opacity(0.36)))
                            ctx.fill(Path(ellipseIn: CGRect(x: orb.x - 2.2, y: orb.y - 2.2, width: 4.4, height: 4.4)), with: .color(Color.white.opacity(0.94)))
                        }
                    } else if drawIdle {
                        ctx.stroke(path, with: .color(dimLine), style: StrokeStyle(lineWidth: 1.0, lineCap: .round, dash: [2.8, 2.8]))
                    }
                }

                // A. Direct Grid <-> House conduit (straight horizontal line on the right, completely clear of Powerwall!)
                let gridToHouseActive = stats.gridConnected && gridPulling && (houseActive || !pwCharging)
                let houseToGridActive = stats.gridConnected && gridExporting
                if gridToHouseActive {
                    drawDirectConduit([gridConnectNode, homeNode], active: true, color: palette.grid)
                } else if houseToGridActive {
                    drawDirectConduit([homeNode, gridConnectNode], active: true, color: palette.battery)
                } else {
                    drawDirectConduit([gridConnectNode, homeNode], active: false, color: palette.grid)
                }

                // B. Dedicated Grid -> Powerwall lower branch ONLY when charging battery from grid without solar
                if stats.gridConnected && gridPulling && pwCharging && !solarActive {
                    let underY = groundY - 1.2
                    drawDirectConduit(
                        [CGPoint(x: gridX - 5, y: underY - 3), CGPoint(x: houseR + 3, y: underY), CGPoint(x: pwBottomNode.x, y: underY), pwBottomNode],
                        active: true,
                        color: palette.grid,
                        drawIdle: false
                    )
                }

                // C. Solar -> House
                drawDirectConduit([solarHouseEntry, homeNode], active: solarActive && (houseActive || gridExporting), color: palette.solar)

                // D. Solar -> Powerwall
                if solarActive && pwCharging {
                    drawDirectConduit([solarPwEntry, pwTopNode], active: true, color: palette.solar, drawIdle: false)
                }

                // E. Powerwall -> House
                drawDirectConduit([pwRightNode, CGPoint(x: winRect.minX, y: pwRightNode.y)], active: pwDischarging, color: palette.battery)

                // F. Home / Solar / Battery -> EV Wall Connector
                if showWallCharger {
                    let evSource = pwDischarging ? pwTopNode : CGPoint(x: houseL + 3.5, y: chargerCenter.y)
                    drawDirectConduit([evSource, CGPoint(x: houseL, y: chargerCenter.y), chargerCenter], active: evCharging, color: evCharging ? palette.ev : palette.solar)
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 2)
        .background(RoundedRectangle(cornerRadius: 9).fill(palette.surfaceVariant.opacity(palette.isBlack ? 0.85 : 0.55)))
        .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(palette.border.opacity(0.8), lineWidth: 1))
    }
}

// MARK: - Precipitation Timeline & Weather Map Views (iOS & iPadOS)

extension HallstatRootView {
    func precipitationTimelineCard(_ w: LocationWeather) -> some View {
        let timeline = w.todayTimeline.isEmpty ? Array(w.hourlyRestOfDay.prefix(18)) : w.todayTimeline
        let totalMm = w.effectiveTodayPrecipMm()
        let maxProb = w.maxTodayPrecipProb()
        let peakMm = timeline.map(\.precipitationMm).max() ?? 0.0
        let chartScaleMm = max(3.2, peakMm * 1.18)
        let summary = w.precipitationWindowSummary(tempUnit: viewModel.tempUnit, use24Hour: viewModel.use24HourTime)

        let tickIndices: [Int] = {
            guard !timeline.isEmpty else { return [] }
            if timeline.count >= 20 {
                return [0, 4, 8, 12, 16, 20].filter { $0 < timeline.count }
            }
            let step = max(1, timeline.count / 5)
            return Array(stride(from: 0, to: timeline.count, by: step).prefix(6))
        }()

        return VStack(alignment: .leading, spacing: isPhoneIdiom ? 3 : 4) {
            HStack(spacing: 5) {
                Image(systemName: "drop.fill")
                    .font(.system(size: fs(9.5, pad: 11.5)))
                    .foregroundColor(palette.accent)
                Text("PRECIPITATION TIMELINE")
                    .font(uiFont(fs(8.2, pad: 9.5, maxScale: 1.35), weight: .black))
                    .tracking(0.6)
                    .foregroundColor(palette.accent)
                    .lineLimit(1)
                Spacer(minLength: 4)
                Text("\(viewModel.tempUnit.formatPrecip(totalMm)) today")
                    .font(uiFont(fs(7.6, pad: 9, maxScale: 1.3), weight: .heavy, tabular: true))
                    .foregroundColor(palette.accent)
                    .padding(.horizontal, 6.5)
                    .padding(.vertical, 1.5)
                    .background(Capsule().fill(palette.accent.opacity(0.15)))
                    .overlay(Capsule().strokeBorder(palette.accent.opacity(0.45), lineWidth: 1))
                if maxProb > 0 {
                    Text("\(maxProb)% max")
                        .font(uiFont(fs(7.2, pad: 8.5, maxScale: 1.3), weight: .bold, tabular: true))
                        .foregroundColor(palette.textSecondary)
                        .padding(.horizontal, 5.5)
                        .padding(.vertical, 1.5)
                        .background(Capsule().fill(palette.surfaceVariant))
                        .overlay(Capsule().strokeBorder(palette.border, lineWidth: 1))
                }
            }

            Text(summary)
                .font(uiFont(fs(8, pad: 9.8, maxScale: 1.35), weight: .semibold))
                .foregroundColor(palette.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)

            VStack(spacing: 2) {
                Canvas { ctx, size in
                    let cw = size.width
                    let ch = size.height
                    guard cw > 20, ch > 16, !timeline.isEmpty else { return }

                    for lvl in [0.25, 0.55, 0.85] {
                        let y = ch * CGFloat(1.0 - lvl)
                        var gridLine = Path()
                        gridLine.move(to: CGPoint(x: 0, y: y))
                        gridLine.addLine(to: CGPoint(x: cw, y: y))
                        ctx.stroke(
                            gridLine,
                            with: .color(palette.border.opacity(0.45)),
                            style: StrokeStyle(lineWidth: 1, dash: [4, 4])
                        )
                    }

                    let count = timeline.count
                    let slotW = cw / CGFloat(count)
                    let barW = min(16, max(3, slotW * 0.62))
                    var curvePoints: [CGPoint] = []

                    for (idx, item) in timeline.enumerated() {
                        let cx = slotW * (CGFloat(idx) + 0.5)
                        let barLeft = cx - barW * 0.5
                        let alpha: Double = item.isPast ? 0.44 : 0.94

                        if item.precipProbPercent > 0 {
                            let probH = max(3, ch * CGFloat(item.precipProbPercent) / 100.0 * 0.82)
                            let pRect = CGRect(x: barLeft, y: ch - probH, width: barW, height: probH)
                            ctx.fill(Path(roundedRect: pRect, cornerRadius: 3), with: .color(palette.accent.opacity(item.isPast ? 0.08 : 0.14)))
                        }

                        let rawFrac = min(1.0, max(0.0, item.precipitationMm / chartScaleMm))
                        let barH: CGFloat
                        if item.precipitationMm >= 0.03 {
                            barH = max(5, CGFloat(rawFrac) * (ch - 6))
                        } else if item.precipProbPercent >= 30 {
                            barH = 3.5
                        } else {
                            barH = 0
                        }

                        if barH > 0 {
                            let barCol: Color = item.precipitationMm >= 7.5
                                ? palette.grid
                                : (item.precipitationMm >= 2.5 ? palette.accent : palette.house)
                            let bRect = CGRect(x: barLeft, y: ch - barH, width: barW, height: barH)
                            ctx.fill(Path(roundedRect: bRect, cornerRadius: 3), with: .color(barCol.opacity(alpha)))
                        }

                        curvePoints.append(CGPoint(x: cx, y: ch - max(1, barH)))

                        if item.isNow {
                            var nowLine = Path()
                            nowLine.move(to: CGPoint(x: cx, y: 1))
                            nowLine.addLine(to: CGPoint(x: cx, y: ch))
                            ctx.stroke(nowLine, with: .color(palette.solar.opacity(0.9)), lineWidth: 1.8)
                            ctx.fill(Path(ellipseIn: CGRect(x: cx - 3.2, y: 1.5, width: 6.4, height: 6.4)), with: .color(palette.solar))
                        }
                    }

                    if curvePoints.count >= 2 && timeline.contains(where: { $0.precipitationMm >= 0.05 }) {
                        var curve = Path()
                        curve.move(to: curvePoints[0])
                        for i in 1..<curvePoints.count {
                            let prev = curvePoints[i - 1]
                            let curr = curvePoints[i]
                            let midX = (prev.x + curr.x) * 0.5
                            curve.addCurve(
                                to: curr,
                                control1: CGPoint(x: midX, y: prev.y),
                                control2: CGPoint(x: midX, y: curr.y)
                            )
                        }
                        ctx.stroke(curve, with: .color(palette.house.opacity(0.82)), style: StrokeStyle(lineWidth: 1.6, lineCap: .round))
                    }
                }
                .frame(height: isPhoneIdiom ? 44 : 53)

                if !tickIndices.isEmpty {
                    HStack {
                        ForEach(Array(tickIndices.enumerated()), id: \.offset) { pair in
                            let item = timeline[pair.element]
                            Text(item.isNow ? "Now" : item.shortAxisLabel(use24Hour: viewModel.use24HourTime))
                                .font(uiFont(fs(6.8, pad: 8.2, maxScale: 1.3), weight: item.isNow ? .black : .semibold, tabular: true))
                                .foregroundColor(item.isNow ? palette.solar : palette.textSecondary)
                            if pair.offset < tickIndices.count - 1 {
                                Spacer(minLength: 2)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 6.5)
            .padding(.vertical, 4)
            .background(RoundedRectangle(cornerRadius: 8).fill(palette.surfaceVariant.opacity(0.6)))
            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(palette.border.opacity(0.75), lineWidth: 1))
        }
        .padding(.horizontal, isPhoneIdiom ? 9 : 10)
        .padding(.vertical, isPhoneIdiom ? 5 : 6)
        .background(RoundedRectangle(cornerRadius: 14).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
    }

    private func parseIsoMinutesOfDay(_ iso: String) -> Int? {
        let parts = iso.split(separator: "T")
        guard parts.count == 2 else { return nil }
        let tPart = String(parts[1])
        guard tPart.count >= 5,
              let hh = Int(tPart.prefix(2)),
              let mm = Int(tPart.dropFirst(3).prefix(2)) else { return nil }
        return min(23, max(0, hh)) * 60 + min(59, max(0, mm))
    }

    func solarOutlookCard(_ w: LocationWeather) -> some View {
        let showSolar = viewModel.metricToggles.showSolarOutlook
        let showDaylightArc = viewModel.metricToggles.showSunArcMoon
        let rawTimeline = w.todayTimeline.isEmpty ? Array(w.hourlyRestOfDay.prefix(18)) : w.todayTimeline
        let peakW = Int(w.peakSolarWm2().rounded())
        let summary = w.solarOutlookSummary(use24Hour: viewModel.use24HourTime)
        let srMins = parseIsoMinutesOfDay(w.sunriseIso) ?? 420
        let ssMins = max(srMins + 60, parseIsoMinutesOfDay(w.sunsetIso) ?? 1050)
        let spanMins = max(60, ssMins - srMins)

        return TimelineView(.everyMinute) { ctx in
            let tz = w.resolvedTimeZone()
            let daylight = AstronomyHelper.daylightProgress(
                sunriseIso: w.sunriseIso,
                sunsetIso: w.sunsetIso,
                timeZone: tz,
                now: ctx.date
            )
            let effectiveTimeline: [HourlyForecastItem] = {
                if rawTimeline.contains(where: { $0.shortwaveRadiationWm2 > 1.0 }) {
                    return rawTimeline
                }
                var cal = Calendar(identifier: .gregorian)
                cal.timeZone = tz
                let doy = cal.ordinality(of: .day, in: .year, for: ctx.date) ?? 355
                let curHr = cal.component(.hour, from: ctx.date)
                let offSec = w.resolvedOffsetSeconds(at: ctx.date)
                let estLon = (Double(offSec) / 3600.0) * 15.0
                let fmt = DateFormatter()
                fmt.locale = Locale(identifier: "en_US_POSIX")
                fmt.timeZone = tz
                fmt.dateFormat = "yyyy-MM-dd"
                let datePrefix = fmt.string(from: ctx.date)
                return (0...23).map { hr in
                    let wm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                        latitude: w.latitude,
                        longitude: estLon,
                        dayOfYear: doy,
                        utcOffsetSeconds: offSec,
                        localMinutesOfDay: Double(hr) * 60.0 - 30.0,
                        cloudCoverPercent: w.cloudCoverPercent
                    )
                    return HourlyForecastItem(
                        timeLabel: "\(hr):00",
                        tempF: w.tempF,
                        weatherCode: w.weatherCode,
                        condition: w.conditionLabel,
                        precipProbPercent: 0,
                        isNow: hr == curHr,
                        isoTimestamp: String(format: "%@T%02d:00", datePrefix, hr),
                        precipitationMm: 0.0,
                        cloudCoverPercent: w.cloudCoverPercent,
                        isPast: hr < curHr,
                        shortwaveRadiationWm2: wm2
                    )
                }
            }()
            let effectivePeakW = max(peakW, Int((effectiveTimeline.map(\.shortwaveRadiationWm2).max() ?? 0.0).rounded()))
            let effectiveScaleMax = max(420.0, Double(effectivePeakW) * 1.12)
            let effectiveSunHours: Double = {
                let rawHrs = w.sunshineHours()
                if rawHrs > 0.05 { return rawHrs }
                let brightCount = Double(effectiveTimeline.filter { $0.shortwaveRadiationWm2 >= 110.0 }.count)
                return brightCount * min(1.0, max(0.2, 1.0 - (Double(w.cloudCoverPercent) / 100.0) * 0.72))
            }()
            let headerSubtitle: String = {
                if showSolar && showDaylightArc {
                    let sunStr = String(format: "%.1fh sun", effectiveSunHours)
                    let dayBase = daylight.daylightDurationLabel.replacingOccurrences(of: " daylight", with: "")
                    return "\(sunStr) · \(dayBase)"
                }
                return showSolar ? summary : daylight.daylightDurationLabel
            }()

            return VStack(alignment: .leading, spacing: 3.5) {
                HStack(spacing: 4) {
                    Image(systemName: "sun.max.fill")
                        .font(.system(size: fs(9.5, pad: 11)))
                        .foregroundColor(palette.solar)
                    Text(headerSubtitle)
                        .font(uiFont(fs(7.8, pad: 9.2, maxScale: 1.3), weight: .semibold))
                        .foregroundColor(palette.textPrimary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                    Spacer(minLength: 4)
                    if showSolar {
                        Text(effectivePeakW > 0 ? "\(effectivePeakW) W/m²" : String(format: "%.1fh sun", effectiveSunHours))
                            .font(uiFont(fs(7.2, pad: 8.5, maxScale: 1.25), weight: .heavy, tabular: true))
                            .foregroundColor(palette.solar)
                            .lineLimit(1)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(Capsule().fill(palette.solar.opacity(0.16)))
                            .overlay(Capsule().strokeBorder(palette.solar.opacity(0.45), lineWidth: 1))
                    }
                }

                // Combined Plot: Daylight Arch arching directly over the Daylight Solar Production Bar Graph
                Canvas { cCtx, size in
                    let cw = size.width
                    let ch = size.height
                    guard cw > 20, ch > 14 else { return }

                    let horizonY = ch * 0.89
                    let leftX: CGFloat = 8
                    let rightX = max(24, cw - 8)
                    let spanX = rightX - leftX
                    let arcPeakH = ch * 0.76
                    let sunU = min(1.0, max(0.0, daylight.fraction))

                    var horizon = Path()
                    horizon.move(to: CGPoint(x: 0, y: horizonY))
                    horizon.addLine(to: CGPoint(x: cw, y: horizonY))
                    cCtx.stroke(horizon, with: .color(palette.border.opacity(0.65)), style: StrokeStyle(lineWidth: 1.1, dash: [4, 3]))

                    if showSolar && !effectiveTimeline.isEmpty {
                        let slotPx = spanX * (60.0 / CGFloat(spanMins))
                        let barW = min(13, max(3.5, slotPx * 0.60))
                        let maxBarPool = showDaylightArc ? (arcPeakH * 0.78) : (ch * 0.78)

                        for (idx, item) in effectiveTimeline.enumerated() {
                            let parsedMins = parseIsoMinutesOfDay(item.isoTimestamp)
                            let midMins = parsedMins != nil ? (parsedMins! - 30) : (idx * 60 + 30)
                            if midMins < srMins - 25 || midMins > ssMins + 25 { continue }

                            let u = min(0.955, max(0.045, Double(midMins - srMins) / Double(spanMins)))
                            let cx = leftX + spanX * CGFloat(u)
                            let frac = min(1.0, max(0.0, item.shortwaveRadiationWm2 / effectiveScaleMax))
                            let rawBarH = CGFloat(frac) * maxBarPool
                            let barH: CGFloat
                            if item.shortwaveRadiationWm2 >= 8.0 {
                                if showDaylightArc {
                                    let archCeiling = max(2.6, CGFloat(sin(u * .pi)) * arcPeakH - 2.6)
                                    barH = min(max(2.8, rawBarH), archCeiling)
                                } else {
                                    barH = max(2.8, rawBarH)
                                }
                            } else {
                                barH = 1.4
                            }

                            let isPastBar: Bool = {
                                if daylight.isDaytime { return u < sunU - 0.03 }
                                if sunU >= 0.99 { return true }
                                return item.isPast
                            }()
                            let col = item.shortwaveRadiationWm2 >= 8.0
                                ? palette.solar.opacity(isPastBar ? 0.54 : 0.92)
                                : palette.border.opacity(0.35)
                            let rect = CGRect(x: cx - barW * 0.5, y: horizonY - barH, width: barW, height: barH)
                            cCtx.fill(Path(roundedRect: rect, cornerRadius: 2.2), with: .color(col))

                            if !showDaylightArc && item.isNow {
                                var line = Path()
                                line.move(to: CGPoint(x: cx, y: ch * 0.08))
                                line.addLine(to: CGPoint(x: cx, y: horizonY))
                                cCtx.stroke(line, with: .color(palette.accent), lineWidth: 1.7)
                            }
                        }
                    }

                    if showDaylightArc {
                        var fullArc = Path()
                        fullArc.move(to: CGPoint(x: leftX, y: horizonY))
                        for s in 1...32 {
                            let u = Double(s) / 32.0
                            let x = leftX + spanX * CGFloat(u)
                            let y = horizonY - CGFloat(sin(u * .pi)) * arcPeakH
                            fullArc.addLine(to: CGPoint(x: x, y: y))
                        }
                        cCtx.stroke(fullArc, with: .color(palette.border.opacity(0.58)), style: StrokeStyle(lineWidth: 1.7, lineCap: .round))

                        if sunU > 0.005 {
                            var litArc = Path()
                            litArc.move(to: CGPoint(x: leftX, y: horizonY))
                            for s in 1...26 {
                                let u = (Double(s) / 26.0) * sunU
                                let x = leftX + spanX * CGFloat(u)
                                let y = horizonY - CGFloat(sin(u * .pi)) * arcPeakH
                                litArc.addLine(to: CGPoint(x: x, y: y))
                            }
                            cCtx.stroke(litArc, with: .color(palette.solar), style: StrokeStyle(lineWidth: 2.4, lineCap: .round))
                        }

                        let sunX = leftX + spanX * CGFloat(sunU)
                        let sunY = horizonY - CGFloat(sin(sunU * .pi)) * arcPeakH
                        if daylight.isDaytime && horizonY - sunY > 5 {
                            var dropLine = Path()
                            dropLine.move(to: CGPoint(x: sunX, y: sunY + 3.5))
                            dropLine.addLine(to: CGPoint(x: sunX, y: horizonY))
                            cCtx.stroke(dropLine, with: .color(palette.accent.opacity(0.65)), style: StrokeStyle(lineWidth: 1.3, dash: [3, 2.5]))
                        }
                        let orbCol = daylight.isDaytime ? palette.solar : palette.house
                        cCtx.fill(Path(ellipseIn: CGRect(x: sunX - 6.2, y: sunY - 6.2, width: 12.4, height: 12.4)), with: .color(orbCol.opacity(0.32)))
                        cCtx.fill(Path(ellipseIn: CGRect(x: sunX - 3.3, y: sunY - 3.3, width: 6.6, height: 6.6)), with: .color(orbCol))
                    }
                }
                .frame(height: isPhoneIdiom ? 44 : 50)

                HStack {
                    Text(w.formattedSunrise(use24Hour: viewModel.use24HourTime))
                        .font(uiFont(fs(7, pad: 8.2, maxScale: 1.25), weight: .semibold, tabular: true))
                        .foregroundColor(palette.textSecondary)
                    Spacer(minLength: 2)
                    Text(showDaylightArc ? daylight.statusLabel : summary)
                        .font(uiFont(fs(7.2, pad: 8.5, maxScale: 1.25), weight: .bold, tabular: true))
                        .foregroundColor((!showDaylightArc || daylight.isDaytime) ? palette.solar : palette.house)
                        .lineLimit(1)
                    Spacer(minLength: 2)
                    Text(w.formattedSunset(use24Hour: viewModel.use24HourTime))
                        .font(uiFont(fs(7, pad: 8.2, maxScale: 1.25), weight: .semibold, tabular: true))
                        .foregroundColor(palette.textSecondary)
                }
            }
            .padding(.horizontal, 9)
            .padding(.vertical, 6)
            .background(RoundedRectangle(cornerRadius: 12).fill(palette.surface))
            .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
        }
    }

    func precipitationWeatherMapCard(_ w: LocationWeather) -> some View {
        HallstatInteractiveWeatherMapCard(
            viewModel: viewModel,
            weather: w,
            palette: palette,
            isPhoneIdiom: isPhoneIdiom,
            fontScale: fontScale,
            systemIsDark: systemScheme == .dark
        )
    }
}

private struct HallstatInteractiveWeatherMapCard: View {
    @ObservedObject var viewModel: HallstatViewModel
    let weather: LocationWeather
    let palette: HallstatPalette
    let isPhoneIdiom: Bool
    let fontScale: CGFloat
    let systemIsDark: Bool

    @State private var localLat: Double = 37.7749
    @State private var localLon: Double = -122.4194
    @State private var localZoom: Double = HallstatDefaults.defaultMapZoom
    @State private var dragStartWorldX: Double? = nil
    @State private var dragStartWorldY: Double? = nil
    @State private var pinchStartZoom: Double? = nil
    @State private var isLoopPlaying: Bool = false
    @State private var activeFrameIdx: Int = 0

    private func fs(_ phone: CGFloat, pad: CGFloat? = nil, maxScale: CGFloat = 2.0) -> CGFloat {
        let base = isPhoneIdiom ? phone : (pad ?? (phone * 1.22))
        return base * min(fontScale, maxScale)
    }

    private func uiFont(_ size: CGFloat, weight: Font.Weight = .regular, tabular: Bool = false) -> Font {
        viewModel.appFont.font(size: size, weight: weight, tabularDigits: tabular)
    }

    private static func decodeTileImage(_ data: Data) -> Image? {
        #if os(iOS)
        guard let ui = UIImage(data: data) else { return nil }
        return Image(uiImage: ui)
        #elseif canImport(AppKit)
        guard let ns = NSImage(data: data) else { return nil }
        return Image(nsImage: ns)
        #else
        return nil
        #endif
    }

    private var anchorLat: Double {
        viewModel.activeMapData?.cityLat ?? viewModel.activeLocation?.latitude ?? 37.7749
    }

    private var anchorLon: Double {
        viewModel.activeMapData?.cityLon ?? viewModel.activeLocation?.longitude ?? -122.4194
    }

    private var playableFrames: [RadarTimelineFrame] {
        guard let mapData = viewModel.activeMapData else { return [] }
        return mapData.radarFrames.filter { !(mapData.radarTilesByEpoch[$0.epochSec] ?? []).isEmpty }
    }

    private var activeFrame: RadarTimelineFrame? {
        let frames = playableFrames
        guard !frames.isEmpty else { return nil }
        if viewModel.showRadarLoop {
            let safeIdx = min(frames.count - 1, max(0, activeFrameIdx))
            return frames[safeIdx]
        }
        return frames.last
    }

    private var activeRadarTiles: [PositionedTileData] {
        guard let mapData = viewModel.activeMapData else { return [] }
        if let f = activeFrame, let tiles = mapData.radarTilesByEpoch[f.epochSec], !tiles.isEmpty {
            return tiles
        }
        if let lastEpoch = mapData.radarFrames.last?.epochSec, let tiles = mapData.radarTilesByEpoch[lastEpoch] {
            return tiles
        }
        return []
    }

    private var radarTimeLabel: String {
        let sec = activeFrame?.epochSec ?? viewModel.activeMapData?.radarTimestampSec ?? 0
        guard sec > 0 else { return "Precip Field" }
        let dt = Date(timeIntervalSince1970: TimeInterval(sec))
        let fmt = DateFormatter()
        fmt.timeZone = viewModel.activeWeather?.resolvedTimeZone() ?? .current
        fmt.dateFormat = viewModel.use24HourTime ? "HH:mm" : "h:mm a"
        let prefix = activeFrame?.isNowcast == true ? "Forecast" : "Radar"
        return "\(prefix) \(fmt.string(from: dt))"
    }

    private var defaultObservedFrameIdx: Int {
        let frames = playableFrames
        if let lastPast = frames.lastIndex(where: { !$0.isNowcast }) {
            return lastPast
        }
        return max(0, frames.count - 1)
    }

    private var isPanned: Bool {
        abs(localLat - anchorLat) > 0.04 || abs(localLon - anchorLon) > 0.04
    }

    private var isPannedOrZoomed: Bool {
        isPanned || abs(localZoom - HallstatDefaults.defaultMapZoom) > 0.15
    }

    var body: some View {
        let mapData = viewModel.activeMapData
        let showClouds = viewModel.showMapClouds
        let showWind = viewModel.showMapWind
        let frames = playableFrames

        return VStack(alignment: .leading, spacing: isPhoneIdiom ? 4.5 : 6) {
            HStack(spacing: 5) {
                Image(systemName: "cloud.rain.circle.fill")
                    .font(.system(size: fs(10.5, pad: 13)))
                    .foregroundColor(palette.house)
                Text("PRECIPITATION MAP")
                    .font(uiFont(fs(8.5, pad: 10, maxScale: 1.35), weight: .black))
                    .tracking(0.6)
                    .foregroundColor(palette.accent)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                Spacer(minLength: 4)
                Text(radarTimeLabel)
                    .font(uiFont(fs(7.5, pad: 9, maxScale: 1.25), weight: .heavy, tabular: true))
                    .foregroundColor(palette.house)
                    .lineLimit(1)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 2)
                    .background(Capsule().fill(palette.house.opacity(0.14)))
                    .overlay(Capsule().strokeBorder(palette.house.opacity(0.45), lineWidth: 1))
            }

            ZStack(alignment: .topLeading) {
                TimelineView(.animation(minimumInterval: 1.0 / 22.0, paused: !showWind)) { timeline in
                    let windPhase = showWind
                        ? CGFloat((timeline.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: 2.3)) / 2.3)
                        : 0

                    Canvas { ctx, size in
                        let vw = size.width
                        let vh = size.height
                        guard vw > 20, vh > 20 else { return }

                        let bgCol = palette.isDark ? Color(hex: 0x0E1522) : Color(hex: 0xDCE5F0)
                        ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(bgCol))

                        let centerWorldX = WebMercatorProjection.lonToWorldPx(localLon, displayZoom: localZoom)
                        let centerWorldY = WebMercatorProjection.latToWorldPx(localLat, displayZoom: localZoom)

                        func drawTileLayer(_ tiles: [PositionedTileData], opacity: Double = 1.0) {
                            guard !tiles.isEmpty else { return }
                            ctx.drawLayer { layerCtx in
                                layerCtx.opacity = opacity
                                for t in tiles {
                                    let scale = pow(2.0, localZoom - Double(t.zoom))
                                    let tilePx = 256.0 * scale
                                    let worldLeft = Double(t.tileX) * tilePx
                                    let worldTop = Double(t.tileY) * tilePx
                                    let sx = CGFloat(Double(vw) * 0.5 + (worldLeft - centerWorldX))
                                    let sy = CGFloat(Double(vh) * 0.5 + (worldTop - centerWorldY))
                                    let side = CGFloat(ceil(tilePx))
                                    if sx + side < 0 || sy + side < 0 || sx > vw || sy > vh { continue }
                                    if let img = Self.decodeTileImage(t.data) {
                                        let resolved = layerCtx.resolve(img)
                                        layerCtx.draw(resolved, in: CGRect(x: sx, y: sy, width: side, height: side))
                                    }
                                }
                            }
                        }

                        // Layer 1: Keyless Basemap (Esri Dark Gray Base / OpenStreetMap)
                        if let baseTiles = mapData?.baseTiles, !baseTiles.isEmpty {
                            drawTileLayer(baseTiles, opacity: 1.0)
                        } else {
                            let gridCol = palette.isDark ? Color(hex: 0x233047) : Color(hex: 0xB7C5D6)
                            for i in 1...4 {
                                let gx = vw * CGFloat(i) / 5.0
                                let gy = vh * CGFloat(i) / 5.0
                                var gl = Path()
                                gl.move(to: CGPoint(x: gx, y: 0))
                                gl.addLine(to: CGPoint(x: gx, y: vh))
                                gl.move(to: CGPoint(x: 0, y: gy))
                                gl.addLine(to: CGPoint(x: vw, y: gy))
                                ctx.stroke(gl, with: .color(gridCol), lineWidth: 1)
                            }
                        }

                        struct ProjectedCell {
                            let sx: CGFloat
                            let sy: CGFloat
                            let cloud: Int
                            let precipMm: Double
                            let vx: CGFloat
                            let vy: CGFloat
                            let windMph: CGFloat
                        }

                        var projected: [ProjectedCell] = []
                        if let mapData, !mapData.cells.isEmpty {
                            projected.reserveCapacity(mapData.cells.count)
                            for cell in mapData.cells {
                                let wx = WebMercatorProjection.lonToWorldPx(cell.longitude, displayZoom: localZoom)
                                let wy = WebMercatorProjection.latToWorldPx(cell.latitude, displayZoom: localZoom)
                                let vec = WmoWeatherCodes.windFlowVector(fromDegrees: cell.windDirectionDeg)
                                projected.append(
                                    ProjectedCell(
                                        sx: CGFloat(Double(vw) * 0.5 + (wx - centerWorldX)),
                                        sy: CGFloat(Double(vh) * 0.5 + (wy - centerWorldY)),
                                        cloud: cell.cloudCoverPercent,
                                        precipMm: cell.precipitationMm,
                                        vx: CGFloat(vec.vx),
                                        vy: CGFloat(vec.vy),
                                        windMph: CGFloat(cell.windSpeedMph)
                                    )
                                )
                            }
                        }

                        // Layer 2: Optional Cloud Coverage & Fallback Spatial Precip Field
                        let cloudCol = palette.isDark ? Color(hex: 0xCBD5E1) : Color(hex: 0x475569)
                        let radarTiles = activeRadarTiles
                        if !projected.isEmpty {
                            let blobR = min(72, max(26, min(vw, vh) * 0.26))
                            for p in projected {
                                if showClouds && p.cloud >= 15 {
                                    let cAlpha = min(0.095, max(0.015, Double(p.cloud) / 100.0 * (palette.isDark ? 0.085 : 0.075)))
                                    let cRect = CGRect(x: p.sx - blobR, y: p.sy - blobR, width: blobR * 2, height: blobR * 2)
                                    ctx.fill(
                                        Path(ellipseIn: cRect),
                                        with: .radialGradient(
                                            Gradient(colors: [cloudCol.opacity(cAlpha), cloudCol.opacity(0)]),
                                            center: CGPoint(x: p.sx, y: p.sy),
                                            startRadius: 2,
                                            endRadius: blobR
                                        )
                                    )
                                }

                                if p.precipMm >= 0.06 && radarTiles.isEmpty {
                                    let rCol = p.precipMm >= 4.0 ? palette.grid : (p.precipMm >= 1.2 ? palette.accent : palette.house)
                                    let rAlpha = min(0.48, max(0.18, 0.18 + (p.precipMm / 6.0) * 0.28))
                                    let rR = blobR * 0.82
                                    let rRect = CGRect(x: p.sx - rR, y: p.sy - rR, width: rR * 2, height: rR * 2)
                                    ctx.fill(
                                        Path(ellipseIn: rRect),
                                        with: .radialGradient(
                                            Gradient(colors: [rCol.opacity(rAlpha), rCol.opacity(0)]),
                                            center: CGPoint(x: p.sx, y: p.sy),
                                            startRadius: 2,
                                            endRadius: rR
                                        )
                                    )
                                }
                            }
                        } else if showClouds && weather.cloudCoverPercent >= 15 {
                            let r = max(vw, vh) * 0.55
                            let center = CGPoint(x: vw * 0.5, y: vh * 0.5)
                            ctx.fill(
                                Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)),
                                with: .radialGradient(
                                    Gradient(colors: [cloudCol.opacity(Double(weather.cloudCoverPercent) / 100.0 * 0.22), cloudCol.opacity(0)]),
                                    center: center,
                                    startRadius: 2,
                                    endRadius: r
                                )
                            )
                        }

                        // Layer 3: Live / Animated RainViewer Doppler Radar Tiles
                        if !radarTiles.isEmpty {
                            drawTileLayer(radarTiles, opacity: 0.80)
                        }

                        // Layer 4: Crisp Dark-Theme City Labels Above Radar
                        if let labelTiles = mapData?.labelTiles, !labelTiles.isEmpty {
                            drawTileLayer(labelTiles, opacity: 0.94)
                        }

                        // Layer 5: Optional Animated Wind Streamlines & Vector Arrows
                        if showWind {
                            let fb = WmoWeatherCodes.windFlowVector(fromDegrees: weather.windDirectionDeg)
                            let fbVx = CGFloat(fb.vx)
                            let fbVy = CGFloat(fb.vy)
                            let fbSpd = max(2.0, CGFloat(weather.windSpeedMph))

                            func sampleWind(_ px: CGFloat, _ py: CGFloat) -> (ux: CGFloat, uy: CGFloat, spd: CGFloat) {
                                guard !projected.isEmpty else { return (fbVx, fbVy, fbSpd) }
                                var sumW: CGFloat = 0
                                var sumVx: CGFloat = 0
                                var sumVy: CGFloat = 0
                                var sumSpd: CGFloat = 0
                                for p in projected {
                                    let dx = px - p.sx
                                    let dy = py - p.sy
                                    let wt = 1.0 / (dx * dx + dy * dy + 850.0)
                                    sumW += wt
                                    sumVx += p.vx * wt
                                    sumVy += p.vy * wt
                                    sumSpd += p.windMph * wt
                                }
                                guard sumW > 0 else { return (fbVx, fbVy, fbSpd) }
                                let rvx = sumVx / sumW
                                let rvy = sumVy / sumW
                                let mag = hypot(rvx, rvy)
                                let ux = mag > 0.001 ? rvx / mag : fbVx
                                let uy = mag > 0.001 ? rvy / mag : fbVy
                                return (ux, uy, max(1.5, sumSpd / sumW))
                            }

                            func windColor(_ mph: CGFloat) -> Color {
                                if mph >= 22 { return palette.solar }
                                if mph >= 11 { return palette.house }
                                return palette.ev
                            }

                            for r in 0..<3 {
                                let gy = vh * (CGFloat(r) + 0.55) / 3.0
                                for c in 0..<4 {
                                    let gx = vw * (CGFloat(c) + 0.5) / 4.0
                                    let sample = sampleWind(gx, gy)
                                    let col = windColor(sample.spd).opacity(palette.isDark ? 0.52 : 0.62)
                                    let halfL: CGFloat = 6.5
                                    let tail = CGPoint(x: gx - sample.ux * halfL, y: gy - sample.uy * halfL)
                                    let tip = CGPoint(x: gx + sample.ux * halfL, y: gy + sample.uy * halfL)
                                    let px = -sample.uy
                                    let py = sample.ux
                                    var arrow = Path()
                                    arrow.move(to: tail)
                                    arrow.addLine(to: tip)
                                    arrow.move(to: tip)
                                    arrow.addLine(to: CGPoint(x: tip.x - sample.ux * 4.2 + px * 2.8, y: tip.y - sample.uy * 4.2 + py * 2.8))
                                    arrow.move(to: tip)
                                    arrow.addLine(to: CGPoint(x: tip.x - sample.ux * 4.2 - px * 2.8, y: tip.y - sample.uy * 4.2 - py * 2.8))
                                    ctx.stroke(arrow, with: .color(col), style: StrokeStyle(lineWidth: 1.35, lineCap: .round))
                                }
                            }

                            for idx in 0..<28 {
                                let seedX = (CGFloat(idx) * 0.61803395).truncatingRemainder(dividingBy: 1.0)
                                let seedY = ((CGFloat(idx) * 0.38196602) + CGFloat(idx / 7) * 0.17).truncatingRemainder(dividingBy: 1.0)
                                let localT = (windPhase + CGFloat(idx) * 0.137).truncatingRemainder(dividingBy: 1.0)
                                let envAlpha = Double(sin(Double(localT) * .pi))
                                if envAlpha <= 0.04 { continue }

                                let baseX = vw * (0.06 + seedX * 0.88)
                                let baseY = vh * (0.08 + seedY * 0.84)
                                let s0 = sampleWind(baseX, baseY)
                                let travel = 24.0 + min(36.0, s0.spd) * 1.15
                                let tailLen = 14.0 + min(30.0, s0.spd) * 0.55

                                let headX = baseX + s0.ux * (localT - 0.5) * travel
                                let headY = baseY + s0.uy * (localT - 0.5) * travel
                                let s1 = sampleWind(headX, headY)
                                let midX = headX - s1.ux * (tailLen * 0.5)
                                let midY = headY - s1.uy * (tailLen * 0.5)
                                let tailX = midX - s0.ux * (tailLen * 0.5)
                                let tailY = midY - s0.uy * (tailLen * 0.5)

                                let sCol = windColor(s1.spd)
                                let headAlpha = min(0.95, envAlpha * (palette.isDark ? 0.90 : 0.85))
                                var streak = Path()
                                streak.move(to: CGPoint(x: tailX, y: tailY))
                                streak.addQuadCurve(to: CGPoint(x: headX, y: headY), control: CGPoint(x: midX, y: midY))
                                ctx.stroke(
                                    streak,
                                    with: .linearGradient(
                                        Gradient(colors: [sCol.opacity(0), sCol.opacity(headAlpha * 0.55), sCol.opacity(headAlpha)]),
                                        startPoint: CGPoint(x: tailX, y: tailY),
                                        endPoint: CGPoint(x: headX, y: headY)
                                    ),
                                    style: StrokeStyle(lineWidth: 2.0, lineCap: .round)
                                )
                                ctx.fill(
                                    Path(ellipseIn: CGRect(x: headX - 1.6, y: headY - 1.6, width: 3.2, height: 3.2)),
                                    with: .color(Color.white.opacity(headAlpha * 0.85))
                                )
                            }
                        }

                        // Layer 6: Geo-anchored Tactical Range Ring & Active City Pin
                        let cityWx = WebMercatorProjection.lonToWorldPx(anchorLon, displayZoom: localZoom)
                        let cityWy = WebMercatorProjection.latToWorldPx(anchorLat, displayZoom: localZoom)
                        let pinPos = CGPoint(
                            x: CGFloat(Double(vw) * 0.5 + (cityWx - centerWorldX)),
                            y: CGFloat(Double(vh) * 0.5 + (cityWy - centerWorldY))
                        )
                        let ringR = max(20, min(vw, vh) * 0.28)
                        ctx.stroke(
                            Path(ellipseIn: CGRect(x: pinPos.x - ringR, y: pinPos.y - ringR, width: ringR * 2, height: ringR * 2)),
                            with: .color((palette.isDark ? Color.white : Color.black).opacity(0.24)),
                            style: StrokeStyle(lineWidth: 1.1, dash: [5, 5])
                        )
                        ctx.fill(Path(ellipseIn: CGRect(x: pinPos.x - 8, y: pinPos.y - 8, width: 16, height: 16)), with: .color(palette.solar.opacity(0.34)))
                        ctx.fill(Path(ellipseIn: CGRect(x: pinPos.x - 4.4, y: pinPos.y - 4.4, width: 8.8, height: 8.8)), with: .color(.white))
                        ctx.fill(Path(ellipseIn: CGRect(x: pinPos.x - 3, y: pinPos.y - 3, width: 6, height: 6)), with: .color(palette.solar))
                    }
                }
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 2)
                        .onChanged { val in
                            if dragStartWorldX == nil || dragStartWorldY == nil {
                                dragStartWorldX = WebMercatorProjection.lonToWorldPx(localLon, displayZoom: localZoom)
                                dragStartWorldY = WebMercatorProjection.latToWorldPx(localLat, displayZoom: localZoom)
                            }
                            let newWx = (dragStartWorldX ?? 0) - Double(val.translation.width)
                            let newWy = (dragStartWorldY ?? 0) - Double(val.translation.height)
                            localLon = WebMercatorProjection.worldPxToLon(newWx, displayZoom: localZoom)
                            localLat = WebMercatorProjection.worldPxToLat(newWy, displayZoom: localZoom)
                            viewModel.onMapViewportChanged(lat: localLat, lon: localLon, zoom: localZoom, systemIsDark: systemIsDark)
                        }
                        .onEnded { _ in
                            dragStartWorldX = nil
                            dragStartWorldY = nil
                        }
                )
                .simultaneousGesture(
                    MagnificationGesture()
                        .onChanged { scale in
                            if pinchStartZoom == nil {
                                pinchStartZoom = localZoom
                            }
                            guard scale > 0 else { return }
                            let baseZ = pinchStartZoom ?? localZoom
                            localZoom = min(10.0, max(4.0, baseZ + log2(Double(scale))))
                            viewModel.onMapViewportChanged(lat: localLat, lon: localLon, zoom: localZoom, systemIsDark: systemIsDark)
                        }
                        .onEnded { _ in
                            pinchStartZoom = nil
                        }
                )
                .clipShape(RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(palette.border.opacity(0.75), lineWidth: 1))

                // Top Bar inside Map: City + Zoom badge & Clouds/Wind Toggles
                HStack(alignment: .center) {
                    if let loc = viewModel.activeLocation {
                        Text(String(format: "%@ · z%.1f", loc.name, localZoom))
                            .font(uiFont(fs(7.8, pad: 9.2, maxScale: 1.25), weight: .heavy, tabular: true))
                            .foregroundColor(palette.textPrimary)
                            .lineLimit(1)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2.5)
                            .background(RoundedRectangle(cornerRadius: 6).fill(palette.surface.opacity(0.88)))
                            .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(palette.border, lineWidth: 1))
                    }
                    Spacer(minLength: 4)
                    HStack(spacing: 4) {
                        mapOverlayTogglePill(
                            icon: "cloud.fill",
                            label: "Clouds \(weather.cloudCoverPercent)%",
                            active: showClouds,
                            activeColor: palette.cloud
                        ) {
                            viewModel.showMapClouds.toggle()
                            viewModel.persistDisplayPrefs()
                        }
                        mapOverlayTogglePill(
                            icon: "wind",
                            label: "Wind \(viewModel.tempUnit.formatWind(weather.windSpeedMph)) \(weather.windCardinal)",
                            active: showWind,
                            activeColor: palette.ev
                        ) {
                            viewModel.showMapWind.toggle()
                            viewModel.persistDisplayPrefs()
                        }
                    }
                }
                .padding(6)

                // Bottom-Right Zoom & Recenter Controls
                VStack {
                    Spacer()
                    HStack(spacing: 4) {
                        Spacer()
                        if viewModel.isLoadingMap {
                            ProgressView()
                                .controlSize(.mini)
                                .tint(palette.house)
                                .padding(.trailing, 2)
                        }
                        if isPannedOrZoomed {
                            let keepZoom = viewModel.leaveMapZoomedIn && isPanned
                            mapZoomButton(systemIcon: "location.fill") {
                                localLat = anchorLat
                                localLon = anchorLon
                                if !keepZoom {
                                    localZoom = HallstatDefaults.defaultMapZoom
                                }
                                viewModel.resetMapViewport(resetZoom: !keepZoom, systemIsDark: systemIsDark)
                            }
                        }
                        mapZoomButton(systemIcon: "minus") {
                            localZoom = max(4.0, localZoom - 0.65)
                            viewModel.onMapViewportChanged(lat: localLat, lon: localLon, zoom: localZoom, systemIsDark: systemIsDark)
                        }
                        mapZoomButton(systemIcon: "plus") {
                            localZoom = min(10.0, localZoom + 0.65)
                            viewModel.onMapViewportChanged(lat: localLat, lon: localLon, zoom: localZoom, systemIsDark: systemIsDark)
                        }
                    }
                }
                .padding(6)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            // Optional Animated Radar Loop Playback Scrubber Bar (#1)
            if viewModel.showRadarLoop && frames.count > 1 {
                HStack(spacing: 7) {
                    Button {
                        isLoopPlaying.toggle()
                    } label: {
                        Image(systemName: isLoopPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(palette.house)
                            .frame(width: 22, height: 22)
                            .background(RoundedRectangle(cornerRadius: 6).fill(palette.house.opacity(0.18)))
                            .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(palette.house.opacity(0.50), lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    HStack(spacing: 3) {
                        ForEach(Array(frames.enumerated()), id: \.element.epochSec) { idx, frame in
                            let selected = idx == activeFrameIdx
                            let segCol: Color = {
                                if selected && frame.isNowcast { return palette.solar }
                                if selected { return palette.house }
                                if idx < activeFrameIdx { return palette.house.opacity(0.45) }
                                return palette.border.opacity(0.55)
                            }()
                            Capsule()
                                .fill(segCol)
                                .frame(maxWidth: .infinity)
                                .frame(height: selected ? 6 : 4)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    isLoopPlaying = false
                                    activeFrameIdx = idx
                                }
                        }
                    }

                    Text("\(min(frames.count, activeFrameIdx + 1))/\(frames.count)")
                        .font(uiFont(fs(7.2, pad: 8.2, maxScale: 1.2), weight: .bold, tabular: true))
                        .foregroundColor(palette.textSecondary)
                        .lineLimit(1)
                }
                .padding(.horizontal, 7)
                .padding(.vertical, 3.5)
                .background(RoundedRectangle(cornerRadius: 8).fill(palette.surfaceVariant.opacity(0.65)))
            }

            HStack {
                HStack(spacing: 7) {
                    if showClouds {
                        mapLegendDot(color: palette.cloud, label: "Clouds")
                    }
                    if showWind {
                        mapLegendDot(color: palette.ev, label: "Wind")
                    }
                    mapLegendDot(color: palette.house, label: "Light")
                    mapLegendDot(color: palette.accent, label: "Mod")
                    mapLegendDot(color: palette.grid, label: "Heavy")
                }
                Spacer(minLength: 4)
                Text("OSM · Esri · RainViewer")
                    .font(uiFont(fs(7, pad: 8, maxScale: 1.2)))
                    .foregroundColor(palette.textSecondary.opacity(0.8))
                    .lineLimit(1)
            }
        }
        .padding(.horizontal, isPhoneIdiom ? 9 : 11)
        .padding(.vertical, isPhoneIdiom ? 7 : 9)
        .background(RoundedRectangle(cornerRadius: 14).fill(palette.surface))
        .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(palette.border, lineWidth: palette.cardBorderWidth))
        .onAppear {
            localLat = viewModel.mapCenterLat ?? anchorLat
            localLon = viewModel.mapCenterLon ?? anchorLon
            localZoom = min(10.0, max(4.0, viewModel.mapZoom))
            activeFrameIdx = defaultObservedFrameIdx
        }
        .onChange(of: viewModel.selectedLocationId) { _, _ in
            let nextLat = viewModel.activeLocation?.latitude ?? anchorLat
            let nextLon = viewModel.activeLocation?.longitude ?? anchorLon
            localLat = nextLat
            localLon = nextLon
            localZoom = viewModel.leaveMapZoomedIn ? min(10.0, max(4.0, viewModel.mapZoom)) : HallstatDefaults.defaultMapZoom
        }
        .onChange(of: viewModel.activeMapData?.cityLat) { _, _ in
            if viewModel.mapCenterLat == nil && viewModel.mapCenterLon == nil {
                localLat = anchorLat
                localLon = anchorLon
                localZoom = min(10.0, max(4.0, viewModel.mapZoom))
            }
        }
        .onChange(of: viewModel.activeMapData?.cityLon) { _, _ in
            if viewModel.mapCenterLat == nil && viewModel.mapCenterLon == nil {
                localLat = anchorLat
                localLon = anchorLon
                localZoom = min(10.0, max(4.0, viewModel.mapZoom))
            }
        }
        .onChange(of: viewModel.mapZoom) { _, newZoom in
            if viewModel.mapCenterLat == nil && viewModel.mapCenterLon == nil {
                localLat = anchorLat
                localLon = anchorLon
                localZoom = min(10.0, max(4.0, newZoom))
            }
        }
        .onChange(of: playableFrames.count) { _, newCount in
            if !isLoopPlaying {
                activeFrameIdx = defaultObservedFrameIdx
            } else if activeFrameIdx >= newCount {
                activeFrameIdx = max(0, newCount - 1)
            }
        }
        .task(id: "\(viewModel.showRadarLoop)_\(isLoopPlaying)_\(playableFrames.count)") {
            guard viewModel.showRadarLoop, isLoopPlaying, playableFrames.count > 1 else {
                if !viewModel.showRadarLoop, !playableFrames.isEmpty {
                    activeFrameIdx = defaultObservedFrameIdx
                }
                return
            }
            while !Task.isCancelled {
                let count = playableFrames.count
                guard count > 1 else { break }
                let isLast = activeFrameIdx >= count - 1
                try? await Task.sleep(nanoseconds: isLast ? 1_250_000_000 : 620_000_000)
                guard !Task.isCancelled else { break }
                activeFrameIdx = (activeFrameIdx + 1) % max(1, playableFrames.count)
            }
        }
    }

    private func mapZoomButton(systemIcon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemIcon)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(palette.textPrimary)
                .frame(width: 24, height: 24)
                .background(RoundedRectangle(cornerRadius: 7).fill(palette.surface.opacity(0.92)))
                .overlay(RoundedRectangle(cornerRadius: 7).strokeBorder(palette.border, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func mapOverlayTogglePill(
        icon: String,
        label: String,
        active: Bool,
        activeColor: Color,
        action: @escaping () -> Void
    ) -> some View {
        let alpha: Double = active ? 1.0 : 0.52
        return Button(action: action) {
            HStack(spacing: 3) {
                Image(systemName: icon)
                    .font(.system(size: 9, weight: .bold))
                    .foregroundColor(activeColor.opacity(alpha))
                Text(label)
                    .font(uiFont(fs(7.3, pad: 8.5, maxScale: 1.2), weight: active ? .heavy : .semibold))
                    .foregroundColor(palette.textPrimary.opacity(alpha))
                    .lineLimit(1)
            }
            .padding(.horizontal, 6.5)
            .padding(.vertical, 3)
            .background(Capsule().fill(palette.surface.opacity(active ? 0.92 : 0.68)))
            .overlay(
                Capsule().strokeBorder(
                    active ? activeColor.opacity(0.85) : palette.border.opacity(0.65),
                    lineWidth: active ? 1.3 : 1.0
                )
            )
        }
        .buttonStyle(.plain)
    }

    private func mapLegendDot(color: Color, label: String) -> some View {
        HStack(spacing: 3) {
            Circle().fill(color).frame(width: 6, height: 6)
            Text(label)
                .font(uiFont(fs(7.5, pad: 8.5, maxScale: 1.25), weight: .semibold))
                .foregroundColor(palette.textSecondary)
                .lineLimit(1)
        }
    }
}
