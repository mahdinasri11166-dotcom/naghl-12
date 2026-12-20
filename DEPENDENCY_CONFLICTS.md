# حل تداخل کتابخانه‌ها

## Packaging
- `pickFirsts` برای META-INF (لایسنس تکراری)
- `pickFirsts` برای `libc++_shared.so` (FFmpeg + Tesseract + ML Kit)

## ResolutionStrategy
- force نسخه یکسان AndroidX Core / AppCompat / Lifecycle / Coroutines
- مسدود کردن `com.android.support` قدیمی (به‌سمت AndroidX)

## ZXing
- exclude گروه `com.android.support`

## Compose
- یک BOM برای جلوگیری از تداخل نسخه UI
