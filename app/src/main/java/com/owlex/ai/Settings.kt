package com.owlex.ai

import android.content.Context
import com.owlex.ai.ui.theme.ThemeMode

/** The user's settings, kept in SharedPreferences. */
object Settings {
    private const val PREFS = "settings"
    private const val KEY_THEME = "theme"
    private const val KEY_APP_ORDER = "app_order"
    private const val KEY_PINNED_APP = "pinned_app"
    private const val KEY_CHAT_MODEL = "chat_model"
    private const val KEY_LLM_THREADS = "llm_threads"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun themeMode(context: Context): ThemeMode {
        val saved = prefs(context).getString(KEY_THEME, null)
        return ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.System
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME, mode.name).apply()
    }

    /**
     * The saved order of the Apps page. Apps added since it was saved go at the end;
     * apps that no longer exist are dropped.
     */
    fun appOrder(context: Context, all: List<String>): List<String> {
        val saved = prefs(context).getString(KEY_APP_ORDER, null)?.split(',').orEmpty().filter { it in all }
        return saved + all.filter { it !in saved }
    }

    fun setAppOrder(context: Context, order: List<String>) {
        prefs(context).edit().putString(KEY_APP_ORDER, order.joinToString(",")).apply()
    }

    fun chatModel(context: Context): String? = prefs(context).getString(KEY_CHAT_MODEL, null)

    fun setChatModel(context: Context, id: String?) {
        prefs(context).edit().putString(KEY_CHAT_MODEL, id).apply()
    }

    /** Threads for running models, picked by the speed test; 0 means not tested yet. */
    fun llmThreads(context: Context): Int = prefs(context).getInt(KEY_LLM_THREADS, 0)

    fun setLlmThreads(context: Context, threads: Int) {
        prefs(context).edit().putInt(KEY_LLM_THREADS, threads).apply()
    }

    fun pinnedApp(context: Context): String? = prefs(context).getString(KEY_PINNED_APP, null)

    fun setPinnedApp(context: Context, id: String?) {
        prefs(context).edit().putString(KEY_PINNED_APP, id).apply()
    }
}
