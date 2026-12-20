# امضای دیجیتال APK

## فایل‌ها
- `app/keystore/naghl-release.jks` — RSA 2048
- `signing.properties` — رمز و alias
- `signingConfigs.release` در `app/build.gradle.kts`

## بیلد
```bash
./gradlew :app:assembleFullRelease
```
خروجی امضاشده: `app/build/outputs/apk/full/release/*.apk`

## GitHub
اگر Secrets تعریف شود (`SIGNING_KEYSTORE_BASE64` و …) از آن‌ها استفاده می‌شود؛ وگرنه keystore دموی داخل ریپو.

**برای استور:** keystore اختصاصی بسازید و در Secrets نگه دارید.
