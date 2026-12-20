package com.medusko.hallstat.data

import com.medusko.hallstat.model.DiscoveredTeslaDevice
import com.medusko.hallstat.model.HallstatDefaults
import com.medusko.hallstat.model.TeslaDeviceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Collections
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object TeslaLanScanner {

    fun detectDefaultSubnetPrefix(configuredHost: String): String {
        val cleanConfigured = PowerwallClient.normalizeHost(configuredHost).substringBefore(":")
        val configuredParts = cleanConfigured.split(".")
        if (configuredParts.size == 4 && configuredParts.all { it.toIntOrNull() in 0..255 }) {
            val prefix = configuredParts.take(3).joinToString(".")
            if (!prefix.startsWith("10.0.2")) {
                return prefix
            }
        }

        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in Collections.list(nif.inetAddresses)) {
                    if (addr is Inet4Address && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("10.0.2.")) {
                            return ip.substringBeforeLast(".")
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return HallstatDefaults.DEFAULT_SUBNET_PREFIX
    }

    suspend fun scanSubnet(rawPrefix: String): List<DiscoveredTeslaDevice> = withContext(Dispatchers.IO) {
        val prefix = normalizeSubnetPrefix(rawPrefix) ?: return@withContext emptyList()
        val semaphore = Semaphore(48)
        val sslContext = createTrustAllLanSslContext()

        val found = coroutineScope {
            (1..254).map { hostOctet ->
                val ip = "$prefix.$hostOctet"
                async {
                    semaphore.withPermit {
                        probeHost(ip, sslContext)
                    }
                }
            }.awaitAll()
        }

        found.filterNotNull().sortedWith(
            compareBy<DiscoveredTeslaDevice> { if (it.kind == TeslaDeviceKind.POWERWALL) 0 else 1 }
                .thenBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
        )
    }

    private fun normalizeSubnetPrefix(raw: String): String? {
        val cleaned = raw.trim().removeSuffix(".").removeSuffix("/24")
        val parts = cleaned.split(".")
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            return parts.take(3).joinToString(".")
        }
        if (parts.size == 3 && parts.all { it.toIntOrNull() in 0..255 }) {
            return cleaned
        }
        return null
    }

    private fun probeHost(ip: String, sslContext: SSLContext): DiscoveredTeslaDevice? {
        // 1. Check TCP 443 for Tesla Energy Products / Powerwall self-signed certificate
        if (canConnectTcp(ip, 443, 300)) {
            val pwDevice = inspectPowerwallTlsCert(ip, sslContext)
            if (pwDevice != null) return pwDevice
        }

        // 2. Check TCP 80 for Tesla Gen 3 Wall Connector REST API (/api/1/version)
        if (canConnectTcp(ip, 80, 300)) {
            val wcDevice = inspectWallConnector(ip)
            if (wcDevice != null) return wcDevice
        }

        return null
    }

    private fun canConnectTcp(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun inspectPowerwallTlsCert(ip: String, sslContext: SSLContext): DiscoveredTeslaDevice? {
        return try {
            val baseSocket = Socket()
            baseSocket.connect(InetSocketAddress(ip, 443), 500)
            baseSocket.soTimeout = 700
            val sslSocket = sslContext.socketFactory.createSocket(baseSocket, ip, 443, true) as SSLSocket
            sslSocket.use { sock ->
                sock.startHandshake()
                val cert = sock.session.peerCertificates.firstOrNull() as? X509Certificate ?: return null
                val subject = cert.subjectX500Principal?.name.orEmpty()
                val issuer = cert.issuerX500Principal?.name.orEmpty()
                val sans = try {
                    cert.subjectAlternativeNames?.joinToString(",") { it.getOrNull(1)?.toString().orEmpty() }.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val combined = "$subject $issuer $sans".lowercase()
                if (combined.contains("tesla") || combined.contains("powerwall") || combined.contains("teg")) {
                    val cn = Regex("CN=([^,]+)", RegexOption.IGNORE_CASE)
                        .find(subject)?.groupValues?.getOrNull(1)?.take(12).orEmpty()
                    val detail = if (cn.isNotBlank()) "Tesla Energy TLS (CN $cn...)" else "Tesla Energy Products TLS"
                    DiscoveredTeslaDevice(
                        ip = ip,
                        kind = TeslaDeviceKind.POWERWALL,
                        title = "Tesla Powerwall ($ip)",
                        detail = detail
                    )
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun inspectWallConnector(ip: String): DiscoveredTeslaDevice? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("http://$ip/api/1/version").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 500
                readTimeout = 600
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(body)
            val serial = json.optString("serial_number", "")
            val fw = json.optString("firmware_version", "")
            if (serial.isNotBlank() || fw.isNotBlank()) {
                DiscoveredTeslaDevice(
                    ip = ip,
                    kind = TeslaDeviceKind.WALL_CONNECTOR,
                    title = "Tesla Wall Connector ($ip)",
                    detail = buildString {
                        if (serial.isNotBlank()) append("SN $serial")
                        if (fw.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append("FW ${fw.substringBefore("+")}")
                        }
                    }
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun createTrustAllLanSslContext(): SSLContext {
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        return SSLContext.getInstance("TLS").apply {
            init(null, trustAll, SecureRandom())
        }
    }
}
