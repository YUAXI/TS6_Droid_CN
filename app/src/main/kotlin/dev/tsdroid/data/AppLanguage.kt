package dev.tsdroid.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The cold-start read may finish after the user has already chosen a new language. */
internal class LanguageCache {
    private val tag = MutableStateFlow<String?>(null)
    val current = tag.asStateFlow()

    suspend fun load(read: suspend () -> String): String {
        current.value?.let { return it }
        tag.compareAndSet(null, read())
        return checkNotNull(current.value)
    }

    suspend fun save(language: String, persist: suspend () -> Unit) {
        persist()
        tag.value = language
    }
}

internal val appLanguage = LanguageCache()

internal fun appLocale(tag: String?): Locale = when (tag) {
    "fr" -> Locale.FRENCH
    "en" -> Locale.ENGLISH
    else -> Locale.SIMPLIFIED_CHINESE
}

/** Only override the locale. Never modify the system's shared Configuration. */
internal fun Context.localized(tag: String? = appLanguage.current.value): Context {
    val locale = appLocale(tag)
    return createConfigurationContext(Configuration().apply { setLocale(locale) })
}
