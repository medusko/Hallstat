package com.medusko.hallstat

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.ui.HallstatScreen
import com.medusko.hallstat.ui.HallstatViewModel
import com.medusko.hallstat.ui.MapTileBitmapCache
import com.medusko.hallstat.ui.components.AboutHallstatDialog
import com.medusko.hallstat.ui.components.HallstatSettingsDialog
import com.medusko.hallstat.ui.components.LocationHazardsDialog
import com.medusko.hallstat.ui.theme.FeelsLikeTheme
import com.medusko.hallstat.ui.theme.HallstatTheme
import com.medusko.hallstat.ui.theme.rememberAnimatedFeelsLikePalette

class MainActivity : ComponentActivity() {

    private val viewModel: HallstatViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionUpdated(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableImmersiveKioskBars()

        val hasLocPerm = hasLocationPermission()
        viewModel.initialize(hasLocPerm)
        if (!viewModel.uiState.value.hideCurrentLocation && !hasLocPerm) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            val config = LocalConfiguration.current
            val isPortraitScreen = config.orientation == Configuration.ORIENTATION_PORTRAIT

            LaunchedEffect(state.isPortraitMode) {
                requestedOrientation = if (state.isPortraitMode) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }

            val systemDark = isSystemInDarkTheme()
            val targetFeelsLike = if (state.themeMode == ThemeMode.FEELS_LIKE) {
                FeelsLikeTheme.paletteForWeather(state.activeWeather)
            } else {
                null
            }
            val animatedFeelsLike = targetFeelsLike?.let { rememberAnimatedFeelsLikePalette(it) }
            val isPureBlack = state.themeMode == ThemeMode.BLACK
            val isDark = when (state.themeMode) {
                ThemeMode.DARK, ThemeMode.BLACK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.FEELS_LIKE -> animatedFeelsLike?.isDark ?: false
                ThemeMode.SYSTEM -> systemDark
            }

            HallstatTheme(
                darkTheme = isDark,
                pureBlack = isPureBlack,
                feelsLikePalette = animatedFeelsLike,
                appFont = state.appFont
            ) {
                HallstatScreen(
                    state = state,
                    isDarkTheme = isDark,
                    feelsLikePalette = animatedFeelsLike,
                    isPortraitScreen = isPortraitScreen,
                    onLocationTapped = viewModel::onLocationTapped,
                    onMoveLocation = viewModel::moveLocation,
                    onOpenHazards = viewModel::openHazardsDialog,
                    onUserScrollInteraction = viewModel::recordUserInteractionOnCustomLocation,
                    onToggleUnit = viewModel::toggleTempUnit,
                    onToggleOrientation = viewModel::toggleOrientation,
                    onToggleFullScreen = viewModel::toggleFullScreenMode,
                    onSetDrawerOpen = viewModel::setFullScreenDrawerOpen,
                    onSetLocationsDrawerOpen = viewModel::setLocationsDrawerOpen,
                    onToggleMapClouds = viewModel::toggleMapClouds,
                    onToggleMapWind = viewModel::toggleMapWind,
                    onMapViewportChanged = viewModel::onMapViewportChanged,
                    onResetMapViewport = viewModel::resetMapViewport,
                    onToggleTheme = viewModel::toggleTheme,
                    onRefreshAll = viewModel::refreshAll,
                    onOpenSettings = viewModel::openSettings,
                    onOpenAbout = viewModel::openAbout
                )

                if (state.showSettingsDialog) {
                    HallstatSettingsDialog(
                        state = state,
                        isPortrait = isPortraitScreen,
                        defaultSubnetPrefix = viewModel.defaultSubnetPrefix(),
                        onDismiss = viewModel::dismissSettings,
                        onSearchCities = viewModel::searchCities,
                        onClearSearch = viewModel::clearCitySearch,
                        onAddCity = viewModel::addCustomLocation,
                        onRemoveLocation = viewModel::removeCustomLocation,
                        onMoveLocation = viewModel::moveLocation,
                        onSavePowerwall = viewModel::savePowerwallConfig,
                        onTestPowerwall = viewModel::testPowerwallConfig,
                        onScanLan = viewModel::scanLanForTeslaDevices,
                        onSetWeatherProvider = viewModel::setWeatherProvider,
                        onSetRefreshInterval = viewModel::setRefreshInterval,
                        onSetMetricToggles = viewModel::setMetricToggles,
                        onSetTempUnit = viewModel::setTempUnit,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetPortraitMode = viewModel::setPortraitMode,
                        onSetFullScreenMode = viewModel::setFullScreenMode,
                        onSetUse24HourTime = viewModel::setUse24HourTime,
                        onSetHideCurrentLocation = viewModel::setHideCurrentLocation,
                        onSetFontScalePercent = viewModel::setFontScalePercent,
                        onSetAppFont = viewModel::setAppFont,
                        onSetIdleReturnSeconds = viewModel::setIdleReturnSeconds,
                        onSetAllowIpFallback = viewModel::setAllowIpLocationFallback,
                        onSetApproximateLocationPrivacy = viewModel::setApproximateLocationPrivacy,
                        onSetShowPrecipitationMap = viewModel::setShowPrecipitationMap,
                        onSetShowMapClouds = viewModel::setShowMapClouds,
                        onSetShowMapWind = viewModel::setShowMapWind,
                        onSetShowRadarLoop = viewModel::setShowRadarLoop,
                        onSetLeaveMapZoomedIn = viewModel::setLeaveMapZoomedIn,
                        onClearCredentials = viewModel::clearSavedPowerwallCredentials
                    )
                }

                if (state.showHazardsDialog) {
                    val activeLoc = state.activeLocation
                    if (activeLoc != null) {
                        LocationHazardsDialog(
                            location = activeLoc,
                            weather = state.activeWeather,
                            isDarkTheme = isDark,
                            onDismiss = viewModel::dismissHazardsDialog
                        )
                    }
                }

                if (state.showAboutDialog) {
                    AboutHallstatDialog(
                        isPortrait = isPortraitScreen,
                        weatherProvider = state.weatherProvider,
                        locationsCount = state.locations.size,
                        powerwallMode = state.powerwallConfig.mode,
                        onDismiss = viewModel::dismissAbout
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        trimMapCaches(level)
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        trimMapCaches(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    /** Releases decoded map bitmaps and downloaded tile bytes when the system asks for memory. */
    private fun trimMapCaches(level: Int) {
        MapTileBitmapCache.trimMemory(level)
        viewModel.onTrimMemory(level)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveKioskBars()
        }
    }

    private fun enableImmersiveKioskBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
}
