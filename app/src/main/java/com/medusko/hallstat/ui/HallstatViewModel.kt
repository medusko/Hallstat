package com.medusko.hallstat.ui

import android.app.Application
import android.content.res.Configuration
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.medusko.hallstat.data.HallstatPreferences
import com.medusko.hallstat.data.PowerwallClient
import com.medusko.hallstat.data.TeslaLanScanner
import com.medusko.hallstat.data.WeatherRepository
import com.medusko.hallstat.model.AppFont
import com.medusko.hallstat.model.DiscoveredTeslaDevice
import com.medusko.hallstat.model.GeocodedCity
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.HallstatPrivacy
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.LocationWeather
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.PrecipitationMapData
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WallConnectorStats
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherMetricToggles
import com.medusko.hallstat.ui.theme.FeelsLikeTheme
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
    val weatherById: Map<String, LocationWeather> = emptyMap(),
    val selectedLocationId: String = HallstatDefaults.CURRENT_LOCATION_ID,
    val idleSecondsRemaining: Int = 0,
    val idleReturnConfiguredSeconds: Int = HallstatPreferences.DEFAULT_IDLE_RETURN_SECONDS,
    val isRefreshing: Boolean = false,
    val powerwallStats: PowerwallStats = PowerwallClient.buildDemoStats(),
    val wallConnectorStats: WallConnectorStats = WallConnectorStats(),
    val powerwallConfig: PowerwallConfig = PowerwallConfig(),
    val isTestingPowerwall: Boolean = false,
    val powerwallTestMessage: String? = null,
    val isScanningLan: Boolean = false,
    val lanScanMessage: String? = null,
    val discoveredDevices: List<DiscoveredTeslaDevice> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    val isPortraitMode: Boolean = false,
    val isFullScreenMode: Boolean = false,
    val use24HourTime: Boolean = false,
    val hideCurrentLocation: Boolean = false,
    val fontScalePercent: Int = 100,
    val appFont: AppFont = AppFont.SANS,
    val showFullScreenDrawer: Boolean = false,
    val showLocationsDrawer: Boolean = false,
    val showPrecipitationMap: Boolean = true,
    val showMapClouds: Boolean = true,
    val showMapWind: Boolean = false,
    val showRadarLoop: Boolean = true,
    val leaveMapZoomedIn: Boolean = true,
    val mapCenterLat: Double? = null,
    val mapCenterLon: Double? = null,
    val mapZoom: Double = HallstatDefaults.DEFAULT_MAP_ZOOM,
    val activeMapData: PrecipitationMapData? = null,
    val isLoadingMap: Boolean = false,
    val showHazardsDialog: Boolean = false,
    val refreshInterval: RefreshInterval = RefreshInterval.ONE_MINUTE,
    val metricToggles: WeatherMetricToggles = WeatherMetricToggles(),
    val allowIpLocationFallback: Boolean = false,
    val approximateLocationPrivacy: Boolean = true,
    val weatherProvider: WeatherFeedProvider = WeatherFeedProvider.OPEN_METEO,
    val citySearchResults: List<GeocodedCity> = emptyList(),
    val isSearchingCities: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val settingsInitialTab: Int = 0,
    val showAboutDialog: Boolean = false
) {
    val activeLocation: LocationSlot?
        get() = locations.firstOrNull { it.id == selectedLocationId } ?: locations.firstOrNull()

    val activeWeather: LocationWeather?
        get() = weatherById[selectedLocationId] ?: weatherById[HallstatDefaults.CURRENT_LOCATION_ID]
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
            isPortraitMode = prefs.isPortraitMode,
            isFullScreenMode = prefs.isFullScreenMode,
            use24HourTime = prefs.use24HourTime,
            hideCurrentLocation = prefs.hideCurrentLocation,
            fontScalePercent = prefs.fontScalePercent,
            appFont = prefs.appFont,
            refreshInterval = prefs.refreshInterval,
            metricToggles = prefs.metricToggles,
            allowIpLocationFallback = prefs.allowIpLocationFallback,
            approximateLocationPrivacy = prefs.approximateLocationPrivacy,
            showPrecipitationMap = prefs.showPrecipitationMap,
            showMapClouds = prefs.showMapClouds,
            showMapWind = prefs.showMapWind,
            showRadarLoop = prefs.showRadarLoop,
            leaveMapZoomedIn = prefs.leaveMapZoomedIn,
            mapZoom = if (prefs.leaveMapZoomedIn) prefs.savedMapZoom else HallstatDefaults.DEFAULT_MAP_ZOOM,
            weatherProvider = prefs.weatherFeedProvider
        )
    )
    val uiState: StateFlow<HallstatUiState> = _uiState.asStateFlow()

    private var hasLocationPermission = false
    private var pollingJob: Job? = null
    private var idleTimerJob: Job? = null
    private var citySearchJob: Job? = null
    private var initialized = false
    private var isForeground = true
    private var lastRefreshCompletedMs = 0L
    private var lastWeatherRefreshMs = 0L
    private var refreshJob: Job? = null
    private var mapJob: Job? = null
    private var mapGestureDebounceJob: Job? = null
    private var mapZoomIdleJob: Job? = null

    /**
     * Records the permission state. Polling is started by [onAppForegrounded] (called from onStart,
     * which always follows onCreate), so we never launch two overlapping refreshes at startup.
     */
    fun initialize(locationPermissionGranted: Boolean) {
        hasLocationPermission = locationPermissionGranted
        initialized = true
    }

    fun onAppForegrounded() {
        isForeground = true
        if (!initialized) return
        val intervalMs = _uiState.value.refreshInterval.intervalMs
        val elapsed = System.currentTimeMillis() - lastRefreshCompletedMs
        val initialDelay = if (lastRefreshCompletedMs > 0L && elapsed in 0 until intervalMs) {
            intervalMs - elapsed
        } else {
            0L
        }
        restartUnifiedPollingLoop(initialDelayMs = initialDelay)
    }

    /** Forwarded from Activity.onTrimMemory so downloaded tile bytes are released under pressure. */
    fun onTrimMemory(level: Int) {
        weatherRepo.trimMemory(level)
    }

    fun onAppBackgrounded() {
        isForeground = false
        pollingJob?.cancel()
        pollingJob = null
        idleTimerJob?.cancel()
        idleTimerJob = null
        mapZoomIdleJob?.cancel()
        mapZoomIdleJob = null
    }

    fun onLocationPermissionUpdated(granted: Boolean) {
        if (hasLocationPermission != granted) {
            hasLocationPermission = granted
            if (!_uiState.value.hideCurrentLocation) {
                refreshAllWeather()
            }
        }
    }

    private fun restartUnifiedPollingLoop(initialDelayMs: Long = 0L) {
        pollingJob?.cancel()
        if (!isForeground) return
        pollingJob = viewModelScope.launch {
            if (initialDelayMs > 0L) {
                delay(initialDelayMs)
            }
            while (isActive && isForeground) {
                refreshAllInternal(forceWeather = false)
                delay(_uiState.value.refreshInterval.intervalMs)
            }
        }
    }

    fun refreshAll() {
        // Manual refresh: ignore taps while a refresh is already in flight
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshAllInternal(forceWeather = true)
        }
    }

    /**
     * Energy telemetry follows the user's refresh interval. Weather, AQI, and alerts change far
     * more slowly upstream, so they refresh at most every [WEATHER_MIN_REFRESH_MS] unless forced.
     * This cuts third-party requests (and the location data they carry) by up to 10x on the
     * default 1 minute interval.
     */
    private suspend fun refreshAllInternal(forceWeather: Boolean) {
        val now = System.currentTimeMillis()
        val weatherDue = forceWeather || lastWeatherRefreshMs == 0L ||
            now - lastWeatherRefreshMs >= WEATHER_MIN_REFRESH_MS
        _uiState.update { it.copy(isRefreshing = true) }
        coroutineScope {
            val weatherTask = if (weatherDue) async { refreshWeatherInternal() } else null
            val energyTask = async { refreshEnergyInternal() }
            weatherTask?.await()
            energyTask.await()
        }
        lastRefreshCompletedMs = System.currentTimeMillis()
        _uiState.update { it.copy(isRefreshing = false) }
    }

    fun refreshAllWeather() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            refreshWeatherInternal()
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun refreshWeatherInternal() {
        val currentState = _uiState.value
        val approxPrivacy = currentState.approximateLocationPrivacy
        val updatedLocations = if (!currentState.hideCurrentLocation) {
            val currentBefore = currentState.locations.firstOrNull { it.isCurrentLocation }
            val resolvedCurrent = weatherRepo.resolveCurrentLocation(
                hasLocationPermission = hasLocationPermission,
                allowIpFallback = currentState.allowIpLocationFallback,
                approximatePrivacy = approxPrivacy,
                previousFallback = currentBefore
            )
            val customs = currentState.locations.filterNot { it.isCurrentLocation }.take(HallstatDefaults.MAX_VISIBLE_SLOTS - 1)
            listOf(resolvedCurrent) + customs
        } else {
            currentState.locations.filterNot { it.isCurrentLocation }.take(HallstatDefaults.MAX_VISIBLE_SLOTS)
        }
        if (updatedLocations != currentState.locations) {
            prefs.saveLocationsOrder(updatedLocations)
        }
        _uiState.update { state ->
            val validSelected = if (updatedLocations.any { it.id == state.selectedLocationId }) {
                state.selectedLocationId
            } else {
                updatedLocations.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
            }
            state.copy(locations = updatedLocations, selectedLocationId = validSelected)
        }

        val provider = _uiState.value.weatherProvider
        // Deduplicate fetches when two slots map to the same rounded coordinate grid cell
        val groupsByGrid = updatedLocations.groupBy {
            HallstatPrivacy.gridKey(it.latitude, it.longitude, approxPrivacy)
        }
        val weatherByGrid = coroutineScope {
            groupsByGrid.map { (gridKey, slots) ->
                async {
                    gridKey to weatherRepo.fetchWeather(slots.first(), provider, approxPrivacy)
                }
            }.awaitAll().toMap()
        }
        val fetched = mutableMapOf<String, LocationWeather>()
        groupsByGrid.forEach { (gridKey, slots) ->
            val baseWeather = weatherByGrid[gridKey] ?: return@forEach
            slots.forEach { slot ->
                fetched[slot.id] = if (baseWeather.locationId == slot.id) {
                    baseWeather
                } else {
                    baseWeather.copy(
                        locationId = slot.id,
                        hazards = baseWeather.hazards.map { h ->
                            if (h.id.contains(baseWeather.locationId)) {
                                h.copy(id = h.id.replace(baseWeather.locationId, slot.id))
                            } else {
                                h
                            }
                        }
                    )
                }
            }
        }
        lastWeatherRefreshMs = System.currentTimeMillis()
        _uiState.update { state ->
            // Keep the last good reading when a refresh fails instead of showing placeholder values
            val merged = fetched.mapValues { (id, fresh) ->
                val previous = state.weatherById[id]
                if (fresh.isError && previous != null && !previous.isError) previous else fresh
            }
            state.copy(weatherById = state.weatherById + merged)
        }
        refreshActivePrecipitationMap(force = false)
    }

    private fun isEffectiveDarkTheme(mode: ThemeMode): Boolean {
        return when (mode) {
            ThemeMode.DARK, ThemeMode.BLACK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.FEELS_LIKE -> FeelsLikeTheme.isDarkForWeather(_uiState.value.activeWeather)
            ThemeMode.SYSTEM -> {
                val uiMode = getApplication<Application>().resources.configuration.uiMode
                (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun refreshActivePrecipitationMap(force: Boolean, debounceMs: Long = 0L) {
        mapJob?.cancel()
        val state = _uiState.value
        val slot = state.activeLocation
        val weather = state.activeWeather
        if (slot == null || weather == null || !state.showPrecipitationMap) {
            _uiState.update { it.copy(activeMapData = null, isLoadingMap = false) }
            return
        }
        val wantDark = isEffectiveDarkTheme(state.themeMode)
        val approx = state.approximateLocationPrivacy
        val cLat = state.mapCenterLat
        val cLon = state.mapCenterLon
        val z = state.mapZoom
        val loopEnabled = state.showRadarLoop
        mapJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isLoadingMap = it.activeMapData == null) }
            val mapData = weatherRepo.fetchPrecipitationMapData(
                slot = slot,
                isDarkStyle = wantDark,
                approximatePrivacy = approx,
                force = force,
                centerLatOverride = cLat,
                centerLonOverride = cLon,
                displayZoom = z,
                preloadRadarLoop = loopEnabled,
                activeWeather = weather
            )
            val latestSlot = _uiState.value.activeLocation
            if (latestSlot?.id == slot.id) {
                _uiState.update { it.copy(activeMapData = mapData, isLoadingMap = false) }
            }
        }
    }

    fun onMapViewportChanged(newLat: Double, newLon: Double, newZoom: Double) {
        val clampedLat = newLat.coerceIn(-82.0, 82.0)
        val wrappedLon = (((newLon + 180.0) % 360.0) + 360.0) % 360.0 - 180.0
        val clampedZoom = newZoom.coerceIn(4.0, 10.0)
        val keepZoom = _uiState.value.leaveMapZoomedIn
        if (keepZoom) {
            prefs.savedMapZoom = clampedZoom
        }
        _uiState.update {
            it.copy(
                mapCenterLat = clampedLat,
                mapCenterLon = wrappedLon,
                mapZoom = clampedZoom
            )
        }
        mapGestureDebounceJob?.cancel()
        mapGestureDebounceJob = viewModelScope.launch {
            delay(280L)
            refreshActivePrecipitationMap(force = false)
        }
        mapZoomIdleJob?.cancel()
        if (!keepZoom) {
            val timeoutSec = _uiState.value.idleReturnConfiguredSeconds.let { if (it > 0) it else HallstatPreferences.DEFAULT_IDLE_RETURN_SECONDS }
            mapZoomIdleJob = viewModelScope.launch {
                delay(timeoutSec * 1000L)
                if (isActive && !_uiState.value.leaveMapZoomedIn) {
                    _uiState.update {
                        it.copy(
                            mapCenterLat = null,
                            mapCenterLon = null,
                            mapZoom = HallstatDefaults.DEFAULT_MAP_ZOOM
                        )
                    }
                    refreshActivePrecipitationMap(force = false)
                }
            }
        }
    }

    fun resetMapViewport(resetZoom: Boolean = true) {
        mapZoomIdleJob?.cancel()
        if (resetZoom && _uiState.value.leaveMapZoomedIn) {
            prefs.savedMapZoom = HallstatDefaults.DEFAULT_MAP_ZOOM
        }
        _uiState.update {
            it.copy(
                mapCenterLat = null,
                mapCenterLon = null,
                mapZoom = if (resetZoom) HallstatDefaults.DEFAULT_MAP_ZOOM else it.mapZoom
            )
        }
        refreshActivePrecipitationMap(force = false)
    }

    fun refreshEnergyNow() {
        viewModelScope.launch {
            refreshEnergyInternal()
        }
    }

    private suspend fun refreshEnergyInternal() {
        val config = _uiState.value.powerwallConfig
        coroutineScope {
            val pwTask = async { powerwallClient.fetchStats(config) }
            val wcTask = async { powerwallClient.fetchWallConnectorStats(config) }
            val pwStats = pwTask.await()
            val wcStats = wcTask.await()
            _uiState.update {
                it.copy(powerwallStats = pwStats, wallConnectorStats = wcStats)
            }
        }
    }

    fun onLocationTapped(locationId: String) {
        if (locationId == _uiState.value.selectedLocationId) {
            _uiState.update { it.copy(showLocationsDrawer = false, showHazardsDialog = true) }
            return
        }
        _uiState.update { it.copy(showLocationsDrawer = false) }
        selectLocation(locationId)
    }

    fun selectLocation(locationId: String) {
        mapZoomIdleJob?.cancel()
        val prevId = _uiState.value.selectedLocationId
        _uiState.update {
            it.copy(
                selectedLocationId = locationId,
                mapCenterLat = null,
                mapCenterLon = null,
                mapZoom = if (it.leaveMapZoomedIn) it.mapZoom else HallstatDefaults.DEFAULT_MAP_ZOOM,
                activeMapData = if (locationId != prevId) null else it.activeMapData
            )
        }
        val homeId = _uiState.value.locations.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
        if (locationId == homeId) {
            cancelIdleTimer()
        } else {
            resetIdleTimer()
        }
        refreshActivePrecipitationMap(force = false)
    }

    fun setLocationsDrawerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                showLocationsDrawer = open,
                showFullScreenDrawer = if (open) false else it.showFullScreenDrawer
            )
        }
    }

    fun toggleLocationsDrawer() {
        setLocationsDrawerOpen(!_uiState.value.showLocationsDrawer)
    }

    fun openHazardsDialog() {
        _uiState.update { it.copy(showHazardsDialog = true) }
    }

    fun dismissHazardsDialog() {
        _uiState.update { it.copy(showHazardsDialog = false) }
    }

    fun toggleFullScreenMode() {
        setFullScreenMode(!_uiState.value.isFullScreenMode)
    }

    fun setFullScreenMode(enabled: Boolean) {
        prefs.isFullScreenMode = enabled
        _uiState.update {
            it.copy(
                isFullScreenMode = enabled,
                showFullScreenDrawer = if (!enabled) false else it.showFullScreenDrawer
            )
        }
    }

    fun setFullScreenDrawerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                showFullScreenDrawer = open,
                showLocationsDrawer = if (open) false else it.showLocationsDrawer
            )
        }
    }

    fun moveLocation(fromIndex: Int, toIndex: Int) {
        val current = _uiState.value.locations.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        if (current[fromIndex].isCurrentLocation) return
        val hasPinnedCurrent = current.firstOrNull()?.isCurrentLocation == true
        val minTarget = if (hasPinnedCurrent) 1 else 0
        val clampedTo = toIndex.coerceIn(minTarget, current.lastIndex)
        if (clampedTo == fromIndex) return
        val item = current.removeAt(fromIndex)
        current.add(clampedTo, item)
        val normalized = if (hasPinnedCurrent) {
            val currentSlot = current.firstOrNull { it.isCurrentLocation }
            val customs = current.filterNot { it.isCurrentLocation }
            if (currentSlot != null) listOf(currentSlot) + customs else customs
        } else {
            current
        }
        prefs.saveLocationsOrder(normalized)
        _uiState.update { it.copy(locations = normalized) }
    }

    fun recordUserInteractionOnCustomLocation() {
        val homeId = _uiState.value.locations.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
        if (_uiState.value.selectedLocationId != homeId) {
            resetIdleTimer()
        }
    }

    private fun resetIdleTimer() {
        idleTimerJob?.cancel()
        val configured = _uiState.value.idleReturnConfiguredSeconds
        val homeId = _uiState.value.locations.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
        if (configured <= 0 || _uiState.value.selectedLocationId == homeId) {
            _uiState.update { it.copy(idleSecondsRemaining = 0) }
            return
        }
        // A single delay instead of a 1 Hz countdown: the countdown value is not rendered, and
        // publishing it every second forced a full-screen recomposition for the whole idle window.
        _uiState.update { it.copy(idleSecondsRemaining = configured) }
        idleTimerJob = viewModelScope.launch {
            delay(configured * 1000L)
            val latestHomeId = _uiState.value.locations.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
            if (isActive && _uiState.value.selectedLocationId != latestHomeId) {
                _uiState.update {
                    it.copy(
                        selectedLocationId = latestHomeId,
                        idleSecondsRemaining = 0,
                        mapCenterLat = null,
                        mapCenterLon = null,
                        mapZoom = if (it.leaveMapZoomedIn) it.mapZoom else HallstatDefaults.DEFAULT_MAP_ZOOM,
                        activeMapData = null
                    )
                }
                refreshActivePrecipitationMap(force = false)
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
        val next = when (_uiState.value.themeMode) {
            ThemeMode.DARK -> ThemeMode.BLACK
            ThemeMode.BLACK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.FEELS_LIKE
            ThemeMode.FEELS_LIKE -> ThemeMode.DARK
            ThemeMode.SYSTEM -> ThemeMode.FEELS_LIKE
        }
        prefs.themeMode = next
        _uiState.update { it.copy(themeMode = next) }
        refreshActivePrecipitationMap(force = false)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
        refreshActivePrecipitationMap(force = false)
    }

    fun toggleOrientation() {
        setPortraitMode(!_uiState.value.isPortraitMode)
    }

    fun setPortraitMode(portrait: Boolean) {
        prefs.isPortraitMode = portrait
        _uiState.update { it.copy(isPortraitMode = portrait) }
    }

    fun setUse24HourTime(enabled: Boolean) {
        prefs.use24HourTime = enabled
        _uiState.update { it.copy(use24HourTime = enabled) }
    }

    fun setFontScalePercent(percent: Int) {
        val snapped = HallstatPreferences.snapFontScale(percent)
        prefs.fontScalePercent = snapped
        _uiState.update { it.copy(fontScalePercent = snapped) }
    }

    fun setAppFont(font: AppFont) {
        prefs.appFont = font
        _uiState.update { it.copy(appFont = font) }
    }

    fun setHideCurrentLocation(hide: Boolean) {
        prefs.hideCurrentLocation = hide
        val existing = _uiState.value.locations
        val customs = existing.filterNot { it.isCurrentLocation }
        val updated = if (hide) {
            if (customs.isNotEmpty()) {
                customs.take(HallstatDefaults.MAX_VISIBLE_SLOTS)
            } else {
                HallstatDefaults.defaultLocations.filterNot { it.isCurrentLocation }.take(HallstatDefaults.MAX_VISIBLE_SLOTS)
            }
        } else {
            val currentSlot = existing.firstOrNull { it.isCurrentLocation } ?: HallstatDefaults.defaultLocations.first()
            listOf(currentSlot) + customs.take(HallstatDefaults.MAX_VISIBLE_SLOTS - 1)
        }
        prefs.saveLocationsOrder(updated)
        val nextSelected = if (updated.any { it.id == _uiState.value.selectedLocationId }) {
            _uiState.value.selectedLocationId
        } else {
            updated.firstOrNull()?.id ?: HallstatDefaults.CURRENT_LOCATION_ID
        }
        _uiState.update {
            it.copy(
                hideCurrentLocation = hide,
                locations = updated,
                selectedLocationId = nextSelected
            )
        }
        if (!hide) {
            refreshAllWeather()
        }
    }

    fun setRefreshInterval(interval: RefreshInterval) {
        prefs.refreshInterval = interval
        _uiState.update { it.copy(refreshInterval = interval) }
        restartUnifiedPollingLoop()
    }

    fun setMetricToggles(toggles: WeatherMetricToggles) {
        prefs.metricToggles = toggles
        _uiState.update { it.copy(metricToggles = toggles) }
    }

    fun setShowPrecipitationMap(enabled: Boolean) {
        prefs.showPrecipitationMap = enabled
        _uiState.update { it.copy(showPrecipitationMap = enabled) }
        refreshActivePrecipitationMap(force = false)
    }

    fun setShowMapClouds(enabled: Boolean) {
        prefs.showMapClouds = enabled
        _uiState.update { it.copy(showMapClouds = enabled) }
    }

    fun toggleMapClouds() {
        setShowMapClouds(!_uiState.value.showMapClouds)
    }

    fun setShowMapWind(enabled: Boolean) {
        prefs.showMapWind = enabled
        _uiState.update { it.copy(showMapWind = enabled) }
    }

    fun toggleMapWind() {
        setShowMapWind(!_uiState.value.showMapWind)
    }

    fun setShowRadarLoop(enabled: Boolean) {
        prefs.showRadarLoop = enabled
        _uiState.update { it.copy(showRadarLoop = enabled) }
        if (enabled) {
            refreshActivePrecipitationMap(force = false)
        }
    }

    fun setLeaveMapZoomedIn(enabled: Boolean) {
        mapZoomIdleJob?.cancel()
        prefs.leaveMapZoomedIn = enabled
        if (enabled) {
            prefs.savedMapZoom = _uiState.value.mapZoom
            _uiState.update { it.copy(leaveMapZoomedIn = true) }
        } else {
            prefs.savedMapZoom = HallstatDefaults.DEFAULT_MAP_ZOOM
            _uiState.update {
                it.copy(
                    leaveMapZoomedIn = false,
                    mapCenterLat = null,
                    mapCenterLon = null,
                    mapZoom = HallstatDefaults.DEFAULT_MAP_ZOOM
                 )
            }
            refreshActivePrecipitationMap(force = false)
        }
    }

    fun setAllowIpLocationFallback(allow: Boolean) {
        prefs.allowIpLocationFallback = allow
        _uiState.update { it.copy(allowIpLocationFallback = allow) }
        refreshAllWeather()
    }

    fun setApproximateLocationPrivacy(enabled: Boolean) {
        prefs.approximateLocationPrivacy = enabled
        _uiState.update { it.copy(approximateLocationPrivacy = enabled) }
        refreshAllWeather()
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
        if (_uiState.value.selectedLocationId != HallstatDefaults.CURRENT_LOCATION_ID) {
            resetIdleTimer()
        }
    }

    fun openSettings(initialTab: Int = 0) {
        _uiState.update {
            it.copy(
                showSettingsDialog = true,
                settingsInitialTab = initialTab,
                powerwallTestMessage = null,
                lanScanMessage = null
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
                powerwallTestMessage = null,
                lanScanMessage = null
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

    fun addCustomLocation(city: GeocodedCity) {
        val existing = _uiState.value.locations
        if (existing.size >= HallstatDefaults.MAX_VISIBLE_SLOTS) return
        val newId = "custom_${System.currentTimeMillis()}"
        val newSlot = LocationSlot(
            id = newId,
            isCurrentLocation = false,
            name = city.name,
            region = city.displaySubtitle,
            latitude = city.latitude,
            longitude = city.longitude
        )
        val updated = existing + newSlot
        prefs.saveLocationsOrder(updated)
        _uiState.update {
            it.copy(
                locations = updated,
                citySearchResults = emptyList(),
                isSearchingCities = false
            )
        }
        viewModelScope.launch {
            val w = weatherRepo.fetchWeather(newSlot, _uiState.value.weatherProvider, _uiState.value.approximateLocationPrivacy)
            _uiState.update { state ->
                state.copy(weatherById = state.weatherById + (newId to w))
            }
        }
    }

    fun removeCustomLocation(locationId: String) {
        val existing = _uiState.value.locations
        val target = existing.firstOrNull { it.id == locationId } ?: return
        if (target.isCurrentLocation) return
        val updated = existing.filterNot { it.id == locationId }
        if (updated.isEmpty()) return
        prefs.saveLocationsOrder(updated)
        val nextSelected = if (_uiState.value.selectedLocationId == locationId) {
            updated.first().id
        } else {
            _uiState.value.selectedLocationId
        }
        _uiState.update {
            it.copy(
                locations = updated,
                selectedLocationId = nextSelected,
                weatherById = it.weatherById - locationId
            )
        }
        if (nextSelected == updated.first().id) {
            cancelIdleTimer()
        }
    }

    fun updateCustomLocation(locationId: String, city: GeocodedCity) {
        if (locationId == HallstatDefaults.CURRENT_LOCATION_ID) return
        val updated = _uiState.value.locations.map { slot ->
            if (slot.id == locationId) {
                slot.copy(
                    name = city.name,
                    region = city.displaySubtitle,
                    latitude = city.latitude,
                    longitude = city.longitude
                )
            } else {
                slot
            }
        }
        prefs.saveLocationsOrder(updated)
        _uiState.update {
            it.copy(
                locations = updated,
                citySearchResults = emptyList(),
                isSearchingCities = false
            )
        }
        val target = updated.firstOrNull { it.id == locationId } ?: return
        viewModelScope.launch {
            val w = weatherRepo.fetchWeather(target, _uiState.value.weatherProvider, _uiState.value.approximateLocationPrivacy)
            _uiState.update { state ->
                state.copy(weatherById = state.weatherById + (locationId to w))
            }
        }
    }

    fun savePowerwallConfig(config: PowerwallConfig) {
        val prev = _uiState.value.powerwallConfig
        // TLS pins are stored per host, so switching hosts never needs to discard an existing pin
        if (prev.gatewayHost != config.gatewayHost || prev.gatewayPassword != config.gatewayPassword ||
            prev.proxyBaseUrl != config.proxyBaseUrl || prev.mode != config.mode ||
            prev.companionApiToken != config.companionApiToken
        ) {
            prefs.clearGatewayToken()
            powerwallClient.resetSessionState()
        }
        prefs.savePowerwallConfig(config)
        _uiState.update { it.copy(powerwallConfig = config, powerwallTestMessage = null) }
        refreshEnergyNow()
    }

    fun clearSavedPowerwallCredentials() {
        prefs.clearPowerwallCredentials()
        powerwallClient.resetSessionState()
        val resetConfig = prefs.loadPowerwallConfig()
        _uiState.update {
            it.copy(
                powerwallConfig = resetConfig,
                powerwallTestMessage = "Saved password, token, and TLS certificate pin cleared."
            )
        }
        refreshEnergyNow()
    }

    fun testPowerwallConfig(config: PowerwallConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingPowerwall = true, powerwallTestMessage = null) }
            prefs.clearGatewayToken()
            powerwallClient.resetSessionState()
            val (pw, wc) = coroutineScope {
                val pwTask = async { powerwallClient.fetchStats(config) }
                val wcTask = async { powerwallClient.fetchWallConnectorStats(config) }
                pwTask.await() to wcTask.await()
            }
            val pwMsg = if (pw.errorMessage != null) {
                "Powerwall failed: ${pw.errorMessage}"
            } else {
                "Powerwall OK (${pw.sourceLabel}): ${pw.batteryPercent.toInt()}% SoC"
            }
            val wcMsg = if (!config.showWallCharger) {
                "Wall Connector hidden"
            } else if (wc.isReachable) {
                "Wall Connector OK (${wc.host}): ${wc.statusLabel}"
            } else {
                "Wall Connector unreachable (${wc.host})"
            }
            _uiState.update {
                it.copy(
                    isTestingPowerwall = false,
                    powerwallTestMessage = "$pwMsg | $wcMsg",
                    powerwallStats = if (pw.errorMessage == null) pw else it.powerwallStats,
                    wallConnectorStats = wc
                )
            }
        }
    }

    companion object {
        private const val WEATHER_MIN_REFRESH_MS = 10L * 60L * 1000L
    }

    fun defaultSubnetPrefix(): String {
        return TeslaLanScanner.detectDefaultSubnetPrefix(_uiState.value.powerwallConfig.gatewayHost)
    }

    fun scanLanForTeslaDevices(subnetPrefix: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningLan = true,
                    lanScanMessage = "Scanning $subnetPrefix.1 to $subnetPrefix.254...",
                    discoveredDevices = emptyList()
                )
            }
            val devices = TeslaLanScanner.scanSubnet(subnetPrefix)
            val msg = if (devices.isEmpty()) {
                "No Tesla devices responded on $subnetPrefix.0/24."
            } else {
                "Found ${devices.size} Tesla device${if (devices.size == 1) "" else "s"} on $subnetPrefix.0/24. Tap to apply."
            }
            _uiState.update {
                it.copy(
                    isScanningLan = false,
                    lanScanMessage = msg,
                    discoveredDevices = devices
                )
            }
        }
    }
}
