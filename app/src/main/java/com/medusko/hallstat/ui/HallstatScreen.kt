package com.medusko.hallstat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.medusko.hallstat.model.DailyForecastItem
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HourlyForecastItem
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.TempUnit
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

@Composable
fun HallstatScreen(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    isPortraitScreen: Boolean,
    onSelectLocation: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onUserScrollInteraction: () -> Unit,
    onToggleUnit: () -> Unit,
    onToggleOrientation: () -> Unit,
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
            isPortrait = isPortraitScreen,
            powerwallMode = state.powerwallConfig.mode,
            powerwallHasError = state.powerwallStats.errorMessage != null,
            tempUnit = state.tempUnit,
            isDarkTheme = isDarkTheme,
            isRefreshing = state.isRefreshing,
            selectedLocationId = state.selectedLocationId,
            idleSecondsRemaining = state.idleSecondsRemaining,
            onReturnToCurrent = { onSelectLocation(HallstatDefaults.CURRENT_LOCATION_ID) },
            onToggleUnit = onToggleUnit,
            onRefresh = onRefreshAll,
            onToggleOrientation = onToggleOrientation,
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

        if (isPortraitScreen) {
            HallstatPortraitLayout(
                state = state,
                isDarkTheme = isDarkTheme,
                onSelectLocation = onSelectLocation,
                onMoveLocation = onMoveLocation,
                onUserScrollInteraction = onUserScrollInteraction,
                onOpenSettings = onOpenSettings
            )
        } else {
            // Symmetrical Three-Pillar Landscape Layout (26% / 48% / 26%)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    compactFill = true,
                    onSelectLocation = onSelectLocation,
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
                    isDarkTheme = isDarkTheme,
                    idleSecondsRemaining = if (state.selectedLocationId != HallstatDefaults.CURRENT_LOCATION_ID) {
                        state.idleSecondsRemaining
                    } else {
                        0
                    },
                    onReturnToCurrent = { onSelectLocation(HallstatDefaults.CURRENT_LOCATION_ID) },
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
                    onSetupClick = { onOpenSettings(1) }
                )
            }
        }
    }
}

@Composable
private fun HallstatPortraitLayout(
    state: HallstatUiState,
    isDarkTheme: Boolean,
    onSelectLocation: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Center Weather Hero & Forecasts prioritized right under clock in Portrait
        WeatherCenterPillar(
            modifier = Modifier.fillMaxWidth(),
            location = state.activeLocation,
            weather = state.activeWeather,
            tempUnit = state.tempUnit,
            metricToggles = state.metricToggles,
            isDarkTheme = isDarkTheme,
            scrollableInternally = false,
            idleSecondsRemaining = if (state.selectedLocationId != HallstatDefaults.CURRENT_LOCATION_ID) {
                state.idleSecondsRemaining
            } else {
                0
            },
            onReturnToCurrent = { onSelectLocation(HallstatDefaults.CURRENT_LOCATION_ID) },
            onUserInteract = onUserScrollInteraction
        )

        // 2. Powerwall & Wall Connector Telemetry
        PowerwallPillar(
            modifier = Modifier.fillMaxWidth(),
            stats = state.powerwallStats,
            wallConnector = state.wallConnectorStats,
            showWallCharger = state.powerwallConfig.showWallCharger,
            isDarkTheme = isDarkTheme,
            compactFill = false,
            onSetupClick = { onOpenSettings(1) }
        )

        // 3. 5 Reorderable Locations
        LocationsPillar(
            modifier = Modifier.fillMaxWidth(),
            locations = state.locations,
            weatherById = state.weatherById,
            selectedLocationId = state.selectedLocationId,
            tempUnit = state.tempUnit,
            isDarkTheme = isDarkTheme,
            compactFill = false,
            onSelectLocation = onSelectLocation,
            onMoveLocation = onMoveLocation,
            onEditLocations = { onOpenSettings(0) }
        )
    }
}

