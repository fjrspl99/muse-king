package com.jarbi.musemulti.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * App language: Bahasa Indonesia, English, Chinese, Japanese. The
 * choice is stored in SharedPreferences and applied by wrapping the
 * base context of every Activity (and the Application) — the app has
 * no appcompat dependency, so AppCompatDelegate per-app locales are
 * not available; the manual wrap is the standard pattern and works
 * from minSdk 28.
 *
 * Default (0.1.5): follow the device locale when it is one of the
 * four supported languages, otherwise English — so a fresh install
 * anywhere in the world starts in a language the user can read. A
 * saved choice always wins over the default.
 */
object LocaleHelper {
    const val LANG_INDONESIAN = "in"
    const val LANG_ENGLISH = "en"
    const val LANG_CHINESE = "zh"
    const val LANG_JAPANESE = "ja"

    /** Display names are endonyms on purpose — never translated. */
    val LANGUAGES = listOf(
        LANG_INDONESIAN to "Bahasa Indonesia",
        LANG_ENGLISH to "English",
        LANG_CHINESE to "中文",
        LANG_JAPANESE to "日本語",
    )

    private const val PREFS = "museking_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun localeFor(code: String): Locale = when (code) {
        LANG_ENGLISH -> Locale.ENGLISH
        LANG_CHINESE -> Locale.SIMPLIFIED_CHINESE
        LANG_JAPANESE -> Locale.JAPANESE
        else -> Locale(LANG_INDONESIAN)
    }

    /**
     * Default language: the device locale when it is supported,
     * otherwise English. "id" is accepted alongside "in" — Android
     * reports Indonesian as either code depending on version.
     */
    fun defaultLanguage(): String = when (Locale.getDefault().language) {
        LANG_INDONESIAN, "id" -> LANG_INDONESIAN
        LANG_ENGLISH -> LANG_ENGLISH
        LANG_CHINESE -> LANG_CHINESE
        LANG_JAPANESE -> LANG_JAPANESE
        else -> LANG_ENGLISH
    }

    fun getSavedLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANGUAGE, null) ?: defaultLanguage()
    }

    fun setLanguage(context: Context, code: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, code).apply()
    }

    /** Returns a context whose resources use the saved language. */
    fun wrap(context: Context): Context {
        val locale = localeFor(getSavedLanguage(context))
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
