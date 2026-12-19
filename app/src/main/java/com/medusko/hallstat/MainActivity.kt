package com.medusko.hallstat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.ui.HallstatScreen
import com.medusko.hallstat.ui.HallstatViewModel
import com.medusko.hallstat.ui.components.AboutHallstatDialog
import com.medusko.hallstat.ui.components.HallstatSettingsDialog
import com.medusko.hallstat.ui.theme.HallstatTheme

class MainActivity : ComponentActivity() {

    private val viewModel: HallstatViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionUpdated(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Hallway kiosk display: keep screen awake and enable immersive bars
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableImmersiveKioskBars()

        val hasLocPerm = hasLocationPermission()
        viewModel.initialize(hasLocPerm)
        if (!hasLocPerm) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            HallstatTheme(darkTheme = isDark) {
                HallstatScreen(
                    state = state,
                    isDarkTheme = isDark,
                    onSelectLocation = viewModel::selectLocation,
                    onUserScrollInteraction = viewModel::recordUserInteractionOnCustomLocation,
                    onToggleUnit = viewModel::toggleTempUnit,
                    onToggleTheme = viewModel::toggleTheme,
                    onRefreshAll = {
                        viewModel.refreshAllWeather()
                        viewModel.refreshPowerwallNow()
                    },
                    onOpenSettings = viewModel::openSettings,
                    onOpenAbout = viewModel::openAbout
                )

                if (state.showSettingsDialog) {
                    HallstatSettingsDialog(
                        state = state,
                        onDismiss = viewModel::dismissSettings,
                        onSearchCities = viewModel::searchCities,
                        onClearSearch = viewModel::clearCitySearch,
                        onSelectCityForSlot = viewModel::updateCustomLocation,
                        onSavePowerwall = viewModel::savePowerwallConfig,
                        onTestPowerwall = viewModel::testPowerwallConfig,
                        onSetWeatherProvider = viewModel::setWeatherProvider,
                        onSetTempUnit = viewModel::setTempUnit,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetIdleReturnSeconds = viewModel::setIdleReturnSeconds
                    )
                }

                if (state.showAboutDialog) {
                    AboutHallstatDialog(onDismiss = viewModel::dismissAbout)
                }
            }
        }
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
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }
}
