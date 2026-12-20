# Deep audit — Naghl Now 4.4.0

Static analysis of all modules, functions, imports, resources, and cross-file coordination.

## Summary

| Metric | Value |
|--------|-------|
| Kotlin files | 62 |
| Activities | 35 (all in Manifest) |
| String keys (FA) | 439 |
| R.string usages | 347 (0 missing) |
| FA / EN / AR gap | 0 |
| Static issues | **0** |

## Checks passed

- package declaration order
- brace balance (QrPayload string `{` only)
- no BOM / smart quotes
- no printStackTrace
- no duplicate class names
- ViewBinding ↔ layout IDs
- AppLog imports where used
- Compose MainActivity FeatureCard
- FileClient / FileServer 2MB buffers
- LanScanner.findByCode ↔ NearbyRadar
- Receive EXTRA_ADDRESS ↔ radar connect
- UdpTransfer.Receiver API
- Prefs app_language
- Translate onProgress
- speed_latency positional `%1$d` `%2$d`
- Gradle compose + JitPack + gradlew JVM opts
- strings.xml well-formed FA/EN/AR

## Modules

| Package | Role |
|---------|------|
| `ui/` | Screens (transfer, tools, radar, translate, …) |
| `network/` | HTTP server/client, UDP, Wi-Fi Direct, LAN discovery |
| `utils/` | AppLog, Prefs, Crypto, Locale, Network, Translate client |
| `metadata/` | EXIF / FFmpeg strip |
| `planner/` | reminders |

## Runtime note

This audit is static. Confirm on device/CI:

```bash
./gradlew assembleDebug --stacktrace
```
