package com.medusko.hallstat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.medusko.hallstat.BuildConfig
import com.medusko.hallstat.model.DiscoveredTeslaDevice
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.TeslaDeviceKind
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.ui.HallstatUiState
import com.medusko.hallstat.ui.theme.BatteryEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HallstatSettingsDialog(
    state: HallstatUiState,
    isPortrait: Boolean,
    defaultSubnetPrefix: String,
    onDismiss: () -> Unit,
    onSearchCities: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCityForSlot: (String, GeocodedCity) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onSavePowerwall: (PowerwallConfig) -> Unit,
    onTestPowerwall: (PowerwallConfig) -> Unit,
    onScanLan: (String) -> Unit,
    onSetWeatherProvider: (WeatherFeedProvider) -> Unit,
    onSetRefreshInterval: (RefreshInterval) -> Unit,
    onSetMetricToggles: (WeatherMetricToggles) -> Unit,
    onSetTempUnit: (TempUnit) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetPortraitMode: (Boolean) -> Unit,
    onSetIdleReturnSeconds: (Int) -> Unit,
    onSetAllowIpFallback: (Boolean) -> Unit
) {
    var activeTab by remember(state.settingsInitialTab) { mutableIntStateOf(state.settingsInitialTab) }
    val firstCustomId = state.locations.firstOrNull { !it.isCurrentLocation }?.id ?: "custom_1"
    var editingLocationId by remember { mutableStateOf(firstCustomId) }
    var searchQuery by remember { mutableStateOf("") }

    var pwMode by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.mode) }
    var pwHost by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayHost) }
    var pwEmail by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayEmail) }
    var pwPassword by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayPassword) }
    var pwProxyUrl by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.proxyBaseUrl) }
    var showWallCharger by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.showWallCharger) }
    var wallConnectorHost by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.wallConnectorHost) }
    var subnetPrefix by remember(defaultSubnetPrefix) { mutableStateOf(defaultSubnetPrefix) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.94f else 0.86f)
                .fillMaxHeight(if (isPortrait) 0.86f else 0.90f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Hallstat Settings",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Locations", "Powerwall & EV", "Display & Feeds").forEachIndexed { idx, label ->
                        val selected = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.clickable { activeTab = idx }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        0 -> LocationsSettingsTab(
                            locations = state.locations,
                            editingLocationId = editingLocationId,
                            searchQuery = searchQuery,
                            isSearching = state.isSearchingCities,
                            results = state.citySearchResults,
                            onSelectSlot = { locId ->
                                editingLocationId = locId
                                searchQuery = ""
                                onClearSearch()
                            },
                            onMoveLocation = onMoveLocation,
                            onSearchChange = { q ->
                                searchQuery = q
                                onSearchCities(q)
                            },
                            onPickCity = { city ->
                                onSelectCityForSlot(editingLocationId, city)
                                searchQuery = ""
                            }
                        )

                        1 -> {
                            Text(
                                text = "Configure Tesla Powerwall and Gen 3 Wall Connector endpoints. Credentials stay encrypted on this device inside Android Keystore.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Auto-Discovery Card
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "AUTO-DISCOVER TESLA DEVICES ON LAN",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = subnetPrefix,
                                            onValueChange = { subnetPrefix = it },
                                            label = { Text("Subnet Prefix", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = { onScanLan(subnetPrefix) },
                                            enabled = !state.isScanningLan,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            if (state.isScanningLan) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                            }
                                            Text("Scan Network", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    state.lanScanMessage?.let { msg ->
                                        Text(
                                            text = msg,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (state.discoveredDevices.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            state.discoveredDevices.forEach { dev ->
                                                DiscoveredDeviceRow(dev) {
                                                    if (dev.kind == TeslaDeviceKind.POWERWALL) {
                                                        pwHost = dev.ip
                                                        pwMode = PowerwallConnectionMode.LOCAL_GATEWAY
                                                    } else {
                                                        wallConnectorHost = dev.ip
                                                        showWallCharger = true
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PowerwallConnectionMode.entries.forEach { mode ->
                                    SelectableChip(
                                        text = mode.label,
                                        selected = pwMode == mode,
                                        onClick = { pwMode = mode }
                                    )
                                }
                            }

                            if (pwMode == PowerwallConnectionMode.LOCAL_GATEWAY) {
                                OutlinedTextField(
                                    value = pwHost,
                                    onValueChange = { pwHost = it },
                                    label = { Text("Gateway IP (e.g. 192.168.0.55)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = pwEmail,
                                    onValueChange = { pwEmail = it },
                                    label = { Text("Tesla Email (optional)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = pwPassword,
                                    onValueChange = { pwPassword = it },
                                    label = { Text("Gateway Customer Password (last 5 of sticker)", fontSize = 11.sp) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (pwMode == PowerwallConnectionMode.PYPOWERWALL_PROXY) {
                                OutlinedTextField(
                                    value = pwProxyUrl,
                                    onValueChange = { pwProxyUrl = it },
                                    label = { Text("Proxy Base URL (e.g. http://192.168.0.20:8675 or :8787)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // EV Wall Charger Settings
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Show Car Charger Widget",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Disable if you do not have a Tesla Wall Connector.",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = showWallCharger,
                                            onCheckedChange = { showWallCharger = it }
                                        )
                                    }
                                    if (showWallCharger) {
                                        OutlinedTextField(
                                            value = wallConnectorHost,
                                            onValueChange = { wallConnectorHost = it },
                                            label = { Text("Tesla Wall Connector IP (e.g. 192.168.0.42)", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            val draftConfig = PowerwallConfig(
                                mode = pwMode,
                                gatewayHost = pwHost,
                                gatewayEmail = pwEmail,
                                gatewayPassword = pwPassword,
                                proxyBaseUrl = pwProxyUrl,
                                showWallCharger = showWallCharger,
                                wallConnectorHost = wallConnectorHost
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onSavePowerwall(draftConfig) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Save & Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onTestPowerwall(draftConfig) },
                                    enabled = !state.isTestingPowerwall,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (state.isTestingPowerwall) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text("Test Connection", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            state.powerwallTestMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (msg.contains("failed", ignoreCase = true)) Color(0xFFEF4444) else BatteryEmerald
                                )
                            }
                        }

                        2 -> {
                            Text(
                                text = "Auto-Refresh Interval (Weather & Powerwall)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RefreshInterval.entries.forEach { interval ->
                                    SelectableChip(
                                        text = interval.label,
                                        selected = state.refreshInterval == interval,
                                        onClick = { onSetRefreshInterval(interval) }
                                    )
                                }
                            }

                            Text(
                                text = "Weather Detail Metrics (Tap to Toggle On/Off)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val t = state.metricToggles
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SelectableChip("Sunrise", t.showSunrise) {
                                    onSetMetricToggles(t.copy(showSunrise = !t.showSunrise))
                                }
                                SelectableChip("Feels Like", t.showFeelsLike) {
                                    onSetMetricToggles(t.copy(showFeelsLike = !t.showFeelsLike))
                                }
                                SelectableChip("Wind", t.showWind) {
                                    onSetMetricToggles(t.copy(showWind = !t.showWind))
                                }
                                SelectableChip("Humidity", t.showHumidity) {
                                    onSetMetricToggles(t.copy(showHumidity = !t.showHumidity))
                                }
                                SelectableChip("UV Index", t.showUv) {
                                    onSetMetricToggles(t.copy(showUv = !t.showUv))
                                }
                                SelectableChip("Sunset", t.showSunset) {
                                    onSetMetricToggles(t.copy(showSunset = !t.showSunset))
                                }
                            }

                            Text(
                                text = "Weather Data Feed (Free APIs)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WeatherFeedProvider.entries.forEach { provider ->
                                    SelectableChip(
                                        text = provider.label,
                                        selected = state.weatherProvider == provider,
                                        onClick = { onSetWeatherProvider(provider) }
                                    )
                                }
                            }

                            Text(
                                text = "Orientation, Theme & Units",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SelectableChip("Landscape", !state.isPortraitMode) { onSetPortraitMode(false) }
                                SelectableChip("Portrait", state.isPortraitMode) { onSetPortraitMode(true) }
                                TempUnit.entries.forEach { unit ->
                                    SelectableChip(unit.symbol, state.tempUnit == unit) { onSetTempUnit(unit) }
                                }
                                ThemeMode.entries.forEach { mode ->
                                    SelectableChip(mode.label, state.themeMode == mode) { onSetThemeMode(mode) }
                                }
                            }

                            Text(
                                text = "Auto-Return to Current Location After Idle",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(30 to "30s", 60 to "60s", 120 to "2 min", 0 to "Never").forEach { (sec, label) ->
                                    SelectableChip(
                                        text = label,
                                        selected = state.idleReturnConfiguredSeconds == sec,
                                        onClick = { onSetIdleReturnSeconds(sec) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Allow IP Geolocation Fallback",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Used when GPS permission is unavailable. Disable for strict device-only location.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.allowIpLocationFallback,
                                    onCheckedChange = onSetAllowIpFallback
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
private fun DiscoveredDeviceRow(device: DiscoveredTeslaDevice, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = device.detail,
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Use IP",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun LocationsSettingsTab(
    locations: List<LocationSlot>,
    editingLocationId: String,
    searchQuery: String,
    isSearching: Boolean,
    results: List<GeocodedCity>,
    onSelectSlot: (String) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onPickCity: (GeocodedCity) -> Unit
) {
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(64) }

    Text(
        text = "Drag the grip handle (or tap arrows) to reorder all 5 locations. Tap any custom city to replace it via Open-Meteo search.",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        locations.forEachIndexed { index, slot ->
            val isDragging = draggingId == slot.id
            val isSelected = !slot.isCurrentLocation && slot.id == editingLocationId

            val handleDrag: (Float) -> Unit = { delta ->
                dragOffsetY += delta
                val step = (rowHeightPx + 10).coerceAtLeast(48)
                val activeIndex = locations.indexOfFirst { it.id == slot.id }
                if (activeIndex >= 0) {
                    if (dragOffsetY > step * 0.6f && activeIndex < locations.lastIndex) {
                        onMoveLocation(activeIndex, activeIndex + 1)
                        dragOffsetY -= step
                    } else if (dragOffsetY < -step * 0.6f && activeIndex > 0) {
                        onMoveLocation(activeIndex, activeIndex - 1)
                        dragOffsetY += step
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .onSizeChanged { if (it.height > 20) rowHeightPx = it.height }
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        shadowElevation = if (isDragging) 10f else 0f
                    }
                    .clickable(enabled = !slot.isCurrentLocation) { onSelectSlot(slot.id) },
                shape = RoundedCornerShape(9.dp),
                color = when {
                    isDragging -> MaterialTheme.colorScheme.surfaceVariant
                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    if (isSelected || isDragging) 1.5.dp else 1.dp,
                    if (isSelected || isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 24.dp, height = 32.dp)
                            .pointerInput(slot.id) {
                                detectDragGestures(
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
                                    onDrag = { change, amount ->
                                        change.consume()
                                        handleDrag(amount.y)
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Drag to reorder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (slot.isCurrentLocation) "${slot.name} (Auto)" else slot.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (slot.isCurrentLocation) "Position ${index + 1} | Current Location" else "Position ${index + 1} | ${slot.region}",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { if (index > 0) onMoveLocation(index, index - 1) },
                        enabled = index > 0,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (index < locations.lastIndex) onMoveLocation(index, index + 1) },
                        enabled = index < locations.lastIndex,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    val selectedName = locations.firstOrNull { it.id == editingLocationId }?.name ?: "Selected Slot"
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        label = { Text("Replace $selectedName (Open-Meteo search)", fontSize = 11.sp) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    if (results.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            results.forEach { city ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickCity(city) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = city.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = city.displaySubtitle,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Apply",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutHallstatDialog(isPortrait: Boolean, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.92f else 0.72f)
                .fillMaxHeight(if (isPortrait) 0.84f else 0.88f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Hallstat",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Medusko Weather & Powerwall Kiosk Dashboard",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "KEY CAPABILITIES",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                InfoBullet("Three-Pillar Landscape & Portrait Kiosk", "Switch orientation from the top bar with symmetrical columns, large clock, and keep-screen-awake support.")
                                InfoBullet("Drag-Reorderable Locations", "Reorder Current Location and 4 custom cities directly on the display or in Settings with idle auto-return.")
                                InfoBullet("Powerwall & Wall Connector LAN Telemetry", "Auto-discovers local Tesla Energy devices and Gen 3 Wall Connectors with encrypted Keystore credential storage.")
                                InfoBullet("Privacy-First Free Feeds", "Queries Open-Meteo and NOAA/NWS directly with zero ads, zero tracking, and optional IP fallback control.")
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "RELEASE NOTES (v${BuildConfig.VERSION_NAME})",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("- Enlarged hallway clock and date header with Flip Screen orientation toggle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("- Symmetrical Left/Right columns and lighter Edit/Setup controls", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("- Drag-and-drop city ordering on both display and Settings", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("- Fully scrollable weather center with Sunrise toggle and larger metrics", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("- Unified refresh interval (1 min, 5 min, 15 min, 1 hour)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("- Powerwall LAN scanner and Tesla Gen 3 Wall Connector EV status tile", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "LINKS & RESOURCES",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ResourceLinkPill("Live Web App") { uriHandler.openUri("https://medusko.github.io/Hallstat/") }
                            ResourceLinkPill("Source Code") { uriHandler.openUri("https://github.com/medusko/Hallstat") }
                            ResourceLinkPill("Changelog") { uriHandler.openUri("https://github.com/medusko/Hallstat/blob/main/CHANGELOG.md") }
                            ResourceLinkPill("Releases") { uriHandler.openUri("https://github.com/medusko/Hallstat/releases") }
                            ResourceLinkPill("Issues") { uriHandler.openUri("https://github.com/medusko/Hallstat/issues") }
                            ResourceLinkPill("Privacy Policy") { uriHandler.openUri("https://medusko.github.io/privacy/#hallstat") }
                            ResourceLinkPill("Sponsor") { uriHandler.openUri("https://github.com/sponsors/Zlatty") }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LinkRow("Website:", "medusko.com") { uriHandler.openUri("https://medusko.com") }
                                LinkRow("Support:", "support@medusko.com") { uriHandler.openUri("mailto:support@medusko.com") }
                                LinkRow("Privacy:", "privacy@medusko.com") { uriHandler.openUri("mailto:privacy@medusko.com") }
                                LinkRow("Social:", "@meduskodev") { uriHandler.openUri("https://twitter.com/meduskodev") }
                            }
                        }
                    }

                    Text(
                        text = "Hallstat v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) | Beta | Engineered by Medusko",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun InfoBullet(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(text = description, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 13.5.sp)
    }
}

@Composable
private fun ResourceLinkPill(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun LinkRow(label: String, value: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(68.dp)
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onClick() }
        )
    }
}
