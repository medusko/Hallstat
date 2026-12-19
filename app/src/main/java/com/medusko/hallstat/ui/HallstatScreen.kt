package com.medusko.hallstat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.ui.components.weatherVisualForCode
import com.medusko.hallstat.ui.theme.AlertRed
import com.medusko.hallstat.ui.theme.BatteryEmerald
import com.medusko.hallstat.ui.theme.BatteryEmeraldDark
import com.medusko.hallstat.ui.theme.GridViolet
import com.medusko.hallstat.ui.theme.GridVioletDark
import com.medusko.hallstat.ui.theme.HouseSky
import com.medusko.hallstat.ui.theme.HouseSkyDark
import com.medusko.hallstat.ui.theme.MeduskoCobalt
import com.medusko.hallstat.ui.theme.SolarAmber
import com.medusko.hallstat.ui.theme.SolarAmberLight
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HallstatScreen(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    onSelectLocation: (Int) -> Unit,
    onUserScrollInteraction: () -> Unit,
    onToggleUnit: () -> Unit,
    onToggleTheme: () -> Unit,
    onRefreshAll: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    onOpenAbout: () -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HallstatTopBar(
            powerwallMode = state.powerwallConfig.mode,
            powerwallHasError = state.powerwallStats.errorMessage != null,
            tempUnit = state.tempUnit,
            isDarkTheme = isDarkTheme,
            isRefreshing = state.isRefreshingWeather,
            selectedSlotIndex = state.selectedSlotIndex,
            idleSecondsRemaining = state.idleSecondsRemaining,
            onReturnToCurrent = { onSelectLocation(0) },
            onToggleUnit = onToggleUnit,
            onRefresh = onRefreshAll,
            onOpenAbout = onOpenAbout,
            onToggleTheme = onToggleTheme,
            onOpenSettings = { onOpenSettings(2) }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline)
        )

        // Three-Pillar Landscape Layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // LEFT PILLAR: 5 Locations Selector (Current + 4 Custom)
            LocationsPillar(
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxHeight(),
                locations = state.locations,
                weatherBySlot = state.weatherBySlot,
                selectedSlotIndex = state.selectedSlotIndex,
                tempUnit = state.tempUnit,
                isDarkTheme = isDarkTheme,
                onSelectLocation = onSelectLocation,
                onEditLocations = { onOpenSettings(0) }
            )

            // CENTER PILLAR: Hero Weather + Horizontal Rest-of-Day + Multi-Day Forecast
            WeatherCenterPillar(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
                location = state.activeLocation,
                weather = state.activeWeather,
                tempUnit = state.tempUnit,
                isDarkTheme = isDarkTheme,
                idleSecondsRemaining = if (state.selectedSlotIndex != 0) state.idleSecondsRemaining else 0,
                onReturnToCurrent = { onSelectLocation(0) },
                onUserInteract = onUserScrollInteraction
            )

            // RIGHT PILLAR: Tesla Powerwall Live Telemetry
            PowerwallPillar(
                modifier = Modifier
                    .weight(0.31f)
                    .fillMaxHeight(),
                stats = state.powerwallStats,
                isDarkTheme = isDarkTheme,
                onSetupClick = { onOpenSettings(1) }
            )
        }
    }
}

@Composable
private fun HallstatTopBar(
    powerwallMode: PowerwallConnectionMode,
    powerwallHasError: Boolean,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    selectedSlotIndex: Int,
    idleSecondsRemaining: Int,
    onReturnToCurrent: () -> Unit,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L)
        }
    }

    val timeText = remember(now.minute, now.hour) {
        now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    }
    val dateText = remember(now.dayOfYear) {
        now.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
    }

    val badgeColor = when {
        powerwallHasError -> AlertRed
        powerwallMode == PowerwallConnectionMode.DEMO -> if (isDarkTheme) SolarAmber else SolarAmberLight
        else -> if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    }
    val badgeText = if (powerwallHasError) "OFFLINE" else powerwallMode.badgeLabel

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Brand Title + Powerwall mode badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "Hallstat",
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                modifier = Modifier.clickable { onOpenSettings() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeText,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        letterSpacing = 0.4.sp,
                        maxLines = 1
                    )
                }
            }

            if (selectedSlotIndex != 0 && idleSecondsRemaining > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.clickable { onReturnToCurrent() }
                ) {
                    Text(
                        text = "Home in ${idleSecondsRemaining}s",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
            }
        }

        // Hallway Digital Clock
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = timeText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = dateText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Right Pill Controls (HotBoi & Lagatron parity)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopBarTextPill(text = tempUnit.symbol, onClick = onToggleUnit)
            TopBarIconPill(
                icon = Icons.Rounded.Refresh,
                contentDesc = "Refresh",
                isLoading = isRefreshing,
                onClick = onRefresh
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.outline)
            )
            TopBarIconPill(icon = Icons.Rounded.Info, contentDesc = "About", onClick = onOpenAbout)
            TopBarIconPill(
                icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDesc = "Theme",
                onClick = onToggleTheme
            )
            TopBarIconPill(icon = Icons.Rounded.Settings, contentDesc = "Settings", onClick = onOpenSettings)
        }
    }
}

