package com.medusko.hallstat.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.RefreshInterval
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import com.medusko.hallstat.model.WeatherMetricToggles
import org.json.JSONArray
import org.json.JSONObject

class HallstatPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val securePrefs: SharedPreferences? = openEncryptedVault(context)

    @Volatile
    private var volatilePassword: String = ""

    @Volatile
    private var volatileToken: String = ""

    @Volatile
    private var volatileTlsPinHost: String = ""

    @Volatile
    private var volatileTlsPin: String = ""

    init {
        // Delete any legacy plaintext fallback file if it ever existed from an older build
        try {
            context.deleteSharedPreferences(SECURE_FALLBACK_PREFS_NAME)
        } catch (_: Exception) {
        }
    }

    private fun openEncryptedVault(context: Context): SharedPreferences? {
        fun createOnce(): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            createOnce()
        } catch (_: Exception) {
            try {
                context.deleteSharedPreferences(SECURE_PREFS_NAME)
                createOnce()
            } catch (_: Exception) {
                // Keep secrets strictly in volatile RAM rather than writing plaintext XML to disk
                null
            }
        }
    }

    var themeMode: ThemeMode
        get() {
            val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
            return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
        }
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    var tempUnit: TempUnit
        get() {
            val raw = prefs.getString(KEY_TEMP_UNIT, TempUnit.FAHRENHEIT.name)
            return TempUnit.entries.firstOrNull { it.name == raw } ?: TempUnit.FAHRENHEIT
        }
        set(value) {
            prefs.edit().putString(KEY_TEMP_UNIT, value.name).apply()
        }

    var isPortraitMode: Boolean
        get() = prefs.getBoolean(KEY_PORTRAIT_MODE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PORTRAIT_MODE, value).apply()
        }

    var isFullScreenMode: Boolean
        get() = prefs.getBoolean(KEY_FULL_SCREEN_MODE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_FULL_SCREEN_MODE, value).apply()
        }

    var use24HourTime: Boolean
        get() = prefs.getBoolean(KEY_USE_24_HOUR_TIME, false)
        set(value) {
            prefs.edit().putBoolean(KEY_USE_24_HOUR_TIME, value).apply()
        }

    var hideCurrentLocation: Boolean
        get() = prefs.getBoolean(KEY_HIDE_CURRENT_LOCATION, false)
        set(value) {
            prefs.edit().putBoolean(KEY_HIDE_CURRENT_LOCATION, value).apply()
        }

    var fontScalePercent: Int
        get() = snapFontScale(prefs.getInt(KEY_FONT_SCALE_PERCENT, 100))
        set(value) {
            prefs.edit().putInt(KEY_FONT_SCALE_PERCENT, snapFontScale(value)).apply()
        }

    var refreshInterval: RefreshInterval
        get() {
            val raw = prefs.getString(KEY_REFRESH_INTERVAL, RefreshInterval.ONE_MINUTE.name)
            return RefreshInterval.entries.firstOrNull { it.name == raw } ?: RefreshInterval.ONE_MINUTE
        }
        set(value) {
            prefs.edit().putString(KEY_REFRESH_INTERVAL, value.name).apply()
        }

    var weatherFeedProvider: WeatherFeedProvider
        get() {
            val raw = prefs.getString(KEY_WEATHER_PROVIDER, WeatherFeedProvider.OPEN_METEO.name)
            return WeatherFeedProvider.entries.firstOrNull { it.name == raw } ?: WeatherFeedProvider.OPEN_METEO
        }
        set(value) {
            prefs.edit().putString(KEY_WEATHER_PROVIDER, value.name).apply()
        }

    var idleReturnSeconds: Int
        get() = prefs.getInt(KEY_IDLE_RETURN_SECONDS, DEFAULT_IDLE_RETURN_SECONDS)
        set(value) {
            prefs.edit().putInt(KEY_IDLE_RETURN_SECONDS, value.coerceAtLeast(0)).apply()
        }

    var allowIpLocationFallback: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_IP_FALLBACK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ALLOW_IP_FALLBACK, value).apply()
        }

    var approximateLocationPrivacy: Boolean
        get() = prefs.getBoolean(KEY_APPROX_LOCATION_PRIVACY, true)
        set(value) {
            prefs.edit().putBoolean(KEY_APPROX_LOCATION_PRIVACY, value).apply()
        }

    var metricToggles: WeatherMetricToggles
        get() = WeatherMetricToggles(
            showSunrise = prefs.getBoolean(KEY_METRIC_SUNRISE, true),
            showFeelsLike = prefs.getBoolean(KEY_METRIC_FEELS, true),
            showWind = prefs.getBoolean(KEY_METRIC_WIND, true),
            showHumidity = prefs.getBoolean(KEY_METRIC_HUMIDITY, true),
            showUv = prefs.getBoolean(KEY_METRIC_UV, true),
            showSunset = prefs.getBoolean(KEY_METRIC_SUNSET, true)
        )
        set(value) {
            prefs.edit()
                .putBoolean(KEY_METRIC_SUNRISE, value.showSunrise)
                .putBoolean(KEY_METRIC_FEELS, value.showFeelsLike)
                .putBoolean(KEY_METRIC_WIND, value.showWind)
                .putBoolean(KEY_METRIC_HUMIDITY, value.showHumidity)
                .putBoolean(KEY_METRIC_UV, value.showUv)
                .putBoolean(KEY_METRIC_SUNSET, value.showSunset)
                .apply()
        }

    fun loadLocations(): List<LocationSlot> {
        val defaults = HallstatDefaults.defaultLocations
        val hideCurrent = hideCurrentLocation
        val rawOrdered = prefs.getString(KEY_ORDERED_LOCATIONS, null)
        if (!rawOrdered.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawOrdered)
                val parsed = mutableListOf<LocationSlot>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id", if (obj.optBoolean("isCurrent")) HallstatDefaults.CURRENT_LOCATION_ID else "custom_$i")
                    val isCurrent = obj.optBoolean("isCurrent", id == HallstatDefaults.CURRENT_LOCATION_ID)
                    parsed.add(
                        LocationSlot(
                            id = id,
                            isCurrentLocation = isCurrent,
                            name = obj.optString("name", "Location"),
                            region = obj.optString("region", ""),
                            latitude = obj.optDouble("latitude", 37.7749),
                            longitude = obj.optDouble("longitude", -122.4194)
                        )
                    )
                }
                if (parsed.isNotEmpty()) {
                    return normalizeLocationsList(parsed, hideCurrent, defaults)
                }
            } catch (_: Exception) {
            }
        }
        return normalizeLocationsList(defaults, hideCurrent, defaults)
    }

    private fun normalizeLocationsList(
        raw: List<LocationSlot>,
        hideCurrent: Boolean,
        defaults: List<LocationSlot>
    ): List<LocationSlot> {
        val customs = raw.filterNot { it.isCurrentLocation }
        return if (hideCurrent) {
            if (customs.isNotEmpty()) {
                customs.take(HallstatDefaults.MAX_VISIBLE_SLOTS)
            } else {
                defaults.filterNot { it.isCurrentLocation }.take(HallstatDefaults.MAX_VISIBLE_SLOTS)
            }
        } else {
            val current = raw.firstOrNull { it.isCurrentLocation } ?: defaults.first()
            listOf(current) + customs.take(HallstatDefaults.MAX_VISIBLE_SLOTS - 1)
        }
    }

    fun saveLocationsOrder(locations: List<LocationSlot>) {
        val sanitized = if (hideCurrentLocation) {
            locations.filterNot { it.isCurrentLocation }
        } else {
            locations
        }
        val arr = JSONArray()
        sanitized.forEach { slot ->
            arr.put(
                JSONObject().apply {
                    put("id", slot.id)
                    put("isCurrent", slot.isCurrentLocation)
                    put("name", slot.name)
                    put("region", slot.region)
                    put("latitude", slot.latitude)
                    put("longitude", slot.longitude)
                }
            )
        }
        prefs.edit().putString(KEY_ORDERED_LOCATIONS, arr.toString()).apply()
    }

    fun loadPowerwallConfig(): PowerwallConfig {
        val modeRaw = prefs.getString(KEY_PW_MODE, PowerwallConnectionMode.DEMO.name)
        val mode = PowerwallConnectionMode.entries.firstOrNull { it.name == modeRaw }
            ?: PowerwallConnectionMode.DEMO
        val savedHost = prefs.getString(KEY_PW_HOST, null)
        val savedWallHost = prefs.getString(KEY_WALL_CONNECTOR_HOST, null)
        val password = securePrefs?.getString(KEY_PW_PASSWORD, "") ?: volatilePassword
        return PowerwallConfig(
            mode = mode,
            gatewayHost = if (savedHost.isNullOrBlank()) HallstatDefaults.DEFAULT_POWERWALL_HOST else savedHost,
            gatewayEmail = prefs.getString(KEY_PW_EMAIL, "").orEmpty(),
            gatewayPassword = password,
            proxyBaseUrl = prefs.getString(KEY_PW_PROXY_URL, "").orEmpty(),
            showWallCharger = prefs.getBoolean(KEY_SHOW_WALL_CHARGER, true),
            wallConnectorHost = if (savedWallHost.isNullOrBlank()) HallstatDefaults.DEFAULT_WALL_CONNECTOR_HOST else savedWallHost
        )
    }

    fun savePowerwallConfig(config: PowerwallConfig) {
        prefs.edit()
            .putString(KEY_PW_MODE, config.mode.name)
            .putString(KEY_PW_HOST, config.gatewayHost.trim())
            .putString(KEY_PW_EMAIL, config.gatewayEmail.trim())
            .putString(KEY_PW_PROXY_URL, config.proxyBaseUrl.trim())
            .putBoolean(KEY_SHOW_WALL_CHARGER, config.showWallCharger)
            .putString(KEY_WALL_CONNECTOR_HOST, config.wallConnectorHost.trim())
            .apply()
        val vault = securePrefs
        if (vault != null) {
            vault.edit().putString(KEY_PW_PASSWORD, config.gatewayPassword).apply()
        } else {
            volatilePassword = config.gatewayPassword
        }
    }

    var cachedGatewayToken: String
        get() = securePrefs?.getString(KEY_PW_TOKEN, "") ?: volatileToken
        set(value) {
            val vault = securePrefs
            if (vault != null) {
                vault.edit().putString(KEY_PW_TOKEN, value).apply()
            } else {
                volatileToken = value
            }
        }

    fun getGatewayTlsPin(host: String): String {
        val normalized = host.trim().lowercase()
        if (normalized.isEmpty()) return ""
        val vault = securePrefs
        return if (vault != null) {
            val pinnedHost = vault.getString(KEY_PW_TLS_PIN_HOST, "").orEmpty().lowercase()
            if (pinnedHost == normalized) vault.getString(KEY_PW_TLS_PIN, "").orEmpty() else ""
        } else {
            if (volatileTlsPinHost == normalized) volatileTlsPin else ""
        }
    }

    fun setGatewayTlsPin(host: String, sha256Hex: String) {
        val normalized = host.trim().lowercase()
        val vault = securePrefs
        if (vault != null) {
            if (normalized.isEmpty() || sha256Hex.isEmpty()) {
                vault.edit().remove(KEY_PW_TLS_PIN_HOST).remove(KEY_PW_TLS_PIN).apply()
            } else {
                vault.edit()
                    .putString(KEY_PW_TLS_PIN_HOST, normalized)
                    .putString(KEY_PW_TLS_PIN, sha256Hex.lowercase())
                    .apply()
            }
        } else {
            volatileTlsPinHost = normalized
            volatileTlsPin = sha256Hex.lowercase()
        }
    }

    fun clearPowerwallCredentials() {
        volatilePassword = ""
        volatileToken = ""
        volatileTlsPinHost = ""
        volatileTlsPin = ""
        securePrefs?.edit()
            ?.remove(KEY_PW_PASSWORD)
            ?.remove(KEY_PW_TOKEN)
            ?.remove(KEY_PW_TLS_PIN)
            ?.remove(KEY_PW_TLS_PIN_HOST)
            ?.apply()
        prefs.edit()
            .putString(KEY_PW_MODE, PowerwallConnectionMode.DEMO.name)
            .remove(KEY_PW_EMAIL)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "hallstat_prefs"
        private const val SECURE_PREFS_NAME = "hallstat_secure_vault"
        private const val SECURE_FALLBACK_PREFS_NAME = "hallstat_secure_fallback"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TEMP_UNIT = "temp_unit"
        private const val KEY_PORTRAIT_MODE = "portrait_mode"
        private const val KEY_FULL_SCREEN_MODE = "full_screen_mode"
        private const val KEY_USE_24_HOUR_TIME = "use_24_hour_time"
        private const val KEY_HIDE_CURRENT_LOCATION = "hide_current_location"
        private const val KEY_FONT_SCALE_PERCENT = "font_scale_percent"
        private const val KEY_REFRESH_INTERVAL = "refresh_interval"
        private const val KEY_WEATHER_PROVIDER = "weather_provider"
        private const val KEY_IDLE_RETURN_SECONDS = "idle_return_seconds"
        private const val KEY_ALLOW_IP_FALLBACK = "allow_ip_fallback"
        private const val KEY_APPROX_LOCATION_PRIVACY = "approx_location_privacy"
        private const val KEY_METRIC_SUNRISE = "metric_sunrise"
        private const val KEY_METRIC_FEELS = "metric_feels"
        private const val KEY_METRIC_WIND = "metric_wind"
        private const val KEY_METRIC_HUMIDITY = "metric_humidity"
        private const val KEY_METRIC_UV = "metric_uv"
        private const val KEY_METRIC_SUNSET = "metric_sunset"
        private const val KEY_ORDERED_LOCATIONS = "ordered_locations"
        private const val KEY_PW_MODE = "pw_mode"
        private const val KEY_PW_HOST = "pw_host"
        private const val KEY_PW_EMAIL = "pw_email"
        private const val KEY_PW_PASSWORD = "pw_password"
        private const val KEY_PW_PROXY_URL = "pw_proxy_url"
        private const val KEY_PW_TOKEN = "pw_token"
        private const val KEY_PW_TLS_PIN = "pw_tls_pin"
        private const val KEY_PW_TLS_PIN_HOST = "pw_tls_pin_host"
        private const val KEY_SHOW_WALL_CHARGER = "show_wall_charger"
        private const val KEY_WALL_CONNECTOR_HOST = "wall_connector_host"
        const val DEFAULT_IDLE_RETURN_SECONDS = 60

        fun snapFontScale(percent: Int): Int {
            val snapped = ((percent + 12) / 25) * 25
            return snapped.coerceIn(100, 200)
        }
    }
}
