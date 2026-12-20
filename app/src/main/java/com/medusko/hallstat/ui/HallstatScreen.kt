package com.medusko.hallstat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.HazardSeverity
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WallConnectorStats
import com.medusko.hallstat.model.WeatherMetricToggles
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

private val EvTealDark = Color(0xFF2DD4BF)
private val EvTealLight = Color(0xFF0D9488)
private val CLOCK_12H_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val CLOCK_24H_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val CLOCK_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

@Composable
fun HallstatScreen(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    isPortraitScreen: Boolean,
    onLocationTapped: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onOpenHazards: () -> Unit,
    onUserScrollInteraction: () -> Unit,
    onToggleUnit: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onSetDrawerOpen: (Boolean) -> Unit,
    onToggleTheme: () -> Unit,
    onRefreshAll: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    onOpenAbout: () -> Unit
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val rem = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(rem.coerceIn(500L, 60_050L) + 50L)
        }
    }
    val timeText = remember(now.minute, now.hour, state.use24HourTime) {
        now.format(if (state.use24HourTime) CLOCK_24H_FMT else CLOCK_12H_FMT)
    }
    val dateText = remember(now.dayOfYear) {
        now.format(CLOCK_DATE_FMT)
    }
    val textScale = (state.fontScalePercent / 100f).coerceIn(1f, 2f)
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, textScale) {
        Density(density = baseDensity.density, fontScale = baseDensity.fontScale * textScale)
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!state.isFullScreenMode) {
                    HallstatTopBar(
                        isPortrait = isPortraitScreen,
                        timeText = timeText,
                        dateText = dateText,
                        powerwallMode = state.powerwallConfig.mode,
                        powerwallHasError = state.powerwallStats.errorMessage != null,
                        tempUnit = state.tempUnit,
                        themeMode = state.themeMode,
                        isDarkTheme = isDarkTheme,
                        isRefreshing = state.isRefreshing,
                        onToggleUnit = onToggleUnit,
                        onRefresh = onRefreshAll,
                        onToggleOrientation = onToggleOrientation,
                        onToggleFullScreen = onToggleFullScreen,
                        onOpenAbout = onOpenAbout,
                        onToggleTheme = onToggleTheme,
                        onOpenSettings = { onOpenSettings(1) },
                        onOpenPowerwallSettings = { onOpenSettings(2) }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }

                if (isPortraitScreen) {
                    HallstatPortraitLayout(
                        state = state,
                        isDarkTheme = isDarkTheme,
                        timeText = timeText,
                        dateText = dateText,
                        textScale = textScale,
                        onLocationTapped = onLocationTapped,
                        onOpenHazards = onOpenHazards,
                        onUserScrollInteraction = onUserScrollInteraction,
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    // Symmetrical Three-Pillar Landscape Layout (26% / 48% / 26%)
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LocationsPillar(
                            modifier = Modifier
                                .weight(0.26f)
                                .fillMaxHeight(),
                            locations = state.locations,
                            weatherById = state.weatherById,
                            selectedLocationId = state.selectedLocationId,
                            tempUnit = state.tempUnit,
                            isDarkTheme = isDarkTheme,
                            hideEditButton = state.isFullScreenMode,
                            textScale = textScale,
                            onLocationTapped = onLocationTapped,
                            onMoveLocation = onMoveLocation,
                            onEditLocations = { onOpenSettings(0) }
                        )

                        WeatherCenterPillar(
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight(),
                            location = state.activeLocation,
                            weather = state.activeWeather,
                            tempUnit = state.tempUnit,
                            metricToggles = state.metricToggles,
                            use24HourTime = state.use24HourTime,
                            isDarkTheme = isDarkTheme,
                            showEmbeddedClock = state.isFullScreenMode,
                            timeText = timeText,
                            dateText = dateText,
                            isPortraitMode = false,
                            textScale = textScale,
                            onOpenHazards = onOpenHazards,
                            onUserInteract = onUserScrollInteraction
                        )

                        PowerwallPillar(
                            modifier = Modifier
                                .weight(0.26f)
                                .fillMaxHeight(),
                            stats = state.powerwallStats,
                            wallConnector = state.wallConnectorStats,
                            showWallCharger = state.powerwallConfig.showWallCharger,
                            isDarkTheme = isDarkTheme,
                            compactFill = true,
                            isPortraitMode = false,
                            hideSetupButton = state.isFullScreenMode,
                            textScale = textScale,
                            onSetupClick = { onOpenSettings(2) }
                        )
                    }
                }
            }

            // Full Screen Drawer Trigger & Scrollable Floating Controls Drawer (normal UI density)
            if (state.isFullScreenMode) {
                CompositionLocalProvider(LocalDensity provides baseDensity) {
                    if (state.showFullScreenDrawer) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { onSetDrawerOpen(false) }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 10.dp)
                    ) {
                        if (!state.showFullScreenDrawer) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clickable { onRefreshAll() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (state.isRefreshing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Refresh dashboard",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clickable { onSetDrawerOpen(true) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = "Open controls drawer",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            FullScreenControlDrawer(
                                powerwallMode = state.powerwallConfig.mode,
                                powerwallHasError = state.powerwallStats.errorMessage != null,
                                tempUnit = state.tempUnit,
                                themeMode = state.themeMode,
                                isDarkTheme = isDarkTheme,
                                isRefreshing = state.isRefreshing,
                                onClose = { onSetDrawerOpen(false) },
                                onExitFullScreen = {
                                    onSetDrawerOpen(false)
                                    onToggleFullScreen()
                                },
                                onToggleUnit = onToggleUnit,
                                onRefresh = {
                                    onRefreshAll()
                                    onSetDrawerOpen(false)
                                },
                                onToggleOrientation = {
                                    onToggleOrientation()
                                    onSetDrawerOpen(false)
                                },
                                onOpenAbout = {
                                    onSetDrawerOpen(false)
                                    onOpenAbout()
                                },
                                onToggleTheme = onToggleTheme,
                                onOpenLocationsSettings = {
                                    onSetDrawerOpen(false)
                                    onOpenSettings(0)
                                },
                                onOpenSettings = {
                                    onSetDrawerOpen(false)
                                    onOpenSettings(1)
                                },
                                onOpenPowerwallSettings = {
                                    onSetDrawerOpen(false)
                                    onOpenSettings(2)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenControlDrawer(
    powerwallMode: PowerwallConnectionMode,
    powerwallHasError: Boolean,
    tempUnit: TempUnit,
    themeMode: ThemeMode,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    onClose: () -> Unit,
    onExitFullScreen: () -> Unit,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOrientation: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenLocationsSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPowerwallSettings: () -> Unit
) {
    val badgeColor = when {
        powerwallHasError -> AlertRed
        powerwallMode == PowerwallConnectionMode.DEMO -> if (isDarkTheme) SolarAmber else SolarAmberLight
        else -> if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    }
    val maxDrawerHeight = (LocalConfiguration.current.screenHeightDp.dp - 20.dp).coerceAtLeast(180.dp)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 10.dp,
        modifier = Modifier
            .width(220.dp)
            .heightIn(max = maxDrawerHeight)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "CONTROLS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close drawer",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModeStatusPill(
                    text = if (powerwallHasError) "OFFLINE" else powerwallMode.badgeLabel,
                    color = badgeColor,
                    onClick = onOpenPowerwallSettings
                )
                DrawerActionRow(Icons.Rounded.FullscreenExit, "Exit Full Screen", onExitFullScreen)
                DrawerActionRow(Icons.Rounded.Thermostat, "Units (${tempUnit.symbol})", onToggleUnit)
                DrawerActionRow(Icons.Rounded.Refresh, if (isRefreshing) "Refreshing..." else "Refresh Now", onRefresh)
                DrawerActionRow(Icons.Rounded.ScreenRotation, "Flip Orientation", onToggleOrientation)
                val nextThemeIcon = when (themeMode) {
                    ThemeMode.DARK -> Icons.Rounded.Brightness2
                    ThemeMode.BLACK -> Icons.Rounded.LightMode
                    ThemeMode.LIGHT -> Icons.Rounded.DarkMode
                    ThemeMode.SYSTEM -> Icons.Rounded.Brightness2
                }
                val nextThemeLabel = when (themeMode) {
                    ThemeMode.DARK -> "Black Theme (OLED)"
                    ThemeMode.BLACK -> "Light Theme"
                    ThemeMode.LIGHT -> "Dark Theme"
                    ThemeMode.SYSTEM -> "Black Theme (OLED)"
                }
                DrawerActionRow(
                    nextThemeIcon,
                    nextThemeLabel,
                    onToggleTheme
                )
                DrawerActionRow(Icons.Rounded.LocationOn, "Locations", onOpenLocationsSettings)
                DrawerActionRow(Icons.Rounded.Bolt, "Powerwall & EV", onOpenPowerwallSettings)
                DrawerActionRow(Icons.Rounded.Info, "About", onOpenAbout)
                DrawerActionRow(Icons.Rounded.Settings, "Settings", onOpenSettings)
            }
        }
    }
}

@Composable
private fun DrawerActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun HallstatPortraitLayout(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    timeText: String,
    dateText: String,
    textScale: Float,
    onLocationTapped: (String) -> Unit,
    onOpenHazards: () -> Unit,
    onUserScrollInteraction: () -> Unit,
    onOpenSettings: (Int) -> Unit
) {
    val portraitScroll = rememberScrollState()
    LaunchedEffect(portraitScroll.isScrollInProgress) {
        if (portraitScroll.isScrollInProgress) {
            onUserScrollInteraction()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(portraitScroll)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Center Weather (with exact 3 visible Next Days + scrollable rest)
        WeatherCenterPillar(
            modifier = Modifier.fillMaxWidth(),
            location = state.activeLocation,
            weather = state.activeWeather,
            tempUnit = state.tempUnit,
            metricToggles = state.metricToggles,
            use24HourTime = state.use24HourTime,
            isDarkTheme = isDarkTheme,
            scrollableInternally = false,
            showEmbeddedClock = state.isFullScreenMode,
            timeText = timeText,
            dateText = dateText,
            isPortraitMode = true,
            textScale = textScale,
            onOpenHazards = onOpenHazards,
            onUserInteract = onUserScrollInteraction
        )

        // 2. Locations moved right below Next Days as small compact widgets
        CompactLocationsStrip(
            locations = state.locations,
            weatherById = state.weatherById,
            selectedLocationId = state.selectedLocationId,
            tempUnit = state.tempUnit,
            isDarkTheme = isDarkTheme,
            hideEditButton = state.isFullScreenMode,
            textScale = textScale,
            onLocationTapped = onLocationTapped,
            onEditLocations = { onOpenSettings(0) }
        )

        // 3. Powerwall & Wall Connector with enlarged right-aligned numbers
        PowerwallPillar(
            modifier = Modifier.fillMaxWidth(),
            stats = state.powerwallStats,
            wallConnector = state.wallConnectorStats,
            showWallCharger = state.powerwallConfig.showWallCharger,
            isDarkTheme = isDarkTheme,
            compactFill = false,
            isPortraitMode = true,
            hideSetupButton = state.isFullScreenMode,
            textScale = textScale,
            onSetupClick = { onOpenSettings(2) }
        )
    }
}

@Composable
private fun CompactLocationsStrip(
    locations: List<LocationSlot>,
    weatherById: Map<String, LocationWeather>,
    selectedLocationId: String,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    hideEditButton: Boolean,
    textScale: Float = 1f,
    onLocationTapped: (String) -> Unit,
    onEditLocations: () -> Unit
) {
    val activeAccent = if (isDarkTheme) MaterialTheme.colorScheme.primary else MeduskoCobalt
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "LOCATIONS",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hideEditButton) {
                LighterHeaderPillButton(
                    label = "Edit",
                    icon = Icons.Rounded.Edit,
                    isDarkTheme = isDarkTheme,
                    onClick = onEditLocations
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(locations, key = { it.id }) { slot ->
                val weather = weatherById[slot.id]
                val isSelected = slot.id == selectedLocationId
                val hasHazard = (weather?.hazards?.isNotEmpty() == true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        activeAccent.copy(alpha = if (isDarkTheme) 0.18f else 0.11f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) activeAccent else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .width((114f * textScale.coerceAtMost(1.35f)).dp)
                        .heightIn(min = (58f * textScale.coerceAtMost(1.45f)).dp)
                        .clickable { onLocationTapped(slot.id) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (slot.isCurrentLocation) Icons.Rounded.MyLocation else Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = if (slot.isCurrentLocation || isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = slot.name,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasHazard) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isDarkTheme) SolarAmber else SolarAmberLight)
                                )
                            }
                        }

                        if (weather != null) {
                            val visual = weatherVisualForCode(weather.weatherCode, isDarkTheme)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Icon(
                                    imageVector = visual.icon,
                                    contentDescription = weather.conditionLabel,
                                    tint = visual.tint,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = tempUnit.formatTemp(weather.tempF),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else {
                            Text(
                                text = "--",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HallstatTopBar(
    isPortrait: Boolean,
    timeText: String,
    dateText: String,
    powerwallMode: PowerwallConnectionMode,
    powerwallHasError: Boolean,
    tempUnit: TempUnit,
    themeMode: ThemeMode,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPowerwallSettings: () -> Unit
) {
    val badgeColor = when {
        powerwallHasError -> AlertRed
        powerwallMode == PowerwallConnectionMode.DEMO -> if (isDarkTheme) SolarAmber else SolarAmberLight
        else -> if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    }
    val badgeText = if (powerwallHasError) "OFFLINE" else powerwallMode.badgeLabel

    if (isPortrait) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                    Text(
                        text = "Hallstat",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ModeStatusPill(badgeText, badgeColor, onOpenPowerwallSettings)
                }
                TopControlButtons(
                    tempUnit = tempUnit,
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    isRefreshing = isRefreshing,
                    compact = true,
                    onToggleUnit = onToggleUnit,
                    onRefresh = onRefresh,
                    onToggleOrientation = onToggleOrientation,
                    onToggleFullScreen = onToggleFullScreen,
                    onOpenAbout = onOpenAbout,
                    onToggleTheme = onToggleTheme,
                    onOpenSettings = onOpenSettings
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = timeText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = dateText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Hallstat",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                ModeStatusPill(badgeText, badgeColor, onOpenPowerwallSettings)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Text(
                    text = timeText,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = dateText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopControlButtons(
                    tempUnit = tempUnit,
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    isRefreshing = isRefreshing,
                    compact = false,
                    onToggleUnit = onToggleUnit,
                    onRefresh = onRefresh,
                    onToggleOrientation = onToggleOrientation,
                    onToggleFullScreen = onToggleFullScreen,
                    onOpenAbout = onOpenAbout,
                    onToggleTheme = onToggleTheme,
                    onOpenSettings = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun ModeStatusPill(text: String, color: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        modifier = Modifier.clickable { onClick() }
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
                    .background(color)
            )
            Text(
                text = text,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                letterSpacing = 0.4.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TopControlButtons(
    tempUnit: TempUnit,
    themeMode: ThemeMode,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    compact: Boolean,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val gap = if (compact) 4.dp else 5.dp
    val btnSize = if (compact) 27.dp else 30.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopBarTextPill(text = tempUnit.symbol, size = btnSize, onClick = onToggleUnit)
        TopBarIconPill(Icons.Rounded.Refresh, "Refresh", btnSize, isRefreshing, onRefresh)
        TopBarIconPill(Icons.Rounded.ScreenRotation, "Flip screen orientation", btnSize, false, onToggleOrientation)
        TopBarIconPill(Icons.Rounded.Fullscreen, "Enter full screen mode", btnSize, false, onToggleFullScreen)
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(MaterialTheme.colorScheme.outline)
        )
        TopBarIconPill(Icons.Rounded.Info, "About", btnSize, false, onOpenAbout)
        val themeIcon = when (themeMode) {
            ThemeMode.DARK -> Icons.Rounded.Brightness2
            ThemeMode.BLACK -> Icons.Rounded.LightMode
            ThemeMode.LIGHT -> Icons.Rounded.DarkMode
            ThemeMode.SYSTEM -> if (isDarkTheme) Icons.Rounded.Brightness2 else Icons.Rounded.DarkMode
        }
        TopBarIconPill(
            themeIcon,
            "Toggle theme",
            btnSize,
            false,
            onToggleTheme
        )
        TopBarIconPill(Icons.Rounded.Settings, "Settings", btnSize, false, onOpenSettings)
    }
}

@Composable
private fun TopBarTextPill(text: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .height(size)
            .clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 7.dp)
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
    size: androidx.compose.ui.unit.Dp,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .size(size)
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

@Composable
private fun LighterHeaderPillButton(
    label: String,
    icon: ImageVector? = null,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isDarkTheme) Color(0xFF2B3242) else Color(0xFFE7DFD1)
    val border = if (isDarkTheme) Color(0xFF475569) else Color(0xFFC5B9A5)
    val textColor = if (isDarkTheme) Color(0xFFE2E8F0) else Color(0xFF1E1A16)

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = textColor,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

// ==================== LEFT PILLAR: DRAG-REORDERABLE LOCATIONS ====================

@Composable
private fun LocationsPillar(
    modifier: Modifier,
    locations: List<LocationSlot>,
    weatherById: Map<String, LocationWeather>,
    selectedLocationId: String,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    hideEditButton: Boolean,
    textScale: Float,
    onLocationTapped: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onEditLocations: () -> Unit
) {
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestLocations by rememberUpdatedState(locations)
    val density = LocalDensity.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hideEditButton) {
                LighterHeaderPillButton(
                    label = "Edit",
                    icon = Icons.Rounded.Edit,
                    isDarkTheme = isDarkTheme,
                    onClick = onEditLocations
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val spacing = 6.dp
            val spacingPx = with(density) { spacing.toPx() }
            val slotCount = locations.size.coerceIn(1, 5)
            val naturalHeight = (maxHeight - spacing * (slotCount - 1)) / slotCount.toFloat()
            val minHeight = (54f * textScale.coerceAtMost(1.5f)).dp
            val targetCardHeight = if (naturalHeight > minHeight) naturalHeight else minHeight
            val totalHeight = targetCardHeight * locations.size + spacing * (locations.size - 1).coerceAtLeast(0)
            val needsScroll = totalHeight > maxHeight + 1.dp
            val stepPx = with(density) { targetCardHeight.toPx() } + spacingPx

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), enabled = draggingId == null && needsScroll),
                verticalArrangement = Arrangement.spacedBy(spacing)
            ) {
                locations.forEach { slot ->
                    key(slot.id) {
                        val isDragging = draggingId == slot.id

                        DisposableEffect(slot.id) {
                            onDispose {
                                if (draggingId == slot.id) {
                                    draggingId = null
                                    dragOffsetY = 0f
                                }
                            }
                        }

                        val handleDragDelta: (Float) -> Unit = { delta ->
                            val listNow = latestLocations
                            val minIdx = if (listNow.firstOrNull()?.isCurrentLocation == true) 1 else 0
                            val activeIndex = listNow.indexOfFirst { it.id == slot.id }
                            if (!slot.isCurrentLocation && activeIndex >= minIdx) {
                                val step = stepPx.coerceAtLeast(48f)
                                var nextOffset = dragOffsetY + delta
                                if (activeIndex <= minIdx && nextOffset < 0f) nextOffset = 0f
                                if (activeIndex >= listNow.lastIndex && nextOffset > 0f) nextOffset = 0f
                                if (nextOffset > step * 0.55f && activeIndex < listNow.lastIndex) {
                                    onMoveLocation(activeIndex, activeIndex + 1)
                                    nextOffset -= step
                                } else if (nextOffset < -step * 0.55f && activeIndex > minIdx) {
                                    onMoveLocation(activeIndex, activeIndex - 1)
                                    nextOffset += step
                                }
                                dragOffsetY = nextOffset
                            }
                        }

                        val dragMod = if (!slot.isCurrentLocation) {
                            Modifier.pointerInput(slot.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingId = slot.id
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        handleDragDelta(dragAmount.y)
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }

                        val cardModifier = Modifier
                            .fillMaxWidth()
                            .height(targetCardHeight)
                            .zIndex(if (isDragging) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                shadowElevation = if (isDragging) 14f else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .then(dragMod)

                        LocationCard(
                            modifier = cardModifier,
                            slot = slot,
                            weather = weatherById[slot.id],
                            isSelected = (slot.id == selectedLocationId),
                            isDragging = isDragging,
                            tempUnit = tempUnit,
                            isDarkTheme = isDarkTheme,
                            onClick = { onLocationTapped(slot.id) },
                            onGripDragStart = {
                                if (!slot.isCurrentLocation) {
                                    draggingId = slot.id
                                    dragOffsetY = 0f
                                }
                            },
                            onGripDrag = handleDragDelta,
                            onGripDragEnd = {
                                draggingId = null
                                dragOffsetY = 0f
                            }
                        )
                    }
                }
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
    isDragging: Boolean,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    onGripDragStart: () -> Unit,
    onGripDrag: (Float) -> Unit,
    onGripDragEnd: () -> Unit
) {
    val activeAccent = if (isDarkTheme) MaterialTheme.colorScheme.primary else MeduskoCobalt
    val cardBg = when {
        isDragging -> MaterialTheme.colorScheme.surfaceVariant
        isSelected -> activeAccent.copy(alpha = if (isDarkTheme) 0.16f else 0.10f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isSelected || isDragging) activeAccent else MaterialTheme.colorScheme.outline
    val borderWidth = if (isSelected || isDragging) 1.5.dp else 1.dp
    val hazardCount = weather?.hazards?.size ?: 0
    val highestSeverity = weather?.hazards?.maxByOrNull { it.severity.ordinal }?.severity

    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (slot.isCurrentLocation) 10.dp else 4.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!slot.isCurrentLocation) {
                Box(
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .size(width = 18.dp, height = 36.dp)
                        .pointerInput(slot.id) {
                            detectDragGestures(
                                onDragStart = { onGripDragStart() },
                                onDragEnd = { onGripDragEnd() },
                                onDragCancel = { onGripDragEnd() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    onGripDrag(amount.y)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Drag to reorder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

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
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp,
                        color = if (slot.isCurrentLocation || isSelected) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hazardCount > 0) {
                        val dotColor = if (highestSeverity == HazardSeverity.SEVERE || highestSeverity == HazardSeverity.EXTREME) {
                            AlertRed
                        } else {
                            if (isDarkTheme) SolarAmber else SolarAmberLight
                        }
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
                Text(
                    text = slot.name,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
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
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = null,
                            tint = visual.tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tempUnit.formatTemp(weather.tempF),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "H:${tempUnit.formatTemp(weather.highF)} L:${tempUnit.formatTemp(weather.lowF)}",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeatherCenterPillar(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather?,
    tempUnit: TempUnit,
    metricToggles: WeatherMetricToggles,
    use24HourTime: Boolean,
    isDarkTheme: Boolean,
    scrollableInternally: Boolean = true,
    showEmbeddedClock: Boolean = false,
    timeText: String = "",
    dateText: String = "",
    isPortraitMode: Boolean = false,
    textScale: Float = 1f,
    onOpenHazards: () -> Unit,
    onUserInteract: () -> Unit
) {
    val hourlyListState = rememberLazyListState()
    val verticalScrollState = rememberScrollState()

    LaunchedEffect(hourlyListState.isScrollInProgress, verticalScrollState.isScrollInProgress) {
        if (hourlyListState.isScrollInProgress || verticalScrollState.isScrollInProgress) {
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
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
        val hazardCount = weather.hazards.size
        val highestSeverity = weather.hazards.maxByOrNull { it.severity.ordinal }?.severity
        val hazardColor = when (highestSeverity) {
            HazardSeverity.EXTREME, HazardSeverity.SEVERE -> AlertRed
            HazardSeverity.MODERATE, HazardSeverity.ADVISORY -> if (isDarkTheme) SolarAmber else SolarAmberLight
            null -> if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
        }

        val contentModifier = if (scrollableInternally) {
            Modifier
                .fillMaxSize()
                .verticalScroll(verticalScrollState)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        }

        Column(
            modifier = contentModifier,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Full Screen Mode: Clock & Date placed cleanly on top of Current Weather
            if (showEmbeddedClock) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = dateText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                )
            }

            // 1. Center Weather Hero Header (tappable to view Hazards & Air Quality)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenHazards() }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = location.name,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hazardCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = hazardColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, hazardColor.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = "Active hazards",
                                        tint = hazardColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "$hazardCount ${if (hazardCount == 1) "Hazard" else "Hazards"}",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = hazardColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = buildString {
                                append(if (location.isCurrentLocation) "Current Location" else location.region)
                                append(" | H:${tempUnit.formatTemp(weather.highF)} L:${tempUnit.formatTemp(weather.lowF)}")
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        val aqi = weather.airQuality
                        if (aqi != null) {
                            val aqiColor = Color(if (isDarkTheme) aqi.severity.darkHex else aqi.severity.lightHex)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = aqiColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, aqiColor.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "AQI ${aqi.usAqi}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = aqiColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = weather.conditionLabel,
                        tint = visual.tint,
                        modifier = Modifier.size(38.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = tempUnit.formatTemp(weather.tempF),
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 40.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = weather.conditionLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 2. Configurable Metrics Strip (Portrait puts Sunset directly under Sunrise)
            if (metricToggles.anyEnabled) {
                val sunriseLabel = weather.formattedSunrise(use24HourTime)
                val sunsetLabel = weather.formattedSunset(use24HourTime)
                if (isPortraitMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (metricToggles.showSunrise || metricToggles.showSunset) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (metricToggles.showSunrise) {
                                    MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunrise", sunriseLabel)
                                }
                                if (metricToggles.showSunset) {
                                    MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunset", sunsetLabel)
                                }
                            }
                        }
                        if (metricToggles.showFeelsLike || metricToggles.showHumidity) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (metricToggles.showFeelsLike) {
                                    MiniWeatherMetric(Icons.Rounded.Thermostat, "Feels", tempUnit.formatTemp(weather.feelsLikeF))
                                }
                                if (metricToggles.showHumidity) {
                                    MiniWeatherMetric(Icons.Rounded.WaterDrop, "Humid", "${weather.humidityPercent}%")
                                }
                            }
                        }
                        if (metricToggles.showWind || metricToggles.showUv) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (metricToggles.showWind) {
                                    MiniWeatherMetric(Icons.Rounded.Air, "Wind", "${tempUnit.formatWind(weather.windSpeedMph)} ${weather.windCardinal}")
                                }
                                if (metricToggles.showUv) {
                                    MiniWeatherMetric(Icons.Rounded.WbSunny, "UV", String.format(Locale.US, "%.0f", weather.uvIndex))
                                }
                            }
                        }
                    }
                } else {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (metricToggles.showSunrise) {
                            MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunrise", sunriseLabel)
                        }
                        if (metricToggles.showFeelsLike) {
                            MiniWeatherMetric(Icons.Rounded.Thermostat, "Feels", tempUnit.formatTemp(weather.feelsLikeF))
                        }
                        if (metricToggles.showWind) {
                            MiniWeatherMetric(Icons.Rounded.Air, "Wind", "${tempUnit.formatWind(weather.windSpeedMph)} ${weather.windCardinal}")
                        }
                        if (metricToggles.showHumidity) {
                            MiniWeatherMetric(Icons.Rounded.WaterDrop, "Humid", "${weather.humidityPercent}%")
                        }
                        if (metricToggles.showUv) {
                            MiniWeatherMetric(Icons.Rounded.WbSunny, "UV", String.format(Locale.US, "%.0f", weather.uvIndex))
                        }
                        if (metricToggles.showSunset) {
                            MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunset", sunsetLabel)
                        }
                    }
                }
            }

            // 3. Rest-of-Day Horizontally Scrolling Forecast Widget (compact)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "REST OF DAY",
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyRow(
                    state = hourlyListState,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(end = 2.dp)
                ) {
                    items(weather.hourlyRestOfDay) { hour ->
                        HourlyForecastTile(
                            item = hour,
                            tempUnit = tempUnit,
                            use24HourTime = use24HourTime,
                            isDarkTheme = isDarkTheme
                        )
                    }
                }
            }

            // 4. Multi-Day Forecast (Today omitted; Portrait displays 3 upcoming rows scrollable)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "NEXT DAYS",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                val weekMin = weather.dailyForecast.minOfOrNull { it.lowF } ?: 40.0
                val weekMax = weather.dailyForecast.maxOfOrNull { it.highF } ?: 80.0
                val span = max(1.0, weekMax - weekMin)

                if (isPortraitMode) {
                    val dailyScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((116f * textScale.coerceAtMost(1.4f)).dp)
                            .verticalScroll(dailyScroll),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weather.dailyForecast.forEach { day ->
                            DailyForecastRow(day, weekMin, span, tempUnit, isDarkTheme)
                        }
                    }
                } else {
                    weather.dailyForecast.forEach { day ->
                        DailyForecastRow(day, weekMin, span, tempUnit, isDarkTheme)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWeatherMetric(icon: ImageVector, label: String, value: String) {
    val compactTextStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.padding(end = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(11.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
            Text(
                text = label,
                style = compactTextStyle,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 8.5.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = value,
                style = compactTextStyle,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 11.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HourlyForecastTile(
    item: HourlyForecastItem,
    tempUnit: TempUnit,
    use24HourTime: Boolean,
    isDarkTheme: Boolean
) {
    val compactTextStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    val visual = weatherVisualForCode(item.weatherCode, isDarkTheme)
    val bg = if (item.isNow) {
        MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.18f else 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val border = if (item.isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.width(42.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = item.formattedTime(use24HourTime),
                style = compactTextStyle,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = if (item.isNow) FontWeight.Black else FontWeight.SemiBold,
                color = if (item.isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = tempUnit.formatTemp(item.tempF),
                style = compactTextStyle,
                fontSize = 11.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else item.condition,
                style = compactTextStyle,
                fontSize = 7.sp,
                lineHeight = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (item.precipProbPercent >= 25) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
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
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.dayLabel,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(44.dp),
            maxLines = 1,
            softWrap = false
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
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else "",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = tempUnit.formatTemp(item.lowF),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp),
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (startFrac > 0.001f) Spacer(modifier = Modifier.weight(startFrac))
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
                if (endFrac > 0.001f) Spacer(modifier = Modifier.weight(endFrac))
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = tempUnit.formatTemp(item.highF),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

// ==================== RIGHT PILLAR: POWERWALL + WALL CONNECTOR ====================

@Composable
private fun PowerwallPillar(
    modifier: Modifier,
    stats: PowerwallStats,
    wallConnector: WallConnectorStats,
    showWallCharger: Boolean,
    isDarkTheme: Boolean,
    compactFill: Boolean,
    isPortraitMode: Boolean,
    hideSetupButton: Boolean = false,
    textScale: Float = 1f,
    onSetupClick: () -> Unit
) {
    val batteryColor = if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    val solarColor = if (isDarkTheme) SolarAmber else SolarAmberLight
    val houseColor = if (isDarkTheme) HouseSky else HouseSkyDark
    val gridColor = if (isDarkTheme) GridViolet else GridVioletDark
    val evColor = if (isDarkTheme) EvTealDark else EvTealLight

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

    val effectiveVoltage = stats.voltageV ?: wallConnector.gridVoltageV
    val effectiveHz = stats.frequencyHz ?: wallConnector.gridHz
    val elecFooter = if (effectiveVoltage != null && effectiveHz != null) {
        String.format(Locale.US, "%.0fV %.0fHz", effectiveVoltage, effectiveHz)
    } else {
        stats.sourceLabel
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = if (hideSetupButton && !isPortraitMode) 74.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "POWERWALL",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hideSetupButton) {
                LighterHeaderPillButton(
                    label = "Setup",
                    isDarkTheme = isDarkTheme,
                    onClick = onSetupClick
                )
            }
        }

        val batteryCard: @Composable () -> Unit = {
            val gridBadgeColor = if (stats.gridConnected) batteryColor else AlertRed
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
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
                                modifier = Modifier.size(20.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "${stats.batteryPercent.roundToInt()}%",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 22.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "Res ${stats.backupReservePercent.roundToInt()}%",
                                    fontSize = 8.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(bottom = 2.dp)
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
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = gridBadgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(stateAccent)
                        )
                        Text(
                            text = stats.errorMessage ?: stats.activitySummary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (stats.errorMessage != null) AlertRed else MaterialTheme.colorScheme.onSurface,
                            maxLines = if (stats.errorMessage != null) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val tilesContent: @Composable (Modifier) -> Unit = { rowMod ->
            // Row 1: Solar | Battery
            Row(
                modifier = rowMod,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PowerFlowTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    icon = Icons.Rounded.WbSunny,
                    label = "SOLAR",
                    valueText = String.format(Locale.US, "%.2f", stats.solarPowerKw),
                    unit = "kW",
                    subtext = if (stats.solarPowerKw > 0.05) "Gen" else "Idle",
                    accent = solarColor,
                    isPortraitMode = isPortraitMode
                )
                PowerFlowTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    icon = Icons.Rounded.Bolt,
                    label = "BATTERY",
                    valueText = String.format(Locale.US, "%.2f", abs(stats.batteryFlowKw)),
                    unit = "kW",
                    subtext = batteryFlowText,
                    accent = batteryColor,
                    isPortraitMode = isPortraitMode
                )
            }

            // Row 2: House | Grid
            Row(
                modifier = rowMod,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PowerFlowTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    icon = Icons.Rounded.Home,
                    label = "HOUSE",
                    valueText = String.format(Locale.US, "%.2f", stats.houseLoadKw),
                    unit = "kW",
                    subtext = "Pulling",
                    accent = houseColor,
                    isPortraitMode = isPortraitMode
                )
                PowerFlowTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    icon = Icons.Rounded.ElectricBolt,
                    label = "GRID",
                    valueText = String.format(Locale.US, "%.2f", abs(stats.gridFlowKw)),
                    unit = "kW",
                    subtext = gridFlowText,
                    accent = gridColor,
                    isPortraitMode = isPortraitMode
                )
            }

            // Row 3: Car Charger (optional) | Self-Powered
            Row(
                modifier = rowMod,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showWallCharger) {
                    val chargerAccent = when {
                        wallConnector.isCharging -> evColor
                        wallConnector.vehicleConnected -> solarColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    PowerFlowTile(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        icon = Icons.Rounded.EvStation,
                        label = "CAR",
                        valueText = String.format(Locale.US, "%.2f", wallConnector.powerKw),
                        unit = "kW",
                        subtext = wallConnector.statusLabel,
                        accent = chargerAccent,
                        isPortraitMode = isPortraitMode
                    )
                }
                SelfPoweredTile(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    percent = stats.selfPoweredPercent,
                    footerText = elecFooter,
                    accent = batteryColor,
                    isPortraitMode = isPortraitMode
                )
            }
        }

        if (compactFill) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val minTileHeight = (58f * textScale).dp
                val batteryReserve = (68f * textScale.coerceAtMost(1.3f)).dp
                val naturalTileHeight = (maxHeight - batteryReserve - 16.dp) / 3f
                val canFillExactly = naturalTileHeight >= minTileHeight && stats.errorMessage == null
                if (canFillExactly) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        batteryCard()
                        tilesContent(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        batteryCard()
                        tilesContent(
                            Modifier
                                .fillMaxWidth()
                                .height(minTileHeight)
                        )
                    }
                }
            }
        } else {
            batteryCard()
            tilesContent(
                Modifier
                    .fillMaxWidth()
                    .height((74f * textScale.coerceAtMost(1.6f)).dp)
            )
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
    accent: Color,
    isPortraitMode: Boolean
) {
    val valSize = if (isPortraitMode) 25.sp else 21.sp
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        fontSize = if (isPortraitMode) 9.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = " · $subtext",
                        fontSize = if (isPortraitMode) 9.sp else 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(if (isPortraitMode) 15.dp else 13.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = valueText,
                    fontSize = valSize,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    lineHeight = valSize,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = unit,
                    fontSize = if (isPortraitMode) 9.5.sp else 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SelfPoweredTile(
    modifier: Modifier,
    percent: Int,
    footerText: String,
    accent: Color,
    isPortraitMode: Boolean
) {
    val valSize = if (isPortraitMode) 25.sp else 21.sp
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SELF",
                        fontSize = if (isPortraitMode) 9.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        color = accent,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = " · $footerText",
                        fontSize = if (isPortraitMode) 8.5.sp else 7.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Self-Powered",
                    tint = accent,
                    modifier = Modifier.size(if (isPortraitMode) 15.dp else 13.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((percent / 100f).coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent)
                    )
                }
                Text(
                    text = "$percent%",
                    fontSize = valSize,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = accent,
                    textAlign = TextAlign.End,
                    lineHeight = valSize,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
