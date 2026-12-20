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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HazardSeverity
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.TeslaDeviceKind
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherHazard
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.ui.HallstatUiState
import com.medusko.hallstat.ui.theme.AlertRed
import com.medusko.hallstat.ui.theme.BatteryEmerald
import com.medusko.hallstat.ui.theme.SolarAmber
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HallstatSettingsDialog(
    state: HallstatUiState,
    isPortrait: Boolean,
    defaultSubnetPrefix: String,
    onDismiss: () -> Unit,
    onSearchCities: (String) -> Unit,
    onClearSearch: () -> Unit,
    onAddCity: (GeocodedCity) -> Unit,
    onRemoveLocation: (String) -> Unit,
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
    onSetFullScreenMode: (Boolean) -> Unit,
    onSetUse24HourTime: (Boolean) -> Unit,
    onSetHideCurrentLocation: (Boolean) -> Unit,
    onSetFontScalePercent: (Int) -> Unit,
    onSetIdleReturnSeconds: (Int) -> Unit,
    onSetAllowIpFallback: (Boolean) -> Unit,
    onSetApproximateLocationPrivacy: (Boolean) -> Unit,
    onClearCredentials: () -> Unit
) {
    // Tab order: 0 = Locations, 1 = Display & Feeds (middle), 2 = Powerwall & EV (last)
    var activeTab by remember(state.settingsInitialTab) { mutableIntStateOf(state.settingsInitialTab) }
    var showPowerwallHelp by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isDraggingLocation by remember { mutableStateOf(false) }

    var pwMode by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.mode) }
    var pwHost by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayHost) }
    var pwEmail by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayEmail) }
    var pwPassword by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayPassword) }
    var pwProxyUrl by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.proxyBaseUrl) }
    var pwCompanionToken by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.companionApiToken) }
    var showWallCharger by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.showWallCharger) }
    var wallConnectorHost by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.wallConnectorHost) }
    var subnetPrefix by remember(defaultSubnetPrefix) { mutableStateOf(defaultSubnetPrefix) }

    val bodyScroll = rememberScrollState()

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
                    listOf("Locations", "Display & Feeds", "Powerwall & EV").forEachIndexed { idx, label ->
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
                        .verticalScroll(bodyScroll, enabled = !isDraggingLocation),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        0 -> LocationsSettingsTab(
                            locations = state.locations,
                            hideCurrentLocation = state.hideCurrentLocation,
                            searchQuery = searchQuery,
                            isSearching = state.isSearchingCities,
                            results = state.citySearchResults,
                            onSetHideCurrentLocation = onSetHideCurrentLocation,
                            onMoveLocation = onMoveLocation,
                            onDraggingChanged = { isDraggingLocation = it },
                            onRemoveLocation = onRemoveLocation,
                            onSearchChange = { q ->
                                searchQuery = q
                                onSearchCities(q)
                            },
                            onAddCity = { city ->
                                onAddCity(city)
                                searchQuery = ""
                                onClearSearch()
                            }
                        )

                        1 -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Text Scaling",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Adjust dashboard font size from 100% to 200% in 25% steps",
                                                fontSize = 9.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "${state.fontScalePercent}%",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = state.fontScalePercent.toFloat(),
                                        onValueChange = { raw ->
                                            val snapped = ((raw / 25f).roundToInt() * 25).coerceIn(100, 200)
                                            onSetFontScalePercent(snapped)
                                        },
                                        valueRange = 100f..200f,
                                        steps = 3,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(100, 125, 150, 175, 200).forEach { pct ->
                                            SelectableChip("$pct%", state.fontScalePercent == pct) {
                                                onSetFontScalePercent(pct)
                                            }
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Auto-Refresh Interval (Weather, Hazards & Powerwall)",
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
                                text = "Display Mode, Orientation, Clock, Theme & Units",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SelectableChip("Full Screen", state.isFullScreenMode) {
                                    onSetFullScreenMode(!state.isFullScreenMode)
                                }
                                SelectableChip("Landscape", !state.isPortraitMode) { onSetPortraitMode(false) }
                                SelectableChip("Portrait", state.isPortraitMode) { onSetPortraitMode(true) }
                                SelectableChip("12-Hour", !state.use24HourTime) { onSetUse24HourTime(false) }
                                SelectableChip("24-Hour", state.use24HourTime) { onSetUse24HourTime(true) }
                                TempUnit.entries.forEach { unit ->
                                    SelectableChip(unit.symbol, state.tempUnit == unit) { onSetTempUnit(unit) }
                                }
                                ThemeMode.entries.forEach { mode ->
                                    SelectableChip(mode.label, state.themeMode == mode) { onSetThemeMode(mode) }
                                }
                            }

                            Text(
                                text = "Background Auto-Return to Current Location",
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
                                        text = "Approximate Location Privacy (~1 km)",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Rounds outgoing weather and AQI coordinates to ~1.1 km neighborhood precision so your exact home GPS address is never sent.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.approximateLocationPrivacy,
                                    onCheckedChange = onSetApproximateLocationPrivacy
                                )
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
                                        text = "Off by default. When location permission is unavailable, sends your public IP to get.geojs.io (cached 1 hour) to estimate your city.",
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

                        2 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Configure Tesla Powerwall and Gen 3 Wall Connector endpoints. Credentials stay encrypted on this device inside Android Keystore.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                    modifier = Modifier.clickable { showPowerwallHelp = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = "Powerwall 2 and 3 setup instructions",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Setup Guide",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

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
                                    // Password keyboard type keeps the IME from learning or suggesting the secret
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (pwMode == PowerwallConnectionMode.PYPOWERWALL_PROXY) {
                                OutlinedTextField(
                                    value = pwProxyUrl,
                                    onValueChange = { pwProxyUrl = it },
                                    label = { Text("Proxy Base URL (e.g. http://192.168.0.20:8675 or :8787)", fontSize = 11.sp) },
                                    supportingText = { Text("http:// is LAN-only. Remote proxies must use https://.", fontSize = 10.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = pwCompanionToken,
                                    onValueChange = { pwCompanionToken = it },
                                    label = { Text("Companion API Token (optional)", fontSize = 11.sp) },
                                    supportingText = { Text("Required when hallstat_server.py is bound to a LAN address.", fontSize = 10.sp) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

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
                                companionApiToken = pwCompanionToken.trim(),
                                showWallCharger = showWallCharger,
                                wallConnectorHost = wallConnectorHost
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                OutlinedButton(
                                    onClick = {
                                        pwPassword = ""
                                        pwCompanionToken = ""
                                        pwMode = PowerwallConnectionMode.DEMO
                                        onClearCredentials()
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Clear Credentials", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AlertRed)
                                }
                            }
                            state.powerwallTestMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (msg.contains("failed", ignoreCase = true)) AlertRed else BatteryEmerald
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPowerwallHelp) {
        PowerwallSetupInstructionsDialog(
            isPortrait = isPortrait,
            onDismiss = { showPowerwallHelp = false }
        )
    }
}

@Composable
private fun PowerwallSetupInstructionsDialog(
    isPortrait: Boolean,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.94f else 0.80f)
                .fillMaxHeight(if (isPortrait) 0.82f else 0.86f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Powerwall 2 & 3 Setup Guide",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Local Gateway, sticker password, and pypowerwall proxy instructions",
                            fontSize = 10.5.sp,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SetupGuideCard(
                        title = "POWERWALL 2 / BACKUP GATEWAY 2",
                        bullets = listOf(
                            "Mode & IP" to "Select Local Gateway HTTPS (PW2/+). Tap Scan Network or enter your Gateway IP.",
                            "Where to find the password" to "Open the hinged white Backup Gateway 2 door by hand (no tools, no exposed wiring). Read the QR sticker on the inside of the door and enter the last 5 characters of its password (or paste the full sticker password).",
                            "First connection security" to "Hallstat pins the Gateway TLS certificate fingerprint on first connect (TOFU) and stores your password in hardware-backed Android Keystore."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 (DIRECT STICKER PASSWORD)",
                        bullets = listOf(
                            "Safety notice" to "Do not unscrew the Powerwall 3 front cover yourself. Removing it exposes energized internal hardware.",
                            "Where to get the password" to "Check your installer handover folder or commissioning PDF for a duplicate peel-off QR sticker (TeslaPW_xxxxxx and its password), or request it from your installer or Tesla Powerwall Support via the Tesla App (Support menu) with your system serial number.",
                            "Leader unit & firmware" to "If Scan Network finds multiple units, test each IP because only the Leader accepts login. Newer Powerwall 3 firmware can block direct LAN REST reads (HTTP 403 or 404); if so, use Proxy mode below."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 VIA PROXY (RECOMMENDED, NO STICKER)",
                        bullets = listOf(
                            "Install pypowerwall" to "Run pypowerwall on an always-on computer or Raspberry Pi on your home network: pip install pypowerwall, then pypowerwall setup using your Tesla account login.",
                            "Configure Hallstat" to "Switch to pypowerwall / Proxy (PW3) mode and enter http://<host-ip>:8675 (LAN-only http://; use https:// for remote proxies).",
                            "Companion server token" to "If using hallstat_server.py bound to a LAN address, paste the Companion API Token printed at startup (or set via HALLSTAT_TOKEN)."
                        )
                    )
                    SetupGuideCard(
                        title = "WALL CONNECTOR & TROUBLESHOOTING",
                        bullets = listOf(
                            "Gen 3 Wall Connector" to "No password is required. Tap Scan Network or enter its local IP to display live charging status from /api/1/vitals.",
                            "HTTP 401 / HTTP 429" to "HTTP 401 means the password was rejected (use the sticker password, not your Tesla account password) or you targeted a Follower IP. On HTTP 429, wait 60 seconds before retrying.",
                            "TLS certificate changed" to "If you replace your Gateway or reset its certificate, tap Clear Credentials in Powerwall & EV and reconnect."
                        )
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResourceLinkPill("pypowerwall Setup") {
                            uriHandler.openUri("https://github.com/jasonacox/pypowerwall")
                        }
                        ResourceLinkPill("Tesla Powerwall Support") {
                            uriHandler.openUri("https://www.tesla.com/support/energy/powerwall")
                        }
                    }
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
private fun SetupGuideCard(
    title: String,
    bullets: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.primary
            )
            bullets.forEach { (heading, body) ->
                InfoBullet(heading, body)
            }
        }
    }
}

@Composable
private fun LocationsSettingsTab(
    locations: List<LocationSlot>,
    hideCurrentLocation: Boolean,
    searchQuery: String,
    isSearching: Boolean,
    results: List<GeocodedCity>,
    onSetHideCurrentLocation: (Boolean) -> Unit,
    onMoveLocation: (Int, Int) -> Unit,
    onDraggingChanged: (Boolean) -> Unit,
    onRemoveLocation: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onAddCity: (GeocodedCity) -> Unit
) {
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(66) }
    val latestLocations by rememberUpdatedState(locations)
    val latestRowHeight by rememberUpdatedState(rowHeightPx)
    val spacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
    val canAddMore = locations.size < HallstatDefaults.MAX_VISIBLE_SLOTS

    // City search bar at the TOP of Locations settings
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        label = {
            Text(
                text = if (canAddMore) {
                    "Add a city (${locations.size}/${HallstatDefaults.MAX_VISIBLE_SLOTS} slots used)"
                } else {
                    "All ${HallstatDefaults.MAX_VISIBLE_SLOTS} slots used (remove a city to add)"
                },
                fontSize = 11.sp
            )
        },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        },
        singleLine = true,
        enabled = canAddMore,
        modifier = Modifier.fillMaxWidth()
    )

    if (results.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            results.forEach { city ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddCity(city) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add city",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Add",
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

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Remove Current Location",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hides automatic GPS/IP location and adds 1 extra custom city slot (${HallstatDefaults.MAX_VISIBLE_SLOTS} custom cities total).",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = hideCurrentLocation,
                onCheckedChange = onSetHideCurrentLocation
            )
        }
    }

    Text(
        text = if (hideCurrentLocation) {
            "Drag any city tile to reorder. Tap X to remove a city."
        } else {
            "Current Location stays pinned on top. Drag custom city tiles to reorder, or tap X to remove."
        },
        fontSize = 10.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        locations.forEach { slot ->
            key(slot.id) {
                val isDragging = draggingId == slot.id

                DisposableEffect(slot.id) {
                    onDispose {
                        if (draggingId == slot.id) {
                            draggingId = null
                            dragOffsetY = 0f
                            onDraggingChanged(false)
                        }
                    }
                }

                val handleDrag: (Float) -> Unit = { delta ->
                    val listNow = latestLocations
                    val minIdx = if (listNow.firstOrNull()?.isCurrentLocation == true) 1 else 0
                    val activeIndex = listNow.indexOfFirst { it.id == slot.id }
                    if (!slot.isCurrentLocation && activeIndex >= minIdx) {
                        val step = (latestRowHeight + spacingPx).coerceAtLeast(48f)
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

                val dragModifier = if (!slot.isCurrentLocation) {
                    Modifier.pointerInput(slot.id) {
                        detectDragGestures(
                            onDragStart = {
                                draggingId = slot.id
                                dragOffsetY = 0f
                                onDraggingChanged(true)
                            },
                            onDragEnd = {
                                draggingId = null
                                dragOffsetY = 0f
                                onDraggingChanged(false)
                            },
                            onDragCancel = {
                                draggingId = null
                                dragOffsetY = 0f
                                onDraggingChanged(false)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                handleDrag(amount.y)
                            }
                        )
                    }
                } else {
                    Modifier
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 12f else 0f)
                        .onSizeChanged { if (it.height > 20) rowHeightPx = it.height }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            shadowElevation = if (isDragging) 14f else 0f
                            scaleX = if (isDragging) 1.02f else 1f
                            scaleY = if (isDragging) 1.02f else 1f
                        }
                        .then(dragModifier),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        if (isDragging) 1.5.dp else 1.dp,
                        if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!slot.isCurrentLocation) {
                            Icon(
                                imageVector = Icons.Rounded.DragIndicator,
                                contentDescription = "Drag tile to reorder",
                                tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (slot.isCurrentLocation) "${slot.name} (Current)" else slot.name,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (slot.isCurrentLocation) "Pinned on top (automatic GPS / IP location)" else slot.region,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!slot.isCurrentLocation) {
                            IconButton(
                                onClick = { onRemoveLocation(slot.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete ${slot.name}",
                                    tint = AlertRed,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPowerwallHelp) {
        PowerwallSetupInstructionsDialog(
            isPortrait = isPortrait,
            onDismiss = { showPowerwallHelp = false }
        )
    }
}

@Composable
private fun PowerwallSetupInstructionsDialog(
    isPortrait: Boolean,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.94f else 0.80f)
                .fillMaxHeight(if (isPortrait) 0.82f else 0.86f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Powerwall 2 & 3 Setup Guide",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Local Gateway, sticker password, and pypowerwall proxy instructions",
                            fontSize = 10.5.sp,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SetupGuideCard(
                        title = "POWERWALL 2 / BACKUP GATEWAY 2",
                        bullets = listOf(
                            "Mode & IP" to "Select Local Gateway HTTPS (PW2/+). Tap Scan Network or enter your Gateway IP.",
                            "Where to find the password" to "Open the hinged white Backup Gateway 2 door by hand (no tools, no exposed wiring). Read the QR sticker on the inside of the door and enter the last 5 characters of its password (or paste the full sticker password).",
                            "First connection security" to "Hallstat pins the Gateway TLS certificate fingerprint on first connect (TOFU) and stores your password in hardware-backed Android Keystore."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 (DIRECT STICKER PASSWORD)",
                        bullets = listOf(
                            "Safety notice" to "Do not unscrew the Powerwall 3 front cover yourself. Removing it exposes energized internal hardware.",
                            "Where to get the password" to "Check your installer handover folder or commissioning PDF for a duplicate peel-off QR sticker (TeslaPW_xxxxxx and its password), or request it from your installer or Tesla Powerwall Support via the Tesla App (Support menu) with your system serial number.",
                            "Leader unit & firmware" to "If Scan Network finds multiple units, test each IP because only the Leader accepts login. Newer Powerwall 3 firmware can block direct LAN REST reads (HTTP 403 or 404); if so, use Proxy mode below."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 VIA PROXY (RECOMMENDED, NO STICKER)",
                        bullets = listOf(
                            "Install pypowerwall" to "Run pypowerwall on an always-on computer or Raspberry Pi on your home network: pip install pypowerwall, then pypowerwall setup using your Tesla account login.",
                            "Configure Hallstat" to "Switch to pypowerwall / Proxy (PW3) mode and enter http://<host-ip>:8675 (LAN-only http://; use https:// for remote proxies).",
                            "Companion server token" to "If using hallstat_server.py bound to a LAN address, paste the Companion API Token printed at startup (or set via HALLSTAT_TOKEN)."
                        )
                    )
                    SetupGuideCard(
                        title = "WALL CONNECTOR & TROUBLESHOOTING",
                        bullets = listOf(
                            "Gen 3 Wall Connector" to "No password is required. Tap Scan Network or enter its local IP to display live charging status from /api/1/vitals.",
                            "HTTP 401 / HTTP 429" to "HTTP 401 means the password was rejected (use the sticker password, not your Tesla account password) or you targeted a Follower IP. On HTTP 429, wait 60 seconds before retrying.",
                            "TLS certificate changed" to "If you replace your Gateway or reset its certificate, tap Clear Credentials in Powerwall & EV and reconnect."
                        )
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResourceLinkPill("pypowerwall Setup") {
                            uriHandler.openUri("https://github.com/jasonacox/pypowerwall")
                        }
                        ResourceLinkPill("Tesla Powerwall Support") {
                            uriHandler.openUri("https://www.tesla.com/support/energy/powerwall")
                        }
                    }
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
private fun SetupGuideCard(
    title: String,
    bullets: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.primary
            )
            bullets.forEach { (heading, body) ->
                InfoBullet(heading, body)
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
fun LocationHazardsDialog(
    location: LocationSlot,
    weather: LocationWeather?,
    onDismiss: () -> Unit
) {
    val hazards = weather?.hazards.orEmpty()
    val aqi = weather?.airQuality

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.82f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${location.name} Hazards",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (location.isCurrentLocation) "Current Location alerts and air quality" else "${location.region} alerts and air quality",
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Air Quality Card (6-tier US EPA AirNow color coding)
                    if (aqi != null) {
                        val aqiColor = Color(aqi.severity.darkHex)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = aqiColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, aqiColor.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "AIR QUALITY",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.7.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = aqi.categoryLabel,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = String.format(Locale.US, "PM2.5: %.1f ug/m3  |  PM10: %.1f ug/m3", aqi.pm25, aqi.pm10),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "AQI ${aqi.usAqi}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = aqiColor
                                )
                            }
                        }
                    }

                    if (hazards.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BatteryEmerald.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, BatteryEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Clear",
                                    tint = BatteryEmerald,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = "No Active Weather Hazards",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "No active advisories, watches, warnings, or severe local weather conditions reported for ${location.name}.",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        hazards.forEach { hazard ->
                            HazardCard(hazard)
                        }
                    }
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

    if (showPowerwallHelp) {
        PowerwallSetupInstructionsDialog(
            isPortrait = isPortrait,
            onDismiss = { showPowerwallHelp = false }
        )
    }
}

@Composable
private fun PowerwallSetupInstructionsDialog(
    isPortrait: Boolean,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.94f else 0.80f)
                .fillMaxHeight(if (isPortrait) 0.82f else 0.86f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Powerwall 2 & 3 Setup Guide",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Local Gateway, sticker password, and pypowerwall proxy instructions",
                            fontSize = 10.5.sp,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SetupGuideCard(
                        title = "POWERWALL 2 / BACKUP GATEWAY 2",
                        bullets = listOf(
                            "Mode & IP" to "Select Local Gateway HTTPS (PW2/+). Tap Scan Network or enter your Gateway IP.",
                            "Where to find the password" to "Open the hinged white Backup Gateway 2 door by hand (no tools, no exposed wiring). Read the QR sticker on the inside of the door and enter the last 5 characters of its password (or paste the full sticker password).",
                            "First connection security" to "Hallstat pins the Gateway TLS certificate fingerprint on first connect (TOFU) and stores your password in hardware-backed Android Keystore."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 (DIRECT STICKER PASSWORD)",
                        bullets = listOf(
                            "Safety notice" to "Do not unscrew the Powerwall 3 front cover yourself. Removing it exposes energized internal hardware.",
                            "Where to get the password" to "Check your installer handover folder or commissioning PDF for a duplicate peel-off QR sticker (TeslaPW_xxxxxx and its password), or request it from your installer or Tesla Powerwall Support via the Tesla App (Support menu) with your system serial number.",
                            "Leader unit & firmware" to "If Scan Network finds multiple units, test each IP because only the Leader accepts login. Newer Powerwall 3 firmware can block direct LAN REST reads (HTTP 403 or 404); if so, use Proxy mode below."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 VIA PROXY (RECOMMENDED, NO STICKER)",
                        bullets = listOf(
                            "Install pypowerwall" to "Run pypowerwall on an always-on computer or Raspberry Pi on your home network: pip install pypowerwall, then pypowerwall setup using your Tesla account login.",
                            "Configure Hallstat" to "Switch to pypowerwall / Proxy (PW3) mode and enter http://<host-ip>:8675 (LAN-only http://; use https:// for remote proxies).",
                            "Companion server token" to "If using hallstat_server.py bound to a LAN address, paste the Companion API Token printed at startup (or set via HALLSTAT_TOKEN)."
                        )
                    )
                    SetupGuideCard(
                        title = "WALL CONNECTOR & TROUBLESHOOTING",
                        bullets = listOf(
                            "Gen 3 Wall Connector" to "No password is required. Tap Scan Network or enter its local IP to display live charging status from /api/1/vitals.",
                            "HTTP 401 / HTTP 429" to "HTTP 401 means the password was rejected (use the sticker password, not your Tesla account password) or you targeted a Follower IP. On HTTP 429, wait 60 seconds before retrying.",
                            "TLS certificate changed" to "If you replace your Gateway or reset its certificate, tap Clear Credentials in Powerwall & EV and reconnect."
                        )
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResourceLinkPill("pypowerwall Setup") {
                            uriHandler.openUri("https://github.com/jasonacox/pypowerwall")
                        }
                        ResourceLinkPill("Tesla Powerwall Support") {
                            uriHandler.openUri("https://www.tesla.com/support/energy/powerwall")
                        }
                    }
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
private fun SetupGuideCard(
    title: String,
    bullets: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.primary
            )
            bullets.forEach { (heading, body) ->
                InfoBullet(heading, body)
            }
        }
    }
}

@Composable
private fun HazardCard(hazard: WeatherHazard) {
    val accent = when (hazard.severity) {
        HazardSeverity.EXTREME, HazardSeverity.SEVERE -> AlertRed
        HazardSeverity.MODERATE, HazardSeverity.ADVISORY -> SolarAmber
    }
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = hazard.severity.label,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = hazard.event,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = hazard.severity.label.uppercase(Locale.US),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = accent
                )
            }
            Text(
                text = hazard.headline,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (hazard.description.isNotBlank()) {
                Text(
                    text = hazard.description,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
            }
            if (hazard.instruction.isNotBlank()) {
                Text(
                    text = "Guidance: ${hazard.instruction}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 14.sp
                )
            }
            Text(
                text = "Status: ${hazard.expires}  |  ${hazard.source}",
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                            text = "About Hallstat",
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
                                InfoBullet("Full Screen Kiosk & Control Drawer", "Hide top chrome to expand pillars vertically, move the clock above current weather, and tuck controls into a drawer.")
                                InfoBullet("Hazards & Air Quality Inspection", "Tap the selected location or weather header to inspect active NWS alerts, local weather risks, and US AQI.")
                                InfoBullet("Dynamic City Manager", "Search to add cities, drag entire tiles to reorder, and tap X to delete custom locations.")
                                InfoBullet("Powerwall & Wall Connector Telemetry", "Enlarged right-aligned kW readouts across Solar, Battery, House, Grid, Car Charger, and Self-Powered tiles.")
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

    if (showPowerwallHelp) {
        PowerwallSetupInstructionsDialog(
            isPortrait = isPortrait,
            onDismiss = { showPowerwallHelp = false }
        )
    }
}

@Composable
private fun PowerwallSetupInstructionsDialog(
    isPortrait: Boolean,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isPortrait) 0.94f else 0.80f)
                .fillMaxHeight(if (isPortrait) 0.82f else 0.86f),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Powerwall 2 & 3 Setup Guide",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Local Gateway, sticker password, and pypowerwall proxy instructions",
                            fontSize = 10.5.sp,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SetupGuideCard(
                        title = "POWERWALL 2 / BACKUP GATEWAY 2",
                        bullets = listOf(
                            "Mode & IP" to "Select Local Gateway HTTPS (PW2/+). Tap Scan Network or enter your Gateway IP.",
                            "Where to find the password" to "Open the hinged white Backup Gateway 2 door by hand (no tools, no exposed wiring). Read the QR sticker on the inside of the door and enter the last 5 characters of its password (or paste the full sticker password).",
                            "First connection security" to "Hallstat pins the Gateway TLS certificate fingerprint on first connect (TOFU) and stores your password in hardware-backed Android Keystore."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 (DIRECT STICKER PASSWORD)",
                        bullets = listOf(
                            "Safety notice" to "Do not unscrew the Powerwall 3 front cover yourself. Removing it exposes energized internal hardware.",
                            "Where to get the password" to "Check your installer handover folder or commissioning PDF for a duplicate peel-off QR sticker (TeslaPW_xxxxxx and its password), or request it from your installer or Tesla Powerwall Support via the Tesla App (Support menu) with your system serial number.",
                            "Leader unit & firmware" to "If Scan Network finds multiple units, test each IP because only the Leader accepts login. Newer Powerwall 3 firmware can block direct LAN REST reads (HTTP 403 or 404); if so, use Proxy mode below."
                        )
                    )
                    SetupGuideCard(
                        title = "POWERWALL 3 VIA PROXY (RECOMMENDED, NO STICKER)",
                        bullets = listOf(
                            "Install pypowerwall" to "Run pypowerwall on an always-on computer or Raspberry Pi on your home network: pip install pypowerwall, then pypowerwall setup using your Tesla account login.",
                            "Configure Hallstat" to "Switch to pypowerwall / Proxy (PW3) mode and enter http://<host-ip>:8675 (LAN-only http://; use https:// for remote proxies).",
                            "Companion server token" to "If using hallstat_server.py bound to a LAN address, paste the Companion API Token printed at startup (or set via HALLSTAT_TOKEN)."
                        )
                    )
                    SetupGuideCard(
                        title = "WALL CONNECTOR & TROUBLESHOOTING",
                        bullets = listOf(
                            "Gen 3 Wall Connector" to "No password is required. Tap Scan Network or enter its local IP to display live charging status from /api/1/vitals.",
                            "HTTP 401 / HTTP 429" to "HTTP 401 means the password was rejected (use the sticker password, not your Tesla account password) or you targeted a Follower IP. On HTTP 429, wait 60 seconds before retrying.",
                            "TLS certificate changed" to "If you replace your Gateway or reset its certificate, tap Clear Credentials in Powerwall & EV and reconnect."
                        )
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResourceLinkPill("pypowerwall Setup") {
                            uriHandler.openUri("https://github.com/jasonacox/pypowerwall")
                        }
                        ResourceLinkPill("Tesla Powerwall Support") {
                            uriHandler.openUri("https://www.tesla.com/support/energy/powerwall")
                        }
                    }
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
private fun SetupGuideCard(
    title: String,
    bullets: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.primary
            )
            bullets.forEach { (heading, body) ->
                InfoBullet(heading, body)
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
