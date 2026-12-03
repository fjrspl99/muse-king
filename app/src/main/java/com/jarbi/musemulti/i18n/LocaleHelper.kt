package com.jarbi.musemulti.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * App language (user 4 Des 03:47 WIB): Bahasa Indonesia, English,
 * Chinese. The choice is stored in SharedPreferences and applied by
 * wrapping the base context of every Activity (and the Application)
 * — the app has no appcompat dependency, so AppCompatDelegate
 * per-app locales are not available; the manual wrap is the
 * standard pattern and works from minSdk 28.
 *
 * Default is Indonesian: the base values/strings.xml is Indonesian,
 * so forcing the saved language (default "in") keeps the app's
 * behaviour identical to before this feature existed, whatever the
 * phone's system language is.
 */
object LocaleHelper {
    const val LANG_INDONESIAN = "in"
    const val LANG_ENGLISH = "en"
    const val LANG_CHINESE = "zh"

    /** Display names are endonyms on purpose — never translated. */
    val LANGUAGES = listOf(
        LANG_INDONESIAN to "Bahasa Indonesia",
        LANG_ENGLISH to "English",
        LANG_CHINESE to "中文",
    )

    private const val PREFS = "museking_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun localeFor(code: String): Locale = when (code) {
        LANG_ENGLISH -> Locale.ENGLISH
        LANG_CHINESE -> Locale.SIMPLIFIED_CHINESE
        else -> Locale(LANG_INDONESIAN)
    }

    fun getSavedLanguage(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, LANG_INDONESIAN) ?: LANG_INDONESIAN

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
