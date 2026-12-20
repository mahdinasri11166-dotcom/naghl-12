package com.offlineshare.utils

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * SQLite store: transfer history, integrity chain, network cache.
 * Queries are parameterized; WAL enabled for concurrent read/write.
 */
class LocalDb private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
        db.execSQL("PRAGMA foreign_keys=ON")
        db.execSQL("PRAGMA synchronous=NORMAL")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE history (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              name TEXT NOT NULL,
              dir TEXT NOT NULL,
              bytes INTEGER NOT NULL DEFAULT 0,
              time INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_time ON history(time DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_dir ON history(dir)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_dir_time ON history(dir, time DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_name ON history(name)")

        db.execSQL(
            """
            CREATE TABLE integrity (
              idx INTEGER PRIMARY KEY,
              time_ms INTEGER NOT NULL,
              name TEXT NOT NULL,
              size INTEGER NOT NULL,
              content_sha TEXT NOT NULL,
              prev_hash TEXT NOT NULL,
              entry_hash TEXT NOT NULL,
              direction TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_integrity_time ON integrity(time_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_integrity_sha ON integrity(content_sha)")

        db.execSQL(
            """
            CREATE TABLE network_cache (
              cache_key TEXT PRIMARY KEY NOT NULL,
              payload TEXT NOT NULL,
              created_at INTEGER NOT NULL,
              expires_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_net_cache_exp ON network_cache(expires_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS network_cache (
                  cache_key TEXT PRIMARY KEY NOT NULL,
                  payload TEXT NOT NULL,
                  created_at INTEGER NOT NULL,
                  expires_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_net_cache_exp ON network_cache(expires_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_dir ON history(dir)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_integrity_time ON integrity(time_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_integrity_sha ON integrity(content_sha)")
        }
    }

    // —— History ——

    fun insertHistory(name: String, dir: String, bytes: Long, time: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insert(
                "history", null,
                ContentValues().apply {
                    put("name", name.take(240))
                    put("dir", dir.take(16))
                    put("bytes", bytes)
                    put("time", time)
                }
            )
            // Keep newest 200 rows (subquery by id)
            // Keep 200 newest: delete ids not in top-200 by time
            db.execSQL(
                """
                DELETE FROM history WHERE id NOT IN (
                  SELECT id FROM (
                    SELECT id FROM history ORDER BY time DESC, id DESC LIMIT 200
                  )
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadHistory(limit: Int = 100): List<Prefs.HistoryItem> {
        val out = ArrayList<Prefs.HistoryItem>(limit.coerceAtMost(200))
        readableDatabase.rawQuery(
            """
            SELECT name, dir, bytes, time
            FROM history
            ORDER BY time DESC, id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Prefs.HistoryItem(
                        c.getString(0),
                        c.getString(1),
                        c.getLong(2),
                        c.getLong(3)
                    )
                )
            }
        }
        return out
    }

    /** Filtered history: direction sent|received, optional name LIKE. */
    fun queryHistory(
        dir: String? = null,
        nameQuery: String? = null,
        sinceTime: Long = 0L,
        limit: Int = 50
    ): List<Prefs.HistoryItem> {
        val where = StringBuilder("time >= ?")
        val args = ArrayList<String>().apply { add(sinceTime.toString()) }
        if (!dir.isNullOrBlank()) {
            where.append(" AND dir = ?")
            args.add(dir)
        }
        if (!nameQuery.isNullOrBlank()) {
            where.append(" AND name LIKE ?")
            args.add("%${nameQuery.replace("%", "")}%")
        }
        val out = ArrayList<Prefs.HistoryItem>()
        readableDatabase.rawQuery(
            """
            SELECT name, dir, bytes, time
            FROM history
            WHERE $where
            ORDER BY time DESC, id DESC
            LIMIT ?
            """.trimIndent(),
            (args + limit.coerceIn(1, 500).toString()).toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Prefs.HistoryItem(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3)))
            }
        }
        return out
    }

    data class HistoryStats(
        val totalCount: Int,
        val sentCount: Int,
        val receivedCount: Int,
        val totalBytes: Long,
        val sentBytes: Long,
        val receivedBytes: Long
    )

    fun historyStats(): HistoryStats {
        var totalC = 0
        var sentC = 0
        var recvC = 0
        var totalB = 0L
        var sentB = 0L
        var recvB = 0L
        readableDatabase.rawQuery(
            """
            SELECT
              COUNT(*) AS c,
              SUM(bytes) AS b,
              SUM(CASE WHEN dir = 'sent' THEN 1 ELSE 0 END) AS sc,
              SUM(CASE WHEN dir = 'sent' THEN bytes ELSE 0 END) AS sb,
              SUM(CASE WHEN dir = 'received' THEN 1 ELSE 0 END) AS rc,
              SUM(CASE WHEN dir = 'received' THEN bytes ELSE 0 END) AS rb
            FROM history
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                totalC = c.getInt(0)
                totalB = c.getLong(1)
                sentC = c.getInt(2)
                sentB = c.getLong(3)
                recvC = c.getInt(4)
                recvB = c.getLong(5)
            }
        }
        return HistoryStats(totalC, sentC, recvC, totalB, sentB, recvB)
    }

    fun clearHistory() {
        writableDatabase.delete("history", null, null)
    }

    // —— Integrity ——

    fun insertIntegrity(
        idx: Int,
        timeMs: Long,
        name: String,
        size: Long,
        contentSha: String,
        prevHash: String,
        entryHash: String,
        direction: String
    ) {
        writableDatabase.insertWithOnConflict(
            "integrity",
            null,
            ContentValues().apply {
                put("idx", idx)
                put("time_ms", timeMs)
                put("name", name.take(240))
                put("size", size)
                put("content_sha", contentSha)
                put("prev_hash", prevHash)
                put("entry_hash", entryHash)
                put("direction", direction.take(16))
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun loadIntegrity(): List<IntegrityChain.Entry> {
        val out = ArrayList<IntegrityChain.Entry>()
        readableDatabase.rawQuery(
            """
            SELECT idx, time_ms, name, size, content_sha, prev_hash, entry_hash, direction
            FROM integrity
            ORDER BY idx ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    IntegrityChain.Entry(
                        index = c.getInt(0),
                        timeMs = c.getLong(1),
                        name = c.getString(2),
                        size = c.getLong(3),
                        contentSha256 = c.getString(4),
                        prevHash = c.getString(5),
                        entryHash = c.getString(6),
                        direction = c.getString(7)
                    )
                )
            }
        }
        return out
    }

    fun clearIntegrity() {
        writableDatabase.delete("integrity", null, null)
    }

    fun nextIntegrityIndex(): Int {
        readableDatabase.rawQuery("SELECT IFNULL(MAX(idx), -1) FROM integrity", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) + 1 else 0
        }
    }

    // —— Network cache ——

    fun putNetworkCache(key: String, payload: String, ttlMs: Long) {
        val now = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict(
            "network_cache",
            null,
            ContentValues().apply {
                put("cache_key", key.take(200))
                put("payload", payload.take(50_000))
                put("created_at", now)
                put("expires_at", now + ttlMs.coerceAtLeast(1_000L))
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getNetworkCache(key: String): String? {
        val now = System.currentTimeMillis()
        readableDatabase.rawQuery(
            """
            SELECT payload, expires_at FROM network_cache
            WHERE cache_key = ? LIMIT 1
            """.trimIndent(),
            arrayOf(key)
        ).use { c ->
            if (!c.moveToFirst()) return null
            val exp = c.getLong(1)
            if (exp < now) {
                // expired — delete async-ish
                writableDatabase.delete("network_cache", "cache_key = ?", arrayOf(key))
                return null
            }
            return c.getString(0)
        }
    }

    fun purgeExpiredNetworkCache() {
        writableDatabase.delete(
            "network_cache",
            "expires_at < ?",
            arrayOf(System.currentTimeMillis().toString())
        )
    }

    fun clearNetworkCache() {
        writableDatabase.delete("network_cache", null, null)
    }

    fun networkCacheStats(): Pair<Int, Int> {
        var total = 0
        var live = 0
        val now = System.currentTimeMillis()
        readableDatabase.rawQuery(
            "SELECT COUNT(*), SUM(CASE WHEN expires_at >= $now THEN 1 ELSE 0 END) FROM network_cache",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                total = c.getInt(0)
                live = c.getInt(1)
            }
        }
        return total to live
    }

    companion object {
        private const val DB_NAME = "naghl_local.db"
        private const val DB_VERSION = 3

        @Volatile private var instance: LocalDb? = null

        fun get(ctx: Context): LocalDb =
            instance ?: synchronized(this) {
                instance ?: LocalDb(ctx).also { instance = it }
            }
    }
}
