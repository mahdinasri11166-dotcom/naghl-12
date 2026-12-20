# بهینه‌سازی بیلد Gradle

## فعال‌شده
- Parallel + build cache + configuration cache
- Kotlin incremental
- Parallel GC / 4GB heap
- nonTransitive R class
- ABI فقط arm (armeabi-v7a, arm64-v8a)
- resourceConfigurations: fa, en, ar
- Compose BOM برای یک نسخه بودن UI libs
- R8 fullMode خاموش (پایداری release)

## دستورات سریع
```bash
./gradlew :app:assembleFullDebug --build-cache
./gradlew :app:assembleFullRelease
./gradlew clean
```

## وابستگی‌ها
- Core + Compose: همه flavorها
- FFmpeg / ML Kit / Tesseract: implementation (سورس مشترک)
- JitPack فقط یک بار در settings.gradle.kts