@Composable
private fun TopBarTextPill(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .height(28.dp)
            .clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = text,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun TopBarIconPill(
    icon: ImageVector,
    contentDesc: String,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .size(28.dp)
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

// ==================== LEFT PILLAR: 5 LOCATIONS ====================

@Composable
private fun LocationsPillar(
    modifier: Modifier,
    locations: List<LocationSlot>,
    weatherBySlot: Map<Int, LocationWeather>,
    selectedSlotIndex: Int,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    onSelectLocation: (Int) -> Unit,
    onEditLocations: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "LOCATIONS",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onEditLocations() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit locations",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "Edit",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            locations.forEach { slot ->
                LocationCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    slot = slot,
                    weather = weatherBySlot[slot.index],
                    isSelected = (slot.index == selectedSlotIndex),
                    tempUnit = tempUnit,
                    isDarkTheme = isDarkTheme,
                    onClick = { onSelectLocation(slot.index) }
                )
            }
        }
    }
}

@Composable
private fun LocationCard(
    modifier: Modifier,
    slot: LocationSlot,
    weather: LocationWeather?,
    isSelected: Boolean,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val activeAccent = if (isDarkTheme) MaterialTheme.colorScheme.primary else MeduskoCobalt
    val cardBg = if (isSelected) {
        activeAccent.copy(alpha = if (isDarkTheme) 0.16f else 0.10f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isSelected) activeAccent else MaterialTheme.colorScheme.outline
    val borderWidth = if (isSelected) 1.5.dp else 1.dp

    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (slot.isCurrentLocation) Icons.Rounded.MyLocation else Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = if (slot.isCurrentLocation || isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (slot.isCurrentLocation) "CURRENT" else slot.region.substringBefore(",").uppercase(Locale.US),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        color = if (slot.isCurrentLocation || isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = slot.name,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = weather?.conditionLabel ?: "Loading...",
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (weather != null) {
                val visual = weatherVisualForCode(weather.weatherCode, isDarkTheme)
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = null,
                            tint = visual.tint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = tempUnit.formatTemp(weather.tempF),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "H:${tempUnit.formatTemp(weather.highF)} L:${tempUnit.formatTemp(weather.lowF)}",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = activeAccent
                )
            }
        }
    }
}

// ==================== CENTER PILLAR: WEATHER HERO + HOURLY + MULTI-DAY ====================

