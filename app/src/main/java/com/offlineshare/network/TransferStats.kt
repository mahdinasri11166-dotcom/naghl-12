package com.offlineshare.network

import java.util.concurrent.atomic.AtomicLong

/**
 * Live upload stats for ShareIt-like speed display on sender.
 */
object TransferStats {
    private val bytesSentSession = AtomicLong(0)
    private val startMs = AtomicLong(0)
    private val lastBytes = AtomicLong(0)
    private val lastMs = AtomicLong(0)
    @Volatile var lastSpeedBps: Long = 0
        private set
    @Volatile var activeDownloads: Int = 0

    fun onServerStart() {
        bytesSentSession.set(0)
        startMs.set(System.currentTimeMillis())
        lastBytes.set(0)
        lastMs.set(System.currentTimeMillis())
        lastSpeedBps = 0
        activeDownloads = 0
    }

    fun addBytes(n: Long) {
        if (n <= 0) return
        val total = bytesSentSession.addAndGet(n)
        val now = System.currentTimeMillis()
        val prevMs = lastMs.get()
        val prevBytes = lastBytes.get()
        val dt = (now - prevMs).coerceAtLeast(1)
        if (dt >= 200) {
            lastSpeedBps = ((total - prevBytes) * 1000L) / dt
            lastBytes.set(total)
            lastMs.set(now)
        }
    }

    fun sessionBytes(): Long = bytesSentSession.get()

    fun avgSpeedBps(): Long {
        val elapsed = (System.currentTimeMillis() - startMs.get()).coerceAtLeast(1)
        return (bytesSentSession.get() * 1000L) / elapsed
    }
}
