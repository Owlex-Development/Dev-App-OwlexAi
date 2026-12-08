package com.owlex.ai

import android.content.Context
import com.owlex.ai.ui.theme.ThemeMode

/** The user's settings, kept in SharedPreferences. */
object Settings {
    private const val PREFS = "settings"
    private const val KEY_THEME = "theme"

    fun themeMode(context: Context): ThemeMode {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null)
        return ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.System
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, mode.name).apply()
    }
}
