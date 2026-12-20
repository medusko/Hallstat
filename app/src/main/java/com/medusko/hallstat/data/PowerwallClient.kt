package com.medusko.hallstat.data

import com.medusko.hallstat.model.PowerwallActivityState
import com.medusko.hallstat.model.PowerwallConfig
import com.medusko.hallstat.model.PowerwallConnectionMode
import com.medusko.hallstat.model.PowerwallStats
import com.medusko.hallstat.model.WallConnectorStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Calendar
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

class PowerwallClient(private val prefs: HallstatPreferences? = null) {

    suspend fun fetchStats(config: PowerwallConfig): PowerwallStats = withContext(Dispatchers.IO) {
        when (config.mode) {
            PowerwallConnectionMode.DEMO -> buildDemoStats()
            PowerwallConnectionMode.LOCAL_GATEWAY -> fetchLocalGatewayStats(config)
            PowerwallConnectionMode.PYPOWERWALL_PROXY -> fetchProxyStats(config)
        }
    }

    suspend fun fetchWallConnectorStats(config: PowerwallConfig): WallConnectorStats = withContext(Dispatchers.IO) {
        val host = normalizeHost(config.wallConnectorHost)
        if (!config.showWallCharger) {
            return@withContext WallConnectorStats(
                isEnabled = false,
                host = host,
                statusLabel = "Disabled"
            )
        }
        if (host.isBlank()) {
            return@withContext WallConnectorStats(
                isEnabled = true,
                host = "",
                isReachable = false,
                statusLabel = "Not Configured"
            )
        }
        val raw = httpRequest(
            urlStr = "http://$host/api/1/vitals",
            method = "GET",
            headers = mapOf("Accept" to "application/json")
        )
        if (!raw.isNullOrBlank()) {
            parseWallConnectorVitals(raw, host)?.let { return@withContext it }
        }
        WallConnectorStats(
            isEnabled = true,
            host = host,
            isReachable = false,
            statusLabel = "Offline"
        )
    }

    private fun fetchLocalGatewayStats(config: PowerwallConfig): PowerwallStats {
        val host = normalizeHost(config.gatewayHost)
        if (host.isBlank()) {
            return errorStats(
                mode = PowerwallConnectionMode.LOCAL_GATEWAY,
                source = "Gateway Not Configured",
                message = "Enter your Powerwall Gateway IP address in Settings."
            )
        }
        val allowSelfSigned = isPrivateLanHost(host)
        var token = prefs?.cachedGatewayToken.orEmpty()

        if (token.isBlank() && config.gatewayPassword.isNotBlank()) {
            token = loginLocalGateway(host, config.gatewayEmail, config.gatewayPassword, allowSelfSigned).orEmpty()
            if (token.isNotBlank()) {
                prefs?.cachedGatewayToken = token
            }
        }

        var response = queryLocalGatewayEndpoints(host, token, allowSelfSigned)
        if (response == null && config.gatewayPassword.isNotBlank()) {
            val freshToken = loginLocalGateway(host, config.gatewayEmail, config.gatewayPassword, allowSelfSigned).orEmpty()
            if (freshToken.isNotBlank()) {
                prefs?.cachedGatewayToken = freshToken
                response = queryLocalGatewayEndpoints(host, freshToken, allowSelfSigned)
            }
        }

        return response ?: errorStats(
            mode = PowerwallConnectionMode.LOCAL_GATEWAY,
            source = host,
            message = "Unable to reach Powerwall Gateway at $host. Verify LAN Wi-Fi and customer password."
        )
    }

