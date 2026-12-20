package com.offlineshare.utils

import android.util.LruCache
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Small process-memory LRU. Sized from ~1/32 of max heap (capped) to stay light on low-RAM phones.
 */
object MemoryCache {

    data class Entry<T>(val value: T, val expiresAt: Long)

    // ~1/32 of max heap, between 256KB and 2MB of tracked cache budget
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024 / 32).toInt().coerceIn(256, 2048)

    private val infoCache = object : LruCache<String, Entry<Any>>(maxKb / 4) {
        override fun sizeOf(key: String, value: Entry<Any>): Int =
            (key.length + 48).coerceAtLeast(16)
    }

    private val blobCache = object : LruCache<String, Entry<ByteArray>>(maxKb * 3 / 4) {
        override fun sizeOf(key: String, value: Entry<ByteArray>): Int =
            (value.value.size / 1024).coerceAtLeast(1)
    }

    private val hits = AtomicInteger(0)
    private val misses = AtomicInteger(0)
    private val lastTrim = AtomicLong(0)

    @Suppress("UNCHECKED_CAST")
    fun <T> get(key: String): T? {
        val e = infoCache.get(key) ?: run {
            misses.incrementAndGet()
            return null
        }
        if (e.expiresAt < System.currentTimeMillis()) {
            infoCache.remove(key)
            misses.incrementAndGet()
            return null
        }
        hits.incrementAndGet()
        return e.value as? T
    }

    fun put(key: String, value: Any, ttlMs: Long = 4_000L) {
        infoCache.put(key, Entry(value, System.currentTimeMillis() + ttlMs.coerceAtLeast(300L)))
    }

    fun getBytes(key: String): ByteArray? {
        val e = blobCache.get(key) ?: return null
        if (e.expiresAt < System.currentTimeMillis()) {
            blobCache.remove(key)
            return null
        }
        return e.value
    }

    fun putBytes(key: String, value: ByteArray, ttlMs: Long = 15_000L) {
        if (value.size > 512 * 1024) return // skip >512KB
        blobCache.put(key, Entry(value, System.currentTimeMillis() + ttlMs))
    }

    fun clear() {
        infoCache.evictAll()
        blobCache.evictAll()
        System.gc()
    }

    fun trim() {
        infoCache.trimToSize((infoCache.maxSize() / 3).coerceAtLeast(1))
        blobCache.trimToSize((blobCache.maxSize() / 3).coerceAtLeast(1))
        lastTrim.set(System.currentTimeMillis())
    }

    fun stats(): String =
        "hits=${hits.get()} misses=${misses.get()} info=${infoCache.size()}/${infoCache.maxSize()} " +
            "blob=${blobCache.size()}/${blobCache.maxSize()} heap=${heapSummary()}"

    fun heapSummary(): String {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val max = rt.maxMemory() / (1024 * 1024)
        return "${used}MB/${max}MB"
    }
}
