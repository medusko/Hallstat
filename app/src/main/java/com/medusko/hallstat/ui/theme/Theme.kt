package com.medusko.hallstat.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.medusko.hallstat.R
import com.medusko.hallstat.model.AppFont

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

@Composable
fun HallstatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    appFont: AppFont = AppFont.SANS,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        pureBlack -> BlackColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val typography = remember(appFont) { hallstatTypography(appFont) }
    val isDarkAppearance = pureBlack || darkTheme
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
