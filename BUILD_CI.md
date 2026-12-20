# CI Build checklist

1. Upload ZIP contents to **repo root** (gradlew next to settings.gradle.kts).
2. Actions → Build APK → Run workflow.
3. Download artifact `NaghlNow-full-debug-apk`.

## Local
```bash
chmod +x gradlew
./gradlew :app:assembleFullDebug
./gradlew :app:assembleFullRelease
```

## Fixed historically
- duplicate tool_qr / bare & in strings
- Prefs object closed early (p + translate/log methods)
- isActive import
- R imports
