package com.offlineshare.utils

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object Prefs {
    private const val NAME = "naghlnow_prefs"
    private const val MAX_HISTORY = 50

    /** 0=off, 1=gps-ish light (strip on), 2=full strip (default) */
    const val PRIVACY_OFF = 0
    const val PRIVACY_STANDARD = 1
    const val PRIVACY_MAX = 2

    private fun p(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun isStripMetadata(ctx: Context): Boolean =
        getPrivacyProfile(ctx) != PRIVACY_OFF

    fun setStripMetadata(ctx: Context, v: Boolean) {
        setPrivacyProfile(ctx, if (v) PRIVACY_MAX else PRIVACY_OFF)
    }

    fun getPrivacyProfile(ctx: Context): Int =
        p(ctx).getInt("privacy_profile", PRIVACY_MAX)

    fun setPrivacyProfile(ctx: Context, level: Int) {
        p(ctx).edit()
            .putInt("privacy_profile", level.coerceIn(0, 2))
            .putBoolean("strip_metadata", level != PRIVACY_OFF)
            .apply()
    }

    fun isCompressImages(ctx: Context) = p(ctx).getBoolean("compress_images", false)
    fun setCompressImages(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("compress_images", v).apply()

    fun getDeviceName(ctx: Context): String {
        val saved = p(ctx).getString("device_name", null)
        if (!saved.isNullOrBlank()) return saved
        return android.os.Build.MODEL ?: "نقل‌نو"
    }

    fun setDeviceName(ctx: Context, name: String) =
        p(ctx).edit().putString("device_name", name.trim().ifBlank { null }).apply()

    fun getTransferPin(ctx: Context): String {
        // Legacy plain pin (migrated on next set)
        return p(ctx).getString("transfer_pin", "") ?: ""
    }

    fun hasTransferPin(ctx: Context): Boolean {
        val h = p(ctx).getString("transfer_pin_hash", null)
        val plain = p(ctx).getString("transfer_pin", null)
        return !h.isNullOrBlank() || !plain.isNullOrBlank()
    }

    fun verifyTransferPin(ctx: Context, pin: String): Boolean {
        val hash = p(ctx).getString("transfer_pin_hash", null)
        val salt = p(ctx).getString("transfer_pin_salt", null)
        if (!hash.isNullOrBlank() && !salt.isNullOrBlank()) {
            return SecurityUtils.verifyPin(pin, hash, salt)
        }
        val plain = p(ctx).getString("transfer_pin", "") ?: ""
        return plain.isNotEmpty() && plain == pin
    }

    fun setTransferPin(ctx: Context, pin: String) {
        val trimmed = pin.trim()
        if (trimmed.isEmpty()) {
            p(ctx).edit()
                .remove("transfer_pin")
                .remove("transfer_pin_hash")
                .remove("transfer_pin_salt")
                .apply()
            return
        }
        // Hash for verification; plain kept only in MODE_PRIVATE prefs (backup disabled)
        // and used as AES passphrase during an active transfer session.
        val (hash, salt) = SecurityUtils.hashPin(trimmed)
        p(ctx).edit()
            .putString("transfer_pin", trimmed)
            .putString("transfer_pin_hash", hash)
            .putString("transfer_pin_salt", salt)
            .apply()
    }


    fun getDownloadTreeUri(ctx: Context): String? =
        p(ctx).getString("download_tree_uri", null)

    fun setDownloadTreeUri(ctx: Context, uri: String?) {
        p(ctx).edit().putString("download_tree_uri", uri).apply()
    }

    fun getBytesSent(ctx: Context) = p(ctx).getLong("bytes_sent", 0L)
    fun getBytesReceived(ctx: Context) = p(ctx).getLong("bytes_received", 0L)
    fun getTransferCount(ctx: Context) = p(ctx).getInt("transfer_count", 0)

    fun addSent(ctx: Context, bytes: Long) {
        p(ctx).edit()
            .putLong("bytes_sent", getBytesSent(ctx) + bytes.coerceAtLeast(0))
            .putInt("transfer_count", getTransferCount(ctx) + 1)
            .apply()
    }

    fun addReceived(ctx: Context, bytes: Long) {
        p(ctx).edit()
            .putLong("bytes_received", getBytesReceived(ctx) + bytes.coerceAtLeast(0))
            .putInt("transfer_count", getTransferCount(ctx) + 1)
            .apply()
    }

    fun resetStats(ctx: Context) {
        p(ctx).edit()
            .putLong("bytes_sent", 0L)
            .putLong("bytes_received", 0L)
            .putInt("transfer_count", 0)
            .apply()
    }

    fun getLanguage(ctx: Context): String {
        val v = p(ctx).getString("app_language", null)
            ?: p(ctx).getString("language", "fa")
        return v ?: "fa"
    }

    fun setLanguage(ctx: Context, tag: String) {
        p(ctx).edit().putString("app_language", tag).apply()
    }

    fun isOnboardingDone(ctx: Context) = p(ctx).getBoolean("onboarding_done", false)
    fun setOnboardingDone(ctx: Context) =
        p(ctx).edit().putBoolean("onboarding_done", true).apply()

    data class HistoryItem(
        val name: String,
        val direction: String,
        val bytes: Long,
        val time: Long
    )

    fun addHistory(ctx: Context, name: String, direction: String, bytes: Long) {
        try {
            LocalDb.get(ctx).insertHistory(name, direction, bytes.coerceAtLeast(0))
            // one-time migrate legacy JSON if present
            migrateHistoryIfNeeded(ctx)
        } catch (_: Exception) {
            try {
                val arr = JSONArray(p(ctx).getString("history_json", "[]"))
                val obj = JSONObject()
                    .put("name", name)
                    .put("dir", direction)
                    .put("bytes", bytes.coerceAtLeast(0))
                    .put("time", System.currentTimeMillis())
                val next = JSONArray()
                next.put(obj)
                for (i in 0 until minOf(arr.length(), MAX_HISTORY - 1)) {
                    next.put(arr.getJSONObject(i))
                }
                p(ctx).edit().putString("history_json", next.toString()).apply()
            } catch (_: Exception) {}
        }
    }

    private fun migrateHistoryIfNeeded(ctx: Context) {
        val raw = p(ctx).getString("history_json", null) ?: return
        if (raw == "[]") return
        try {
            val arr = JSONArray(raw)
            val db = LocalDb.get(ctx)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                db.insertHistory(
                    o.optString("name"),
                    o.optString("dir"),
                    o.optLong("bytes"),
                    o.optLong("time", System.currentTimeMillis())
                )
            }
            p(ctx).edit().remove("history_json").apply()
        } catch (_: Exception) {}
    }

    fun getHistory(ctx: Context): List<HistoryItem> {
        return try {
            val fromDb = LocalDb.get(ctx).loadHistory(MAX_HISTORY)
            if (fromDb.isNotEmpty()) return fromDb
            val arr = JSONArray(p(ctx).getString("history_json", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(o.optString("name"), o.optString("dir"), o.optLong("bytes"), o.optLong("time"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearHistory(ctx: Context) {
        try { LocalDb.get(ctx).clearHistory() } catch (_: Exception) {}
        p(ctx).edit().putString("history_json", "[]").apply()
    }

    fun getDeviceId(ctx: Context): String {
        var id = p(ctx).getString("device_id", null)
        if (id.isNullOrBlank()) {
            id = java.util.UUID.randomUUID().toString().take(8)
            p(ctx).edit().putString("device_id", id).apply()
        }
        return id
    }

    /** Absolute path to local avatar file, or null for default. */
    fun getAvatarPath(ctx: Context): String? =
        p(ctx).getString("avatar_path", null)

    fun setAvatarPath(ctx: Context, path: String?) {
        p(ctx).edit().putString("avatar_path", path).apply()
    }

    fun getAvatarPreset(ctx: Context): Int =
        p(ctx).getInt("avatar_preset", 0)

    fun setAvatarPreset(ctx: Context, index: Int) {
        p(ctx).edit().putInt("avatar_preset", index.coerceIn(0, 5)).apply()
    }

    /** @deprecated use hash; kept for migration */
    fun getSafeBoxPin(ctx: Context): String? =
        p(ctx).getString("safebox_pin", null)

    fun setSafeBoxPin(ctx: Context, pin: String) {
        // migrate path still sets plain then SafeBox overwrites with hash
        p(ctx).edit().putString("safebox_pin", pin).apply()
    }

    fun getSafeBoxPinHash(ctx: Context): String? =
        p(ctx).getString("safebox_pin_hash", null)

    fun setSafeBoxPinHash(ctx: Context, hash: String) {
        p(ctx).edit().putString("safebox_pin_hash", hash).remove("safebox_pin").apply()
    }

    fun getSafeBoxSalt(ctx: Context): String? =
        p(ctx).getString("safebox_salt", null)

    fun setSafeBoxSalt(ctx: Context, saltB64: String) {
        p(ctx).edit().putString("safebox_salt", saltB64).apply()
    }

    fun getGuestUntil(ctx: Context): Long = p(ctx).getLong("guest_until", 0L)
    fun setGuestUntil(ctx: Context, until: Long) {
        p(ctx).edit().putLong("guest_until", until).apply()
    }

    fun setLastTransferSpeed(ctx: Context, bytesPerSec: Long) {
        p(ctx).edit().putLong("last_speed", bytesPerSec).apply()
    }
    fun getLastTransferSpeed(ctx: Context): Long = p(ctx).getLong("last_speed", 0L)
    fun setLastTransferName(ctx: Context, name: String) {
        p(ctx).edit().putString("last_transfer_name", name).apply()
    }
    fun getLastTransferName(ctx: Context): String =
        p(ctx).getString("last_transfer_name", "") ?: ""

    fun getTranslateFrom(ctx: Context) = p(ctx).getString("tr_from", "auto") ?: "auto"
    fun setTranslateFrom(ctx: Context, code: String) =
        p(ctx).edit().putString("tr_from", code).apply()

    fun getTranslateTo(ctx: Context) = p(ctx).getString("tr_to", "en") ?: "en"
    fun setTranslateTo(ctx: Context, code: String) =
        p(ctx).edit().putString("tr_to", code).apply()

    fun isFileLogEnabled(ctx: Context) = p(ctx).getBoolean("file_log", false)
    fun setFileLogEnabled(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("file_log", v).apply()

    fun getLogMinLevel(ctx: Context) = p(ctx).getInt("log_min_level", android.util.Log.DEBUG)
    fun setLogMinLevel(ctx: Context, level: Int) =
        p(ctx).edit().putInt("log_min_level", level).apply()

    fun setLastTranslation(ctx: Context, source: String, result: String) {
        p(ctx).edit()
            .putString("last_tr_src", source.take(500))
            .putString("last_tr_res", result.take(4000))
            .apply()
    }

    fun getLastTranslationSource(ctx: Context): String =
        p(ctx).getString("last_tr_src", "") ?: ""

    fun getLastTranslationResult(ctx: Context): String =
        p(ctx).getString("last_tr_res", "") ?: ""

    fun isGuestMode(ctx: Context) = p(ctx).getBoolean("guest_mode", false)
    fun setGuestMode(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("guest_mode", v).apply()

    /** If true, transfer PIN is kept only in SessionPin (memory), not in prefs. */
    fun isSessionPinOnly(ctx: Context) = p(ctx).getBoolean("session_pin_only", true)
    fun setSessionPinOnly(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("session_pin_only", v).apply()

    fun isConfirmPeer(ctx: Context) = p(ctx).getBoolean("confirm_peer", true)
    fun setConfirmPeer(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("confirm_peer", v).apply()

    fun isWifiHintShown(ctx: Context) = p(ctx).getBoolean("wifi_hint_shown", false)
    fun setWifiHintShown(ctx: Context) =
        p(ctx).edit().putBoolean("wifi_hint_shown", true).apply()

    fun getTransferStatsSummary(ctx: Context): String {
        val sent = getBytesSent(ctx)
        val recv = getBytesReceived(ctx)
        val n = getTransferCount(ctx)
        return "n=$n;sent=$sent;recv=$recv"
    }
}
