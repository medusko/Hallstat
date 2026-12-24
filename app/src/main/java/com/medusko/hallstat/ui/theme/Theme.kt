package com.medusko.hallstat.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.medusko.hallstat.R
import com.medusko.hallstat.model.AppFont
import com.medusko.hallstat.model.AstronomyHelper
import com.medusko.hallstat.model.LocationWeather

private val PoppinsFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Light),
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_regular, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_bold, FontWeight.ExtraBold),
    Font(R.font.poppins_black, FontWeight.Black)
)

private val CourierPrimeFontFamily = FontFamily(
    Font(R.font.courier_prime_regular, FontWeight.Light),
    Font(R.font.courier_prime_regular, FontWeight.Normal),
    Font(R.font.courier_prime_regular, FontWeight.Medium),
    Font(R.font.courier_prime_bold, FontWeight.SemiBold),
    Font(R.font.courier_prime_bold, FontWeight.Bold),
    Font(R.font.courier_prime_bold, FontWeight.ExtraBold),
    Font(R.font.courier_prime_bold, FontWeight.Black)
)

fun appFontFamily(appFont: AppFont): FontFamily = when (appFont) {
    AppFont.SANS -> FontFamily.SansSerif
    AppFont.POPPINS -> PoppinsFontFamily
    AppFont.COURIER -> CourierPrimeFontFamily
    AppFont.MONO -> FontFamily.Monospace
    AppFont.SERIF -> FontFamily.Serif
}

private fun hallstatTypography(appFont: AppFont): Typography {
    val family = appFontFamily(appFont)
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family)
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = MeduskoSky,
    secondary = BatteryEmerald,
    tertiary = SolarAmber,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    outline = DarkBorder,
    onPrimary = Color(0xFF0B0D11),
    onSecondary = Color(0xFF06281E),
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary
)

private val BlackColorScheme = darkColorScheme(
    primary = MeduskoSky,
    secondary = BatteryEmerald,
    tertiary = SolarAmber,
    background = BlackBackground,
    surface = BlackSurface,
    surfaceVariant = BlackSurfaceVariant,
    outline = BlackBorder,
    onPrimary = Color(0xFF0B0D11),
    onSecondary = Color(0xFF06281E),
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary
)

private val LightColorScheme = lightColorScheme(
    primary = MeduskoCobalt,
    secondary = BatteryEmeraldDark,
    tertiary = SolarAmberLight,
    background = LightBackground,
    surface = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    outline = LightBorder,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary,
    onSurfaceVariant = LightTextSecondary
)

enum class FeelsLikeMood {
    SUNNY_WARM,
    PARTLY_SUNNY,
    CLOUDY_GRAY,
    RAINY_SLATE,
    SNOWY_FROST,
    STORMY_DUSK,
    NIGHT_CLEAR,
    NIGHT_CLOUDY
}

data class FeelsLikePalette(
    val mood: FeelsLikeMood,
    val isDark: Boolean,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color,
    val colorScheme: ColorScheme
)

object FeelsLikeTheme {

