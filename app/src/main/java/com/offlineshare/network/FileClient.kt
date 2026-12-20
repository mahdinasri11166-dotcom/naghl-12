package com.offlineshare.network

import android.content.Context
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.CryptoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * HTTP client for Naghl Now LAN transfers.
 * Blocking APIs kept for call sites; preferred API is the suspend helpers below.
 */
object FileClient {

    data class RemoteFile(val name: String, val size: Long)

    data class ProgressInfo(
        val percent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long = -1L
    )

    data class ServerInfo(
        val device: String?,
        val pinRequired: Boolean,
        val fileCount: Int,
        val protocol: Int = 1
    )

    // —— Suspend API (Kotlin coroutines / Dispatchers.IO) ——

    suspend fun getInfoAsync(baseAddress: String, context: Context? = null): ServerInfo =
        withContext(Dispatchers.IO) { getInfo(baseAddress, context) }

    suspend fun listFilesAsync(baseAddress: String, pairingCode: String = "", pin: String = ""): List<RemoteFile> =
        withContext(Dispatchers.IO) { listFiles(baseAddress, pairingCode, pin) }

    suspend fun downloadAsync(
        baseAddress: String,
        fileName: String,
        destFile: File,
        pin: String = "",
        pairingCode: String = "",
        resume: Boolean = true,
        shouldCancel: () -> Boolean = { false },
        onProgress: (ProgressInfo) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        download(
            baseAddress = baseAddress,
            fileName = fileName,
            destFile = destFile,
            pin = pin,
            pairingCode = pairingCode,
            resume = resume,
            shouldCancel = {
                shouldCancel() || job?.isActive == false
            },
            onProgress = onProgress
        )
    }


