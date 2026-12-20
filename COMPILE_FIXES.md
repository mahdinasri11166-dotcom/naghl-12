# Compile fixes (4.13.4)

## Prefs.kt
- `private fun p(ctx): SharedPreferences` inside `object Prefs`
- Methods: `isFileLogEnabled`, `setFileLogEnabled`, `getLogMinLevel`, `setLogMinLevel`
- Methods: `getTranslateFrom/To`, `setTranslateFrom/To`, `setLastTranslation`
- Do not close `object Prefs` before these methods

## SendActivity.kt
```kotlin
import kotlinx.coroutines.isActive
// or
while (kotlinx.coroutines.isActive && ...)
```

## TranslateActivity.kt
```kotlin
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    ...
}
```
AppLog.e accepts `Throwable?`.

## R
`import com.offlineshare.R` in activities/adapters that reference `R.string` / `R.layout`.
