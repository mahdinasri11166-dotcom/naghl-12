# Implemented roadmap items (v4.6.0)

## Transfer / connection
- Wi-Fi / hotspot same-network reminder on Send
- Live send speed (TransferStats + ticker)
- Peer confirm dialog before download
- Parallel download (2) kept
- Radar + 6-digit code kept
- QS tiles: Send + Receive
- Home screen widget: Send / Receive

## Privacy
- SessionPin memory PIN
- Prefs: session_pin_only, confirm_peer, guest_mode
- FLAG_SECURE / backup rules from 4.5.x

## UX
- Guest mode blocks Send from home
- productFlavors: `full` and `lite` (applicationIdSuffix .lite)

## Build
```bash
./gradlew assembleFullDebug
./gradlew assembleLiteDebug
```
