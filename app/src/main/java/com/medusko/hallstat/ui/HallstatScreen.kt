package com.medusko.hallstat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.medusko.hallstat.model.AstronomyHelper
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HazardSeverity
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.MoonPhaseInfo
import com.medusko.hallstat.model.PositionedTileBytes
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.PrecipitationMapData
import com.medusko.hallstat.model.RegionalWeatherCell
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WallConnectorStats
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.model.WebMercatorProjection
import com.medusko.hallstat.model.WmoWeatherCodes
import com.medusko.hallstat.ui.components.weatherVisualForCode
import com.medusko.hallstat.ui.theme.AlertRed
import com.medusko.hallstat.ui.theme.BatteryEmerald
import com.medusko.hallstat.ui.theme.BatteryEmeraldDark
import com.medusko.hallstat.ui.theme.FeelsLikeBlurredBackdrop
import com.medusko.hallstat.ui.theme.FeelsLikePalette
import com.medusko.hallstat.ui.theme.GridViolet
import com.medusko.hallstat.ui.theme.GridVioletDark
import com.medusko.hallstat.ui.theme.HouseSky
import com.medusko.hallstat.ui.theme.HouseSkyDark
import com.medusko.hallstat.ui.theme.MeduskoCobalt
import com.medusko.hallstat.ui.theme.MeduskoSky
import com.medusko.hallstat.ui.theme.SolarAmber
import com.medusko.hallstat.ui.theme.SolarAmberLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val EvTealDark = Color(0xFF2DD4BF)
private val EvTealLight = Color(0xFF0F766E)
private val CLOCK_12H_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val CLOCK_24H_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val CLOCK_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

@Composable
fun HallstatScreen(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    feelsLikePalette: FeelsLikePalette? = null,
    isPortraitScreen: Boolean,
    onLocationTapped: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onOpenHazards: () -> Unit,
    onUserScrollInteraction: () -> Unit,
    onToggleUnit: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onSetDrawerOpen: (Boolean) -> Unit,
    onSetLocationsDrawerOpen: (Boolean) -> Unit,
    onToggleMapClouds: () -> Unit,
    onToggleMapWind: () -> Unit,
    onMapViewportChanged: (Double, Double, Double) -> Unit,
    onResetMapViewport: (Boolean) -> Unit,
    onToggleTheme: () -> Unit,
    onRefreshAll: () -> Unit,
    onOpenSettings: (Int) -> Unit,
    onOpenAbout: () -> Unit
) {
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowEpochMs = System.currentTimeMillis()
            val rem = 60_000L - (nowEpochMs % 60_000L)
            delay(rem.coerceIn(500L, 60_050L) + 50L)
        }
    }
    val activeZone = remember(state.activeWeather?.timezoneId, state.activeWeather?.utcOffsetSeconds) {
        state.activeWeather?.resolvedZoneId() ?: ZoneId.systemDefault()
    }
    val now = remember(nowEpochMs / 60_000L, activeZone) {
        Instant.ofEpochMilli(nowEpochMs).atZone(activeZone)
    }
    val timeText = remember(now.minute, now.hour, state.use24HourTime) {
        now.format(if (state.use24HourTime) CLOCK_24H_FMT else CLOCK_12H_FMT)
    }
    val dateText = remember(now.dayOfYear, now.year) {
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
        ) {
            if (feelsLikePalette != null) {
                FeelsLikeBlurredBackdrop(palette = feelsLikePalette)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isPortraitScreen) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            HallstatPortraitLayout(
                                modifier = Modifier.fillMaxSize(),
                                state = state,
                                isDarkTheme = isDarkTheme,
                                timeText = timeText,
                                dateText = dateText,
                                nowEpochMs = nowEpochMs,
                                textScale = textScale,
                                onToggleMapClouds = onToggleMapClouds,
                                onToggleMapWind = onToggleMapWind,
                                onMapViewportChanged = onMapViewportChanged,
                                onResetMapViewport = onResetMapViewport,
                                onOpenHazards = onOpenHazards,
                                onUserScrollInteraction = onUserScrollInteraction,
                                onOpenSettings = onOpenSettings
                            )
                            CitiesDrawerPullTab(
                                hasAnyHazard = state.locations.any { loc ->
                                    state.weatherById[loc.id]?.hazards?.isNotEmpty() == true
                                },
                                isDarkTheme = isDarkTheme,
                                onOpenDrawer = { onSetLocationsDrawerOpen(true) }
                            )
                        }
                    } else {
                        // Landscape Layout: Expanded Weather Space (78%) + Powerwall (22%) with faded pull-tab overlay
                        Box(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WeatherWorkspacePillar(
                                    modifier = Modifier
                                        .weight(0.78f)
                                        .fillMaxHeight(),
                                    location = state.activeLocation,
                                    weather = state.activeWeather,
                                    referenceWeather = state.weatherById[HallstatDefaults.CURRENT_LOCATION_ID],
                                    mapData = state.activeMapData,
                                    isLoadingMap = state.isLoadingMap,
                                    showPrecipitationMap = state.showPrecipitationMap,
                                    showMapClouds = state.showMapClouds,
                                    showMapWind = state.showMapWind,
                                    showRadarLoop = state.showRadarLoop,
                                    leaveMapZoomedIn = state.leaveMapZoomedIn,
                                    mapCenterLat = state.mapCenterLat,
                                    mapCenterLon = state.mapCenterLon,
                                    mapZoom = state.mapZoom,
                                    tempUnit = state.tempUnit,
                                    metricToggles = state.metricToggles,
                                    use24HourTime = state.use24HourTime,
                                    isDarkTheme = isDarkTheme,
                                    showEmbeddedClock = state.isFullScreenMode,
                                    timeText = timeText,
                                    dateText = dateText,
                                    nowEpochMs = nowEpochMs,
                                    textScale = textScale,
                                    onToggleMapClouds = onToggleMapClouds,
                                    onToggleMapWind = onToggleMapWind,
                                    onMapViewportChanged = onMapViewportChanged,
                                    onResetMapViewport = onResetMapViewport,
                                    onOpenHazards = onOpenHazards,
                                    onUserInteract = onUserScrollInteraction
                                )

                                PowerwallPillar(
                                    modifier = Modifier
                                        .weight(0.22f)
                                        .fillMaxHeight(),
                                    weather = state.activeWeather,
                                    metricToggles = state.metricToggles,
                                    use24HourTime = state.use24HourTime,
                                    nowEpochMs = nowEpochMs,
                                    stats = state.powerwallStats,
                                    wallConnector = state.wallConnectorStats,
                                    showWallCharger = state.powerwallConfig.showWallCharger,
                                    isDarkTheme = isDarkTheme,
                                    compactFill = true,
                                    isPortraitMode = false,
                                    hideSetupButton = state.isFullScreenMode,
                                    textScale = textScale,
                                    onUserInteract = onUserScrollInteraction,
                                    onSetupClick = { onOpenSettings(2) }
                                )
                            }
                            CitiesDrawerPullTab(
                                hasAnyHazard = state.locations.any { loc ->
                                    state.weatherById[loc.id]?.hazards?.isNotEmpty() == true
                                },
                                isDarkTheme = isDarkTheme,
                                onOpenDrawer = { onSetLocationsDrawerOpen(true) }
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.showLocationsDrawer,
                        enter = fadeIn(animationSpec = tween(180)),
                        exit = fadeOut(animationSpec = tween(160))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.48f))
                                .clickable { onSetLocationsDrawerOpen(false) }
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.showLocationsDrawer,
                        enter = slideInHorizontally(
                            initialOffsetX = { -it },
                            animationSpec = tween(210)
                        ),
                        exit = slideOutHorizontally(
                            targetOffsetX = { -it },
                            animationSpec = tween(180)
                        ),
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        CitiesLeftSideDrawer(
                            locations = state.locations,
                            weatherById = state.weatherById,
                            selectedLocationId = state.selectedLocationId,
                            tempUnit = state.tempUnit,
                            isDarkTheme = isDarkTheme,
                            textScale = textScale,
                            onLocationTapped = onLocationTapped,
                            onMoveLocation = onMoveLocation,
                            onEditLocations = {
                                onSetLocationsDrawerOpen(false)
                                onOpenSettings(0)
                            },
                            onClose = { onSetLocationsDrawerOpen(false) }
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
    val drawerSurface = MaterialTheme.colorScheme.surface.let {
        if (it.alpha < 0.95f) it.copy(alpha = 0.96f) else it
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = drawerSurface,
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
                    ThemeMode.LIGHT -> Icons.Rounded.WbCloudy
                    ThemeMode.FEELS_LIKE -> Icons.Rounded.DarkMode
                    ThemeMode.SYSTEM -> Icons.Rounded.WbCloudy
                }
                val nextThemeLabel = when (themeMode) {
                    ThemeMode.DARK -> "Black Theme (OLED)"
                    ThemeMode.BLACK -> "Light Theme"
                    ThemeMode.LIGHT -> "Feels Like Theme"
                    ThemeMode.FEELS_LIKE -> "Dark Theme"
                    ThemeMode.SYSTEM -> "Feels Like Theme"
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
    modifier: Modifier = Modifier,
    state: HallstatUiState,
    isDarkTheme: Boolean,
    timeText: String,
    dateText: String,
    nowEpochMs: Long,
    textScale: Float,
    onToggleMapClouds: () -> Unit,
    onToggleMapWind: () -> Unit,
    onMapViewportChanged: (Double, Double, Double) -> Unit,
    onResetMapViewport: (Boolean) -> Unit,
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

    val activeWeather = state.activeWeather
    Column(
        modifier = modifier
            .verticalScroll(portraitScroll)
            .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Center Weather (with 3 visible Next Days + scrollable rest)
        WeatherCenterPillar(
            modifier = Modifier.fillMaxWidth(),
            location = state.activeLocation,
            weather = activeWeather,
            referenceWeather = state.weatherById[HallstatDefaults.CURRENT_LOCATION_ID],
            tempUnit = state.tempUnit,
            metricToggles = state.metricToggles,
            use24HourTime = state.use24HourTime,
            isDarkTheme = isDarkTheme,
            scrollableInternally = false,
            showEmbeddedClock = state.isFullScreenMode,
            timeText = timeText,
            dateText = dateText,
            nowEpochMs = nowEpochMs,
            isPortraitMode = true,
            useTwoColumnDaily = false,
            textScale = textScale,
            onOpenHazards = onOpenHazards,
            onUserInteract = onUserScrollInteraction
        )

        // 2. Precipitation Timeline + Weather Map (always paired together when shown)
        val showPrecipSection = activeWeather != null && (activeWeather.willRainToday || state.showPrecipitationMap)
        if (activeWeather != null && showPrecipSection) {
            PrecipitationTimelineCard(
                modifier = Modifier.fillMaxWidth(),
                weather = activeWeather,
                tempUnit = state.tempUnit,
                use24HourTime = state.use24HourTime,
                isDarkTheme = isDarkTheme
            )
            PrecipitationWeatherMapCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(268.dp),
                location = state.activeLocation,
                weather = activeWeather,
                mapData = state.activeMapData,
                isLoadingMap = state.isLoadingMap,
                showMapClouds = state.showMapClouds,
                showMapWind = state.showMapWind,
                showRadarLoop = state.showRadarLoop,
                leaveMapZoomedIn = state.leaveMapZoomedIn,
                mapCenterLat = state.mapCenterLat,
                mapCenterLon = state.mapCenterLon,
                mapZoom = state.mapZoom,
                tempUnit = state.tempUnit,
                use24HourTime = state.use24HourTime,
                isDarkTheme = isDarkTheme,
                onToggleMapClouds = onToggleMapClouds,
                onToggleMapWind = onToggleMapWind,
                onMapViewportChanged = onMapViewportChanged,
                onResetMapViewport = onResetMapViewport
            )
        }

        // 3. Solar Outlook (with Daylight Arc) + Powerwall & Wall Connector
        PowerwallPillar(
            modifier = Modifier.fillMaxWidth(),
            weather = activeWeather,
            metricToggles = state.metricToggles,
            use24HourTime = state.use24HourTime,
            nowEpochMs = nowEpochMs,
            stats = state.powerwallStats,
            wallConnector = state.wallConnectorStats,
            showWallCharger = state.powerwallConfig.showWallCharger,
            isDarkTheme = isDarkTheme,
            compactFill = false,
            isPortraitMode = true,
            hideSetupButton = state.isFullScreenMode,
            textScale = textScale,
            onUserInteract = onUserScrollInteraction,
            onSetupClick = { onOpenSettings(2) }
        )
    }
}