    fun resolveMood(
        weather: LocationWeather?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FeelsLikeMood {
        if (weather == null) return FeelsLikeMood.CLOUDY_GRAY
        val isDaytime = if (weather.sunriseIso.isNotBlank() && weather.sunsetIso.isNotBlank()) {
            AstronomyHelper.daylightProgress(
                sunriseIso = weather.sunriseIso,
                sunsetIso = weather.sunsetIso,
                timezoneId = weather.timezoneId,
                utcOffsetSeconds = weather.utcOffsetSeconds,
                nowEpochMs = nowEpochMs
            ).isDaytime
        } else {
            true
        }
        val code = weather.weatherCode
        return when {
            code in 95..99 -> FeelsLikeMood.STORMY_DUSK
            code in 71..77 || code in 85..86 -> FeelsLikeMood.SNOWY_FROST
            code in 51..67 || code in 80..82 -> FeelsLikeMood.RAINY_SLATE
            !isDaytime -> when {
                code in listOf(3, 45, 48) || weather.cloudCoverPercent >= 65 -> FeelsLikeMood.NIGHT_CLOUDY
                else -> FeelsLikeMood.NIGHT_CLEAR
            }
            code in listOf(3, 45, 48) -> FeelsLikeMood.CLOUDY_GRAY
            code == 2 -> when {
                weather.cloudCoverPercent >= 62 -> FeelsLikeMood.CLOUDY_GRAY
                weather.cloudCoverPercent <= 28 -> FeelsLikeMood.SUNNY_WARM
                else -> FeelsLikeMood.PARTLY_SUNNY
            }
            else -> FeelsLikeMood.SUNNY_WARM
        }
    }

    fun isDarkForWeather(
        weather: LocationWeather?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean = paletteFor(resolveMood(weather, nowEpochMs)).isDark

    fun paletteForWeather(
        weather: LocationWeather?,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FeelsLikePalette = paletteFor(resolveMood(weather, nowEpochMs), weather?.feelsLikeF)

    fun paletteFor(mood: FeelsLikeMood, feelsLikeF: Double? = null): FeelsLikePalette = when (mood) {
        FeelsLikeMood.SUNNY_WARM -> {
            val isHot = (feelsLikeF ?: 74.0) >= 84.0
            val skyTop = if (isHot) Color(0xFFF4BC3C) else Color(0xFFF6CB52)
            val skyMid = if (isHot) Color(0xFFFAD974) else Color(0xFFFCE38A)
            val skyBottom = Color(0xFFFFF2BE)
            FeelsLikePalette(
                mood = mood,
                isDark = false,
                skyTop = skyTop,
                skyMid = skyMid,
                skyBottom = skyBottom,
                orbPrimary = Color(0xFFFFAE00).copy(alpha = 0.56f),
                orbSecondary = Color(0xFFFFFBEB).copy(alpha = 0.72f),
                orbTertiary = Color(0xFFF59E0B).copy(alpha = 0.36f),
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1D4ED8),
                    secondary = BatteryEmeraldDark,
                    tertiary = SolarAmberLight,
                    background = skyMid,
                    surface = Color(0xFFFFFDF4).copy(alpha = 0.78f),
                    surfaceVariant = Color(0xFFF5E5B3).copy(alpha = 0.80f),
                    outline = Color(0xFFD2B870),
                    onPrimary = Color.White,
                    onSecondary = Color.White,
                    onBackground = Color(0xFF1E170B),
                    onSurface = Color(0xFF1E170B),
                    onSurfaceVariant = Color(0xFF4E3D20)
                )
            )
        }

        FeelsLikeMood.PARTLY_SUNNY -> FeelsLikePalette(
            mood = mood,
            isDark = false,
            skyTop = Color(0xFFF2D680),
            skyMid = Color(0xFFE5E3DA),
            skyBottom = Color(0xFFD1DAE4),
            orbPrimary = Color(0xFFFBBF24).copy(alpha = 0.50f),
            orbSecondary = Color(0xFFAAB7C6).copy(alpha = 0.55f),
            orbTertiary = Color(0xFFF8FAFC).copy(alpha = 0.68f),
            colorScheme = lightColorScheme(
                primary = Color(0xFF1D4ED8),
                secondary = BatteryEmeraldDark,
                tertiary = SolarAmberLight,
                background = Color(0xFFE2E1DA),
                surface = Color(0xFFFCFBF8).copy(alpha = 0.78f),
                surfaceVariant = Color(0xFFE3E7ED).copy(alpha = 0.82f),
                outline = Color(0xFFB5C0CD),
                onPrimary = Color.White,
                onSecondary = Color.White,
                onBackground = Color(0xFF151C24),
                onSurface = Color(0xFF151C24),
                onSurfaceVariant = Color(0xFF3A4656)
            )
        )

        FeelsLikeMood.CLOUDY_GRAY -> FeelsLikePalette(
            mood = mood,
            isDark = false,
            skyTop = Color(0xFFA6B1BE),
            skyMid = Color(0xFFBAC4CF),
            skyBottom = Color(0xFFCDD5DE),
            orbPrimary = Color(0xFF8A97A6).copy(alpha = 0.58f),
            orbSecondary = Color(0xFFDFE5EC).copy(alpha = 0.66f),
            orbTertiary = Color(0xFF97A4B3).copy(alpha = 0.52f),
            colorScheme = lightColorScheme(
                primary = Color(0xFF1D4ED8),
                secondary = BatteryEmeraldDark,
                tertiary = SolarAmberLight,
                background = Color(0xFFBAC4CF),
                surface = Color(0xFFF1F4F8).copy(alpha = 0.76f),
                surfaceVariant = Color(0xFFD6DDE6).copy(alpha = 0.82f),
                outline = Color(0xFF9CA8B7),
                onPrimary = Color.White,
                onSecondary = Color.White,
                onBackground = Color(0xFF111822),
                onSurface = Color(0xFF111822),
                onSurfaceVariant = Color(0xFF2D3846)
            )
        )

        FeelsLikeMood.RAINY_SLATE -> FeelsLikePalette(
            mood = mood,
            isDark = true,
            skyTop = Color(0xFF1C2C3E),
            skyMid = Color(0xFF283E54),
            skyBottom = Color(0xFF192737),
            orbPrimary = Color(0xFF3B5A7A).copy(alpha = 0.52f),
            orbSecondary = Color(0xFF4B6D8E).copy(alpha = 0.42f),
            orbTertiary = Color(0xFF121D2A).copy(alpha = 0.58f),
            colorScheme = darkColorScheme(
                primary = Color(0xFF7DD3FC),
                secondary = BatteryEmerald,
                tertiary = SolarAmber,
                background = Color(0xFF233649),
                surface = Color(0xFF111D2A).copy(alpha = 0.74f),
                surfaceVariant = Color(0xFF1B2D41).copy(alpha = 0.78f),
                outline = Color(0xFF3D5673),
                onPrimary = Color(0xFF08131F),
                onSecondary = Color(0xFF06281E),
                onBackground = Color(0xFFF3F7FC),
                onSurface = Color(0xFFF3F7FC),
                onSurfaceVariant = Color(0xFFBBD0E4)
            )
        )

        FeelsLikeMood.SNOWY_FROST -> FeelsLikePalette(
            mood = mood,
            isDark = false,
            skyTop = Color(0xFFC4DDF2),
            skyMid = Color(0xFFDCEBF8),
            skyBottom = Color(0xFFEEF6FC),
            orbPrimary = Color(0xFF9AC2E6).copy(alpha = 0.52f),
            orbSecondary = Color(0xFFFFFFFF).copy(alpha = 0.74f),
            orbTertiary = Color(0xFFB4D3EE).copy(alpha = 0.50f),
            colorScheme = lightColorScheme(
                primary = Color(0xFF1D4ED8),
                secondary = BatteryEmeraldDark,
                tertiary = SolarAmberLight,
                background = Color(0xFFD8E9F7),
                surface = Color(0xFFF7FBFF).copy(alpha = 0.78f),
                surfaceVariant = Color(0xFFDCEAF7).copy(alpha = 0.82f),
                outline = Color(0xFFA2C0DC),
                onPrimary = Color.White,
                onSecondary = Color.White,
                onBackground = Color(0xFF0F1D2E),
                onSurface = Color(0xFF0F1D2E),
                onSurfaceVariant = Color(0xFF334B63)
            )
        )

        FeelsLikeMood.STORMY_DUSK -> FeelsLikePalette(
            mood = mood,
            isDark = true,
            skyTop = Color(0xFF161A28),
            skyMid = Color(0xFF24233A),
            skyBottom = Color(0xFF192131),
            orbPrimary = Color(0xFF3E335E).copy(alpha = 0.52f),
            orbSecondary = Color(0xFF28384F).copy(alpha = 0.48f),
            orbTertiary = Color(0xFFD97706).copy(alpha = 0.18f),
            colorScheme = darkColorScheme(
                primary = Color(0xFF93C5FD),
                secondary = BatteryEmerald,
                tertiary = SolarAmber,
                background = Color(0xFF1D2032),
                surface = Color(0xFF131724).copy(alpha = 0.76f),
                surfaceVariant = Color(0xFF1F2538).copy(alpha = 0.80f),
                outline = Color(0xFF434C6B),
                onPrimary = Color(0xFF0B0D14),
                onSecondary = Color(0xFF06281E),
                onBackground = Color(0xFFF5F7FC),
                onSurface = Color(0xFFF5F7FC),
                onSurfaceVariant = Color(0xFFBDC5DC)
            )
        )

        FeelsLikeMood.NIGHT_CLEAR -> FeelsLikePalette(
            mood = mood,
            isDark = true,
            skyTop = Color(0xFF0E1628),
            skyMid = Color(0xFF18253E),
            skyBottom = Color(0xFF111B2E),
            orbPrimary = Color(0xFF324D7A).copy(alpha = 0.46f),
            orbSecondary = Color(0xFF1E3252).copy(alpha = 0.44f),
            orbTertiary = Color(0xFF475569).copy(alpha = 0.30f),
            colorScheme = darkColorScheme(
                primary = Color(0xFF7DD3FC),
                secondary = BatteryEmerald,
                tertiary = SolarAmber,
                background = Color(0xFF141F35),
                surface = Color(0xFF0F1728).copy(alpha = 0.75f),
                surfaceVariant = Color(0xFF1A2740).copy(alpha = 0.78f),
                outline = Color(0xFF35496B),
                onPrimary = Color(0xFF09111E),
                onSecondary = Color(0xFF06281E),
                onBackground = Color(0xFFF1F5F9),
                onSurface = Color(0xFFF1F5F9),
                onSurfaceVariant = Color(0xFFB6C5DA)
            )
        )

        FeelsLikeMood.NIGHT_CLOUDY -> FeelsLikePalette(
            mood = mood,
            isDark = true,
            skyTop = Color(0xFF232931),
            skyMid = Color(0xFF303843),
            skyBottom = Color(0xFF20262E),
            orbPrimary = Color(0xFF4B5666).copy(alpha = 0.50f),
            orbSecondary = Color(0xFF3B4553).copy(alpha = 0.46f),
            orbTertiary = Color(0xFF181D24).copy(alpha = 0.50f),
            colorScheme = darkColorScheme(
                primary = Color(0xFF93C5FD),
                secondary = BatteryEmerald,
                tertiary = SolarAmber,
                background = Color(0xFF29303A),
                surface = Color(0xFF171C23).copy(alpha = 0.75f),
                surfaceVariant = Color(0xFF232A34).copy(alpha = 0.78f),
                outline = Color(0xFF434E5E),
                onPrimary = Color(0xFF0B0E13),
                onSecondary = Color(0xFF06281E),
                onBackground = Color(0xFFF3F6FA),
                onSurface = Color(0xFFF3F6FA),
                onSurfaceVariant = Color(0xFFBCC5D1)
            )
        )
    }
}

@Composable
fun rememberAnimatedFeelsLikePalette(target: FeelsLikePalette): FeelsLikePalette {
    val spec = tween<Color>(durationMillis = 550)
    val skyTop by animateColorAsState(target.skyTop, spec, label = "flSkyTop")
    val skyMid by animateColorAsState(target.skyMid, spec, label = "flSkyMid")
    val skyBottom by animateColorAsState(target.skyBottom, spec, label = "flSkyBot")
    val orb1 by animateColorAsState(target.orbPrimary, spec, label = "flOrb1")
    val orb2 by animateColorAsState(target.orbSecondary, spec, label = "flOrb2")
    val orb3 by animateColorAsState(target.orbTertiary, spec, label = "flOrb3")

    val cs = target.colorScheme
    val primary by animateColorAsState(cs.primary, spec, label = "flPrimary")
    val secondary by animateColorAsState(cs.secondary, spec, label = "flSecondary")
    val tertiary by animateColorAsState(cs.tertiary, spec, label = "flTertiary")
    val background by animateColorAsState(cs.background, spec, label = "flBg")
    val surface by animateColorAsState(cs.surface, spec, label = "flSurface")
    val surfaceVariant by animateColorAsState(cs.surfaceVariant, spec, label = "flSurfaceVar")
    val outline by animateColorAsState(cs.outline, spec, label = "flOutline")
    val onBackground by animateColorAsState(cs.onBackground, spec, label = "flOnBg")
    val onSurface by animateColorAsState(cs.onSurface, spec, label = "flOnSurface")
    val onSurfaceVariant by animateColorAsState(cs.onSurfaceVariant, spec, label = "flOnSurfaceVar")

    val animatedScheme = cs.copy(
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        outline = outline,
        onBackground = onBackground,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant
    )
    return FeelsLikePalette(
        mood = target.mood,
        isDark = target.isDark,
        skyTop = skyTop,
        skyMid = skyMid,
        skyBottom = skyBottom,
        orbPrimary = orb1,
        orbSecondary = orb2,
        orbTertiary = orb3,
        colorScheme = animatedScheme
    )
}

@Composable
fun FeelsLikeBlurredBackdrop(
    palette: FeelsLikePalette,
    modifier: Modifier = Modifier
) {
    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 54.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.skyTop, palette.skyMid, palette.skyBottom)
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurMod)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 10f || h <= 10f) return@Canvas
            val maxDim = maxOf(w, h)

            // Upper-right solar corona / primary cloud plume
            val c1 = Offset(w * 0.80f, h * 0.16f)
            val r1 = maxDim * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbPrimary, Color.Transparent),
                    center = c1,
                    radius = r1
                ),
                radius = r1,
                center = c1
            )

            // Upper-left drifting cloud bank / secondary sky wash
            val c2 = Offset(w * 0.18f, h * 0.24f)
            val r2 = maxDim * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbTertiary, Color.Transparent),
                    center = c2,
                    radius = r2
                ),
                radius = r2,
                center = c2
            )

            // Mid-horizon diffused atmospheric mist layer
            val c3 = Offset(w * 0.50f, h * 0.62f)
            val r3 = maxDim * 0.68f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbSecondary, Color.Transparent),
                    center = c3,
                    radius = r3
                ),
                radius = r3,
                center = c3
            )

            // Lower-left cloud / warm glow pocket
            val c4 = Offset(w * 0.15f, h * 0.86f)
            val r4 = maxDim * 0.50f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbPrimary.copy(alpha = palette.orbPrimary.alpha * 0.65f), Color.Transparent),
                    center = c4,
                    radius = r4
                ),
                radius = r4,
                center = c4
            )
        }
    }
}

@Composable
fun HallstatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    feelsLikePalette: FeelsLikePalette? = null,
    appFont: AppFont = AppFont.SANS,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        feelsLikePalette != null -> feelsLikePalette.colorScheme
        pureBlack -> BlackColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val typography = remember(appFont) { hallstatTypography(appFont) }
    val isDarkAppearance = feelsLikePalette?.isDark ?: (pureBlack || darkTheme)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colorScheme.background.toArgb()
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDarkAppearance
                isAppearanceLightNavigationBars = !isDarkAppearance
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}
