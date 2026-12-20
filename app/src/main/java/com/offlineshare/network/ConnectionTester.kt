package com.offlineshare.network

import com.offlineshare.utils.AppLog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * Pre-flight checks before transfer (same-LAN reachability + latency).
 */
object ConnectionTester {

    data class Result(
        val ok: Boolean,
        val latencyMs: Long,
        val message: String,
        val device: String? = null
    )

    suspend fun pingHttp(address: String, timeoutMs: Int = 3000): Result =
        withContext(Dispatchers.IO) {
            val base = if (address.startsWith("http")) address.trimEnd('/')
            else "http://${address.trim().trimEnd('/')}"
            val start = System.currentTimeMillis()
            try {
                val conn = (URL("$base/info").openConnection() as HttpURLConnection).apply {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    requestMethod = "GET"
                }
                val code = conn.responseCode
                val body = try {
                    conn.inputStream.bufferedReader().readText()
                } catch (_: Exception) {
                    ""
                } finally {
                    conn.disconnect()
                }
                val ms = System.currentTimeMillis() - start
                if (code !in 200..299) {
                    return@withContext Result(false, ms, "HTTP $code")
                }
                val device = body.lineSequence()
                    .firstOrNull { it.startsWith("device=") }
                    ?.removePrefix("device=")
                Result(true, ms, "ok", device)
            } catch (e: Exception) {
                AppLog.w(AppLog.Cat.NETWORK, "ping fail: ${e.message}", e)
                Result(false, System.currentTimeMillis() - start, e.message ?: "fail")
            }
        }

    suspend fun tcpOpen(host: String, port: Int, timeoutMs: Int = 2000): Boolean =
        withContext(Dispatchers.IO) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), timeoutMs)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
}
