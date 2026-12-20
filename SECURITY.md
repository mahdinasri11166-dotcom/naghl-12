# Security hardening (v4.5.0)

- `allowBackup=false` + backup/data-extraction rules exclude prefs, safebox, logs
- Transfer PIN: PBKDF2-SHA256 hash (120k) + salt; plain kept only in MODE_PRIVATE for AES session
- Settings does not display existing PIN
- FLAG_SECURE on SafeBox and FileLock
- AppLog redacts pin/password/token patterns
- Network config: system CAs only (no user CA trust)
- Cleartext only for offline LAN transfer (required)
