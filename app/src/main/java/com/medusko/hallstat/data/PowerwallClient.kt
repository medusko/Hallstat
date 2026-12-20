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
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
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
        if (host.isBlank() || !isPrivateLanHost(host)) {
            return@withContext WallConnectorStats(
                isEnabled = true,
                host = host,
                isReachable = false,
                statusLabel = if (host.isBlank()) "Not Configured" else "LAN Only"
            )
        }
        val raw = httpRequest(
            urlStr = "http://$host/api/1/vitals",
            method = "GET",
            headers = ACCEPT_JSON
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

    private data class HttpResponse(
        val code: Int,
        val body: String,
        val cookies: String = ""
    ) {
        val isSuccess: Boolean get() = code in 200..299
    }

    private data class GatewaySession(
        val token: String = "",
        val cookies: String = "",
        val lastStatusCode: Int = -1
    )

    /** Gateway session cookies, bound to the host that issued them so they never leak elsewhere. */
    @Volatile
    private var sessionCookies: String = ""
    @Volatile
    private var sessionCookiesHost: String = ""
    @Volatile
    private var tlsPinMismatchMessage: String? = null
    @Volatile
    private var loginBackoffHost: String = ""
    @Volatile
    private var loginBackoffUntilMs: Long = 0L

    /** In-memory pin store used when no preferences vault is available (unit tests). */
    private val memoryPins = ConcurrentHashMap<String, String>()

    /**
     * One trust-on-first-use (TOFU) socket factory per LAN host. Each factory is bound to its own
     * host, so concurrent Gateway, proxy, and Wall Connector requests can never verify against the
     * wrong pin. Reusing the same factory instance also lets the platform connection pool keep
     * TLS sessions alive between polls instead of performing a full handshake every refresh.
     */
    private val pinnedFactories = ConcurrentHashMap<String, SSLSocketFactory>()

    private fun pinnedSocketFactory(pinHost: String): SSLSocketFactory =
        pinnedFactories.getOrPut(pinHost) {
            val trustManager = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    throw CertificateException("Client certificate authentication is not supported")
                }

                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    val leaf = chain?.firstOrNull() ?: throw CertificateException("Missing peer TLS certificate")
                    val fingerprint = sha256Hex(leaf.encoded)
                    val existingPin = prefs?.getTlsPin(pinHost) ?: memoryPins[pinHost].orEmpty()
                    if (existingPin.isNotEmpty() && existingPin != fingerprint) {
                        val msg = "TLS certificate changed for $pinHost. Tap Clear Credentials in Settings if you replaced this device."
                        tlsPinMismatchMessage = msg
                        throw CertificateException(msg)
                    }
                    if (existingPin.isEmpty()) {
                        if (prefs != null) prefs.setTlsPin(pinHost, fingerprint) else memoryPins[pinHost] = fingerprint
                    }
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
            }.socketFactory
        }

    fun resetSessionState() {
        sessionCookies = ""
        sessionCookiesHost = ""
        tlsPinMismatchMessage = null
        loginBackoffHost = ""
        loginBackoffUntilMs = 0L
        memoryPins.clear()
        // Dropping the factories also evicts their pooled keep-alive connections
        pinnedFactories.clear()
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
        if (!isPrivateLanHost(host)) {
            return errorStats(
                mode = PowerwallConnectionMode.LOCAL_GATEWAY,
                source = "Blocked Non-LAN Host",
                message = "Direct Gateway mode only connects to private local network IP addresses or .local hostnames."
            )
        }
        tlsPinMismatchMessage = null
        val pinHost = host.substringBefore(":").lowercase(Locale.US)
        var token = prefs?.getGatewayToken(pinHost).orEmpty()
        var cookies = if (sessionCookiesHost == pinHost) sessionCookies else ""
        var lastCode = -1

        if (token.isBlank() && cookies.isBlank() && config.gatewayPassword.isNotBlank()) {
            val login = loginWithBackoff(host, config.gatewayEmail, config.gatewayPassword, pinHost)
            lastCode = login.lastStatusCode
            if (login.token.isNotBlank() || login.cookies.isNotBlank()) {
                token = login.token
                cookies = login.cookies
                rememberSession(pinHost, token, cookies)
            } else if (lastCode == 401 || lastCode == 429 || lastCode == -1 || lastCode == LOGIN_BACKOFF_CODE) {
                return errorStats(
                    mode = PowerwallConnectionMode.LOCAL_GATEWAY,
                    source = host,
                    message = tlsPinMismatchMessage ?: diagnoseGatewayError(host, lastCode, loginAttempted = true, hasPassword = true)
                )
            }
        }

        val firstTry = queryLocalGatewayEndpoints(host, token, cookies, pinHost)
        if (firstTry.first != null) return firstTry.first!!
        lastCode = firstTry.second

        var loginSucceeded = token.isNotBlank() || cookies.isNotBlank()
        if ((lastCode == 401 || lastCode == 403) && config.gatewayPassword.isNotBlank()) {
            val login = loginWithBackoff(host, config.gatewayEmail, config.gatewayPassword, pinHost)
            if (login.token.isNotBlank() || login.cookies.isNotBlank()) {
                loginSucceeded = true
                token = login.token
                cookies = login.cookies
                rememberSession(pinHost, token, cookies)
                val retry = queryLocalGatewayEndpoints(host, token, cookies, pinHost)
                if (retry.first != null) return retry.first!!
                lastCode = retry.second
            } else {
                lastCode = login.lastStatusCode
                return errorStats(
                    mode = PowerwallConnectionMode.LOCAL_GATEWAY,
                    source = host,
                    message = tlsPinMismatchMessage ?: diagnoseGatewayError(host, lastCode, loginAttempted = true, hasPassword = true)
                )
            }
        }

        return errorStats(
            mode = PowerwallConnectionMode.LOCAL_GATEWAY,
            source = host,
            message = tlsPinMismatchMessage ?: diagnoseGatewayError(
                host = host,
                statusCode = lastCode,
                loginAttempted = loginSucceeded,
                hasPassword = config.gatewayPassword.isNotBlank()
            )
        )
    }

    /**
     * Wraps the Gateway login with a cool-down after a rejected password (HTTP 401/429), so a bad
     * password does not hammer the Gateway every poll and trigger Tesla's login lockout.
     */
    private fun loginWithBackoff(host: String, email: String, password: String, pinHost: String): GatewaySession {
        val now = System.currentTimeMillis()
        if (loginBackoffHost == pinHost && now < loginBackoffUntilMs) {
            return GatewaySession(lastStatusCode = LOGIN_BACKOFF_CODE)
        }
        val session = loginLocalGateway(host, email, password, pinHost)
        val failed = session.token.isBlank() && session.cookies.isBlank()
        if (failed && (session.lastStatusCode == 401 || session.lastStatusCode == 429)) {
            loginBackoffHost = pinHost
            loginBackoffUntilMs = now + LOGIN_BACKOFF_MS
        } else if (!failed) {
            loginBackoffUntilMs = 0L
        }
        return session
    }

    private fun rememberSession(pinHost: String, token: String, cookies: String) {
        prefs?.setGatewayToken(pinHost, token)
        sessionCookies = cookies
        sessionCookiesHost = pinHost
    }

    private fun diagnoseGatewayError(
        host: String,
        statusCode: Int,
        loginAttempted: Boolean,
        hasPassword: Boolean
    ): String {
        return when {
            statusCode == LOGIN_BACKOFF_CODE ->
                "Gateway $host rejected the last login. Hallstat pauses login attempts for 5 minutes to avoid a Tesla lockout. Update the password or tap Test Connection."
            statusCode == -1 ->
                "No HTTPS response from $host:443. Check Wi-Fi subnet and Gateway IP."
            statusCode == 429 ->
                "Gateway $host rate-limited login attempts (HTTP 429). Wait 60 seconds and retry."
            !hasPassword && (statusCode == 401 || statusCode == 403) ->
                "Gateway $host is online (HTTP $statusCode), password required. Enter the last 5 characters of the QR sticker inside your leader Powerwall 3 cover."
            loginAttempted && statusCode == 401 ->
                "Gateway $host rejected password (HTTP 401). Enter the last 5 characters of your leader Powerwall 3 internal QR sticker (not your Tesla account password), and test both 192.168.0.55 and 192.168.0.132."
            loginAttempted && statusCode == 403 ->
                "Powerwall 3 at $host blocks direct home-LAN REST reads (HTTP 403). Run pypowerwall in TEDAPI v1r mode and switch Hallstat to Proxy mode."
            statusCode == 404 ->
                "Gateway $host returned HTTP 404 for legacy REST paths. Switch Hallstat to Proxy mode with pypowerwall for Powerwall 3 TEDAPI access."
            else ->
                "Gateway $host returned HTTP $statusCode. Verify LAN Wi-Fi, leader unit IP, and internal QR sticker password."
        }
    }

    private fun queryLocalGatewayEndpoints(
        host: String,
        token: String,
        cookies: String,
        pinHost: String
    ): Pair<PowerwallStats?, Int> {
        val headers = mutableMapOf("Accept" to "application/json")
        if (token.isNotBlank()) {
            headers["Authorization"] = "Bearer $token"
        }
        val cookieHeader = when {
            cookies.isNotBlank() -> cookies
            token.isNotBlank() -> "AuthCookie=$token"
            else -> ""
        }
        if (cookieHeader.isNotBlank()) {
            headers["Cookie"] = cookieHeader
        }

        val soeResp = httpRequestDetailed("https://$host/api/system_status/soe", "GET", headers = headers, pinHost = pinHost)
        if (!soeResp.isSuccess || soeResp.body.isBlank()) return null to soeResp.code

        val aggResp = httpRequestDetailed("https://$host/api/meters/aggregates", "GET", headers = headers, pinHost = pinHost)
        if (!aggResp.isSuccess || aggResp.body.isBlank()) return null to aggResp.code

        val gridResp = httpRequestDetailed("https://$host/api/system_status/grid_status", "GET", headers = headers, pinHost = pinHost)
        val opResp = httpRequestDetailed("https://$host/api/operation", "GET", headers = headers, pinHost = pinHost)

        val stats = parsePowerwallTelemetry(
            soeJson = soeResp.body,
            aggregatesJson = aggResp.body,
            gridStatusJson = gridResp.body.takeIf { gridResp.isSuccess && it.isNotBlank() },
            operationJson = opResp.body.takeIf { opResp.isSuccess && it.isNotBlank() },
            mode = PowerwallConnectionMode.LOCAL_GATEWAY,
            sourceLabel = "Gateway $host"
        )
        return stats to (if (stats != null) 200 else soeResp.code)
    }

    private fun loginLocalGateway(
        host: String,
        email: String,
        password: String,
        pinHost: String
    ): GatewaySession {
        val trimmed = password.trim()
        val candidates = if (trimmed.length > 5) {
            listOf(trimmed, trimmed.takeLast(5))
        } else {
            listOf(trimmed)
        }
        var lastCode = -1
        for (candidate in candidates) {
            val payload = JSONObject().apply {
                put("username", "customer")
                put("password", candidate)
                put("email", email.ifBlank { "owner@local.lan" })
                put("force_sm_off", false)
            }
            val resp = httpRequestDetailed(
                urlStr = "https://$host/api/login/Basic",
                method = "POST",
                body = payload.toString(),
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                pinHost = pinHost
            )
            lastCode = resp.code
            if (resp.isSuccess) {
                val token = try {
                    JSONObject(resp.body).optString("token", "")
                } catch (_: Exception) {
                    ""
                }
                if (token.isNotBlank() || resp.cookies.isNotBlank()) {
                    return GatewaySession(token = token, cookies = resp.cookies, lastStatusCode = resp.code)
                }
            }
            if (resp.code != 401) break
        }
        return GatewaySession(lastStatusCode = lastCode)
    }

    private fun fetchProxyStats(config: PowerwallConfig): PowerwallStats {
        val rawBase = config.proxyBaseUrl.trim()
        if (rawBase.isBlank()) {
            return errorStats(
                mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                source = "Proxy Not Configured",
                message = "Enter your pypowerwall or Hallstat companion server URL in Settings."
            )
        }
        val target = parseProxyBaseUrl(rawBase)
            ?: return errorStats(
                mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                source = "Invalid Proxy URL",
                message = "Proxy URL must look like http://192.168.0.20:8675 (no credentials, query strings, or fragments)."
            )
        if (!target.isHttps && !target.isLan) {
            return errorStats(
                mode = PowerwallConnectionMode.PYPOWERWALL_PROXY,
                source = "Blocked Cleartext Proxy",
                message = "Cleartext http:// is only allowed for private LAN proxies. Use https:// for remote proxies."
            )
        }
        val baseUrl = target.baseUrl
        // Self-signed LAN proxies are pinned (TOFU) per host:port. Public HTTPS uses system CAs.
        val pinHost = if (target.isHttps && target.isLan) target.hostPort else null

        // Try Hallstat companion unified endpoint first. The companion requires X-Hallstat (forces a
        // CORS preflight for browsers) and, when bound to a LAN address, a shared API token.
        val companionHeaders = buildMap {
            put("Accept", "application/json")
            put("X-Hallstat", "1")
            val token = config.companionApiToken.trim()
            if (token.isNotEmpty() && token.none { it == '\r' || it == '\n' }) put("X-Hallstat-Token", token)
        }
        val unifiedRaw = httpRequest(
            urlStr = "$baseUrl/api/powerwall/status",
            method = "GET",
            headers = companionHeaders,
            pinHost = pinHost
        )
        if (!unifiedRaw.isNullOrBlank()) {
            parseUnifiedProxyJson(unifiedRaw, baseUrl)?.let { return it }
        }

        // Next try standard pypowerwall endpoints (/soe + /aggregates)
        val soe = httpRequest("$baseUrl/soe", "GET", headers = ACCEPT_JSON, pinHost = pinHost)
            ?: httpRequest("$baseUrl/api/system_status/soe", "GET", headers = ACCEPT_JSON, pinHost = pinHost)
        val aggregates = httpRequest("$baseUrl/aggregates", "GET", headers = ACCEPT_JSON, pinHost = pinHost)
            ?: httpRequest("$baseUrl/api/meters/aggregates", "GET", headers = ACCEPT_JSON, pinHost = pinHost)

        if (soe != null && aggregates != null) {
            val grid = httpRequest("$baseUrl/api/system_status/grid_status", "GET", headers = ACCEPT_JSON, pinHost = pinHost)
            val operation = httpRequest("$baseUrl/api/operation", "GET", headers = ACCEPT_JSON, pinHost = pinHost)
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
            message = tlsPinMismatchMessage ?: "Unable to fetch Powerwall data from $baseUrl."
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
        pinHost: String? = null
    ): String? {
        val resp = httpRequestDetailed(urlStr, method, body, headers, pinHost)
        return if (resp.isSuccess) resp.body else null
    }

    private fun httpRequestDetailed(
        urlStr: String,
        method: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        pinHost: String? = null
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5000
                readTimeout = 5000
                doInput = true
                useCaches = false
                // Never follow redirects: a LAN device must not bounce auth headers or cookies elsewhere
                instanceFollowRedirects = false
                setRequestProperty("Accept-Encoding", "gzip")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            if (conn is HttpsURLConnection && pinHost != null) {
                conn.sslSocketFactory = pinnedSocketFactory(pinHost)
                conn.hostnameVerifier = LAN_HOSTNAME_VERIFIER
            }

            if (body != null && (method == "POST" || method == "PUT")) {
                conn.doOutput = true
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }

            val code = conn.responseCode
            val cookieList = conn.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value.orEmpty() }
                .mapNotNull { it.substringBefore(";").trim().takeIf(String::isNotBlank) }
            val cookies = cookieList.joinToString("; ")
            val rawStream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (rawStream != null) {
                val decoded = if (conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) {
                    GZIPInputStream(rawStream)
                } else {
                    rawStream
                }
                readBoundedUtf8(decoded, MAX_RESPONSE_CHARS)
            } else {
                ""
            }
            // Body stream is fully consumed and closed by readBoundedUtf8. We intentionally skip
            // disconnect() on success so the socket (and TLS session) returns to the keep-alive pool.
            HttpResponse(code = code, body = text, cookies = cookies)
        } catch (_: Exception) {
            conn?.disconnect()
            HttpResponse(code = -1, body = "")
        }
    }

    data class ProxyTarget(
        val baseUrl: String,
        val hostPort: String,
        val isHttps: Boolean,
        val isLan: Boolean
    )

    companion object {
        const val MAX_RESPONSE_CHARS = 512 * 1024
        private const val LOGIN_BACKOFF_CODE = -2
        private const val LOGIN_BACKOFF_MS = 5L * 60L * 1000L
        private val MDNS_LOCAL_REGEX = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.local$")
        private val PUBLIC_HOST_REGEX = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*$")
        private val ACCEPT_JSON = mapOf("Accept" to "application/json")
        private val HEX = "0123456789abcdef".toCharArray()
        private val LAN_HOSTNAME_VERIFIER = HostnameVerifier { hostname, _ -> isPrivateLanHost(hostname) }

        /**
         * Validates a user-entered proxy base URL. Only http/https with a plain host[:port] and an
         * optional path are accepted. Missing schemes default to http:// (LAN pypowerwall default).
         */
        fun parseProxyBaseUrl(raw: String): ProxyTarget? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase(Locale.US)
            val (isHttps, rest) = when {
                lower.startsWith("https://") -> true to trimmed.substring(8)
                lower.startsWith("http://") -> false to trimmed.substring(7)
                lower.contains("://") -> return null
                else -> false to trimmed
            }
            if (rest.isEmpty() || rest.any { it == '@' || it == '\\' || it == '?' || it == '#' || it.isWhitespace() }) {
                return null
            }
            val hostPort = rest.substringBefore('/').lowercase(Locale.US)
            val path = rest.substring(hostPort.length)
            val host = hostPort.substringBefore(':')
            if (host.isEmpty() || !PUBLIC_HOST_REGEX.matches(host)) return null
            if (hostPort.contains(':')) {
                val port = hostPort.substringAfter(':').toIntOrNull() ?: return null
                if (port !in 1..65535) return null
            }
            val scheme = if (isHttps) "https" else "http"
            return ProxyTarget(
                baseUrl = "$scheme://$hostPort$path",
                hostPort = hostPort,
                isHttps = isHttps,
                isLan = isPrivateLanHost(hostPort)
            )
        }

        fun readBoundedUtf8(stream: java.io.InputStream, maxChars: Int = MAX_RESPONSE_CHARS): String {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(4096)
                while (sb.length < maxChars) {
                    val toRead = minOf(buf.size, maxChars - sb.length)
                    val read = reader.read(buf, 0, toRead)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                return sb.toString()
            }
        }

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val out = CharArray(digest.size * 2)
            for (i in digest.indices) {
                val v = digest[i].toInt() and 0xFF
                out[i * 2] = HEX[v ushr 4]
                out[i * 2 + 1] = HEX[v and 0x0F]
            }
            return String(out)
        }

        fun normalizeHost(raw: String): String {
            val stripped = raw.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
            if (stripped.any { it == '@' || it == '\\' || it == '?' || it == '#' || it.isWhitespace() }) {
                return ""
            }
            return stripped
        }

        fun isPrivateLanHost(hostPort: String): Boolean {
            if (hostPort.isBlank()) return false
            if (hostPort.any { it == '@' || it == '\\' || it == '?' || it == '#' || it.isWhitespace() }) {
                return false
            }
            val clean = hostPort.substringBefore("/").lowercase(Locale.US)
            val portPart = if (clean.contains(":")) clean.substringAfter(":") else null
            if (portPart != null) {
                val portNum = portPart.toIntOrNull() ?: return false
                if (portNum !in 1..65535) return false
            }
            val host = clean.substringBefore(":")
            if (host == "localhost") return true
            if (MDNS_LOCAL_REGEX.matches(host)) return true

            val parts = host.split(".")
            if (parts.size != 4) return false
            val octets = parts.map { part ->
                if (part.isEmpty() || !part.all(Char::isDigit)) return false
                val n = part.toIntOrNull() ?: return false
                if (n !in 0..255) return false
                n
            }
            val a = octets[0]
            val b = octets[1]
            return when {
                a == 127 -> true
                a == 10 -> true
                a == 192 && b == 168 -> true
                a == 172 && b in 16..31 -> true
                else -> false
            }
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
                    vehicleConnected -> "Plugged In"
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
