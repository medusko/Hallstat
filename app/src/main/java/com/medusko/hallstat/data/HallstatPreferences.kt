package com.medusko.hallstat.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.LocationSlot
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.TempUnit
import com.medusko.hallstat.model.ThemeMode
import com.medusko.hallstat.model.WeatherFeedProvider
import org.json.JSONArray
import org.json.JSONObject

class HallstatPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val securePrefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        context.getSharedPreferences(SECURE_FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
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

    fun loadLocations(): List<LocationSlot> {
        val defaults = HallstatDefaults.defaultLocations
        val current = loadCurrentLocationSlot() ?: defaults.first()
        val rawCustom = prefs.getString(KEY_CUSTOM_LOCATIONS, null)
        val customSlots = mutableListOf<LocationSlot>()
        if (!rawCustom.isNullOrBlank()) {
            try {
                val arr = JSONArray(rawCustom)
                for (i in 0 until minOf(arr.length(), 4)) {
                    val obj = arr.getJSONObject(i)
                    customSlots.add(
                        LocationSlot(
                            index = i + 1,
                            isCurrentLocation = false,
                            name = obj.optString("name", defaults[i + 1].name),
                            region = obj.optString("region", defaults[i + 1].region),
                            latitude = obj.optDouble("latitude", defaults[i + 1].latitude),
                            longitude = obj.optDouble("longitude", defaults[i + 1].longitude)
                        )
                    )
                }
            } catch (_: Exception) {
                customSlots.clear()
            }
        }
        while (customSlots.size < 4) {
            val fallback = defaults[customSlots.size + 1]
            customSlots.add(fallback.copy(index = customSlots.size + 1))
        }
        return listOf(current.copy(index = 0, isCurrentLocation = true)) + customSlots
    }

    fun saveCustomLocations(customFour: List<LocationSlot>) {
        val arr = JSONArray()
        customFour.take(4).forEachIndexed { idx, slot ->
            arr.put(
                JSONObject().apply {
                    put("index", idx + 1)
                    put("name", slot.name)
                    put("region", slot.region)
                    put("latitude", slot.latitude)
                    put("longitude", slot.longitude)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_LOCATIONS, arr.toString()).apply()
    }

    fun saveCurrentLocationSlot(slot: LocationSlot) {
        val obj = JSONObject().apply {
            put("name", slot.name)
            put("region", slot.region)
            put("latitude", slot.latitude)
            put("longitude", slot.longitude)
        }
        prefs.edit().putString(KEY_CURRENT_LOCATION, obj.toString()).apply()
    }

    private fun loadCurrentLocationSlot(): LocationSlot? {
        val raw = prefs.getString(KEY_CURRENT_LOCATION, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            LocationSlot(
                index = 0,
                isCurrentLocation = true,
                name = obj.optString("name", "Current Location"),
                region = obj.optString("region", ""),
                latitude = obj.optDouble("latitude", 37.7749),
                longitude = obj.optDouble("longitude", -122.4194)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun loadPowerwallConfig(): PowerwallConfig {
        val modeRaw = prefs.getString(KEY_PW_MODE, PowerwallConnectionMode.DEMO.name)
        val mode = PowerwallConnectionMode.entries.firstOrNull { it.name == modeRaw }
            ?: PowerwallConnectionMode.DEMO
        return PowerwallConfig(
            mode = mode,
            gatewayHost = prefs.getString(KEY_PW_HOST, "").orEmpty(),
            gatewayEmail = prefs.getString(KEY_PW_EMAIL, "").orEmpty(),
            gatewayPassword = securePrefs.getString(KEY_PW_PASSWORD, "").orEmpty(),
            proxyBaseUrl = prefs.getString(KEY_PW_PROXY_URL, "").orEmpty()
        )
    }

    fun savePowerwallConfig(config: PowerwallConfig) {
        prefs.edit()
            .putString(KEY_PW_MODE, config.mode.name)
            .putString(KEY_PW_HOST, config.gatewayHost.trim())
            .putString(KEY_PW_EMAIL, config.gatewayEmail.trim())
            .putString(KEY_PW_PROXY_URL, config.proxyBaseUrl.trim())
            .apply()
        securePrefs.edit()
            .putString(KEY_PW_PASSWORD, config.gatewayPassword)
            .apply()
    }

    var cachedGatewayToken: String
        get() = securePrefs.getString(KEY_PW_TOKEN, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_PW_TOKEN, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "hallstat_prefs"
        private const val SECURE_PREFS_NAME = "hallstat_secure_vault"
        private const val SECURE_FALLBACK_PREFS_NAME = "hallstat_secure_fallback"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TEMP_UNIT = "temp_unit"
        private const val KEY_WEATHER_PROVIDER = "weather_provider"
        private const val KEY_IDLE_RETURN_SECONDS = "idle_return_seconds"
        private const val KEY_CUSTOM_LOCATIONS = "custom_locations"
        private const val KEY_CURRENT_LOCATION = "current_location"
        private const val KEY_PW_MODE = "pw_mode"
        private const val KEY_PW_HOST = "pw_host"
        private const val KEY_PW_EMAIL = "pw_email"
        private const val KEY_PW_PASSWORD = "pw_password"
        private const val KEY_PW_PROXY_URL = "pw_proxy_url"
        private const val KEY_PW_TOKEN = "pw_token"
        const val DEFAULT_IDLE_RETURN_SECONDS = 60
    }
}