@Composable
private fun WeatherCenterPillar(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather?,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    idleSecondsRemaining: Int,
    onReturnToCurrent: () -> Unit,
    onUserInteract: () -> Unit
) {
    val hourlyListState = rememberLazyListState()
    LaunchedEffect(hourlyListState.isScrollInProgress) {
        if (hourlyListState.isScrollInProgress) {
            onUserInteract()
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        if (location == null || weather == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Fetching live weather forecast...",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Surface
        }

        val visual = weatherVisualForCode(weather.weatherCode, isDarkTheme)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 1. Center Weather Hero Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = location.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = weather.providerLabel,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(if (location.isCurrentLocation) "Current Location" else location.region)
                            append("  •  ")
                            append("H:${tempUnit.formatTemp(weather.highF)}  L:${tempUnit.formatTemp(weather.lowF)}")
                            if (idleSecondsRemaining > 0) {
                                append("  •  Tap to return")
                            }
                        },
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            if (idleSecondsRemaining > 0) onReturnToCurrent()
                        }
                    )
                }

                // Giant Temperature + Condition Icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = weather.conditionLabel,
                        tint = visual.tint,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = tempUnit.formatTemp(weather.tempF),
                            fontSize = 31.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 31.sp
                        )
                        Text(
                            text = weather.conditionLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Compact Environmental Metrics Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniWeatherMetric(Icons.Rounded.Thermostat, "Feels", tempUnit.formatTemp(weather.feelsLikeF))
                MiniWeatherMetric(Icons.Rounded.Air, "Wind", "${tempUnit.formatWind(weather.windSpeedMph)} ${weather.windCardinal}")
                MiniWeatherMetric(Icons.Rounded.WaterDrop, "Humid", "${weather.humidityPercent}%")
                MiniWeatherMetric(Icons.Rounded.WbSunny, "UV", String.format(Locale.US, "%.0f", weather.uvIndex))
                MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunset", weather.sunset)
            }

            // 2. Rest-of-Day Horizontally Scrolling Forecast Widget
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "REST OF DAY",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyRow(
                    state = hourlyListState,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(weather.hourlyRestOfDay) { hour ->
                        HourlyForecastTile(
                            item = hour,
                            tempUnit = tempUnit,
                            isDarkTheme = isDarkTheme
                        )
                    }
                }
            }

            // 3. Multi-Day Forecast List (below hourly)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "NEXT DAYS",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                val weekMin = weather.dailyForecast.minOfOrNull { it.lowF } ?: 40.0
                val weekMax = weather.dailyForecast.maxOfOrNull { it.highF } ?: 80.0
                val span = max(1.0, weekMax - weekMin)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    weather.dailyForecast.forEach { day ->
                        DailyForecastRow(
                            item = day,
                            weekMinF = weekMin,
                            weekSpanF = span,
                            tempUnit = tempUnit,
                            isDarkTheme = isDarkTheme
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWeatherMetric(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(12.dp)
        )
        Column {
            Text(
                text = label,
                fontSize = 7.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 8.sp
            )
            Text(
                text = value,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 10.sp
            )
        }
    }
}

