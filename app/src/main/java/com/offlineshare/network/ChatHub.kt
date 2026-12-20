package com.offlineshare.network

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * LAN chat hub with delivery + read receipts (✓ / ✓✓ / blue ✓✓).
 */
object ChatHub {
    private const val MAX_MESSAGES = 400

    /** 0=sent on server, 1=delivered to peer, 2=read by peer */
    data class Msg(
        val id: Long,
        val from: String,
        val text: String,
        val timeMs: Long,
        val kind: String = "text",
        val fileName: String = "",
        val edited: Boolean = false,
        val status: Int = 0
    )

    private val seq = AtomicLong(0)
    private val messages = CopyOnWriteArrayList<Msg>()
    private const val MAX = 400

    fun clear() {
        messages.clear()
        seq.set(0)
    }

    fun post(from: String, text: String, kind: String = "text", fileName: String = ""): Msg {
        val clean = text.trim().take(4000)
        val m = Msg(
            id = seq.incrementAndGet(),
            from = from.take(40).ifBlank { "Peer" },
            text = clean,
            timeMs = System.currentTimeMillis(),
            kind = kind,
            fileName = fileName.take(180),
            status = 0
        )
        messages.add(m)
        while (messages.size > MAX) messages.removeAt(0)
        return m
    }

    fun edit(id: Long, from: String, newText: String): Msg? {
        val idx = messages.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val old = messages[idx]
        if (old.from != from || old.kind != "text") return null
        val updated = old.copy(
            text = newText.trim().take(4000),
            edited = true,
            timeMs = System.currentTimeMillis()
        )
        messages[idx] = updated
        return updated
    }

    /** Peer acknowledges delivery of messages up to id (from != peer). */
    fun markDelivered(upToId: Long, reader: String) {
        for (i in messages.indices) {
            val m = messages[i]
            if (m.id <= upToId && m.from != reader && m.status < 1) {
                messages[i] = m.copy(status = 1)
            }
        }
    }

    /** Peer marks messages as read. */
    fun markRead(upToId: Long, reader: String) {
        for (i in messages.indices) {
            val m = messages[i]
            if (m.id <= upToId && m.from != reader && m.status < 2) {
                messages[i] = m.copy(status = 2)
            }
        }
    }

    fun since(afterId: Long): List<Msg> =
        messages.filter { it.id > afterId }

    /** Full snapshot for status refresh (including older status changes). */
    fun snapshot(): List<Msg> = messages.toList()
}
