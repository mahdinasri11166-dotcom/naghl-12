# بیلد و خروجی APK در گیت‌هاب

## آپلود ریپو
محتوای این ZIP را **در ریشهٔ ریپو** قرار دهید (نه داخل زیرپوشه):

```
settings.gradle.kts
gradlew
gradle/wrapper/
app/
.github/workflows/build-apk.yml
signing.properties
app/keystore/naghl-release.jks
```

## اجرا
1. Push به `main` یا Actions → **Build APK** → Run workflow
2. پس از موفقیت: Artifacts
   - `NaghlNow-full-debug-apk` (همیشه)
   - `NaghlNow-full-release-signed-apk` (در صورت موفقیت R8/امضا)

## دستورات محلی
```bash
./gradlew :app:assembleFullDebug
./gradlew :app:assembleFullRelease
```

## اگر بیلد fail شد
- کل ریشه را جایگزین کنید (آپلود ناقص شایع‌ترین علت است)
- لاگ `Unresolved reference` معمولاً فایل جاافتاده است
- برای release: ProGuard ممکن است نیاز به keep rule داشته باشد؛ debug همیشه نصب‌پذیر است
