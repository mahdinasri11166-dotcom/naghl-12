# Coroutine & networking architecture (v4.7.0)

## UI layer
- `lifecycleScope.launch` for screen work
- Cancellation via `isActive` / Job cancel on destroy

## FileClient
- Blocking: `getInfo`, `listFiles`, `download` (HttpURLConnection)
- Suspend: `getInfoAsync`, `listFilesAsync`, `downloadAsync` → `Dispatchers.IO`
- Download loop cooperates with cancellation (`shouldCancel` + Job)

## FileServer / LAN / UDP
- Still Executor-based for blocking `ServerSocket.accept` / UDP
- Safe for long-lived sockets; UI never blocks on main thread

## NetworkScopes
- `serviceScope()` / `appIo` for non-UI IO if needed later