    /**
     * Download progress as Flow. Collect on Main; work runs on IO.
     * Errors are thrown as Exception with user-facing message from [NetworkErrors].
     */
    fun downloadFlow(
        baseAddress: String,
        fileName: String,
        destFile: File,
        pin: String = "",
        pairingCode: String = "",
        resume: Boolean = true
    ): Flow<ProgressInfo> = kotlinx.coroutines.flow.channelFlow {
        val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
        try {
            download(
                baseAddress = baseAddress,
                fileName = fileName,
                destFile = destFile,
                pin = pin,
                pairingCode = pairingCode,
                resume = resume,
                shouldCancel = { job?.isActive != true },
                onProgress = { info -> trySend(info) }
            )
        } catch (t: Throwable) {
            val err = NetworkErrors.map(t)
            throw java.io.IOException(err.message, t)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun getInfoResult(baseAddress: String, context: Context? = null, pairingCode: String = ""): NetworkResult<ServerInfo> =
        withContext(Dispatchers.IO) {
            try {
                NetworkResult.Ok(getInfo(baseAddress, context, pairingCode))
            } catch (t: Throwable) {
                NetworkErrors.map(t)
            }
        }

    suspend fun listFilesResult(
        baseAddress: String,
        pairingCode: String = "",
        pin: String = ""
    ): NetworkResult<List<RemoteFile>> =
        withContext(Dispatchers.IO) {
            try {
                NetworkResult.Ok(listFiles(baseAddress, pairingCode, pin))
            } catch (t: Throwable) {
                NetworkErrors.map(t)
            }
        }

    // —— Blocking API ——

    fun getInfo(baseAddress: String, context: Context? = null, pairingCode: String = ""): ServerInfo {
        context?.let { NetworkCache.getInfo(it, baseAddress) }?.let { return it }
        val url = normalize(baseAddress) + "/info"
        val conn = open(url, connectMs = NetPerf.CONNECT_MS, readMs = NetPerf.READ_SHORT_MS)
        applyAuth(conn, pin = "", pairingCode = pairingCode)
        try {
            val text = conn.inputStream.bufferedReader().readText()
            var device: String? = null
            var pin = false
            var files = 0
            var protocol = 1
            text.lineSequence().forEach { line ->
                when {
                    line.startsWith("device=") -> device = line.removePrefix("device=")
                    line.startsWith("pin=") -> pin = line.removePrefix("pin=") == "1"
                    line.startsWith("files=") -> files = line.removePrefix("files=").toIntOrNull() ?: 0
                    line.startsWith("protocol=") -> protocol = line.removePrefix("protocol=").toIntOrNull() ?: 1
                }
            }
            val info = ServerInfo(device, pin, files, protocol)
            context?.let { NetworkCache.putInfo(it, baseAddress, info) }
            return info
        } finally {
            conn.disconnect()
        }
    }

    fun listFiles(baseAddress: String, pairingCode: String = "", pin: String = ""): List<RemoteFile> {
        val url = normalize(baseAddress) + "/list"
        val conn = open(url, connectMs = NetPerf.CONNECT_MS, readMs = NetPerf.READ_SHORT_MS)
        applyAuth(conn, pin = pin, pairingCode = pairingCode)
        try {
            return conn.inputStream.bufferedReader().use { reader ->
                reader.lineSequence()
                    .mapNotNull { line ->
                        val parts = line.split("|")
                        if (parts.size >= 2) RemoteFile(parts[0], parts[1].toLongOrNull() ?: -1L)
                        else null
                    }
                    .toList()
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * @param resume if true and dest exists, send Range and append
     */
    fun download(
        baseAddress: String,
        fileName: String,
        destFile: File,
        pin: String = "",
        pairingCode: String = "",
        resume: Boolean = true,
        shouldCancel: () -> Boolean = { false },
        onProgress: (ProgressInfo) -> Unit = {}
    ) {
        val encoded = java.net.URLEncoder.encode(fileName, "UTF-8")
        val url = normalize(baseAddress) + "/file/$encoded"

        var existing = 0L
        AppLog.transfer("download start ${destFile.name} resume=$resume")
        if (resume && destFile.exists()) {
            existing = destFile.length()
        } else if (destFile.exists()) {
            destFile.delete()
            existing = 0L
        }

        val conn = open(url, connectMs = NetPerf.CONNECT_MS, readMs = NetPerf.READ_TRANSFER_MS).apply {
            setRequestProperty("Connection", "close")
            setRequestProperty("Accept-Encoding", "identity")
            if (pin.isNotBlank()) setRequestProperty("X-Naghl-Pin", pin)
            if (pairingCode.isNotBlank()) setRequestProperty("X-Naghl-Code", pairingCode)
            if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
            // long stall timeout for multi-GB LAN copies
            // applied below on conn
        }

        try {
            val code = conn.responseCode
            if (code !in 200..299 && code != 206) {
                throw IllegalStateException("HTTP $code")
            }

            // Encrypted stream (optional)
            val encHeader = conn.getHeaderField("X-Naghl-Encrypted")
            val isEncrypted = encHeader == "1"

            onProgress(ProgressInfo(5, existing, -1, 0, -1))

            val totalFromHeader = conn.getHeaderField("Content-Range")?.let { cr ->
                // bytes start-end/total
                cr.substringAfter("/").toLongOrNull()
            } ?: conn.contentLengthLong.takeIf { it > 0 }?.let { existing + it }
            val total = totalFromHeader ?: -1L

            var downloaded = existing
            val startTime = System.currentTimeMillis()
            var lastReport = startTime

            val inputStream = if (code == 200 && existing > 0 && conn.getHeaderField("Content-Range") == null) {
                destFile.delete()
                downloaded = 0L
                conn.inputStream
            } else {
                conn.inputStream
            }

            val raw = BufferedInputStream(inputStream, NetPerf.ioBufferSize())
            FileOutputStream(destFile, downloaded > 0).use { output ->
                if (isEncrypted && pin.isNotBlank()) {
                    // CryptoUtils.decryptStream writes plaintext to output
                    // Progress for encrypted: indeterminate until complete
                    onProgress(ProgressInfo(10, downloaded, total, 0, -1))
                    if (shouldCancel()) throw InterruptedException("cancelled")
                    CryptoUtils.decryptStream(raw, output, pin)
                    downloaded = destFile.length()
                    onProgress(ProgressInfo(100, downloaded, downloaded, 0, 0))
                } else {
                    val buffer = ByteArray(NetPerf.ioBufferSize())
                    var read: Int
                    while (raw.read(buffer).also { read = it } != -1) {
                        if (shouldCancel()) throw InterruptedException("cancelled")
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= NetPerf.PROGRESS_MS || (total > 0 && downloaded >= total)) {
                            val elapsed = (now - startTime).coerceAtLeast(1)
                            val sessionBytes = (downloaded - existing).coerceAtLeast(0)
                            val speed = (sessionBytes * 1000L) / elapsed
                            val percent =
                                if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                else 0
                            val remain =
                                if (speed > 0 && total > downloaded) (total - downloaded) / speed
                                else -1L
                            onProgress(ProgressInfo(percent, downloaded, total, speed, remain))
                            lastReport = now
                        }
                    }
                }
            }

            val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1)
            val sessionBytes = (downloaded - existing).coerceAtLeast(1)
            onProgress(
                ProgressInfo(
                    100,
                    downloaded,
                    total.coerceAtLeast(downloaded),
                    (sessionBytes * 1000L) / elapsed,
                    0
                )
            )
            AppLog.transfer("download done ${destFile.name} ${downloaded}B")
            // success path
        } finally {
            try {
                conn.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    fun partialExists(destFile: File): Boolean =
        destFile.exists() && destFile.length() > 0L

    private fun applyAuth(conn: HttpURLConnection, pin: String, pairingCode: String) {
        if (pin.isNotBlank()) conn.setRequestProperty("X-Naghl-Pin", pin)
        if (pairingCode.isNotBlank()) conn.setRequestProperty("X-Naghl-Code", pairingCode)
    }

    private fun open(url: String, connectMs: Int = NetPerf.CONNECT_MS, readMs: Int = NetPerf.READ_SHORT_MS): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectMs
            readTimeout = readMs
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Connection", "close") // one-shot LAN; avoids half-open keepalives on OEMs
        }
    }

    private fun normalize(address: String): String {
        var a = address.trim()
        if (!a.startsWith("http://") && !a.startsWith("https://")) a = "http://$a"
        return a.trimEnd('/')
    }
}
