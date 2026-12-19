package com.medusko.hallstat.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.medusko.hallstat.ui.theme.MeduskoCobalt
import com.medusko.hallstat.ui.theme.MeduskoSky
import com.medusko.hallstat.ui.theme.SolarAmber
import com.medusko.hallstat.ui.theme.SolarAmberLight

data class WeatherVisual(
    val icon: ImageVector,
    val tint: Color
)

@Composable
fun weatherVisualForCode(code: Int, darkTheme: Boolean): WeatherVisual {
    val sunColor = if (darkTheme) SolarAmber else SolarAmberLight
    val rainColor = if (darkTheme) MeduskoSky else MeduskoCobalt
    val cloudColor = if (darkTheme) Color(0xFFCBD5E1) else Color(0xFF64748B)
    val snowColor = if (darkTheme) Color(0xFFE0F2FE) else Color(0xFF0284C7)

    return when (code) {
        0, 1 -> WeatherVisual(Icons.Rounded.WbSunny, sunColor)
        2 -> WeatherVisual(Icons.Rounded.WbCloudy, sunColor)
        3 -> WeatherVisual(Icons.Rounded.Cloud, cloudColor)
        45, 48 -> WeatherVisual(Icons.Rounded.Dehaze, cloudColor)
        51, 53, 55, 56, 57 -> WeatherVisual(Icons.Rounded.Grain, rainColor)
        61, 63, 65, 66, 67, 80, 81, 82 -> WeatherVisual(Icons.Rounded.WaterDrop, rainColor)
        71, 73, 75, 77, 85, 86 -> WeatherVisual(Icons.Rounded.AcUnit, snowColor)
        95, 96, 99 -> WeatherVisual(Icons.Rounded.Thunderstorm, sunColor)
        else -> WeatherVisual(Icons.Rounded.WbCloudy, cloudColor)
    }
}