@Composable
private fun HallstatTopBar(
    isPortrait: Boolean,
    powerwallMode: PowerwallConnectionMode,
    powerwallHasError: Boolean,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    selectedLocationId: String,
    idleSecondsRemaining: Int,
    onReturnToCurrent: () -> Unit,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOrientation: () -> Unit,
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

    if (isPortrait) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Hallstat",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ModeStatusPill(badgeText, badgeColor, onOpenSettings)
                    if (selectedLocationId != HallstatDefaults.CURRENT_LOCATION_ID && idleSecondsRemaining > 0) {
                        IdleReturnPill(idleSecondsRemaining, onReturnToCurrent)
                    }
                }
                TopControlButtons(
                    tempUnit = tempUnit,
                    isDarkTheme = isDarkTheme,
                    isRefreshing = isRefreshing,
                    onToggleUnit = onToggleUnit,
                    onRefresh = onRefresh,
                    onToggleOrientation = onToggleOrientation,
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
                .height(52.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp),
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
                ModeStatusPill(badgeText, badgeColor, onOpenSettings)
                if (selectedLocationId != HallstatDefaults.CURRENT_LOCATION_ID && idleSecondsRemaining > 0) {
                    IdleReturnPill(idleSecondsRemaining, onReturnToCurrent)
                }
            }

            // Enlarged Hallway Clock & Date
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
                    isDarkTheme = isDarkTheme,
                    isRefreshing = isRefreshing,
                    onToggleUnit = onToggleUnit,
                    onRefresh = onRefresh,
                    onToggleOrientation = onToggleOrientation,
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
private fun IdleReturnPill(seconds: Int, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = "Home in ${seconds}s",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun TopControlButtons(
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    isRefreshing: Boolean,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onToggleOrientation: () -> Unit,
    onOpenAbout: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopBarTextPill(text = tempUnit.symbol, onClick = onToggleUnit)
        TopBarIconPill(
            icon = Icons.Rounded.Refresh,
            contentDesc = "Refresh",
            isLoading = isRefreshing,
            onClick = onRefresh
        )
        TopBarIconPill(
            icon = Icons.Rounded.ScreenRotation,
            contentDesc = "Flip screen orientation",
            onClick = onToggleOrientation
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(MaterialTheme.colorScheme.outline)
        )
        TopBarIconPill(icon = Icons.Rounded.Info, contentDesc = "Information", onClick = onOpenAbout)
        TopBarIconPill(
            icon = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
            contentDesc = "Toggle theme",
            onClick = onToggleTheme
        )
        TopBarIconPill(icon = Icons.Rounded.Settings, contentDesc = "Settings", onClick = onOpenSettings)
    }
}

@Composable
private fun TopBarTextPill(text: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .height(30.dp)
            .clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = text,
                fontSize = 11.5.sp,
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
            .size(30.dp)
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp)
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

// ==================== LEFT PILLAR: 5 DRAG-REORDERABLE LOCATIONS ====================

