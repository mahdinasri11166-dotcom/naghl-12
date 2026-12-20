package com.offlineshare.utils

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Local hash-chain integrity log (blockchain-*inspired*, not a distributed ledger).
 *
 * Each entry: index, timestamp, file name, size, sha256, prevHash, entryHash.
 * entryHash = SHA-256(index|ts|name|size|sha256|prevHash)
 * First prevHash = 64 zeros.
 *
 * Purpose: detect local tampering of the transfer history; not a public blockchain.
 */
object IntegrityChain {

    private const val PREFS = "naghl_integrity_chain"
    private const val KEY = "entries"
    private val GENESIS = "0".repeat(64)

    data class Entry(
        val index: Int,
        val timeMs: Long,
        val name: String,
        val size: Long,
        val contentSha256: String,
        val prevHash: String,
        val entryHash: String,
        val direction: String
    )

    fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Bytes(data: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(data)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun entryHash(
        index: Int,
        timeMs: Long,
        name: String,
        size: Long,
        contentSha256: String,
        prevHash: String,
        direction: String
    ): String {
        val payload = "$index|$timeMs|$name|$size|$contentSha256|$prevHash|$direction"
        return sha256Bytes(payload.toByteArray(Charsets.UTF_8))
    }

    fun append(
        context: Context,
        name: String,
        size: Long,
        contentSha256: String,
        direction: String
    ): Entry {
        val db = LocalDb.get(context)
        val index = try {
            db.nextIntegrityIndex()
        } catch (_: Exception) {
            load(context).size
        }
        val prev = load(context).lastOrNull()?.entryHash ?: GENESIS
        val time = System.currentTimeMillis()
        val hash = entryHash(index, time, name, size, contentSha256, prev, direction)
        val e = Entry(index, time, name, size, contentSha256, prev, hash, direction)
        try {
            db.insertIntegrity(index, time, name, size, contentSha256, prev, hash, direction)
        } catch (_: Exception) {
            // fallback prefs
            val list = loadFromPrefs(context).toMutableList()
            list.add(e)
            saveToPrefs(context, if (list.size > 200) list.takeLast(200) else list)
        }
        AppLog.i(AppLog.Cat.CRYPTO, "integrity #$index ${direction} ${name.take(40)} ${contentSha256.take(12)}…")
        return e
    }

    fun load(context: Context): List<Entry> {
        return try {
            val fromDb = LocalDb.get(context).loadIntegrity()
            if (fromDb.isNotEmpty()) fromDb else loadFromPrefs(context)
        } catch (_: Exception) {
            loadFromPrefs(context)
        }
    }

    private fun loadFromPrefs(context: Context): List<Entry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        Entry(
                            index = o.getInt("i"),
                            timeMs = o.getLong("t"),
                            name = o.getString("n"),
                            size = o.getLong("s"),
                            contentSha256 = o.getString("c"),
                            prevHash = o.getString("p"),
                            entryHash = o.getString("h"),
                            direction = o.optString("d", "?")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Returns null if chain is valid; otherwise error message. */
    fun verify(context: Context): String? {
        val list = load(context)
        var prev = GENESIS
        for (e in list) {
            val expect = entryHash(e.index, e.timeMs, e.name, e.size, e.contentSha256, e.prevHash, e.direction)
            if (e.prevHash != prev) return "prev mismatch at #${e.index}"
            if (e.entryHash != expect) return "hash mismatch at #${e.index}"
            prev = e.entryHash
        }
        return null
    }

    private fun saveToPrefs(context: Context, list: List<Entry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("i", e.index)
                    .put("t", e.timeMs)
                    .put("n", e.name)
                    .put("s", e.size)
                    .put("c", e.contentSha256)
                    .put("p", e.prevHash)
                    .put("h", e.entryHash)
                    .put("d", e.direction)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}
