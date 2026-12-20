# SQLite indexes & queries (LocalDb v3)

## Indexes

| Table | Index | Purpose |
|-------|--------|---------|
| history | `idx_history_time (time DESC)` | Latest list |
| history | `idx_history_dir (dir)` | Filter sent/received |
| history | `idx_history_dir_time (dir, time DESC)` | Filtered list |
| history | `idx_history_name (name)` | LIKE search |
| integrity | `idx_integrity_time` | Time browse |
| integrity | `idx_integrity_sha` | Lookup by hash |
| network_cache | `idx_net_cache_exp` | Purge expired |
| network_cache | `idx_net_cache_created` | Age stats |

PRAGMA: WAL, `synchronous=NORMAL`, `ANALYZE` on upgrade to v3.

## Trim history
```sql
DELETE FROM history WHERE id NOT IN (
  SELECT id FROM (
    SELECT id FROM history ORDER BY time DESC, id DESC LIMIT 200
  )
);
```

## Memory cache
`MemoryCache` (LruCache): hot `/info` objects in RAM + optional blobs; trimmed on `onTrimMemory`.