@Composable
private fun LocationsPillar(
    modifier: Modifier,
    locations: List<LocationSlot>,
    weatherById: Map<String, LocationWeather>,
    selectedLocationId: String,
    tempUnit: TempUnit,
    isDarkTheme: Boolean,
    compactFill: Boolean,
    onSelectLocation: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onEditLocations: () -> Unit
) {
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableIntStateOf(120) }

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
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary
            )
            LighterHeaderPillButton(
                label = "Edit",
                icon = Icons.Rounded.Edit,
                isDarkTheme = isDarkTheme,
                onClick = onEditLocations
            )
        }

        Column(
            modifier = if (compactFill) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            locations.forEachIndexed { index, slot ->
                val isDragging = draggingId == slot.id

                val handleDragDelta: (Float) -> Unit = { delta ->
                    dragOffsetY += delta
                    val stepPx = (itemHeightPx + 14).coerceAtLeast(60)
                    val activeIndex = locations.indexOfFirst { it.id == slot.id }
                    if (activeIndex >= 0) {
                        if (dragOffsetY > stepPx * 0.6f && activeIndex < locations.lastIndex) {
                            onMoveLocation(activeIndex, activeIndex + 1)
                            dragOffsetY -= stepPx
                        } else if (dragOffsetY < -stepPx * 0.6f && activeIndex > 0) {
                            onMoveLocation(activeIndex, activeIndex - 1)
                            dragOffsetY += stepPx
                        }
                    }
                }

                val cardModifier = (if (compactFill) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                })
                    .zIndex(if (isDragging) 10f else 0f)
                    .onSizeChanged { size ->
                        if (size.height > 20) itemHeightPx = size.height
                    }
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        shadowElevation = if (isDragging) 14f else 0f
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    }
                    .pointerInput(slot.id, locations.size) {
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

                LocationCard(
                    modifier = cardModifier,
                    slot = slot,
                    weather = weatherById[slot.id],
                    isSelected = (slot.id == selectedLocationId),
                    isDragging = isDragging,
                    tempUnit = tempUnit,
                    isDarkTheme = isDarkTheme,
                    onClick = { onSelectLocation(slot.id) },
                    onGripDragStart = {
                        draggingId = slot.id
                        dragOffsetY = 0f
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

    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (slot.isCurrentLocation) "CURRENT" else slot.region.substringBefore(",").uppercase(Locale.US),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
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
                            modifier = Modifier.size(14.dp)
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

// ==================== CENTER PILLAR: FULLY SCROLLABLE WEATHER HERO + HOURLY + MULTI-DAY ====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeatherCenterPillar(
    modifier: Modifier,
    location: LocationSlot?,
    weather: LocationWeather?,
    tempUnit: TempUnit,
    metricToggles: WeatherMetricToggles,
    isDarkTheme: Boolean,
    scrollableInternally: Boolean = true,
    idleSecondsRemaining: Int,
    onReturnToCurrent: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            fontSize = 19.sp,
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
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(if (location.isCurrentLocation) "Current Location" else location.region)
                            append("  |  ")
                            append("H:${tempUnit.formatTemp(weather.highF)}  L:${tempUnit.formatTemp(weather.lowF)}")
                            if (idleSecondsRemaining > 0) {
                                append("  |  Tap to return")
                            }
                        },
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            if (idleSecondsRemaining > 0) onReturnToCurrent()
                        }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = weather.conditionLabel,
                        tint = visual.tint,
                        modifier = Modifier.size(32.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = tempUnit.formatTemp(weather.tempF),
                            fontSize = 33.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 33.sp
                        )
                        Text(
                            text = weather.conditionLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. Configurable Enlarged Metrics Strip (Sunrise -> Feels -> Wind -> Humid -> UV -> Sunset)
            if (metricToggles.anyEnabled) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    maxItemsInEachRow = if (scrollableInternally) 6 else 3
                ) {
                    if (metricToggles.showSunrise) {
                        MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunrise", weather.sunrise)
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
                        MiniWeatherMetric(Icons.Rounded.WbTwilight, "Sunset", weather.sunset)
                    }
                }
            }

            // 3. Rest-of-Day Horizontally Scrolling Forecast Widget
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "REST OF DAY",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyRow(
                    state = hourlyListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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

            // 4. Multi-Day Forecast Section (scrolls cleanly with whole center pillar)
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

@Composable
private fun MiniWeatherMetric(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(end = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp)
        )
        Column {
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 10.sp
            )
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 13.sp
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
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.width(62.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.timeLabel,
                fontSize = 9.sp,
                fontWeight = if (item.isNow) FontWeight.Black else FontWeight.SemiBold,
                color = if (item.isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = tempUnit.formatTemp(item.tempF),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}% rain" else item.condition,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (item.precipProbPercent >= 25) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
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
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(46.dp),
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.width(52.dp)
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = item.condition,
                tint = visual.tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (item.precipProbPercent > 0) "${item.precipProbPercent}%" else "",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
        Text(
            text = tempUnit.formatTemp(item.lowF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(28.dp)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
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
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = tempUnit.formatTemp(item.highF),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(28.dp)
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
        String.format(Locale.US, "%.0fV • %.1fHz", effectiveVoltage, effectiveHz)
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
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "POWERWALL",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary
            )
            LighterHeaderPillButton(
                label = "Setup",
                isDarkTheme = isDarkTheme,
                onClick = onSetupClick
            )
        }

        // Main Battery State Card
        val gridBadgeColor = if (stats.gridConnected) batteryColor else AlertRed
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
                            modifier = Modifier.size(19.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${stats.batteryPercent.roundToInt()}%",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 19.sp
                            )
                            Text(
                                text = "Res ${stats.backupReservePercent.roundToInt()}%",
                                fontSize = 8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            maxLines = 1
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
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (stats.errorMessage != null) AlertRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val rowModifier = if (compactFill) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier
                .fillMaxWidth()
                .height(66.dp)
        }

        // Row 1: Solar | Battery
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
        }

        // Row 2: House | Grid
        Row(
            modifier = rowModifier,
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
                icon = Icons.Rounded.ElectricBolt,
                label = "GRID",
                valueText = String.format(Locale.US, "%.2f", abs(stats.gridFlowKw)),
                unit = "kW",
                subtext = gridFlowText,
                accent = gridColor
            )
        }

        // Row 3: Car Charger (optional) | Self-Powered (same-sized companion widget)
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showWallCharger) {
                val chargerAccent = when {
                    wallConnector.isCharging -> evColor
                    wallConnector.vehicleConnected -> solarColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                PowerFlowTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Icons.Rounded.EvStation,
                    label = "CAR",
                    valueText = String.format(Locale.US, "%.2f", wallConnector.powerKw),
                    unit = "kW",
                    subtext = wallConnector.statusLabel,
                    accent = chargerAccent
                )
            }
            SelfPoweredTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                percent = stats.selfPoweredPercent,
                footerText = elecFooter,
                accent = batteryColor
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
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    color = accent,
                    maxLines = 1
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = valueText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 14.5.sp,
                    maxLines = 1
                )
                Text(
                    text = unit,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 1.dp)
                )
            }
            Text(
                text = subtext,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 8.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SelfPoweredTile(
    modifier: Modifier,
    percent: Int,
    footerText: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SELF",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    color = accent,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Self-Powered",
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = "$percent%",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = accent,
                lineHeight = 14.5.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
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
                text = footerText,
                fontSize = 6.8.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
