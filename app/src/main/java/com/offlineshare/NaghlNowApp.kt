package com.offlineshare

import android.app.Application
import android.os.Build
import android.util.Log
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.LocaleHelper

/**
 * Startup must never kill the process on any Android 10+ device.
 * Heavy native libs (FFmpeg) are NOT loaded here.
 */
class NaghlNowApp : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    Log.e(TAG, "Uncaught on ${thread.name}", throwable)
                    AppLog.e(AppLog.Cat.SYSTEM, "uncaught: ${throwable.message}", throwable)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }

        safe("LocalDb") {
            com.offlineshare.utils.LocalDb.get(this).purgeExpiredNetworkCache()
        }
        safe("AppLog") { AppLog.init(this) }
        safe("Locale") { LocaleHelper.applyFromPrefs(this) }
        safe("info") {
            AppLog.i(
                AppLog.Cat.SYSTEM,
                "boot sdk=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.joinToString()}"
            )
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        safe("trim") {
            if (level >= TRIM_MEMORY_RUNNING_LOW || level >= TRIM_MEMORY_UI_HIDDEN) {
                com.offlineshare.utils.MemoryCache.trim()
            }
            if (level >= TRIM_MEMORY_COMPLETE) {
                com.offlineshare.utils.MemoryCache.clear()
            }
        }
    }

    private inline fun safe(label: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.w(TAG, "skip $label: ${t.message}", t)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        safe("lowMem") {
            com.offlineshare.utils.MemoryCache.clear()
            com.offlineshare.network.ChatHub.clear()
        }
    }

    companion object {
        private const val TAG = "NaghlNowApp"
    }
}
