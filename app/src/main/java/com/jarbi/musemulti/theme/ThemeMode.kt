package com.jarbi.musemulti.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

/**
 * Light/dark mode (0.1.6, user 4 Des 12:05 WIB): the hero card's
 * button is a theme switch, and the whole app follows the chosen
 * mode. The choice is stored in SharedPreferences `museking_prefs`
 * (same file as the language) under `app_theme_mode`.
 *
 * Default is SYSTEM — a fresh install follows the device, so it
 * matches the user's phone (dark mode) without any tap. Once the
 * user taps the switch, the choice is LIGHT or DARK explicitly and
 * the device setting no longer matters.
 */
enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            values().firstOrNull { it.key == key } ?: SYSTEM
    }
}

object ThemeModeStore {
    private const val PREFS = "museking_prefs"
    private const val KEY_THEME_MODE = "app_theme_mode"

    fun getSaved(context: Context): ThemeMode {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null))
    }

    fun set(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME_MODE, mode.key).apply()
    }

    /**
     * Effective dark flag, usable outside Compose (SessionActivity).
     * SYSTEM reads the device's current night mode from the
     * configuration.
     */
    fun isDark(context: Context): Boolean = when (getSaved(context)) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> {
            val night = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
            night == Configuration.UI_MODE_NIGHT_YES
        }
    }
}

/** Effective dark flag inside Compose: SYSTEM follows the device. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}
