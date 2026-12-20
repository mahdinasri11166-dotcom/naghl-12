package com.offlineshare.network

import android.content.Context
import com.offlineshare.utils.LocalDb
import com.offlineshare.utils.MemoryCache
import org.json.JSONObject

/**
 * Short-TTL cache for LAN /info and peer discovery results to cut repeat HTTP/UDP work.
 */
object NetworkCache {

    private const val TTL_INFO_MS = 4_000L
    private const val TTL_PEER_MS = 8_000L

    fun getInfo(context: Context, address: String): FileClient.ServerInfo? {
        val key = "info:${normalize(address)}"
        MemoryCache.get<FileClient.ServerInfo>(key)?.let { return it }
        val raw = LocalDb.get(context).getNetworkCache(key) ?: return null
        return try {
            val o = JSONObject(raw)
            val info = FileClient.ServerInfo(
                device = o.optString("device").ifBlank { null },
                pinRequired = o.optBoolean("pin"),
                fileCount = o.optInt("files"),
                protocol = o.optInt("protocol", 1)
            )
            MemoryCache.put(key, info, TTL_INFO_MS)
            info
        } catch (_: Exception) {
            null
        }
    }

    fun putInfo(context: Context, address: String, info: FileClient.ServerInfo) {
        val key = "info:${normalize(address)}"
        MemoryCache.put(key, info, TTL_INFO_MS)
        val o = JSONObject()
            .put("device", info.device ?: "")
            .put("pin", info.pinRequired)
            .put("files", info.fileCount)
            .put("protocol", info.protocol)
        LocalDb.get(context).putNetworkCache(key, o.toString(), TTL_INFO_MS)
    }

    fun getPeerJson(context: Context, key: String): String? =
        LocalDb.get(context).getNetworkCache("peer:$key")

    fun putPeerJson(context: Context, key: String, json: String) {
        LocalDb.get(context).putNetworkCache("peer:$key", json, TTL_PEER_MS)
    }

    fun purge(context: Context) {
        LocalDb.get(context).purgeExpiredNetworkCache()
    }

    fun clear(context: Context) {
        MemoryCache.clear()
        LocalDb.get(context).clearNetworkCache()
    }

    private fun normalize(address: String): String {
        var a = address.trim().lowercase()
        if (a.startsWith("http://")) a = a.removePrefix("http://")
        if (a.startsWith("https://")) a = a.removePrefix("https://")
        return a.trimEnd('/')
    }
}
