package com.offlineshare.utils

import android.app.Activity
import android.view.WindowManager
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Security helpers: screen privacy, PIN hashing, constant-time compare.
 */
object SecurityUtils {

    private const val PBKDF2_ITER = 120_000
    private const val KEY_LEN = 256

    /** Prevent screenshots / recents preview on sensitive screens. */
    fun enableFlagSecure(activity: Activity) {
        activity.window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
    }

    fun disableFlagSecure(activity: Activity) {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun hashPin(pin: String, salt: ByteArray = randomSalt()): Pair<String, String> {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITER, KEY_LEN)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = skf.generateSecret(spec).encoded
        return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP) to
            android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, hashB64: String, saltB64: String): Boolean {
        return try {
            val salt = android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
            val expected = android.util.Base64.decode(hashB64, android.util.Base64.NO_WRAP)
            val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITER, KEY_LEN)
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val actual = skf.generateSecret(spec).encoded
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }

    fun randomSalt(size: Int = 16): ByteArray {
        val s = ByteArray(size)
        SecureRandom().nextBytes(s)
        return s
    }

    /** Redact secrets in log lines. */
    fun redact(msg: String): String =
        msg.replace(Regex("""(?i)(pin|password|token|key)=[^\s&,]+"""), "$1=***")
}
