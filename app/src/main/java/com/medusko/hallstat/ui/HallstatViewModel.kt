package com.medusko.hallstat.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.medusko.hallstat.data.HallstatPreferences
import com.medusko.hallstat.data.PowerwallClient
import com.medusko.hallstat.data.WeatherRepository
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HallstatUiState(
    val locations: List<LocationSlot> = emptyList(),
    val weatherBySlot: Map<Int, LocationWeather> = emptyMap(),
    val selectedSlotIndex: Int = 0,
    val idleSecondsRemaining: Int = 0,
    val idleReturnConfiguredSeconds: Int = HallstatPreferences.DEFAULT_IDLE_RETURN_SECONDS,
    val isRefreshingWeather: Boolean = false,
    val powerwallStats: PowerwallStats = PowerwallClient.buildDemoStats(),
    val powerwallConfig: PowerwallConfig = PowerwallConfig(),
    val isTestingPowerwall: Boolean = false,
    val powerwallTestMessage: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    val weatherProvider: WeatherFeedProvider = WeatherFeedProvider.OPEN_METEO,
    val citySearchResults: List<GeocodedCity> = emptyList(),
    val isSearchingCities: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val settingsInitialTab: Int = 0,
    val showAboutDialog: Boolean = false
) {
    val activeLocation: LocationSlot?
        get() = locations.firstOrNull { it.index == selectedSlotIndex } ?: locations.firstOrNull()

    val activeWeather: LocationWeather?
        get() = weatherBySlot[selectedSlotIndex] ?: weatherBySlot[0]
}

class HallstatViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = HallstatPreferences(application)
    private val weatherRepo = WeatherRepository(application)
    private val powerwallClient = PowerwallClient(prefs)

    private val _uiState = MutableStateFlow(
        HallstatUiState(
            locations = prefs.loadLocations(),
            idleReturnConfiguredSeconds = prefs.idleReturnSeconds,
            powerwallConfig = prefs.loadPowerwallConfig(),
            themeMode = prefs.themeMode,
            tempUnit = prefs.tempUnit,
            weatherProvider = prefs.weatherFeedProvider
        )
    )
    val uiState: StateFlow<HallstatUiState> = _uiState.asStateFlow()

    private var hasLocationPermission = false
    private var idleTimerJob: Job? = null
    private var citySearchJob: Job? = null
    private var startedLoops = false

    fun initialize(locationPermissionGranted: Boolean) {
        hasLocationPermission = locationPermissionGranted
        if (!startedLoops) {
            startedLoops = true
            startWeatherLoop()
            startPowerwallLoop()
        } else {
            refreshAllWeather()
        }
    }

    fun onLocationPermissionUpdated(granted: Boolean) {
        if (hasLocationPermission != granted) {
            hasLocationPermission = granted
            refreshAllWeather()
        }
    }

    private fun startWeatherLoop() {
        viewModelScope.launch {
            while (isActive) {
                refreshAllWeather()
                delay(WEATHER_REFRESH_MS)
            }
        }
    }

    private fun startPowerwallLoop() {
        viewModelScope.launch {
            while (isActive) {
                val stats = powerwallClient.fetchStats(_uiState.value.powerwallConfig)
                _uiState.update { it.copy(powerwallStats = stats) }
                delay(POWERWALL_REFRESH_MS)
            }
        }
    }

    fun refreshAllWeather() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingWeather = true) }
            val resolvedCurrent = weatherRepo.resolveCurrentLocation(hasLocationPermission)
            prefs.saveCurrentLocationSlot(resolvedCurrent)

            val updatedLocations = listOf(resolvedCurrent) + _uiState.value.locations.drop(1)
            _uiState.update { it.copy(locations = updatedLocations) }

            val provider = _uiState.value.weatherProvider
            val fetched = coroutineScope {
                updatedLocations.map { slot ->
                    async {
                        slot.index to weatherRepo.fetchWeather(slot, provider)
                    }
                }.awaitAll().toMap()
            }

            _uiState.update { state ->
                state.copy(
                    weatherBySlot = fetched,
                    isRefreshingWeather = false
                )
            }
        }
    }

    fun refreshPowerwallNow() {
        viewModelScope.launch {
            val stats = powerwallClient.fetchStats(_uiState.value.powerwallConfig)
            _uiState.update { it.copy(powerwallStats = stats) }
        }
    }

    fun selectLocation(slotIndex: Int) {
        val clamped = slotIndex.coerceIn(0, 4)
        _uiState.update { it.copy(selectedSlotIndex = clamped) }
        if (clamped == 0) {
            cancelIdleTimer()
        } else {
            resetIdleTimer()
        }
    }

    fun recordUserInteractionOnCustomLocation() {
        if (_uiState.value.selectedSlotIndex != 0) {
            resetIdleTimer()
        }
    }

    private fun resetIdleTimer() {
        idleTimerJob?.cancel()
        val configured = _uiState.value.idleReturnConfiguredSeconds
        if (configured <= 0 || _uiState.value.selectedSlotIndex == 0) {
            _uiState.update { it.copy(idleSecondsRemaining = 0) }
            return
        }
        _uiState.update { it.copy(idleSecondsRemaining = configured) }
        idleTimerJob = viewModelScope.launch {
            var remaining = configured
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining -= 1
                _uiState.update { it.copy(idleSecondsRemaining = remaining) }
            }
            if (isActive && _uiState.value.selectedSlotIndex != 0) {
                _uiState.update { it.copy(selectedSlotIndex = 0, idleSecondsRemaining = 0) }
            }
        }
    }

    private fun cancelIdleTimer() {
        idleTimerJob?.cancel()
        idleTimerJob = null
        _uiState.update { it.copy(idleSecondsRemaining = 0) }
    }

    fun toggleTempUnit() {
        val next = if (_uiState.value.tempUnit == TempUnit.FAHRENHEIT) TempUnit.CELSIUS else TempUnit.FAHRENHEIT
        prefs.tempUnit = next
        _uiState.update { it.copy(tempUnit = next) }
    }

    fun setTempUnit(unit: TempUnit) {
        prefs.tempUnit = unit
        _uiState.update { it.copy(tempUnit = unit) }
    }

    fun toggleTheme() {
        val next = if (_uiState.value.themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        prefs.themeMode = next
        _uiState.update { it.copy(themeMode = next) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setWeatherProvider(provider: WeatherFeedProvider) {
        prefs.weatherFeedProvider = provider
        _uiState.update { it.copy(weatherProvider = provider) }
        refreshAllWeather()
    }

    fun setIdleReturnSeconds(seconds: Int) {
        val safe = seconds.coerceAtLeast(0)
        prefs.idleReturnSeconds = safe
        _uiState.update { it.copy(idleReturnConfiguredSeconds = safe) }
        if (_uiState.value.selectedSlotIndex != 0) {
            resetIdleTimer()
        }
    }

    fun openSettings(initialTab: Int = 0) {
        _uiState.update {
            it.copy(
                showSettingsDialog = true,
                settingsInitialTab = initialTab,
                powerwallTestMessage = null
            )
        }
    }

    fun dismissSettings() {
        citySearchJob?.cancel()
        _uiState.update {
            it.copy(
                showSettingsDialog = false,
                citySearchResults = emptyList(),
                isSearchingCities = false,
                powerwallTestMessage = null
            )
        }
    }

    fun openAbout() {
        _uiState.update { it.copy(showAboutDialog = true) }
    }

    fun dismissAbout() {
        _uiState.update { it.copy(showAboutDialog = false) }
    }

    fun searchCities(query: String) {
        citySearchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(citySearchResults = emptyList(), isSearchingCities = false) }
            return
        }
        citySearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingCities = true) }
            delay(280L)
            val results = weatherRepo.searchCities(query)
            _uiState.update { it.copy(citySearchResults = results, isSearchingCities = false) }
        }
    }

    fun clearCitySearch() {
        citySearchJob?.cancel()
        _uiState.update { it.copy(citySearchResults = emptyList(), isSearchingCities = false) }
    }

    fun updateCustomLocation(slotIndex: Int, city: GeocodedCity) {
        if (slotIndex !in 1..4) return
        val newSlot = LocationSlot(
            index = slotIndex,
            isCurrentLocation = false,
            name = city.name,
            region = city.displaySubtitle,
            latitude = city.latitude,
            longitude = city.longitude
        )
        val updated = _uiState.value.locations.map { if (it.index == slotIndex) newSlot else it }
        prefs.saveCustomLocations(updated.drop(1))
        _uiState.update {
            it.copy(
                locations = updated,
                citySearchResults = emptyList(),
                isSearchingCities = false
            )
        }
        viewModelScope.launch {
            val w = weatherRepo.fetchWeather(newSlot, _uiState.value.weatherProvider)
            _uiState.update { state ->
                state.copy(weatherBySlot = state.weatherBySlot + (slotIndex to w))
            }
        }
    }

    fun savePowerwallConfig(config: PowerwallConfig) {
        val prev = _uiState.value.powerwallConfig
        if (prev.gatewayHost != config.gatewayHost || prev.gatewayPassword != config.gatewayPassword) {
            prefs.cachedGatewayToken = ""
        }
        prefs.savePowerwallConfig(config)
        _uiState.update { it.copy(powerwallConfig = config, powerwallTestMessage = null) }
        refreshPowerwallNow()
    }

    fun testPowerwallConfig(config: PowerwallConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingPowerwall = true, powerwallTestMessage = null) }
            prefs.cachedGatewayToken = ""
            val result = powerwallClient.fetchStats(config)
            val msg = if (result.errorMessage != null) {
                "Connection failed: ${result.errorMessage}"
            } else {
                "Connected (${result.sourceLabel}): ${result.batteryPercent.toInt()}% SoC, Load ${PowerwallClient.formatKw(result.houseLoadKw)}"
            }
            _uiState.update {
                it.copy(
                    isTestingPowerwall = false,
                    powerwallTestMessage = msg,
                    powerwallStats = if (result.errorMessage == null) result else it.powerwallStats
                )
            }
        }
    }

    companion object {
        private const val WEATHER_REFRESH_MS = 10 * 60 * 1000L
        private const val POWERWALL_REFRESH_MS = 4000L
    }
}