    private fun queryLocalGatewayEndpoints(
        host: String,
        token: String,
        allowSelfSigned: Boolean
    ): PowerwallStats? {
        val headers = mutableMapOf("Accept" to "application/json")
        if (token.isNotBlank()) {
            headers["Authorization"] = "Bearer $token"
            headers["Cookie"] = "AuthCookie=$token"
        }

        val soe = httpRequest("https://$host/api/system_status/soe", "GET", headers = headers, allowSelfSignedLan = allowSelfSigned)
            ?: return null
        val aggregates = httpRequest("https://$host/api/meters/aggregates", "GET", headers = headers, allowSelfSignedLan = allowSelfSigned)
            ?: return null
        val gridStatus = httpRequest("https://$host/api/system_status/grid_status", "GET", headers = headers, allowSelfSignedLan = allowSelfSigned)
        val operation = httpRequest("https://$host/api/operation", "GET", headers = headers, allowSelfSignedLan = allowSelfSigned)

        return parsePowerwallTelemetry(
            soeJson = soe,
            aggregatesJson = aggregates,
            gridStatusJson = gridStatus,
            operationJson = operation,
            mode = PowerwallConnectionMode.LOCAL_GATEWAY,
            sourceLabel = "Gateway $host"
        )
    }

    private fun loginLocalGateway(
        host: String,
        email: String,
        password: String,
        allowSelfSigned: Boolean
    ): String? {
        val payload = JSONObject().apply {
            put("username", "customer")
            put("password", password)
            put("email", email.ifBlank { "owner@local.lan" })
            put("force_sm_off", false)
        }
        val raw = httpRequest(
            urlStr = "https://$host/api/login/Basic",
            method = "POST",
            body = payload.toString(),
            headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
            allowSelfSignedLan = allowSelfSigned
        ) ?: return null
        return try {
            JSONObject(raw).optString("token", "").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchProxyStats(config: PowerwallConfig): PowerwallStats {
        val baseUrl = config.proxyBaseUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            return errorStats(
                mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                source = "Proxy Not Configured",
                message = "Enter your pypowerwall or Hallstat companion server URL in Settings."
            )
        }

        val allowSelfSigned = isPrivateLanHost(baseUrl.removePrefix("https://").removePrefix("http://"))

        // Try Hallstat companion unified endpoint first
        val unifiedRaw = httpRequest(
            urlStr = "$baseUrl/api/powerwall/status",
            method = "GET",
            headers = mapOf("Accept" to "application/json"),
            allowSelfSignedLan = allowSelfSigned
        )
        if (!unifiedRaw.isNullOrBlank()) {
            parseUnifiedProxyJson(unifiedRaw, baseUrl)?.let { return it }
        }

        // Next try standard pypowerwall endpoints (/soe + /aggregates)
        val soe = httpRequest("$baseUrl/soe", "GET", allowSelfSignedLan = allowSelfSigned)
            ?: httpRequest("$baseUrl/api/system_status/soe", "GET", allowSelfSignedLan = allowSelfSigned)
        val aggregates = httpRequest("$baseUrl/aggregates", "GET", allowSelfSignedLan = allowSelfSigned)
            ?: httpRequest("$baseUrl/api/meters/aggregates", "GET", allowSelfSignedLan = allowSelfSigned)

        if (soe != null && aggregates != null) {
            val grid = httpRequest("$baseUrl/api/system_status/grid_status", "GET", allowSelfSignedLan = allowSelfSigned)
            val operation = httpRequest("$baseUrl/api/operation", "GET", allowSelfSignedLan = allowSelfSigned)
            parsePowerwallTelemetry(
                soeJson = soe,
                aggregatesJson = aggregates,
                gridStatusJson = grid,
                operationJson = operation,
                mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                sourceLabel = "Proxy ${baseUrl.removePrefix("https://").removePrefix("http://")}"
            )?.let { return it }
        }

        return errorStats(
            mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
            source = baseUrl,
            message = "Unable to fetch Powerwall data from $baseUrl."
        )
    }

    private fun parseUnifiedProxyJson(raw: String, baseUrl: String): PowerwallStats? {
        return try {
            val root = JSONObject(raw)
            if (root.has("soe") && root.has("aggregates")) {
                parsePowerwallTelemetry(
                    soeJson = root.getJSONObject("soe").toString(),
                    aggregatesJson = root.getJSONObject("aggregates").toString(),
                    gridStatusJson = root.optJSONObject("grid_status")?.toString(),
                    operationJson = root.optJSONObject("operation")?.toString(),
                    mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                    sourceLabel = "Companion ${baseUrl.removePrefix("https://").removePrefix("http://")}"
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpRequest(
        urlStr: String,
        method: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        allowSelfSignedLan: Boolean = false
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5000
                readTimeout = 5000
                doInput = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            if (conn is HttpsURLConnection && allowSelfSignedLan) {
                val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                })
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, trustAll, SecureRandom())
                conn.sslSocketFactory = sslContext.socketFactory
                conn.hostnameVerifier = HostnameVerifier { hostname, _ -> isPrivateLanHost(hostname) }
            }

            if (body != null && (method == "POST" || method == "PUT")) {
                conn.doOutput = true
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null) return null
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code in 200..299) text else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        fun normalizeHost(raw: String): String {
            return raw.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
        }

        fun isPrivateLanHost(hostPort: String): Boolean {
            val host = hostPort.substringBefore("/").substringBefore(":").lowercase()
            return host == "localhost" ||
                host == "127.0.0.1" ||
                host == "10.0.2.2" ||
                host.startsWith("192.168.") ||
                host.startsWith("10.") ||
                host.endsWith(".local") ||
                host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*"))
        }

        /**
         * Parses Tesla Powerwall local Gateway payloads.
         * Sign conventions matching Tesla TEG `/api/meters/aggregates`:
         * - battery.instant_power > 0 => discharging to house, < 0 => charging battery
         * - site.instant_power > 0 => pulling/importing from grid, < 0 => exporting to grid
         */
        fun parsePowerwallTelemetry(
            soeJson: String,
            aggregatesJson: String,
            gridStatusJson: String? = null,
            operationJson: String? = null,
            mode: PowerwallConnectionMode = PowerwallConnectionMode.LOCAL_GATEWAY,
            sourceLabel: String = "Powerwall LAN",
            nowEpochMs: Long = System.currentTimeMillis()
        ): PowerwallStats? {
            return try {
                val soeObj = JSONObject(soeJson)
                val pct = soeObj.optDouble("percentage", Double.NaN)
                if (pct.isNaN()) return null

                val agg = JSONObject(aggregatesJson)
                val site = agg.optJSONObject("site")
                val battery = agg.optJSONObject("battery")
                val load = agg.optJSONObject("load")
                val solar = agg.optJSONObject("solar")

                val gridKw = (site?.optDouble("instant_power", 0.0) ?: 0.0) / 1000.0
                val batteryKw = (battery?.optDouble("instant_power", 0.0) ?: 0.0) / 1000.0
                val houseKw = max(0.0, (load?.optDouble("instant_power", 0.0) ?: 0.0) / 1000.0)
                val solarKw = max(0.0, (solar?.optDouble("instant_power", 0.0) ?: 0.0) / 1000.0)

                val voltage = site?.optDouble("instant_average_voltage", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }
                val frequency = site?.optDouble("frequency", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }

                val gridConnected = if (!gridStatusJson.isNullOrBlank()) {
                    val gs = JSONObject(gridStatusJson)
                    val statusStr = gs.optString("grid_status", "SystemGridConnected")
                    !statusStr.contains("Island", ignoreCase = true)
                } else {
                    true
                }

                val backupReserve = if (!operationJson.isNullOrBlank()) {
                    JSONObject(operationJson).optDouble("backup_reserve_percent", 20.0).coerceIn(0.0, 100.0)
                } else {
                    20.0
                }

                val (activityState, activitySummary) = deriveActivityState(
                    gridConnected = gridConnected,
                    solarKw = solarKw,
                    batteryKw = batteryKw,
                    gridKw = gridKw
                )

                val gridImportKw = max(0.0, gridKw)
                val selfPowered = if (houseKw > 0.05) {
                    ((1.0 - (gridImportKw / houseKw)) * 100.0).roundToInt().coerceIn(0, 100)
                } else {
                    100
                }

                PowerwallStats(
                    batteryPercent = pct.coerceIn(0.0, 100.0),
                    backupReservePercent = backupReserve,
                    activityState = activityState,
                    activitySummary = activitySummary,
                    houseLoadKw = houseKw,
                    solarPowerKw = solarKw,
                    batteryFlowKw = batteryKw,
                    gridFlowKw = gridKw,
                    gridConnected = gridConnected,
                    gridStatusLabel = if (gridConnected) "Grid Connected" else "Off-Grid Islanded",
                    voltageV = voltage,
                    frequencyHz = frequency,
                    selfPoweredPercent = selfPowered,
                    modeUsed = mode,
                    sourceLabel = sourceLabel,
                    updatedEpochMs = nowEpochMs
                )
            } catch (_: Exception) {
                null
            }
        }

        fun deriveActivityState(
            gridConnected: Boolean,
            solarKw: Double,
            batteryKw: Double,
            gridKw: Double
        ): Pair<PowerwallActivityState, String> {
            return when {
                !gridConnected -> PowerwallActivityState.OFF_GRID_BACKUP to "Running on backup power"
                batteryKw < -0.10 && solarKw > 0.20 ->
                    PowerwallActivityState.CHARGING_FROM_SOLAR to "Charging from solar (+${formatKw(abs(batteryKw))})"
                batteryKw < -0.10 ->
                    PowerwallActivityState.CHARGING_FROM_GRID to "Charging from grid (+${formatKw(abs(batteryKw))})"
                batteryKw > 0.10 ->
                    PowerwallActivityState.POWERING_HOME to "Discharging to home (${formatKw(batteryKw)})"
                gridKw < -0.10 ->
                    PowerwallActivityState.EXPORTING_SOLAR to "Exporting excess solar (${formatKw(abs(gridKw))})"
                else ->
                    PowerwallActivityState.STANDBY to "Holding reserve on standby"
            }
        }

        fun buildDemoStats(nowEpochMs: Long = System.currentTimeMillis()): PowerwallStats {
            val cal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
            val hourDecimal = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
            val phase = (nowEpochMs / 4000L) % 60
            val ripple = sin(phase * 0.25) * 0.14

            // Smooth daytime solar curve peaking around 1:00 PM
            val solarRaw = if (hourDecimal in 6.5..18.5) {
                sin(((hourDecimal - 6.5) / 12.0) * PI) * 5.6
            } else {
                0.0
            }
            val solarKw = max(0.0, solarRaw + ripple * 0.6)
            val houseKw = max(0.65, 1.85 + sin(hourDecimal * 0.55) * 0.65 + ripple)

            // Energy balance: solar - house = surplus (+) or deficit (-)
            val balance = solarKw - houseKw
            val batteryKw: Double
            val gridKw: Double
            val batteryPct: Double

            if (balance >= 0.0) {
                // Surplus solar charges Powerwall first, then exports remainder
                val chargeCap = (balance * 0.72).coerceAtMost(3.6)
                batteryKw = -chargeCap
                gridKw = -(balance - chargeCap)
                batteryPct = (58.0 + ((hourDecimal - 6.5).coerceIn(0.0, 10.0) * 3.8)).coerceIn(30.0, 96.0)
            } else {
                // Deficit pulls from Powerwall first, small grid trickle if high load
                val deficit = -balance
                batteryKw = (deficit * 0.92).coerceAtMost(3.2)
                gridKw = max(0.0, deficit - batteryKw)
                batteryPct = if (hourDecimal >= 18.0) {
                    (86.0 - (hourDecimal - 18.0) * 4.5).coerceIn(28.0, 88.0)
                } else {
                    (52.0 - (6.5 - hourDecimal).coerceAtLeast(0.0) * 2.5).coerceIn(26.0, 58.0)
                }
            }

            val (state, summary) = deriveActivityState(
                gridConnected = true,
                solarKw = solarKw,
                batteryKw = batteryKw,
                gridKw = gridKw
            )
            val gridImportKw = max(0.0, gridKw)
            val selfPowered = if (houseKw > 0.05) {
                ((1.0 - (gridImportKw / houseKw)) * 100.0).roundToInt().coerceIn(0, 100)
            } else {
                100
            }

            return PowerwallStats(
                batteryPercent = batteryPct,
                backupReservePercent = 20.0,
                activityState = state,
                activitySummary = summary,
                houseLoadKw = houseKw,
                solarPowerKw = solarKw,
                batteryFlowKw = batteryKw,
                gridFlowKw = gridKw,
                gridConnected = true,
                gridStatusLabel = "Grid Connected",
                voltageV = 241.2 + ripple * 1.4,
                frequencyHz = 60.0 + ripple * 0.02,
                selfPoweredPercent = selfPowered,
                modeUsed = PowerwallConnectionMode.DEMO,
                sourceLabel = "Simulated Powerwall",
                updatedEpochMs = nowEpochMs
            )
        }

        fun formatKw(value: Double): String = String.format(java.util.Locale.US, "%.2f kW", value)

        /**
         * Parses Tesla Gen 3 Wall Connector local `/api/1/vitals` JSON payload.
         */
        fun parseWallConnectorVitals(rawJson: String, host: String): WallConnectorStats? {
            return try {
                val obj = JSONObject(rawJson)
                if (!obj.has("vehicle_connected") && !obj.has("grid_v")) return null
                val vehicleConnected = obj.optBoolean("vehicle_connected", false)
                val contactorClosed = obj.optBoolean("contactor_closed", false)
                val currentA = max(0.0, obj.optDouble("vehicle_current_a", 0.0))
                val gridV = obj.optDouble("grid_v", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                val gridHz = obj.optDouble("grid_hz", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                val sessionWh = obj.optDouble("session_energy_wh", Double.NaN).takeIf { !it.isNaN() && it >= 0.0 }
                val powerKw = if (vehicleConnected && (contactorClosed || currentA > 0.1) && gridV != null) {
                    (currentA * gridV) / 1000.0
                } else {
                    0.0
                }
                val isCharging = vehicleConnected && (contactorClosed || powerKw > 0.05)
                val statusLabel = when {
                    isCharging -> "Charging (${currentA.roundToInt()}A)"
                    vehicleConnected -> "Plugged In (Idle)"
                    else -> "Unplugged"
                }
                WallConnectorStats(
                    isEnabled = true,
                    host = host,
                    isReachable = true,
                    vehicleConnected = vehicleConnected,
                    isCharging = isCharging,
                    powerKw = powerKw,
                    currentAmps = currentA,
                    gridVoltageV = gridV,
                    gridHz = gridHz,
                    sessionEnergyKwh = sessionWh?.div(1000.0),
                    statusLabel = statusLabel
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun errorStats(
            mode: PowerwallConnectionMode,
            source: String,
            message: String
        ): PowerwallStats = PowerwallStats(
            batteryPercent = 0.0,
            backupReservePercent = 20.0,
            activityState = PowerwallActivityState.STANDBY,
            activitySummary = "Disconnected",
            houseLoadKw = 0.0,
            solarPowerKw = 0.0,
            batteryFlowKw = 0.0,
            gridFlowKw = 0.0,
            gridConnected = false,
            gridStatusLabel = "Offline",
            voltageV = null,
            frequencyHz = null,
            selfPoweredPercent = 0,
            modeUsed = mode,
            sourceLabel = source,
            updatedEpochMs = System.currentTimeMillis(),
            errorMessage = message
        )
    }
}
