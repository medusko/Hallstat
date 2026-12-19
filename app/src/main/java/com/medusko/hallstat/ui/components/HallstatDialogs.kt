package com.medusko.hallstat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.medusko.hallstat.BuildConfig
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.ui.HallstatUiState
import com.medusko.hallstat.ui.theme.BatteryEmerald

@Composable
fun HallstatSettingsDialog(
    state: HallstatUiState,
    onDismiss: () -> Unit,
    onSearchCities: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCityForSlot: (Int, GeocodedCity) -> Unit,
    onSavePowerwall: (PowerwallConfig) -> Unit,
    onTestPowerwall: (PowerwallConfig) -> Unit,
    onSetWeatherProvider: (WeatherFeedProvider) -> Unit,
    onSetTempUnit: (TempUnit) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetIdleReturnSeconds: (Int) -> Unit
) {
    var activeTab by remember(state.settingsInitialTab) { mutableIntStateOf(state.settingsInitialTab) }
    var editingSlot by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }

    var pwMode by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.mode) }
    var pwHost by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayHost) }
    var pwEmail by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayEmail) }
    var pwPassword by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.gatewayPassword) }
    var pwProxyUrl by remember(state.powerwallConfig) { mutableStateOf(state.powerwallConfig.proxyBaseUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.88f),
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
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Locations", "Powerwall", "Display & Feeds").forEachIndexed { idx, label ->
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
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        0 -> LocationsSettingsTab(
                            locations = state.locations,
                            editingSlot = editingSlot,
                            searchQuery = searchQuery,
                            isSearching = state.isSearchingCities,
                            results = state.citySearchResults,
                            onSelectSlot = { slot ->
                                editingSlot = slot
                                searchQuery = ""
                                onClearSearch()
                            },
                            onSearchChange = { q ->
                                searchQuery = q
                                onSearchCities(q)
                            },
                            onPickCity = { city ->
                                onSelectCityForSlot(editingSlot, city)
                                searchQuery = ""
                            }
                        )

                        1 -> {
                            Text(
                                text = "Choose how Hallstat reads your Tesla Powerwall. Credentials stay encrypted on this device inside Android Keystore.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PowerwallConnectionMode.entries.forEach { mode ->
                                    val selected = (pwMode == mode)
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { pwMode = mode },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                        )
                                    ) {
                                        Text(
                                            text = mode.label,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (pwMode == PowerwallConnectionMode.LOCAL_GATEWAY) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = pwHost,
                                        onValueChange = { pwHost = it },
                                        label = { Text("Gateway IP (e.g. 192.168.1.50)", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = pwEmail,
                                        onValueChange = { pwEmail = it },
                                        label = { Text("Tesla Email (optional)", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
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
                                    label = { Text("Proxy Base URL (e.g. http://192.168.1.20:8675 or :8787)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Supports pypowerwall (/soe and /aggregates) and the included server/hallstat_server.py companion proxy for Powerwall 3 and browser setups.",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val draftConfig = PowerwallConfig(
                                mode = pwMode,
                                gatewayHost = pwHost,
                                gatewayEmail = pwEmail,
                                gatewayPassword = pwPassword,
                                proxyBaseUrl = pwProxyUrl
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (msg.startsWith("Connected")) BatteryEmerald else Color(0xFFEF4444)
                                )
                            }
                        }

                        2 -> {
                            Text(
                                text = "Weather Data Feed (Free APIs)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeatherFeedProvider.entries.forEach { provider ->
                                    SelectableChip(
                                        text = provider.label,
                                        selected = state.weatherProvider == provider,
                                        onClick = { onSetWeatherProvider(provider) }
                                    )
                                }
                            }

                            Text(
                                text = "Temperature & Wind Units",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TempUnit.entries.forEach { unit ->
                                    SelectableChip(
                                        text = "${unit.label} (${unit.symbol})",
                                        selected = state.tempUnit == unit,
                                        onClick = { onSetTempUnit(unit) }
                                    )
                                }
                            }

                            Text(
                                text = "Appearance Theme",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    SelectableChip(
                                        text = mode.label,
                                        selected = state.themeMode == mode,
                                        onClick = { onSetThemeMode(mode) }
                                    )
                                }
                            }

                            Text(
                                text = "Auto-Return to Current Location After Idle",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(30 to "30s", 60 to "60s", 120 to "2 min", 0 to "Never").forEach { (sec, label) ->
                                    SelectableChip(
                                        text = label,
                                        selected = state.idleReturnConfiguredSeconds == sec,
                                        onClick = { onSetIdleReturnSeconds(sec) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationsSettingsTab(
    locations: List<LocationSlot>,
    editingSlot: Int,
    searchQuery: String,
    isSearching: Boolean,
    results: List<GeocodedCity>,
    onSelectSlot: (Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onPickCity: (GeocodedCity) -> Unit
) {
    Text(
        text = "Slot 1 tracks your current location automatically. Select one of the 4 custom slots below and search for a city.",
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        locations.filter { !it.isCurrentLocation }.forEach { slot ->
            val selected = slot.index == editingSlot
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelectSlot(slot.index) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    if (selected) 1.5.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(
                        text = "SLOT ${slot.index + 1}",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = slot.name,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        label = { Text("Search city for Slot ${editingSlot + 1} (Open-Meteo Geocoding)", fontSize = 11.sp) },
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
                        Column {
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
                            text = "Set Slot ${editingSlot + 1}",
                            fontSize = 10.sp,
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
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun AboutHallstatDialog(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "About Hallstat",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Three-pillar landscape hallway dashboard for local weather, multi-city forecasts, and direct Tesla Powerwall energy telemetry. Zero ads, zero tracking, and local-first credential encryption.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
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
                        LinkRow("Social:", "@meduskodev") { uriHandler.openUri("https://twitter.com/meduskodev") }
                    }
                }
                Text(
                    text = "Hallstat v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Beta • Engineered by Medusko",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
