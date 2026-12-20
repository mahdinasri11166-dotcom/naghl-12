package com.offlineshare.network

/**
 * Network throughput helpers for LAN (Wi‑Fi Direct / hotspot).
 * Adaptive buffers balance speed vs RAM on low-end devices.
 */
object NetPerf {
    /** 256KB … 1MB depending on free heap */
    fun ioBufferSize(): Int {
        val free = Runtime.getRuntime().freeMemory()
        return when {
            free > 96L * 1024 * 1024 -> 1024 * 1024      // 1 MB
            free > 48L * 1024 * 1024 -> 512 * 1024       // 512 KB
            else -> 256 * 1024                            // 256 KB
        }
    }

    const val CONNECT_MS = 6_000
    const val READ_SHORT_MS = 10_000
    /** Long read for multi-GB transfers (stall detection) */
    const val READ_TRANSFER_MS = 120_000
    /** UI progress throttle */
    const val PROGRESS_MS = 200L
}
