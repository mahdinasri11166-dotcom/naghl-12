# Synchronization & storage architecture (v4.12.0)

## Offline LAN sync (no cloud)

| Channel | Mechanism | Notes |
|---------|-----------|--------|
| File transfer | HTTP on hotspot / Wi-Fi Direct | Resume via Range |
| Discovery | UDP LAN advertise + QR / 6-digit code | |
| Chat | HTTP poll `/chat?since=` + POST | In-memory `ChatHub` on host |
| Receipts | `/chat/ack` delivered + read | Ticks ✓ / ✓✓ / blue |

Chat is **host-authoritative**: guest polls; full snapshot every 8 polls refreshes tick status.

## Local persistence

| Data | Store | Why |
|------|--------|-----|
| Settings / PIN flags | SharedPreferences | Small key-values |
| Transfer history | **SQLite** `LocalDb` | Append + index by time |
| Integrity chain | **SQLite** `LocalDb` | Avoid huge JSON rewrite |
| Planner notes/events | SharedPreferences JSON | Small lists |
| Chat messages | RAM only (session) | Cleared when server restarts |

## Performance

- SQLite singleton, indexed history
- History/integrity no longer rewrite full JSON on every event
- Chat poll interval ~800ms; full sync less frequent
- Prefs stats still `apply()` (async disk)