@Composable
private fun CitiesDrawerPullTab(
    hasAnyHazard: Boolean,
    isDarkTheme: Boolean,
    onOpenDrawer: () -> Unit
) {
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    val activeAccent = if (isDarkTheme) MaterialTheme.colorScheme.primary else MeduskoCobalt

    Box(
        modifier = Modifier
            .width(22.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumX += dragAmount
                        if (dragAccumX > 18f) {
                            dragAccumX = 0f
                            onOpenDrawer()
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(topEnd = 11.dp, bottomEnd = 11.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            shadowElevation = 2.dp,
            modifier = Modifier
                .width(19.dp)
                .height(82.dp)
                .graphicsLayer { alpha = 0.62f }
                .clickable { onOpenDrawer() }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = activeAccent,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open cities drawer",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                if (hasAnyHazard) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(if (isDarkTheme) SolarAmber else SolarAmberLight)
                    )
                }
            }
        }
    }
}

@Composable
private fun CitiesLeftSideDrawer(
    locations: List<LocationSlot>,
    weatherById: Map<String, LocationWeather>,
    selectedLocationId: String,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    textScale: Float,
    onLocationTapped: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onEditLocations: () -> Unit,
    onClose: () -> Unit
) {
    val drawerWidth = (272f * textScale.coerceAtMost(1.22f)).dp
    val drawerSurface = MaterialTheme.colorScheme.surface.let {
        if (it.alpha < 0.95f) it.copy(alpha = 0.96f) else it
    }
    Surface(
        shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
        color = drawerSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 14.dp,
        modifier = Modifier
            .width(drawerWidth)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "CITIES",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LighterHeaderPillButton(
                        label = "Edit",
                        icon = Icons.Rounded.Edit,
                        isDarkTheme = isDarkTheme,
                        onClick = onEditLocations
                    )
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .size(26.dp)
                            .clickable { onClose() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "Collapse cities drawer",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            LocationsPillar(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                locations = locations,
                weatherById = weatherById,
                selectedLocationId = selectedLocationId,
                tempUnit = tempUnit,
                isDarkTheme = isDarkTheme,
                hideEditButton = true,
                showHeader = false,
                textScale = textScale,
                onLocationTapped = onLocationTapped,
                onMoveLocation = onMoveLocation,
                onEditLocations = onEditLocations
            )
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
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    fontSize = 24.2.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = dateText,
                    fontSize = 16.sp,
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
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    fontSize = 23.1.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = dateText,
                    fontSize = 15.4.sp,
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
            ThemeMode.LIGHT -> Icons.Rounded.WbCloudy
            ThemeMode.FEELS_LIKE -> Icons.Rounded.DarkMode
            ThemeMode.SYSTEM -> if (isDarkTheme) Icons.Rounded.Brightness2 else Icons.Rounded.WbCloudy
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
    val surfaceNow = MaterialTheme.colorScheme.surface
    val isTranslucentTheme = surfaceNow.alpha < 0.95f
    val bg = when {
        isTranslucentTheme -> surfaceNow.copy(alpha = 0.86f)
        isDarkTheme -> Color(0xFF2B3242)
        else -> Color(0xFFE7DFD1)
    }
    val border = when {
        isTranslucentTheme -> MaterialTheme.colorScheme.outline
        isDarkTheme -> Color(0xFF475569)
        else -> Color(0xFFC5B9A5)
    }
    val textColor = when {
        isTranslucentTheme -> MaterialTheme.colorScheme.onSurface
        isDarkTheme -> Color(0xFFE2E8F0)
        else -> Color(0xFF1E1A16)
    }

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
    showHeader: Boolean = true,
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
        if (showHeader) {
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
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val spacing = 5.dp
            val spacingPx = with(density) { spacing.toPx() }
            val slotCount = locations.size.coerceIn(1, 8)
            val naturalHeight = (maxHeight - spacing * (slotCount - 1)) / slotCount.toFloat()
            val minHeight = (48f * textScale.coerceAtMost(1.5f)).dp
            val maxCardHeight = (68f * textScale.coerceAtMost(1.4f)).dp
            val targetCardHeight = naturalHeight.coerceIn(minHeight, maxCardHeight)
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
                .padding(start = if (slot.isCurrentLocation) 10.dp else 4.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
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
                    fontSize = 14.5.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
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

// ==================== LEFT-OF-POWERWALL WEATHER WORKSPACE (FORECAST + RAIN TIMELINE + WEATHER MAP) ====================

@Composable
private fun WeatherWorkspacePillar(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather?,
    referenceWeather: LocationWeather?,
    mapData: PrecipitationMapData?,
    isLoadingMap: Boolean,
    showPrecipitationMap: Boolean,
    showMapClouds: Boolean,
    showMapWind: Boolean,
    showRadarLoop: Boolean,
    leaveMapZoomedIn: Boolean,
    mapCenterLat: Double?,
    mapCenterLon: Double?,
    mapZoom: Double,
    tempUnit: TempUnit,
    metricToggles: WeatherMetricToggles,
    use24HourTime: Boolean,
    isDarkTheme: Boolean,
    showEmbeddedClock: Boolean,
    timeText: String,
    dateText: String,
    nowEpochMs: Long,
    textScale: Float,
    onToggleMapClouds: () -> Unit,
    onToggleMapWind: () -> Unit,
    onMapViewportChanged: (Double, Double, Double) -> Unit,
    onResetMapViewport: (Boolean) -> Unit,
    onOpenHazards: () -> Unit,
    onUserInteract: () -> Unit
) {
    val showPrecipColumn = weather != null && (weather.willRainToday || showPrecipitationMap)
    if (weather != null && showPrecipColumn) {
        BoxWithConstraints(modifier = modifier) {
            val leftW = (maxWidth - 8.dp) * 0.53f
            val wideTwoCol = leftW >= (680f * textScale.coerceAtMost(1.25f)).dp
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeatherCenterPillar(
                    modifier = Modifier
                        .weight(0.53f)
                        .fillMaxHeight(),
                    location = location,
                    weather = weather,
                    referenceWeather = referenceWeather,
                    tempUnit = tempUnit,
                    metricToggles = metricToggles,
                    use24HourTime = use24HourTime,
                    isDarkTheme = isDarkTheme,
                    scrollableInternally = true,
                    showEmbeddedClock = showEmbeddedClock,
                    timeText = timeText,
                    dateText = dateText,
                    nowEpochMs = nowEpochMs,
                    isPortraitMode = false,
                    useTwoColumnDaily = wideTwoCol,
                    compactDaily = false,
                    textScale = textScale,
                    onOpenHazards = onOpenHazards,
                    onUserInteract = onUserInteract
                )

                Column(
                    modifier = Modifier
                        .weight(0.47f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrecipitationTimelineCard(
                        modifier = Modifier.fillMaxWidth(),
                        weather = weather,
                        tempUnit = tempUnit,
                        use24HourTime = use24HourTime,
                        isDarkTheme = isDarkTheme
                    )
                    PrecipitationWeatherMapCard(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            location = location,
                            weather = weather,
                            mapData = mapData,
                            isLoadingMap = isLoadingMap,
                            showMapClouds = showMapClouds,
                            showMapWind = showMapWind,
                            showRadarLoop = showRadarLoop,
                            leaveMapZoomedIn = leaveMapZoomedIn,
                            mapCenterLat = mapCenterLat,
                            mapCenterLon = mapCenterLon,
                            mapZoom = mapZoom,
                            tempUnit = tempUnit,
                            use24HourTime = use24HourTime,
                            isDarkTheme = isDarkTheme,
                            onToggleMapClouds = onToggleMapClouds,
                            onToggleMapWind = onToggleMapWind,
                            onMapViewportChanged = onMapViewportChanged,
                            onResetMapViewport = onResetMapViewport
                        )
                }
            }
        }
    } else {
        BoxWithConstraints(modifier = modifier) {
            val canTwoCol = maxWidth >= (610f * textScale.coerceAtMost(1.30f)).dp
            WeatherCenterPillar(
                modifier = Modifier.fillMaxSize(),
                location = location,
                weather = weather,
                referenceWeather = referenceWeather,
                tempUnit = tempUnit,
                metricToggles = metricToggles,
                use24HourTime = use24HourTime,
                isDarkTheme = isDarkTheme,
                scrollableInternally = true,
                showEmbeddedClock = showEmbeddedClock,
                timeText = timeText,
                dateText = dateText,
                nowEpochMs = nowEpochMs,
                isPortraitMode = false,
                useTwoColumnDaily = canTwoCol,
                compactDaily = false,
                textScale = textScale,
                onOpenHazards = onOpenHazards,
                onUserInteract = onUserInteract
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeatherCenterPillar(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather?,
    referenceWeather: LocationWeather? = null,
    tempUnit: TempUnit,
    metricToggles: WeatherMetricToggles,
    use24HourTime: Boolean,
    isDarkTheme: Boolean,
    scrollableInternally: Boolean = true,
    showEmbeddedClock: Boolean = false,
    timeText: String = "",
    dateText: String = "",
    nowEpochMs: Long = System.currentTimeMillis(),
    isPortraitMode: Boolean = false,
    useTwoColumnDaily: Boolean = false,
    compactDaily: Boolean = false,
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

        Column(
            modifier = if (scrollableInternally) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
        ) {
            val innerContentMod = if (scrollableInternally) {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScrollState)
                    .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 4.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)
            }

            Column(
                modifier = innerContentMod,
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
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        fontSize = 25.3.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = dateText,
                        fontSize = 16.sp,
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
                            lineHeight = 24.5.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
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
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val regionText = if (location.isCurrentLocation) {
                            if (weather.airQuality != null && metricToggles.showPollen && weather.pollen != null) "Current" else "Current Location"
                        } else {
                            location.region
                        }
                        Text(
                            text = "$regionText | H:${tempUnit.formatTemp(weather.highF)} L:${tempUnit.formatTemp(weather.lowF)}",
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
                        val pollen = weather.pollen
                        if (metricToggles.showPollen && pollen != null) {
                            val pollenColor = Color(if (isDarkTheme) pollen.level.darkHex else pollen.level.lightHex)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pollenColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, pollenColor.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = pollen.badgeText,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = pollenColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (!location.isCurrentLocation && !weather.isSameTimeZone(referenceWeather, nowEpochMs)) {
                        Text(
                            text = weather.formattedCurrentTimeWithUtc(nowEpochMs, use24HourTime),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp)
                        )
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

            // 2. Configurable Metrics Strip (Portrait puts Sunset directly under Sunrise; includes Moon Phase)
            val moonInfo = remember(nowEpochMs / 3_600_000L) { AstronomyHelper.moonPhase(nowEpochMs) }
            if (metricToggles.hasStripMetrics) {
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
                        if (metricToggles.showSunrise || metricToggles.showSunset || metricToggles.showUv) {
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
                                if (metricToggles.showUv) {
                                    MiniWeatherMetric(Icons.Rounded.WbSunny, "UV", String.format(Locale.US, "%.0f", weather.uvIndex))
                                }
                            }
                        }
                        if (metricToggles.showFeelsLike || metricToggles.showHumidity || metricToggles.showVisibility) {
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
                                if (metricToggles.showVisibility) {
                                    MiniWeatherMetric(Icons.Rounded.Visibility, "Visib", tempUnit.formatVisibility(weather.visibilityMeters))
                                }
                            }
                        }
                        if (metricToggles.showWind || metricToggles.showWindGusts || metricToggles.showMoonPhase) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (metricToggles.showWind) {
                                    MiniWeatherMetric(Icons.Rounded.Air, "Wind", "${tempUnit.formatWind(weather.windSpeedMph)} ${weather.windCardinal}")
                                }
                                if (metricToggles.showWindGusts) {
                                    MiniWeatherMetric(Icons.Rounded.Air, "Gusts", tempUnit.formatWind(weather.windGustsMph))
                                }
                                if (metricToggles.showMoonPhase) {
                                    MiniMoonPhaseMetric(moon = moonInfo, isDarkTheme = isDarkTheme)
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
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        if (metricToggles.showWindGusts) {
                            MiniWeatherMetric(Icons.Rounded.Air, "Gusts", tempUnit.formatWind(weather.windGustsMph))
                        }
                        if (metricToggles.showHumidity) {
                            MiniWeatherMetric(Icons.Rounded.WaterDrop, "Humid", "${weather.humidityPercent}%")
                        }
                        if (metricToggles.showVisibility) {
                            MiniWeatherMetric(Icons.Rounded.Visibility, "Visib", tempUnit.formatVisibility(weather.visibilityMeters))
                        }
                        if (metricToggles.showUv) {
                            MiniWeatherMetric(Icons.Rounded.WbSunny, "UV", String.format(Locale.US, "%.0f", weather.uvIndex))
                        }
                        if (metricToggles.showSunset) {
                            MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunset", sunsetLabel)
                        }
                        if (metricToggles.showMoonPhase) {
                            MiniMoonPhaseMetric(moon = moonInfo, isDarkTheme = isDarkTheme)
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
                } else if (useTwoColumnDaily && weather.dailyForecast.size >= 4) {
                    val days = weather.dailyForecast
                    val half = (days.size + 1) / 2
                    val leftDays = days.take(half)
                    val rightDays = days.drop(half)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (compactDaily) 5.dp else 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(if (compactDaily) 3.5.dp else 5.dp)
                        ) {
                            leftDays.forEach { day ->
                                DailyForecastRow(day, weekMin, span, tempUnit, isDarkTheme, compact = compactDaily)
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(if (compactDaily) 3.5.dp else 5.dp)
                        ) {
                            rightDays.forEach { day ->
                                DailyForecastRow(day, weekMin, span, tempUnit, isDarkTheme, compact = compactDaily)
                            }
                        }
                    }
                } else {
                    weather.dailyForecast.forEach { day ->
                        DailyForecastRow(day, weekMin, span, tempUnit, isDarkTheme)
                    }
                }
            }
            }

            val isStale = weather.isRefreshStale(nowEpochMs)
            Text(
                text = weather.formattedLastRefreshed(nowEpochMs, use24HourTime),
                fontSize = 9.5.sp,
                fontWeight = if (isStale) FontWeight.SemiBold else FontWeight.Light,
                color = if (isStale) AlertRed else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 7.dp)
            )
        }
    }
}

// ==================== CONDITIONAL RAIN ELEMENTS: PRECIPITATION TIMELINE & WEATHER MAP ====================

@Composable
private fun PrecipitationTimelineCard(
    modifier: Modifier,
    weather: LocationWeather,
    tempUnit: TempUnit,
    use24HourTime: Boolean,
    isDarkTheme: Boolean
) {
    val timeline = remember(weather.todayTimeline, weather.hourlyRestOfDay) {
        weather.todayTimeline.ifEmpty { weather.hourlyRestOfDay.take(18) }
    }
    val totalPrecipMm = weather.effectiveTodayPrecipMm()
    val maxProb = weather.maxTodayPrecipProb()
    val peakMm = remember(timeline) { timeline.maxOfOrNull { it.precipitationMm } ?: 0.0 }
    val chartScaleMm = remember(peakMm) { max(3.2, peakMm * 1.18) }
    val summaryText = remember(weather, tempUnit, use24HourTime) {
        weather.precipitationWindowSummary(tempUnit, use24HourTime)
    }

    val rainLightCol = if (isDarkTheme) HouseSky else HouseSkyDark
    val rainModCol = if (isDarkTheme) MeduskoSky else MeduskoCobalt
    val rainHeavyCol = if (isDarkTheme) GridViolet else GridVioletDark
    val nowMarkerCol = if (isDarkTheme) SolarAmber else SolarAmberLight
    val outlineCol = MaterialTheme.colorScheme.outline
    val surfaceVarCol = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, outlineCol)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 5.5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = rainModCol,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "PRECIPITATION TIMELINE",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.7.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = rainModCol.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, rainModCol.copy(alpha = 0.48f))
                    ) {
                        Text(
                            text = "${tempUnit.formatPrecip(totalPrecipMm)} today",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = rainModCol,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.5.dp, vertical = 1.dp)
                        )
                    }
                    if (maxProb > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = surfaceVarCol,
                            border = BorderStroke(1.dp, outlineCol)
                        ) {
                            Text(
                                text = "$maxProb% max",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = summaryText,
                fontSize = 8.8.sp,
                lineHeight = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = surfaceVarCol.copy(alpha = 0.58f),
                border = BorderStroke(1.dp, outlineCol.copy(alpha = 0.75f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 6.5.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        if (w <= 20f || h <= 16f || timeline.isEmpty()) return@Canvas

                        val dashed = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                        for (level in listOf(0.25f, 0.55f, 0.85f)) {
                            val y = h * (1f - level)
                            drawLine(
                                color = outlineCol.copy(alpha = 0.45f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1f,
                                pathEffect = dashed
                            )
                        }

                        val count = timeline.size
                        val slotW = w / count.toFloat()
                        val barW = (slotW * 0.62f).coerceIn(3f, 16f)
                        val curvePoints = ArrayList<Offset>(count)

                        for (i in 0 until count) {
                            val item = timeline[i]
                            val cx = slotW * (i + 0.5f)
                            val barLeft = cx - barW * 0.5f
                            val pastAlpha = if (item.isPast) 0.44f else 0.94f

                            // Background probability column
                            if (item.precipProbPercent > 0) {
                                val probH = (h * (item.precipProbPercent / 100f) * 0.82f).coerceAtLeast(3f)
                                drawRoundRect(
                                    color = rainModCol.copy(alpha = if (item.isPast) 0.08f else 0.14f),
                                    topLeft = Offset(barLeft, h - probH),
                                    size = Size(barW, probH),
                                    cornerRadius = CornerRadius(3f, 3f)
                                )
                            }

                            // Foreground precipitation volume bar (mm / in per hour)
                            val rawFrac = (item.precipitationMm / chartScaleMm).toFloat().coerceIn(0f, 1f)
                            val hasMeasurable = item.precipitationMm >= 0.03
                            val hasChance = item.precipProbPercent >= 30
                            val barH = when {
                                hasMeasurable -> (rawFrac * (h - 6f)).coerceAtLeast(5f)
                                hasChance -> 3.5f
                                else -> 0f
                            }
                            if (barH > 0f) {
                                val col = when {
                                    item.precipitationMm >= 7.5 -> rainHeavyCol
                                    item.precipitationMm >= 2.5 -> rainModCol
                                    else -> rainLightCol
                                }.copy(alpha = pastAlpha)
                                drawRoundRect(
                                    color = col,
                                    topLeft = Offset(barLeft, h - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(3f, 3f)
                                )
                            }

                            val ptY = h - barH.coerceAtLeast(1f)
                            curvePoints.add(Offset(cx, ptY))

                            if (item.isNow) {
                                drawLine(
                                    color = nowMarkerCol.copy(alpha = 0.88f),
                                    start = Offset(cx, 1f),
                                    end = Offset(cx, h),
                                    strokeWidth = 2f
                                )
                                drawCircle(
                                    color = nowMarkerCol,
                                    radius = 3.6f,
                                    center = Offset(cx, 4.5f)
                                )
                            }
                        }

                        if (curvePoints.size >= 2 && timeline.any { it.precipitationMm >= 0.05 }) {
                            val linePath = Path().apply {
                                moveTo(curvePoints.first().x, curvePoints.first().y)
                                for (i in 1 until curvePoints.size) {
                                    val prev = curvePoints[i - 1]
                                    val curr = curvePoints[i]
                                    val midX = (prev.x + curr.x) * 0.5f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }
                            drawPath(
                                path = linePath,
                                color = rainLightCol.copy(alpha = 0.82f),
                                style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // 24-hour axis tick labels
                    if (timeline.isNotEmpty()) {
                        val tickIndices = remember(timeline.size) {
                            if (timeline.size >= 20) {
                                listOf(0, 4, 8, 12, 16, 20).filter { it < timeline.size }
                            } else {
                                val step = (timeline.size / 5).coerceAtLeast(1)
                                (0 until timeline.size step step).take(6)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tickIndices.forEach { idx ->
                                val item = timeline[idx]
                                Text(
                                    text = if (item.isNow) "Now" else item.shortAxisLabel(use24HourTime),
                                    fontSize = 7.5.sp,
                                    fontWeight = if (item.isNow) FontWeight.Black else FontWeight.SemiBold,
                                    color = if (item.isNow) nowMarkerCol else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DecodedPositionedTile(
    val zoom: Int,
    val tileX: Int,
    val tileY: Int,
    val bitmap: ImageBitmap
)

private data class DecodedMapTileSet(
    val baseTiles: List<DecodedPositionedTile>,
    val labelTiles: List<DecodedPositionedTile>,
    val latestRadarTiles: List<DecodedPositionedTile>,
    val radarTilesByEpoch: Map<Long, List<DecodedPositionedTile>>
)

private val EMPTY_DECODED_TILE_SET = DecodedMapTileSet(emptyList(), emptyList(), emptyList(), emptyMap())

/** Decoded tiles paired with the map data they came from, so frame lookups never mix two refreshes. */
private data class DecodedMapState(
    val source: PrecipitationMapData?,
    val tileSet: DecodedMapTileSet
)

private data class ProjectedMapCell(
    val sx: Float,
    val sy: Float,
    val cloud: Int,
    val precipMm: Double,
    val vx: Float,
    val vy: Float,
    val windMph: Float
)

private fun projectMapCells(
    cells: List<RegionalWeatherCell>,
    w: Float,
    h: Float,
    centerWorldX: Double,
    centerWorldY: Double,
    zoom: Double
): List<ProjectedMapCell> {
    if (cells.isEmpty()) return emptyList()
    val projected = ArrayList<ProjectedMapCell>(cells.size)
    for (cell in cells) {
        val cellWx = WebMercatorProjection.lonToWorldPx(cell.longitude, zoom)
        val cellWy = WebMercatorProjection.latToWorldPx(cell.latitude, zoom)
        val (vx, vy) = WmoWeatherCodes.windFlowVector(cell.windDirectionDeg)
        projected.add(
            ProjectedMapCell(
                sx = (w * 0.5 + (cellWx - centerWorldX)).toFloat(),
                sy = (h * 0.5 + (cellWy - centerWorldY)).toFloat(),
                cloud = cell.cloudCoverPercent,
                precipMm = cell.precipitationMm,
                vx = vx,
                vy = vy,
                windMph = cell.windSpeedMph.toFloat()
            )
        )
    }
    return projected
}

/** Inverse-distance weighted wind direction (unit vector) and speed at a screen point. */
private fun sampleMapWind(
    projected: List<ProjectedMapCell>,
    px: Float,
    py: Float,
    fallbackVec: Pair<Float, Float>,
    fallbackSpd: Float
): Triple<Float, Float, Float> {
    if (projected.isEmpty()) {
        return Triple(fallbackVec.first, fallbackVec.second, fallbackSpd)
    }
    var sumW = 0f
    var sumVx = 0f
    var sumVy = 0f
    var sumSpd = 0f
    for (p in projected) {
        val dx = px - p.sx
        val dy = py - p.sy
        val wt = 1f / (dx * dx + dy * dy + 850f)
        sumW += wt
        sumVx += p.vx * wt
        sumVy += p.vy * wt
        sumSpd += p.windMph * wt
    }
    if (sumW <= 0f) return Triple(fallbackVec.first, fallbackVec.second, fallbackSpd)
    val rawVx = sumVx / sumW
    val rawVy = sumVy / sumW
    val mag = hypot(rawVx, rawVy)
    val ux = if (mag > 0.001f) rawVx / mag else fallbackVec.first
    val uy = if (mag > 0.001f) rawVy / mag else fallbackVec.second
    return Triple(ux, uy, (sumSpd / sumW).coerceAtLeast(1.5f))
}

private fun mapWindColor(mph: Float, strong: Color, moderate: Color, light: Color): Color = when {
    mph >= 22f -> strong
    mph >= 11f -> moderate
    else -> light
}

/** True only while the host lifecycle is RESUMED, so decorative loops stop when the app is not in front. */
@Composable
private fun rememberIsResumed(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    return state.isAtLeast(Lifecycle.State.RESUMED)
}

/**
 * Looping 0..1 phase for decorative animations, published at most [maxFps] times per second and
 * only while [running] and the lifecycle is RESUMED. Read the returned state inside a draw lambda
 * (not during composition) so each tick invalidates only that draw layer. Unlike an infinite
 * transition, nothing ticks when there is nothing to animate, and a 30 fps cap halves the redraw
 * work on 60 Hz panels for motion that does not need full refresh rate.
 */
@Composable
private fun rememberThrottledLoopPhase(periodMs: Int, running: Boolean, maxFps: Int = 30): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    val active = running && rememberIsResumed()
    LaunchedEffect(active, periodMs, maxFps) {
        if (!active) return@LaunchedEffect
        val periodNanos = periodMs * 1_000_000L
        // Small slack so vsync jitter does not drop every other target frame
        val minFrameNanos = 1_000_000_000L / maxFps - 4_000_000L
        val startOffsetNanos = (phase.floatValue * periodNanos).toLong()
        var originNanos = 0L
        var started = false
        var lastPublishNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (!started) {
                    originNanos = now - startOffsetNanos
                    lastPublishNanos = now - minFrameNanos
                    started = true
                }
                if (now - lastPublishNanos >= minFrameNanos) {
                    phase.floatValue = ((now - originNanos) % periodNanos).toFloat() / periodNanos
                    lastPublishNanos = now
                }
            }
        }
    }
    return phase
}

private fun decodeTileList(raw: List<PositionedTileBytes>): List<DecodedPositionedTile> {
    if (raw.isEmpty()) return emptyList()
    val out = ArrayList<DecodedPositionedTile>(raw.size)
    for (tile in raw) {
        val bmp = MapTileBitmapCache.decode(tile)
        if (bmp != null) {
            out.add(DecodedPositionedTile(tile.zoom, tile.tileX, tile.tileY, bmp))
        }
    }
    return out
}

private fun decodeMapTileSet(mapData: PrecipitationMapData?): DecodedMapTileSet {
    if (mapData == null) return EMPTY_DECODED_TILE_SET
    val byEpoch = LinkedHashMap<Long, List<DecodedPositionedTile>>()
    for ((epoch, list) in mapData.radarTilesByEpoch) {
        val decoded = decodeTileList(list)
        if (decoded.isNotEmpty()) {
            byEpoch[epoch] = decoded
        }
    }
    val latestRawRadar = mapData.radarFrames.lastOrNull()?.let { mapData.radarTilesByEpoch[it.epochSec] }
        ?: mapData.radarTilesByEpoch.values.lastOrNull()
        ?: emptyList()
    return DecodedMapTileSet(
        baseTiles = decodeTileList(mapData.baseTiles),
        labelTiles = decodeTileList(mapData.labelTiles),
        latestRadarTiles = decodeTileList(latestRawRadar),
        radarTilesByEpoch = byEpoch
    )
}

@Composable
private fun PrecipitationWeatherMapCard(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather,
    mapData: PrecipitationMapData?,
    isLoadingMap: Boolean,
    showMapClouds: Boolean,
    showMapWind: Boolean,
    showRadarLoop: Boolean,
    leaveMapZoomedIn: Boolean,
    mapCenterLat: Double?,
    mapCenterLon: Double?,
    mapZoom: Double,
    tempUnit: TempUnit,
    use24HourTime: Boolean,
    isDarkTheme: Boolean,
    onToggleMapClouds: () -> Unit,
    onToggleMapWind: () -> Unit,
    onMapViewportChanged: (Double, Double, Double) -> Unit,
    onResetMapViewport: (Boolean) -> Unit
) {
    // Decode tiles off the main thread (previously ~90 PNG decodes ran inside composition on every
    // refresh). The previous tiles stay on screen until the new set is ready, and unchanged tiles
    // come straight from MapTileBitmapCache.
    var decodedMap by remember { mutableStateOf(DecodedMapState(null, EMPTY_DECODED_TILE_SET)) }
    LaunchedEffect(mapData) {
        if (mapData == null) {
            decodedMap = DecodedMapState(null, EMPTY_DECODED_TILE_SET)
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.Default) { decodeMapTileSet(mapData) }
        decodedMap = DecodedMapState(mapData, decoded)
    }
    val tileSet = decodedMap.tileSet
    val isResumed = rememberIsResumed()
    val streamPath = remember { Path() }
    val outlineCol = MaterialTheme.colorScheme.outline
    val rainLightCol = if (isDarkTheme) HouseSky else HouseSkyDark
    val rainModCol = if (isDarkTheme) MeduskoSky else MeduskoCobalt
    val rainHeavyCol = if (isDarkTheme) GridViolet else GridVioletDark
    val windCol = if (isDarkTheme) EvTealDark else EvTealLight
    val cloudSwatchCol = if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF64748B)
    val pinAccent = if (isDarkTheme) SolarAmber else SolarAmberLight

    val anchorLat = mapData?.cityLat ?: location?.latitude ?: 37.7749
    val anchorLon = mapData?.cityLon ?: location?.longitude ?: -122.4194

    var localLat by remember(location?.id) { mutableStateOf(mapCenterLat ?: anchorLat) }
    var localLon by remember(location?.id) { mutableStateOf(mapCenterLon ?: anchorLon) }
    var localZoom by remember(location?.id) { mutableStateOf(mapZoom.coerceIn(4.0, 10.0)) }

    LaunchedEffect(location?.id, mapCenterLat, mapCenterLon, mapZoom, anchorLat, anchorLon) {
        if (mapCenterLat == null || mapCenterLon == null) {
            localLat = anchorLat
            localLon = anchorLon
            localZoom = mapZoom.coerceIn(4.0, 10.0)
        }
    }

    val playableFrames = remember(decodedMap) {
        decodedMap.source?.radarFrames.orEmpty().filter { tileSet.radarTilesByEpoch.containsKey(it.epochSec) }
    }
    val defaultObservedIdx = remember(playableFrames) {
        playableFrames.indexOfLast { !it.isNowcast }.takeIf { it >= 0 }
            ?: (playableFrames.size - 1).coerceAtLeast(0)
    }
    var isLoopPlaying by remember { mutableStateOf(false) }
    var activeFrameIdx by remember(playableFrames.size) {
        mutableIntStateOf(defaultObservedIdx)
    }

    LaunchedEffect(showRadarLoop, isLoopPlaying, playableFrames.size, isResumed) {
        if (showRadarLoop && isLoopPlaying && playableFrames.size > 1) {
            // Pause (keeping the current frame) while the app is not in front
            if (!isResumed) return@LaunchedEffect
            while (true) {
                val isLast = activeFrameIdx >= playableFrames.lastIndex
                delay(if (isLast) 1250L else 620L)
                activeFrameIdx = (activeFrameIdx + 1) % playableFrames.size
            }
        } else if (!showRadarLoop && playableFrames.isNotEmpty()) {
            activeFrameIdx = defaultObservedIdx
        }
    }

    val activeFrame = if (showRadarLoop && playableFrames.isNotEmpty()) {
        playableFrames[activeFrameIdx.coerceIn(0, playableFrames.lastIndex)]
    } else {
        playableFrames.lastOrNull()
    }

    val activeRadarTiles = remember(activeFrame, tileSet) {
        if (activeFrame != null) {
            tileSet.radarTilesByEpoch[activeFrame.epochSec] ?: tileSet.latestRadarTiles
        } else {
            tileSet.latestRadarTiles
        }
    }

    val activeEpochSec = activeFrame?.epochSec ?: mapData?.radarTimestampSec
    val radarZone = remember(weather.timezoneId, weather.utcOffsetSeconds) { weather.resolvedZoneId() }
    val radarTimeLabel = remember(activeEpochSec, activeFrame?.isNowcast, use24HourTime, radarZone) {
        if (activeEpochSec != null && activeEpochSec > 0L) {
            try {
                val zdt = Instant.ofEpochSecond(activeEpochSec).atZone(radarZone)
                val fmt = if (use24HourTime) CLOCK_24H_FMT else CLOCK_12H_FMT
                val prefix = if (activeFrame?.isNowcast == true) "Forecast" else "Radar"
                "$prefix ${zdt.format(fmt)}"
            } catch (_: Exception) {
                "Live Radar"
            }
        } else {
            "Precip Field"
        }
    }

    // Read only inside the wind Canvas draw lambda; reading it here would recompose the whole card
    // on every animation frame.
    val windPhaseState = rememberThrottledLoopPhase(periodMs = 2300, running = showMapWind)

    val isPanned = abs(localLat - anchorLat) > 0.04 || abs(localLon - anchorLon) > 0.04
    val isZoomed = abs(localZoom - HallstatDefaults.DEFAULT_MAP_ZOOM) > 0.15
    val isPannedOrZoomed = isPanned || isZoomed

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, outlineCol)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = rainLightCol,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "PRECIPITATION MAP",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.7.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = rainLightCol.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, rainLightCol.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = radarTimeLabel,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = rainLightCol,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                    )
                }
            }

            // Interactive Pan & Pinch-Zoom Map Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isDarkTheme) Color(0xFF0E1522) else Color(0xFFDCE5F0))
                    .pointerInput(location?.id) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            val nextZoom = if (zoomChange != 1f && zoomChange > 0f) {
                                (localZoom + ln(zoomChange.toDouble()) / ln(2.0)).coerceIn(4.0, 10.0)
                            } else {
                                localZoom
                            }
                            val worldX = WebMercatorProjection.lonToWorldPx(localLon, localZoom) - pan.x
                            val worldY = WebMercatorProjection.latToWorldPx(localLat, localZoom) - pan.y
                            localLon = WebMercatorProjection.worldPxToLon(worldX, localZoom)
                            localLat = WebMercatorProjection.worldPxToLat(worldY, localZoom)
                            localZoom = nextZoom
                            onMapViewportChanged(localLat, localLon, localZoom)
                        }
                    }
            ) {
                // Static layers 1-4 plus wind arrows. Redrawn only when data, theme, or viewport change.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 20f || h <= 20f) return@Canvas

                    val centerWorldX = WebMercatorProjection.lonToWorldPx(localLon, localZoom)
                    val centerWorldY = WebMercatorProjection.latToWorldPx(localLat, localZoom)

                    fun drawTileLayer(tiles: List<DecodedPositionedTile>, alpha: Float = 1f) {
                        for (t in tiles) {
                            val scale = 2.0.pow(localZoom - t.zoom.toDouble())
                            val tilePx = 256.0 * scale
                            val worldLeft = t.tileX * tilePx
                            val worldTop = t.tileY * tilePx
                            val screenLeft = (w * 0.5 + (worldLeft - centerWorldX)).toFloat()
                            val screenTop = (h * 0.5 + (worldTop - centerWorldY)).toFloat()
                            val tileSizeInt = ceil(tilePx).toInt().coerceAtLeast(1)
                            if (screenLeft + tileSizeInt < 0f || screenTop + tileSizeInt < 0f ||
                                screenLeft > w || screenTop > h
                            ) {
                                continue
                            }
                            drawImage(
                                image = t.bitmap,
                                dstOffset = IntOffset(screenLeft.roundToInt(), screenTop.roundToInt()),
                                dstSize = IntSize(tileSizeInt, tileSizeInt),
                                alpha = alpha
                            )
                        }
                    }

                    // Layer 1: Keyless Basemap (Esri Dark Gray Base in Dark/Black mode, OpenStreetMap in Light mode)
                    if (tileSet.baseTiles.isNotEmpty()) {
                        drawTileLayer(tileSet.baseTiles, alpha = 1f)
                    } else {
                        val gridLineCol = if (isDarkTheme) Color(0xFF233047) else Color(0xFFB7C5D6)
                        for (i in 1..4) {
                            val gx = w * (i / 5f)
                            val gy = h * (i / 5f)
                            drawLine(gridLineCol, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                            drawLine(gridLineCol, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                        }
                    }

                    val projected = projectMapCells(mapData?.cells.orEmpty(), w, h, centerWorldX, centerWorldY, localZoom)

                    // Layer 2: Optional Cloud Coverage & Fallback Spatial Precipitation Field
                    if (projected.isNotEmpty()) {
                        val cloudBaseColor = if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF475569)
                        val blobRadius = (minOf(w, h) * 0.26f).coerceIn(26f, 72f)
                        for (p in projected) {
                            if (showMapClouds && p.cloud >= 15) {
                                val cloudAlpha = ((p.cloud / 100f) * (if (isDarkTheme) 0.085f else 0.075f))
                                    .coerceIn(0.015f, 0.095f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(cloudBaseColor.copy(alpha = cloudAlpha), Color.Transparent),
                                        center = Offset(p.sx, p.sy),
                                        radius = blobRadius
                                    ),
                                    radius = blobRadius,
                                    center = Offset(p.sx, p.sy)
                                )
                            }

                            if (p.precipMm >= 0.06 && activeRadarTiles.isEmpty()) {
                                val rainCol = when {
                                    p.precipMm >= 4.0 -> rainHeavyCol
                                    p.precipMm >= 1.2 -> rainModCol
                                    else -> rainLightCol
                                }
                                val rainAlpha = (0.18f + (p.precipMm.toFloat() / 6f) * 0.28f).coerceIn(0.18f, 0.48f)
                                val rainR = blobRadius * 0.82f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(rainCol.copy(alpha = rainAlpha), Color.Transparent),
                                        center = Offset(p.sx, p.sy),
                                        radius = rainR
                                    ),
                                    radius = rainR,
                                    center = Offset(p.sx, p.sy)
                                )
                            }
                        }
                    } else if (showMapClouds && weather.cloudCoverPercent >= 15) {
                        val cloudBaseColor = if (isDarkTheme) Color(0xFFE2E8F0) else Color(0xFF475569)
                        val r = max(w, h) * 0.55f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    cloudBaseColor.copy(alpha = (weather.cloudCoverPercent / 100f) * 0.22f),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.5f, h * 0.5f),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(w * 0.5f, h * 0.5f)
                        )
                    }

                    // Layer 3: Live / Animated RainViewer Doppler Radar Tiles (overzoomed cleanly past z=7)
                    if (activeRadarTiles.isNotEmpty()) {
                        drawTileLayer(activeRadarTiles, alpha = 0.80f)
                    }

                    // Layer 4: Crisp Dark-Theme Reference City Labels Above Radar
                    if (tileSet.labelTiles.isNotEmpty()) {
                        drawTileLayer(tileSet.labelTiles, alpha = 0.94f)
                    }

                    // Layer 5a: Static Wind Vector Field (arrows do not move, so they stay out of the animated layer)
                    if (showMapWind) {
                        val fallbackVec = WmoWeatherCodes.windFlowVector(weather.windDirectionDeg)
                        val fallbackSpd = weather.windSpeedMph.toFloat().coerceAtLeast(2f)
                        val cols = 4
                        val rows = 3
                        for (r in 0 until rows) {
                            val gy = h * ((r + 0.55f) / rows.toFloat())
                            for (c in 0 until cols) {
                                val gx = w * ((c + 0.5f) / cols.toFloat())
                                val (ux, uy, spd) = sampleMapWind(projected, gx, gy, fallbackVec, fallbackSpd)
                                val arrowCol = mapWindColor(spd, pinAccent, rainLightCol, windCol)
                                    .copy(alpha = if (isDarkTheme) 0.52f else 0.62f)
                                val halfLen = 6.5f
                                val tail = Offset(gx - ux * halfLen, gy - uy * halfLen)
                                val tip = Offset(gx + ux * halfLen, gy + uy * halfLen)
                                drawLine(arrowCol, tail, tip, strokeWidth = 1.4f, cap = StrokeCap.Round)
                                val px = -uy
                                val py = ux
                                val wing1 = Offset(tip.x - ux * 4.2f + px * 2.8f, tip.y - uy * 4.2f + py * 2.8f)
                                val wing2 = Offset(tip.x - ux * 4.2f - px * 2.8f, tip.y - uy * 4.2f - py * 2.8f)
                                drawLine(arrowCol, tip, wing1, strokeWidth = 1.4f, cap = StrokeCap.Round)
                                drawLine(arrowCol, tip, wing2, strokeWidth = 1.4f, cap = StrokeCap.Round)
                            }
                        }
                    }
                }

                // Layer 5b: Animated Wind Streamlines. Own graphics layer and phase read only at draw time,
                // so each animation frame re-records this small layer instead of recomposing the card and
                // redrawing every tile.
                if (showMapWind) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer()
                    ) {
                        val w = size.width
                        val h = size.height
                        if (w <= 20f || h <= 20f) return@Canvas

                        val windPhase = windPhaseState.floatValue
                        val centerWorldX = WebMercatorProjection.lonToWorldPx(localLon, localZoom)
                        val centerWorldY = WebMercatorProjection.latToWorldPx(localLat, localZoom)
                        val projected = projectMapCells(mapData?.cells.orEmpty(), w, h, centerWorldX, centerWorldY, localZoom)
                        val fallbackVec = WmoWeatherCodes.windFlowVector(weather.windDirectionDeg)
                        val fallbackSpd = weather.windSpeedMph.toFloat().coerceAtLeast(2f)

                        val streamCount = 28
                        for (idx in 0 until streamCount) {
                            val seedX = ((idx * 0.61803395f) % 1f)
                            val seedY = (((idx * 0.38196602f) + (idx / 7) * 0.17f) % 1f)
                            val localT = (windPhase + (idx * 0.137f)) % 1f
                            val envAlpha = sin(localT * Math.PI).toFloat().coerceIn(0f, 1f)
                            if (envAlpha <= 0.04f) continue

                            val baseX = w * (0.06f + seedX * 0.88f)
                            val baseY = h * (0.08f + seedY * 0.84f)
                            val (ux0, uy0, spd0) = sampleMapWind(projected, baseX, baseY, fallbackVec, fallbackSpd)
                            val travel = 24f + spd0.coerceAtMost(36f) * 1.15f
                            val tailLen = (14f + spd0.coerceAtMost(30f) * 0.55f)

                            val headX = baseX + ux0 * (localT - 0.5f) * travel
                            val headY = baseY + uy0 * (localT - 0.5f) * travel
                            val (ux1, uy1, spd1) = sampleMapWind(projected, headX, headY, fallbackVec, fallbackSpd)
                            val midX = headX - ux1 * (tailLen * 0.5f)
                            val midY = headY - uy1 * (tailLen * 0.5f)
                            val tailX = midX - ux0 * (tailLen * 0.5f)
                            val tailY = midY - uy0 * (tailLen * 0.5f)

                            val streakCol = mapWindColor(spd1, pinAccent, rainLightCol, windCol)
                            val headAlpha = (envAlpha * (if (isDarkTheme) 0.90f else 0.85f)).coerceIn(0f, 0.95f)
                            // One reused Path instead of 28 allocations per animation frame
                            streamPath.reset()
                            streamPath.moveTo(tailX, tailY)
                            streamPath.quadraticTo(midX, midY, headX, headY)
                            drawPath(
                                path = streamPath,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        streakCol.copy(alpha = 0f),
                                        streakCol.copy(alpha = headAlpha * 0.55f),
                                        streakCol.copy(alpha = headAlpha)
                                    ),
                                    start = Offset(tailX, tailY),
                                    end = Offset(headX, headY)
                                ),
                                style = Stroke(width = 2.1f, cap = StrokeCap.Round)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = headAlpha * 0.85f),
                                radius = 1.7f,
                                center = Offset(headX, headY)
                            )
                        }
                    }
                }

                // Layer 6: Geo-anchored Tactical Range Ring & Active City Pin (above the wind layer)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 20f || h <= 20f) return@Canvas

                    val centerWorldX = WebMercatorProjection.lonToWorldPx(localLon, localZoom)
                    val centerWorldY = WebMercatorProjection.latToWorldPx(localLat, localZoom)
                    val cityWx = WebMercatorProjection.lonToWorldPx(anchorLon, localZoom)
                    val cityWy = WebMercatorProjection.latToWorldPx(anchorLat, localZoom)
                    val pinPos = Offset(
                        (w * 0.5 + (cityWx - centerWorldX)).toFloat(),
                        (h * 0.5 + (cityWy - centerWorldY)).toFloat()
                    )
                    val ringRadius = (minOf(w, h) * 0.28f).coerceAtLeast(20f)
                    val ringStroke = if (isDarkTheme) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.20f)
                    drawCircle(
                        color = ringStroke,
                        radius = ringRadius,
                        center = pinPos,
                        style = Stroke(
                            width = 1.2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        )
                    )
                    drawCircle(color = pinAccent.copy(alpha = 0.34f), radius = 10f, center = pinPos)
                    drawCircle(color = Color.White, radius = 5.2f, center = pinPos)
                    drawCircle(color = pinAccent, radius = 3.5f, center = pinPos)
                }

                if (location != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, outlineCol.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "${location.name} · z${String.format(Locale.US, "%.1f", localZoom)}",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Top-Right Interactive Layer Toggles: Clouds On/Off & Wind On/Off
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MapOverlayTogglePill(
                        icon = Icons.Rounded.Cloud,
                        label = "Clouds ${weather.cloudCoverPercent}%",
                        active = showMapClouds,
                        activeColor = cloudSwatchCol,
                        isDarkTheme = isDarkTheme,
                        onClick = onToggleMapClouds
                    )
                    MapOverlayTogglePill(
                        icon = Icons.Rounded.Air,
                        label = "Wind ${tempUnit.formatWind(weather.windSpeedMph)} ${weather.windCardinal}",
                        active = showMapWind,
                        activeColor = windCol,
                        isDarkTheme = isDarkTheme,
                        onClick = onToggleMapWind
                    )
                }

                // Bottom-Right Zoom & Recenter Controls
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoadingMap) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .size(14.dp),
                            strokeWidth = 2.dp,
                            color = rainLightCol
                        )
                    }
                    if (isPannedOrZoomed) {
                        val keepZoomOnRecenter = leaveMapZoomedIn && isPanned
                        val resetDesc = if (keepZoomOnRecenter) "Recenter map" else "Reset map zoom"
                        MapZoomActionButton(icon = Icons.Rounded.MyLocation, contentDesc = resetDesc) {
                            localLat = anchorLat
                            localLon = anchorLon
                            if (!keepZoomOnRecenter) {
                                localZoom = HallstatDefaults.DEFAULT_MAP_ZOOM
                            }
                            onResetMapViewport(!keepZoomOnRecenter)
                        }
                    }
                    MapZoomActionButton(icon = Icons.Rounded.Remove, contentDesc = "Zoom out") {
                        localZoom = (localZoom - 0.65).coerceIn(4.0, 10.0)
                        onMapViewportChanged(localLat, localLon, localZoom)
                    }
                    MapZoomActionButton(icon = Icons.Rounded.Add, contentDesc = "Zoom in") {
                        localZoom = (localZoom + 0.65).coerceIn(4.0, 10.0)
                        onMapViewportChanged(localLat, localLon, localZoom)
                    }
                }
            }

            // Optional Animated Radar Loop Playback Scrubber Bar (#1, turnoff-able in Settings)
            if (showRadarLoop && playableFrames.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(horizontal = 7.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = rainLightCol.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, rainLightCol.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { isLoopPlaying = !isLoopPlaying }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isLoopPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isLoopPlaying) "Pause radar loop" else "Play radar loop",
                                tint = rainLightCol,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        playableFrames.forEachIndexed { idx, frame ->
                            val isSelected = idx == activeFrameIdx
                            val segCol = when {
                                isSelected && frame.isNowcast -> pinAccent
                                isSelected -> rainLightCol
                                idx < activeFrameIdx -> rainLightCol.copy(alpha = 0.45f)
                                else -> outlineCol.copy(alpha = 0.55f)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (isSelected) 6.dp else 4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(segCol)
                                    .clickable {
                                        isLoopPlaying = false
                                        activeFrameIdx = idx
                                    }
                            )
                        }
                    }

                    Text(
                        text = "${activeFrameIdx + 1}/${playableFrames.size}",
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            // Legend & Attribution Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (showMapClouds) {
                        MapLegendDot(color = cloudSwatchCol, label = "Clouds")
                    }
                    if (showMapWind) {
                        MapLegendDot(color = windCol, label = "Wind")
                    }
                    MapLegendDot(color = rainLightCol, label = "Light")
                    MapLegendDot(color = rainModCol, label = "Mod")
                    MapLegendDot(color = rainHeavyCol, label = "Heavy")
                }
                Text(
                    text = "OSM · Esri · RainViewer",
                    fontSize = 7.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MapZoomActionButton(
    icon: ImageVector,
    contentDesc: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
        modifier = Modifier
            .size(24.dp)
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

private fun parseIsoMinutesOfDay(iso: String): Int? {
    val tPart = iso.substringAfter('T', "")
    if (tPart.length < 5) return null
    val hh = tPart.substring(0, 2).toIntOrNull() ?: return null
    val mm = tPart.substring(3, 5).toIntOrNull() ?: return null
    return (hh.coerceIn(0, 23) * 60) + mm.coerceIn(0, 59)
}

@Composable
private fun SolarOutlookCard(
    modifier: Modifier,
    weather: LocationWeather,
    showSolarOutlook: Boolean,
    showDaylightArc: Boolean,
    nowEpochMs: Long,
    use24HourTime: Boolean,
    isDarkTheme: Boolean
) {
    if (!showSolarOutlook && !showDaylightArc) return

    val solarCol = if (isDarkTheme) SolarAmber else SolarAmberLight
    val skyCol = if (isDarkTheme) HouseSky else MeduskoCobalt
    val primaryCol = MaterialTheme.colorScheme.primary
    val outlineCol = MaterialTheme.colorScheme.outline
    val timeline = remember(weather.todayTimeline, weather.hourlyRestOfDay) {
        weather.todayTimeline.ifEmpty { weather.hourlyRestOfDay.take(18) }
    }
    val peakWm2 = remember(weather) { weather.peakSolarWm2().roundToInt() }
    val scaleMax = remember(peakWm2) { max(460f, peakWm2 * 1.15f) }
    val summary = remember(weather, use24HourTime) { weather.solarOutlookSummary(use24HourTime) }
    val daylight = remember(weather.sunriseIso, weather.sunsetIso, weather.timezoneId, weather.utcOffsetSeconds, nowEpochMs / 60_000L) {
        AstronomyHelper.daylightProgress(
            sunriseIso = weather.sunriseIso,
            sunsetIso = weather.sunsetIso,
            timezoneId = weather.timezoneId,
            utcOffsetSeconds = weather.utcOffsetSeconds,
            nowEpochMs = nowEpochMs
        )
    }
    val srMins = remember(weather.sunriseIso) { parseIsoMinutesOfDay(weather.sunriseIso) ?: 420 }
    val ssMins = remember(weather.sunsetIso, srMins) {
        (parseIsoMinutesOfDay(weather.sunsetIso) ?: 1050).coerceAtLeast(srMins + 60)
    }
    val spanMins = (ssMins - srMins).coerceAtLeast(60)

    // Guarantee potential solar generation bars even if an upstream feed omitted shortwave_radiation
    val effectiveTimeline = remember(timeline, weather.latitude, weather.cloudCoverPercent, srMins, ssMins, nowEpochMs / 600_000L) {
        if (timeline.any { it.shortwaveRadiationWm2 > 1.0 }) {
            timeline
        } else {
            val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(weather.resolvedZoneId())
            val doy = zdt.dayOfYear
            val curHr = zdt.hour
            val datePrefix = zdt.toLocalDate().toString()
            val offSec = weather.utcOffsetSeconds ?: zdt.offset.totalSeconds
            val estLon = (offSec / 3600.0) * 15.0
            (0..23).map { hr ->
                val wm2 = AstronomyHelper.estimateSolarIrradianceWm2(
                    latitude = weather.latitude,
                    longitude = estLon,
                    dayOfYear = doy,
                    utcOffsetSeconds = offSec,
                    localMinutesOfDay = hr * 60.0 - 30.0,
                    cloudCoverPercent = weather.cloudCoverPercent
                )
                HourlyForecastItem(
                    timeLabel = "$hr:00",
                    tempF = weather.tempF,
                    weatherCode = weather.weatherCode,
                    condition = weather.conditionLabel,
                    precipProbPercent = 0,
                    isNow = hr == curHr,
                    isoTimestamp = String.format(Locale.US, "%sT%02d:00", datePrefix, hr),
                    cloudCoverPercent = weather.cloudCoverPercent,
                    shortwaveRadiationWm2 = wm2,
                    isPast = hr < curHr
                )
            }
        }
    }
    val effectivePeakWm2 = remember(effectiveTimeline, peakWm2) {
        maxOf(peakWm2, (effectiveTimeline.maxOfOrNull { it.shortwaveRadiationWm2 } ?: 0.0).roundToInt())
    }
    val effectiveScaleMax = remember(effectivePeakWm2) { max(420f, effectivePeakWm2 * 1.12f) }
    val effectiveSunHours = remember(weather, effectiveTimeline, srMins, ssMins) {
        val rawHrs = weather.sunshineHours()
        if (rawHrs > 0.05) rawHrs
        else effectiveTimeline.count { it.shortwaveRadiationWm2 >= 110.0 } * (1.0 - (weather.cloudCoverPercent / 100.0) * 0.72).coerceIn(0.2, 1.0)
    }

    val headerSubtitle = remember(showSolarOutlook, showDaylightArc, effectiveSunHours, daylight, summary) {
        when {
            showSolarOutlook && showDaylightArc -> {
                val sunStr = String.format(Locale.US, "%.1fh sun", effectiveSunHours)
                val dayStr = daylight.daylightDurationLabel.removeSuffix(" daylight")
                "$sunStr · $dayStr"
            }
            showSolarOutlook -> summary
            else -> daylight.daylightDurationLabel
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, outlineCol)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = solarCol,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = headerSubtitle,
                        fontSize = 8.3.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showSolarOutlook) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = solarCol.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, solarCol.copy(alpha = 0.50f))
                    ) {
                        Text(
                            text = if (effectivePeakWm2 > 0) "$effectivePeakWm2 W/m²" else String.format(Locale.US, "%.1fh sun", effectiveSunHours),
                            fontSize = 7.6.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = solarCol,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Combined Plot: Daylight Arch arching directly over the Daylight Solar Production Bar Graph
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                val w = size.width
                val h = size.height
                if (w <= 20f || h <= 14f) return@Canvas

                val horizonY = h * 0.89f
                val leftX = 8f
                val rightX = (w - 8f).coerceAtLeast(24f)
                val spanX = rightX - leftX
                val arcPeakH = h * 0.76f
                val sunU = daylight.fraction.coerceIn(0f, 1f)

                // Dashed Horizon Baseline
                drawLine(
                    color = outlineCol.copy(alpha = 0.65f),
                    start = Offset(0f, horizonY),
                    end = Offset(w, horizonY),
                    strokeWidth = 1.1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
                )

                // Layer 1 (Underneath): Daylight-Window Potential Solar Generation Bar Graph
                if (showSolarOutlook && effectiveTimeline.isNotEmpty()) {
                    val slotPx = spanX * (60f / spanMins.toFloat())
                    val barW = (slotPx * 0.60f).coerceIn(3.5f, 13f)
                    val maxBarPool = if (showDaylightArc) arcPeakH * 0.78f else h * 0.78f

                    for (i in effectiveTimeline.indices) {
                        val item = effectiveTimeline[i]
                        val parsedMins = parseIsoMinutesOfDay(item.isoTimestamp)
                        // Open-Meteo & synthesized shortwave_radiation at HH:00 is the preceding 1-hour mean [HH-1:00..HH:00]
                        val midMins = if (parsedMins != null) (parsedMins - 30) else (i * 60 + 30)
                        if (midMins < srMins - 25 || midMins > ssMins + 25) continue

                        val u = ((midMins - srMins).toFloat() / spanMins.toFloat()).coerceIn(0.045f, 0.955f)
                        val cx = leftX + spanX * u
                        val frac = (item.shortwaveRadiationWm2.toFloat() / effectiveScaleMax).coerceIn(0f, 1f)
                        val rawBarH = frac * maxBarPool
                        val barH = if (item.shortwaveRadiationWm2 >= 8.0) {
                            if (showDaylightArc) {
                                val archCeiling = (sin(u * Math.PI).toFloat() * arcPeakH - 2.6f).coerceAtLeast(2.6f)
                                minOf(rawBarH.coerceAtLeast(2.8f), archCeiling)
                            } else {
                                rawBarH.coerceAtLeast(2.8f)
                            }
                        } else {
                            1.4f
                        }

                        val isPastBar = when {
                            daylight.isDaytime -> u < sunU - 0.03f
                            sunU >= 0.99f -> true
                            else -> item.isPast
                        }
                        val barAlpha = if (isPastBar) 0.54f else 0.92f
                        drawRoundRect(
                            color = if (item.shortwaveRadiationWm2 >= 8.0) solarCol.copy(alpha = barAlpha) else outlineCol.copy(alpha = 0.35f),
                            topLeft = Offset(cx - barW * 0.5f, horizonY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.2f, 2.2f)
                        )

                        if (!showDaylightArc && item.isNow) {
                            drawLine(
                                color = primaryCol,
                                start = Offset(cx, h * 0.08f),
                                end = Offset(cx, horizonY),
                                strokeWidth = 1.7f
                            )
                        }
                    }
                }

                // Layer 2 (Over Top): Daylight Arch & Live Sun Orb
                if (showDaylightArc) {
                    val fullArc = Path().apply {
                        moveTo(leftX, horizonY)
                        val steps = 32
                        for (s in 1..steps) {
                            val u = s / steps.toFloat()
                            val x = leftX + spanX * u
                            val y = horizonY - sin(u * Math.PI).toFloat() * arcPeakH
                            lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = fullArc,
                        color = outlineCol.copy(alpha = 0.58f),
                        style = Stroke(width = 1.7f, cap = StrokeCap.Round)
                    )

                    if (sunU > 0.005f) {
                        val litArc = Path().apply {
                            moveTo(leftX, horizonY)
                            val steps = 26
                            for (s in 1..steps) {
                                val u = (s / steps.toFloat()) * sunU
                                val x = leftX + spanX * u
                                val y = horizonY - sin(u * Math.PI).toFloat() * arcPeakH
                                lineTo(x, y)
                            }
                        }
                        drawPath(
                            path = litArc,
                            color = solarCol,
                            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                        )
                    }

                    val sunX = leftX + spanX * sunU
                    val sunY = horizonY - sin(sunU * Math.PI).toFloat() * arcPeakH
                    if (daylight.isDaytime && horizonY - sunY > 5f) {
                        drawLine(
                            color = primaryCol.copy(alpha = 0.65f),
                            start = Offset(sunX, sunY + 3.5f),
                            end = Offset(sunX, horizonY),
                            strokeWidth = 1.3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2.5f), 0f)
                        )
                    }
                    val orbCol = if (daylight.isDaytime) solarCol else skyCol
                    drawCircle(color = orbCol.copy(alpha = 0.32f), radius = 6.4f, center = Offset(sunX, sunY))
                    drawCircle(color = orbCol, radius = 3.5f, center = Offset(sunX, sunY))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = weather.formattedSunrise(use24HourTime),
                    fontSize = 7.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = if (showDaylightArc) daylight.statusLabel else summary,
                    fontSize = 7.6.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (!showDaylightArc || daylight.isDaytime) solarCol else skyCol,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = weather.formattedSunset(use24HourTime),
                    fontSize = 7.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MapOverlayTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    isDarkTheme: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (active) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
    }
    val borderColor = if (active) {
        activeColor.copy(alpha = if (isDarkTheme) 0.85f else 0.75f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }
    val contentAlpha = if (active) 1f else 0.52f

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(if (active) 1.3.dp else 1.dp, borderColor),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.5.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeColor.copy(alpha = contentAlpha),
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = label,
                fontSize = 7.8.sp,
                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun MapLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.5.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniWeatherMetric(icon: ImageVector, label: String, value: String) {
    val compactTextStyle = LocalTextStyle.current.copy(platformStyle = PlatformTextStyle(includeFontPadding = false))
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
private fun MiniMoonPhaseMetric(moon: MoonPhaseInfo, isDarkTheme: Boolean) {
    val compactTextStyle = LocalTextStyle.current.copy(platformStyle = PlatformTextStyle(includeFontPadding = false))
    val outlineCol = MaterialTheme.colorScheme.outline
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(end = 2.dp)
    ) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val r = size.minDimension * 0.44f
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            val darkSide = if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFCBD5E1)
            val litSide = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFFF59E0B)
            drawCircle(color = darkSide, radius = r, center = c)

            val phase = moon.phaseFraction.toFloat()
            val waxing = phase <= 0.5f
            val k = cos(phase * 2.0 * Math.PI).toFloat()
            val moonPath = Path().apply {
                val steps = 18
                for (i in 0..steps) {
                    val theta = -Math.PI / 2.0 + (Math.PI * i / steps.toDouble())
                    val dy = sin(theta).toFloat() * r
                    val dxOuter = cos(theta).toFloat() * r * (if (waxing) 1f else -1f)
                    val pt = Offset(c.x + dxOuter, c.y + dy)
                    if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                for (i in steps downTo 0) {
                    val theta = -Math.PI / 2.0 + (Math.PI * i / steps.toDouble())
                    val dy = sin(theta).toFloat() * r
                    val dxTerm = cos(theta).toFloat() * r * k * (if (waxing) 1f else -1f)
                    lineTo(c.x + dxTerm, c.y + dy)
                }
                close()
            }
            drawPath(path = moonPath, color = litSide)
            drawCircle(color = outlineCol, radius = r, center = c, style = Stroke(width = 1f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
            Text(
                text = "Moon",
                style = compactTextStyle,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 8.5.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = moon.compactMetricLabel,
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
    val compactTextStyle = LocalTextStyle.current.copy(platformStyle = PlatformTextStyle(includeFontPadding = false))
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
    isDarkTheme: Boolean,
    compact: Boolean = false
) {
    val visual = weatherVisualForCode(item.weatherCode, isDarkTheme)
    val startFrac = ((item.lowF - weekMinF) / weekSpanF).toFloat().coerceIn(0f, 0.9f)
    val widthFrac = (((item.highF - item.lowF) / weekSpanF).toFloat()).coerceIn(0.08f, 1f - startFrac)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 26.dp else 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.dayLabel,
            fontSize = if (compact) 11.sp else 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(if (compact) 31.dp else 44.dp),
            maxLines = 1,
            softWrap = false
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp),
            modifier = Modifier.width(if (compact) 36.dp else 48.dp)
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(if (compact) 13.dp else 16.dp)
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else "",
                fontSize = if (compact) 8.sp else 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = tempUnit.formatTemp(item.lowF),
            fontSize = if (compact) 10.5.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (compact) 26.dp else 38.dp),
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.width(if (compact) 4.dp else 6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 58.dp)
                .height(if (compact) 6.dp else 7.5.dp)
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
        Spacer(modifier = Modifier.width(if (compact) 4.dp else 6.dp))
        Text(
            text = tempUnit.formatTemp(item.highF),
            fontSize = if (compact) 11.sp else 12.5.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (compact) 27.dp else 38.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

// ==================== RIGHT PILLAR: SOLAR OUTLOOK + POWERWALL + WALL CONNECTOR ====================

@Composable
private fun PowerwallPillar(
    modifier: Modifier,
    weather: LocationWeather?,
    metricToggles: WeatherMetricToggles,
    use24HourTime: Boolean,
    nowEpochMs: Long,
    stats: PowerwallStats,
    wallConnector: WallConnectorStats,
    showWallCharger: Boolean,
    isDarkTheme: Boolean,
    compactFill: Boolean,
    isPortraitMode: Boolean,
    hideSetupButton: Boolean = false,
    textScale: Float = 1f,
    onUserInteract: () -> Unit = {},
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

    val showSolarWidget = weather != null && (metricToggles.showSolarOutlook || metricToggles.showSunArcMoon)

    val solarHeaderColor = if (isDarkTheme) SolarAmber else SolarAmberLight
    val solarSectionContent: @Composable () -> Unit = {
        if (showSolarWidget && weather != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (hideSetupButton && !isPortraitMode) 28.dp else 0.dp)
                    .padding(start = 2.dp, end = if (hideSetupButton && !isPortraitMode) 68.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = solarHeaderColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (metricToggles.showSolarOutlook) "SOLAR OUTLOOK" else "DAYLIGHT ARC",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    color = solarHeaderColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SolarOutlookCard(
                modifier = Modifier.fillMaxWidth(),
                weather = weather,
                showSolarOutlook = metricToggles.showSolarOutlook,
                showDaylightArc = metricToggles.showSunArcMoon,
                nowEpochMs = nowEpochMs,
                use24HourTime = use24HourTime,
                isDarkTheme = isDarkTheme
            )
        }
    }

    val powerwallHeaderRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (!showSolarWidget && hideSetupButton && !isPortraitMode) 28.dp else 0.dp)
                .padding(
                    start = 2.dp,
                    end = if (!showSolarWidget && hideSetupButton && !isPortraitMode) 74.dp else 2.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = batteryColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "POWERWALL",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    color = batteryColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!hideSetupButton) {
                LighterHeaderPillButton(
                    label = "Setup",
                    isDarkTheme = isDarkTheme,
                    onClick = onSetupClick
                )
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {

        val batteryCard: @Composable (Boolean) -> Unit = { isCompactLandscape ->
            val gridBadgeColor = if (stats.gridConnected) batteryColor else AlertRed
            val explanation = stats.detailedFlowExplanation(wallConnector, showWallCharger)
            val socSize = if (isCompactLandscape) 34.sp else 44.sp
            val graphicH = when {
                isPortraitMode -> 108.dp
                isCompactLandscape -> 56.dp
                else -> 88.dp
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = if (isCompactLandscape) 4.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 3.dp else 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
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
                        if (stats.errorMessage == null) {
                            Text(
                                text = "Res ${stats.backupReservePercent.roundToInt()}%",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (stats.batteryFlowKw < -0.05) {
                                Icons.Rounded.BatteryChargingFull
                            } else {
                                Icons.Rounded.BatteryFull
                            },
                            contentDescription = "Battery",
                            tint = batteryColor,
                            modifier = Modifier.size(if (isCompactLandscape) 23.dp else 28.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${stats.batteryPercent.roundToInt()}%",
                            fontSize = socSize,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = socSize,
                            maxLines = 1,
                            softWrap = false
                        )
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

                    PowerFlowHomeGraphic(
                        stats = stats,
                        wallConnector = wallConnector,
                        showWallCharger = showWallCharger,
                        isDarkTheme = isDarkTheme,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(graphicH)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(stateAccent)
                        )
                        Text(
                            text = explanation,
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (stats.errorMessage != null) AlertRed else MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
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
                val isCompactLandscape = maxHeight < 520.dp
                val minTileHeight = (54f * textScale).dp
                val solarReserve = if (showSolarWidget) {
                    98.dp * textScale.coerceAtMost(1.25f)
                } else {
                    0.dp
                }
                val batteryReserve = (if (isCompactLandscape) 224f else 278f).dp * textScale.coerceAtMost(1.28f) + solarReserve
                val naturalTileHeight = (maxHeight - batteryReserve - 16.dp) / 3f
                val canFillExactly = naturalTileHeight >= minTileHeight && stats.errorMessage == null
                if (canFillExactly) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        solarSectionContent()
                        powerwallHeaderRow()
                        batteryCard(isCompactLandscape)
                        tilesContent(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                } else {
                    val pwScroll = rememberScrollState()
                    LaunchedEffect(pwScroll.isScrollInProgress) {
                        if (pwScroll.isScrollInProgress) onUserInteract()
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(pwScroll),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        solarSectionContent()
                        powerwallHeaderRow()
                        batteryCard(isCompactLandscape)
                        tilesContent(
                            Modifier
                                .fillMaxWidth()
                                .height(minTileHeight)
                        )
                    }
                }
            }
        } else {
            solarSectionContent()
            powerwallHeaderRow()
            batteryCard(false)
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
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    fontSize = valSize,
                    fontWeight = FontWeight.Black,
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
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        fontSize = if (isPortraitMode) 8.5.sp else 7.5.sp,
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
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    fontSize = valSize,
                    fontWeight = FontWeight.Black,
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

@Composable
private fun PowerFlowHomeGraphic(
    stats: PowerwallStats,
    wallConnector: WallConnectorStats,
    showWallCharger: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val solarColor = if (isDarkTheme) SolarAmber else SolarAmberLight
    val batteryColor = if (isDarkTheme) BatteryEmerald else BatteryEmeraldDark
    val houseColor = if (isDarkTheme) HouseSky else HouseSkyDark
    val gridColor = if (isDarkTheme) GridViolet else GridVioletDark
    val evColor = if (isDarkTheme) EvTealDark else EvTealLight
    val borderColor = MaterialTheme.colorScheme.outline
    val surfaceVar = MaterialTheme.colorScheme.surfaceVariant
    val primaryText = MaterialTheme.colorScheme.onSurface
    val mutedText = MaterialTheme.colorScheme.onSurfaceVariant

    val houseFill = if (isDarkTheme) Color(0xFF1A2130) else Color(0xFFE6DFD2)
    val roofIdleFill = if (isDarkTheme) Color(0xFF242D40) else Color(0xFFD7CEBE)
    val pwBodyFill = if (isDarkTheme) Color(0xFF263042) else Color.White

    // Animate only when something actually moves: the sun pulse needs solar, and orbs travel only
    // along active conduits (all of which need solar, grid flow, battery discharge, or EV charging).
    // At night with an idle battery this stops the 60 fps loop entirely.
    val telemetryOk = stats.errorMessage == null
    val flowAnimating = (telemetryOk && stats.solarPowerKw > 0.05) ||
        (telemetryOk && stats.gridConnected && (stats.gridFlowKw > 0.05 || stats.gridFlowKw < -0.05)) ||
        (telemetryOk && stats.batteryFlowKw > 0.05) ||
        (showWallCharger && wallConnector.isCharging)
    val flowPhaseState = rememberThrottledLoopPhase(periodMs = 1600, running = flowAnimating)

    fun pointAlongPolyline(pts: List<Offset>, rawT: Float): Offset {
        if (pts.size < 2) return pts.firstOrNull() ?: Offset.Zero
        val t = rawT.coerceIn(0f, 1f)
        val segs = FloatArray(pts.size - 1)
        var total = 0f
        for (i in 0 until pts.size - 1) {
            val len = hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
            segs[i] = len
            total += len
        }
        if (total <= 0.001f) return pts[0]
        val target = total * t
        var acc = 0f
        for (i in segs.indices) {
            val len = segs[i]
            if (acc + len >= target || i == segs.lastIndex) {
                val localT = if (len > 0.001f) (target - acc) / len else 0f
                return Offset(
                    pts[i].x + (pts[i + 1].x - pts[i].x) * localT,
                    pts[i].y + (pts[i + 1].y - pts[i].y) * localT
                )
            }
            acc += len
        }
        return pts.last()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = surfaceVar.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                // Own layer: animation frames re-record only this graphic, not the whole energy panel
                .graphicsLayer()
        ) {
            val w = size.width
            val h = size.height
            if (w <= 40f || h <= 24f) return@Canvas

            // Phase is read here, in the draw phase, so ticks never trigger recomposition
            val flowPhase = flowPhaseState.floatValue
            val pulse = (0.5f + 0.5f * sin(flowPhase * Math.PI * 2.0)).toFloat()

            val solarActive = stats.errorMessage == null && stats.solarPowerKw > 0.05
            val houseActive = stats.errorMessage == null && stats.houseLoadKw > 0.05
            val pwCharging = stats.errorMessage == null && stats.batteryFlowKw < -0.05
            val pwDischarging = stats.errorMessage == null && stats.batteryFlowKw > 0.05
            val gridPulling = stats.errorMessage == null && stats.gridFlowKw > 0.05
            val gridExporting = stats.errorMessage == null && stats.gridFlowKw < -0.05
            val evCharging = showWallCharger && wallConnector.isCharging
            val evPlugged = showWallCharger && wallConnector.vehicleConnected

            // Vector Sun & Rays above Solar Array
            if (solarActive) {
                val sunCenter = Offset(w * 0.72f, h * 0.16f)
                val glowR = 20f + pulse * 7f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(solarColor.copy(alpha = 0.44f + pulse * 0.18f), Color.Transparent),
                        center = sunCenter,
                        radius = glowR
                    ),
                    radius = glowR,
                    center = sunCenter
                )
                for (ray in 0 until 8) {
                    val ang = ray * (Math.PI / 4.0)
                    val r0 = 8.5f
                    val r1 = 12.5f + pulse * 1.8f
                    drawLine(
                        color = solarColor.copy(alpha = 0.85f),
                        start = Offset(sunCenter.x + cos(ang).toFloat() * r0, sunCenter.y + sin(ang).toFloat() * r0),
                        end = Offset(sunCenter.x + cos(ang).toFloat() * r1, sunCenter.y + sin(ang).toFloat() * r1),
                        strokeWidth = 1.6f,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(color = solarColor, radius = 6.2f, center = sunCenter)
            }

            val groundY = h * 0.86f
            val garageL = w * 0.05f
            val houseL = w * 0.30f
            val houseR = w * 0.69f
            val eaveY = h * 0.44f
            val ridgeY = h * 0.18f

            // Ground architectural baseline
            drawLine(
                color = borderColor.copy(alpha = 0.55f),
                start = Offset(w * 0.03f, groundY),
                end = Offset(w * 0.97f, groundY),
                strokeWidth = 1.5f
            )

            // 1. Attached Left Garage + Wall Connector + Vector Side-Profile Generic Car
            val garageTop = h * 0.50f
            val garageW = houseL - garageL
            drawRoundRect(
                color = houseFill.copy(alpha = 0.92f),
                topLeft = Offset(garageL, garageTop),
                size = Size(garageW + 2f, groundY - garageTop),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(garageL, garageTop),
                size = Size(garageW + 2f, groundY - garageTop),
                cornerRadius = CornerRadius(2f, 2f),
                style = Stroke(width = 1.5f)
            )
            val garageRoof = Path().apply {
                moveTo(garageL - 4f, garageTop)
                lineTo(houseL + 2f, h * 0.39f)
                lineTo(houseL + 2f, garageTop)
                close()
            }
            drawPath(garageRoof, color = roofIdleFill)
            drawPath(garageRoof, color = borderColor, style = Stroke(width = 1.5f, join = StrokeJoin.Round))

            val chargerCenter = Offset(houseL - 4.5f, garageTop + (groundY - garageTop) * 0.42f)
            if (showWallCharger) {
                val carCol = when {
                    evCharging -> evColor
                    evPlugged -> solarColor
                    else -> mutedText.copy(alpha = 0.62f)
                }
                // Wall Connector unit on inner garage wall
                drawRoundRect(
                    color = pwBodyFill,
                    topLeft = Offset(chargerCenter.x - 2.6f, chargerCenter.y - 5f),
                    size = Size(5.2f, 10f),
                    cornerRadius = CornerRadius(1.8f, 1.8f)
                )
                drawRoundRect(
                    color = carCol,
                    topLeft = Offset(chargerCenter.x - 2.6f, chargerCenter.y - 5f),
                    size = Size(5.2f, 10f),
                    cornerRadius = CornerRadius(1.8f, 1.8f),
                    style = Stroke(width = 1.3f)
                )

                // Vector Side-Profile Generic Car inside Garage
                val carL = garageL + 4.5f
                val carR = (houseL - 8.5f).coerceAtLeast(carL + 22f)
                val carSpan = carR - carL
                val wheelR = (carSpan * 0.115f).coerceIn(2.6f, 5.2f)
                val wheelY = groundY - wheelR - 0.8f
                val bodyBottom = wheelY - wheelR * 0.15f
                val beltY = bodyBottom - (groundY - garageTop) * 0.25f
                val roofY = beltY - (groundY - garageTop) * 0.22f

                val carBody = Path().apply {
                    moveTo(carL, bodyBottom)
                    lineTo(carL, beltY + 2.2f)
                    quadraticTo(carL + carSpan * 0.04f, beltY, carL + carSpan * 0.22f, beltY - 0.5f)
                    lineTo(carL + carSpan * 0.36f, roofY)
                    lineTo(carL + carSpan * 0.73f, roofY)
                    lineTo(carL + carSpan * 0.88f, beltY - 0.4f)
                    quadraticTo(carR, beltY, carR, beltY + 2.5f)
                    lineTo(carR, bodyBottom)
                    close()
                }
                drawPath(carBody, color = carCol.copy(alpha = if (evCharging) 0.34f else 0.18f))
                drawPath(
                    carBody,
                    color = carCol,
                    style = Stroke(width = 1.6f, join = StrokeJoin.Round)
                )

                // Cabin side window glass cutout
                val cabinGlass = Path().apply {
                    moveTo(carL + carSpan * 0.27f, beltY - 0.8f)
                    lineTo(carL + carSpan * 0.38f, roofY + 1.8f)
                    lineTo(carL + carSpan * 0.70f, roofY + 1.8f)
                    lineTo(carL + carSpan * 0.81f, beltY - 0.8f)
                    close()
                }
                drawPath(
                    cabinGlass,
                    color = if (isDarkTheme) Color(0xFF0F172A).copy(alpha = 0.75f) else Color.White.copy(alpha = 0.75f)
                )
                drawLine(
                    color = carCol.copy(alpha = 0.75f),
                    start = Offset(carL + carSpan * 0.55f, roofY + 1.8f),
                    end = Offset(carL + carSpan * 0.55f, beltY - 0.8f),
                    strokeWidth = 1.1f
                )

                // Headlight (front-left) & Taillight / Charge port (rear-right)
                drawCircle(
                    color = if (evCharging) Color.White else solarColor.copy(alpha = 0.8f),
                    radius = 1.4f,
                    center = Offset(carL + 1.8f, beltY + 2.0f)
                )

                // Front & Rear Wheels with Alloy Hubs
                val frontWheelX = carL + carSpan * 0.22f
                val rearWheelX = carL + carSpan * 0.78f
                val tireFill = if (isDarkTheme) Color(0xFF0B1120) else Color(0xFF1E293B)
                for (wx in listOf(frontWheelX, rearWheelX)) {
                    drawCircle(color = tireFill, radius = wheelR, center = Offset(wx, wheelY))
                    drawCircle(color = carCol, radius = wheelR, center = Offset(wx, wheelY), style = Stroke(width = 1.4f))
                    drawCircle(color = primaryText.copy(alpha = 0.8f), radius = wheelR * 0.42f, center = Offset(wx, wheelY))
                }

                // Curved EV charging cable when plugged in or charging
                if (evPlugged || evCharging) {
                    val portPos = Offset(carR - 1.5f, beltY + 1.2f)
                    val cablePath = Path().apply {
                        moveTo(chargerCenter.x - 2.4f, chargerCenter.y + 3f)
                        quadraticTo(
                            (chargerCenter.x + portPos.x) * 0.5f,
                            maxOf(chargerCenter.y, portPos.y) + 6f,
                            portPos.x,
                            portPos.y
                        )
                    }
                    drawPath(
                        cablePath,
                        color = if (evCharging) evColor else solarColor,
                        style = Stroke(width = 1.5f, cap = StrokeCap.Round)
                    )
                }
            }

            // 2. Modern Main House Body
            val houseW = houseR - houseL
            drawRect(
                color = houseFill,
                topLeft = Offset(houseL, eaveY),
                size = Size(houseW, groundY - eaveY)
            )
            drawRect(
                color = borderColor,
                topLeft = Offset(houseL, eaveY),
                size = Size(houseW, groundY - eaveY),
                style = Stroke(width = 1.7f)
            )

            // 3. Sleek Powerwall Monolith mounted on LEFT side of House (separated from right-side Grid entry!)
            val pwW = 13.5f
            val pwH = ((groundY - eaveY) * 0.62f).coerceAtLeast(22f)
            val pwTL = Offset(houseL + 7f, groundY - pwH - 3f)
            drawRoundRect(
                color = pwBodyFill,
                topLeft = pwTL,
                size = Size(pwW, pwH),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRoundRect(
                color = if (pwCharging || pwDischarging) batteryColor else batteryColor.copy(alpha = 0.78f),
                topLeft = pwTL,
                size = Size(pwW, pwH),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 1.7f)
            )
            val socFrac = (stats.batteryPercent / 100.0).toFloat().coerceIn(0.08f, 1f)
            val ledH = (pwH - 6f) * socFrac
            drawRoundRect(
                color = batteryColor,
                topLeft = Offset(pwTL.x + pwW - 3.8f, pwTL.y + pwH - 3f - ledH),
                size = Size(2.3f, ledH),
                cornerRadius = CornerRadius(1.1f, 1.1f)
            )

            // 4. Two-Pane Illuminated Living Room Window on RIGHT side of House (direct target for Grid & Solar!)
            val winW = (houseW * 0.34f).coerceAtLeast(18f)
            val winH = ((groundY - eaveY) * 0.38f).coerceAtLeast(13f)
            val winTL = Offset(houseL + houseW * 0.48f, eaveY + (groundY - eaveY) * 0.25f)
            val winCol = if (houseActive) houseColor else mutedText.copy(alpha = 0.38f)
            drawRoundRect(
                color = winCol.copy(alpha = if (houseActive) 0.30f else 0.10f),
                topLeft = winTL,
                size = Size(winW, winH),
                cornerRadius = CornerRadius(3.5f, 3.5f)
            )
            drawRoundRect(
                color = winCol,
                topLeft = winTL,
                size = Size(winW, winH),
                cornerRadius = CornerRadius(3.5f, 3.5f),
                style = Stroke(width = 1.6f)
            )
            // Architectural window mullions
            drawLine(
                color = winCol.copy(alpha = 0.75f),
                start = Offset(winTL.x + winW * 0.5f, winTL.y + 1.5f),
                end = Offset(winTL.x + winW * 0.5f, winTL.y + winH - 1.5f),
                strokeWidth = 1.2f
            )
            drawLine(
                color = winCol.copy(alpha = 0.55f),
                start = Offset(winTL.x + 1.5f, winTL.y + winH * 0.5f),
                end = Offset(winTL.x + winW - 1.5f, winTL.y + winH * 0.5f),
                strokeWidth = 1.1f
            )

            // 5. Overhanging Pitched Solar Array Roof with Multi-Cell PV Grid
            val roofPeakX = (houseL + houseR) * 0.50f
            val roofPath = Path().apply {
                moveTo(houseL - 7f, eaveY)
                lineTo(roofPeakX, ridgeY)
                lineTo(houseR + 7f, eaveY)
                close()
            }
            drawPath(roofPath, color = if (solarActive) solarColor.copy(alpha = 0.24f) else roofIdleFill)
            drawPath(
                roofPath,
                color = if (solarActive) solarColor else borderColor,
                style = Stroke(width = if (solarActive) 2.2f else 1.7f, join = StrokeJoin.Round)
            )
            val panelLineCol = if (solarActive) solarColor.copy(alpha = 0.75f) else borderColor.copy(alpha = 0.55f)
            for (frac in listOf(0.36f, 0.68f)) {
                val py = ridgeY + (eaveY - ridgeY) * frac
                val halfSpan = ((houseW * 0.5f) + 6f) * frac
                drawLine(
                    color = panelLineCol,
                    start = Offset(roofPeakX - halfSpan + 2f, py),
                    end = Offset(roofPeakX + halfSpan - 2f, py),
                    strokeWidth = 1.15f
                )
            }
            drawLine(
                color = panelLineCol,
                start = Offset(roofPeakX, ridgeY + 2.5f),
                end = Offset(roofPeakX, eaveY),
                strokeWidth = 1.25f
            )

            // 6. Tapered Steel Lattice Utility Transmission Tower on Far Right
            val gridX = w * 0.89f
            val towerTopY = h * 0.27f
            val towerHalfBase = 8.5f
            val towerHalfTop = 3.2f
            val gridNodeCol = when {
                !stats.gridConnected -> AlertRed
                gridPulling || gridExporting -> gridColor
                else -> mutedText.copy(alpha = 0.62f)
            }
            // Tapered legs
            drawLine(gridNodeCol, Offset(gridX - towerHalfBase, groundY), Offset(gridX - towerHalfTop, towerTopY), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(gridNodeCol, Offset(gridX + towerHalfBase, groundY), Offset(gridX + towerHalfTop, towerTopY), strokeWidth = 1.8f, cap = StrokeCap.Round)
            // Peak cap
            drawLine(gridNodeCol, Offset(gridX - towerHalfTop, towerTopY), Offset(gridX, towerTopY - 5f), strokeWidth = 1.6f)
            drawLine(gridNodeCol, Offset(gridX + towerHalfTop, towerTopY), Offset(gridX, towerTopY - 5f), strokeWidth = 1.6f)
            // Lattice X-bracing
            val midTowerY = (groundY + towerTopY) * 0.54f
            drawLine(gridNodeCol.copy(alpha = 0.7f), Offset(gridX - towerHalfBase * 0.85f, groundY - 3f), Offset(gridX + towerHalfTop * 1.45f, midTowerY), strokeWidth = 1.1f)
            drawLine(gridNodeCol.copy(alpha = 0.7f), Offset(gridX + towerHalfBase * 0.85f, groundY - 3f), Offset(gridX - towerHalfTop * 1.45f, midTowerY), strokeWidth = 1.1f)
            // Dual utility cross-arms & insulators
            val arm1Y = towerTopY + 6f
            val arm2Y = towerTopY + 15f
            drawLine(gridNodeCol, Offset(gridX - 11.5f, arm1Y), Offset(gridX + 11.5f, arm1Y), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(gridNodeCol, Offset(gridX - 8.5f, arm2Y), Offset(gridX + 8.5f, arm2Y), strokeWidth = 1.7f, cap = StrokeCap.Round)

            // 7. Physically Accurate Direct Energy Conduits (Grid -> House goes STRAIGHT to House, never through Battery!)
            val homeNode = Offset(winTL.x + winW * 0.5f, winTL.y + winH * 0.5f)
            val pwTopNode = Offset(pwTL.x + pwW * 0.5f, pwTL.y)
            val pwRightNode = Offset(pwTL.x + pwW, pwTL.y + pwH * 0.52f)
            val pwBottomNode = Offset(pwTL.x + pwW * 0.5f, pwTL.y + pwH)
            val solarHouseEntry = Offset(homeNode.x, eaveY - 2f)
            val solarPwEntry = Offset(pwTopNode.x, eaveY - 2f)
            val gridConnectNode = Offset(gridX - 7.5f, homeNode.y)
            val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)

            fun drawDirectConduit(pts: List<Offset>, active: Boolean, color: Color, drawIdle: Boolean = true) {
                if (pts.size < 2) return
                val p = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].x, pts[i].y)
                    }
                }
                if (active) {
                    drawPath(p, color = color.copy(alpha = 0.28f), style = Stroke(width = 6.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(p, color = color, style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    for (idx in 0..1) {
                        val t = (flowPhase + idx * 0.5f) % 1f
                        val orb = pointAlongPolyline(pts, t)
                        drawCircle(color = color.copy(alpha = 0.38f), radius = 6.0f, center = orb)
                        drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 3.0f, center = orb)
                    }
                } else if (drawIdle) {
                    drawPath(p, color = borderColor.copy(alpha = 0.50f), style = Stroke(width = 1.3f, cap = StrokeCap.Round, pathEffect = dashedEffect))
                }
            }

            // A. Direct Grid <-> House conduit (straight horizontal line on the right, completely clear of Powerwall!)
            val gridToHouseActive = stats.gridConnected && gridPulling && (houseActive || !pwCharging)
            val houseToGridActive = stats.gridConnected && gridExporting
            when {
                gridToHouseActive -> drawDirectConduit(listOf(gridConnectNode, homeNode), active = true, color = gridColor)
                houseToGridActive -> drawDirectConduit(listOf(homeNode, gridConnectNode), active = true, color = batteryColor)
                else -> drawDirectConduit(listOf(gridConnectNode, homeNode), active = false, color = gridColor)
            }

            // B. Dedicated Grid -> Powerwall lower branch ONLY when charging battery from grid without solar
            if (stats.gridConnected && gridPulling && pwCharging && !solarActive) {
                val underY = groundY - 1.5f
                drawDirectConduit(
                    pts = listOf(Offset(gridX - 6f, underY - 4f), Offset(houseR + 4f, underY), Offset(pwBottomNode.x, underY), pwBottomNode),
                    active = true,
                    color = gridColor,
                    drawIdle = false
                )
            }

            // C. Solar -> House (straight down from right roof slope into House)
            drawDirectConduit(
                pts = listOf(solarHouseEntry, homeNode),
                active = solarActive && (houseActive || gridExporting),
                color = solarColor
            )

            // D. Solar -> Powerwall (straight down from left roof slope into Powerwall)
            if (solarActive && pwCharging) {
                drawDirectConduit(
                    pts = listOf(solarPwEntry, pwTopNode),
                    active = true,
                    color = solarColor,
                    drawIdle = false
                )
            }

            // E. Powerwall -> House (from Powerwall right side into House)
            drawDirectConduit(
                pts = listOf(pwRightNode, Offset(homeNode.x - winW * 0.5f, pwRightNode.y)),
                active = pwDischarging,
                color = batteryColor
            )

            // F. Home / Solar / Battery -> EV Wall Connector in Left Garage
            if (showWallCharger) {
                val evSource = if (pwDischarging) pwTopNode else Offset(houseL + 4f, chargerCenter.y)
                drawDirectConduit(
                    pts = listOf(evSource, Offset(houseL, chargerCenter.y), chargerCenter),
                    active = evCharging,
                    color = if (evCharging) evColor else solarColor
                )
            }
        }
    }
}
