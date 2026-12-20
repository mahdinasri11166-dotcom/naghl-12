package com.offlineshare.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Lightweight Wi-Fi risk signals for offline transfer UX.
 */
object WifiSecurity {

    enum class Risk { UNKNOWN, PRIVATE_LAN, HOTSPOT, PUBLIC_LIKE }

    fun assess(context: Context): Risk {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return Risk.UNKNOWN
            val caps = cm.getNetworkCapabilities(net) ?: return Risk.UNKNOWN
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE)
            ) {
                // may still be hotspot tether
            }
            val ip = NetworkUtils.getLocalIpAddress() ?: return Risk.PRIVATE_LAN
            when {
                ip.startsWith("192.168.43.") || ip.startsWith("192.168.137.") ||
                    ip.startsWith("192.168.42.") -> Risk.HOTSPOT
                ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.") ->
                    Risk.PRIVATE_LAN
                else -> Risk.PUBLIC_LIKE
            }
        } catch (_: Exception) {
            Risk.UNKNOWN
        }
    }
}
