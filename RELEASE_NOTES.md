# نقل نو 4.15.0 — نسخه نهایی پایدار

## نیازمندی
- اندروید ۱۰ به بالا (API 29+)
- CPU: ARM 32/64 (`armeabi-v7a`, `arm64-v8a`)

## پایداری
- بدون بارگذاری FFmpeg هنگام روشن شدن اپ
- Application و Locale با try/catch
- اصلاح isActive / shouldCancel برای کامپایل Kotlin
- Prefs کامل (لاگ، ترجمه، تاریخچه)
- strings بدون تکرار و بدون `&` خام

## بیلد گیت‌هاب
```
./gradlew :app:assembleFullDebug
./gradlew :app:assembleFullRelease
```
Artifacts: `NaghlNow-full-debug-apk` و در صورت موفقیت release امضاشده.

## نصب
نسخه قبلی را حذف کنید، سپس APK جدید را نصب کنید.