@Composable
private fun HourlyForecastTile(
    item: HourlyForecastItem,
    tempUnit: TempUnit,
    isDarkTheme: Boolean
) {
    val visual = weatherVisualForCode(item.weatherCode, isDarkTheme)
    val bg = if (item.isNow) {
        MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.18f else 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val border = if (item.isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.width(54.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.timeLabel,
                fontSize = 8.5.sp,
                fontWeight = if (item.isNow) FontWeight.Black else FontWeight.SemiBold,
                color = if (item.isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = tempUnit.formatTemp(item.tempF),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else "--",
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (item.precipProbPercent >= 25) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun DailyForecastRow(
    item: DailyForecastItem,
    weekMinF: Double,
    weekSpanF: Double,
    tempUnit: TempUnit,
    isDarkTheme: Boolean
) {
    val visual = weatherVisualForCode(item.weatherCode, isDarkTheme)
    val startFrac = ((item.lowF - weekMinF) / weekSpanF).toFloat().coerceIn(0f, 0.9f)
    val widthFrac = (((item.highF - item.lowF) / weekSpanF).toFloat()).coerceIn(0.08f, 1f - startFrac)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Text(
            text = item.dayLabel,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(42.dp),
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.width(48.dp)
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else "",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
        Text(
            text = tempUnit.formatTemp(item.lowF),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(26.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (startFrac > 0.001f) {
                    Spacer(modifier = Modifier.weight(startFrac))
                }
                Box(
                    modifier = Modifier
                        .weight(widthFrac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    if (isDarkTheme) HouseSky else MeduskoCobalt,
                                    if (isDarkTheme) SolarAmber else SolarAmberLight
                                )
                            )
                        )
                )
                val endFrac = (1f - startFrac - widthFrac).coerceAtLeast(0f)
                if (endFrac > 0.001f) {
                    Spacer(modifier = Modifier.weight(endFrac))
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = tempUnit.formatTemp(item.highF),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(26.dp)
        )
    }
}

// ==================== RIGHT PILLAR: POWERWALL STATS ====================

@Composable
private fun PowerwallPillar(
    modifier: Modifier,
    stats: PowerwallStats,
    isDarkTheme: Boolean,
    onSetupClick: () -> Unit
) {
    val batteryColor = if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    val solarColor = if (isDarkTheme) SolarAmber else SolarAmberLight
    val houseColor = if (isDarkTheme) HouseSky else HouseSkyDark
    val gridColor = if (isDarkTheme) GridViolet else GridVioletDark

    val stateAccent = when (stats.activityState) {
        PowerwallActivityState.CHARGING_FROM_SOLAR -> solarColor
        PowerwallActivityState.CHARGING_FROM_GRID -> gridColor
        PowerwallActivityState.POWERING_HOME -> batteryColor
        PowerwallActivityState.EXPORTING_SOLAR -> solarColor
        PowerwallActivityState.OFF_GRID_BACKUP -> AlertRed
        PowerwallActivityState.STANDBY -> MaterialTheme.colorScheme.primary
    }

    val batteryFlowText = when {
        stats.batteryFlowKw < -0.05 -> "Charging"
        stats.batteryFlowKw > 0.05 -> "Discharging"
        else -> "Standby"
    }
    val gridFlowText = when {
        stats.gridFlowKw > 0.05 -> "Pulling"
        stats.gridFlowKw < -0.05 -> "Exporting"
        else -> "Balanced"
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "POWERWALL",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Setup",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onSetupClick() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        // Main Battery State Card
        val gridBadgeColor = if (stats.gridConnected) batteryColor else AlertRed
        Surface(
            shape = RoundedCornerShape(13.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (stats.batteryFlowKw < -0.05) {
                                Icons.Rounded.BatteryChargingFull
                            } else {
                                Icons.Rounded.BatteryFull
                            },
                            contentDescription = "Battery",
                            tint = batteryColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "${stats.batteryPercent.roundToInt()}%",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp
                            )
                            Text(
                                text = "Reserve ${stats.backupReservePercent.roundToInt()}%",
                                fontSize = 8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 9.sp
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = gridBadgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, gridBadgeColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = stats.gridStatusLabel,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = gridBadgeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }

                // Battery Fill Bar with Reserve Marker
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    val fillFrac = (stats.batteryPercent / 100.0).toFloat().coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillFrac)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(batteryColor.copy(alpha = 0.75f), batteryColor)
                                )
                            )
                    )
                    val reserveFrac = (stats.backupReservePercent / 100.0).toFloat().coerceIn(0.02f, 0.98f)
                    Row(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.weight(reserveFrac))
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                        )
                        Spacer(modifier = Modifier.weight((1f - reserveFrac).coerceAtLeast(0.01f)))
                    }
                }

                // What the Powerwall is doing
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(stateAccent)
                    )
                    Text(
                        text = stats.errorMessage ?: stats.activitySummary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (stats.errorMessage != null) AlertRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2x2 Power Flow Grid (House, Solar, Powerwall, Grid)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PowerFlowTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = Icons.Rounded.Home,
                label = "HOUSE",
                valueText = String.format(Locale.US, "%.2f", stats.houseLoadKw),
                unit = "kW",
                subtext = "Pulling",
                accent = houseColor
            )
            PowerFlowTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = Icons.Rounded.WbSunny,
                label = "SOLAR",
                valueText = String.format(Locale.US, "%.2f", stats.solarPowerKw),
                unit = "kW",
                subtext = if (stats.solarPowerKw > 0.05) "Generating" else "Idle",
                accent = solarColor
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PowerFlowTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = Icons.Rounded.Bolt,
                label = "BATTERY",
                valueText = String.format(Locale.US, "%.2f", abs(stats.batteryFlowKw)),
                unit = "kW",
                subtext = batteryFlowText,
                accent = batteryColor
            )
            PowerFlowTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                icon = Icons.Rounded.ElectricBolt,
                label = "GRID",
                valueText = String.format(Locale.US, "%.2f", abs(stats.gridFlowKw)),
                unit = "kW",
                subtext = gridFlowText,
                accent = gridColor
            )
        }

        // Self-Powered Footer Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Self-Powered",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stats.selfPoweredPercent}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = batteryColor
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(gridColor.copy(alpha = 0.3f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((stats.selfPoweredPercent / 100f).coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(batteryColor)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stats.sourceLabel,
                        fontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (stats.voltageV != null && stats.frequencyHz != null) {
                        Text(
                            text = String.format(Locale.US, "%.0fV • %.1fHz", stats.voltageV, stats.frequencyHz),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerFlowTile(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    valueText: String,
    unit: String,
    subtext: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp,
                    color = accent
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = valueText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = unit,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
                Text(
                    text = subtext,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
