package com.offlineshare.utils

import android.util.Log

/**
 * Lazy FFmpeg access — never load native lib at process start.
 * Returns false if ABI/device cannot load FFmpegKit.
 */
object FfmpegSafe {
    @Volatile private var available: Boolean? = null

    fun isAvailable(): Boolean {
        available?.let { return it }
        return synchronized(this) {
            available ?: run {
                val ok = try {
                    Class.forName("com.arthenica.ffmpegkit.FFmpegKit")
                    true
                } catch (t: Throwable) {
                    Log.w("FfmpegSafe", "unavailable: ${t.message}")
                    false
                }
                available = ok
                ok
            }
        }
    }
}
