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
    private const val KEY_TEMPERATURE = "temperature"
    private const val KEY_CONTEXT = "context_size"
    private const val KEY_MAX_REPLY = "max_reply_tokens"
    private const val KEY_LOG_UPLOAD = "log_upload"
    private const val KEY_LINUX_DISTRO = "linux_distro"
    private const val KEY_LINUX_FOR_MODEL = "linux_for_model"

    /** Choices offered on the Settings page. */
    val TEMPERATURES = listOf(0.2f, 0.5f, 0.7f, 1.0f)
    val CONTEXT_SIZES = listOf(2048, 4096, 8192)
    val MAX_REPLIES = listOf(512, 1024, 1536, 3072)
    const val DEFAULT_TEMPERATURE = 0.7f
    const val DEFAULT_CONTEXT = 4096
    const val DEFAULT_MAX_REPLY = 1536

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

    /** The user's Google AI (Gemini API) key, or null. Kept in the app's private storage only. */
    fun googleKey(context: Context): String? = prefs(context).getString("google_key", null)?.takeIf { it.isNotBlank() }

    fun setGoogleKey(context: Context, key: String?) {
        prefs(context).edit().putString("google_key", key?.trim()).apply()
    }

    /** Gemini models hidden because they are not free on the user's key. */
    fun geminiHidden(context: Context): Set<String> = prefs(context).getStringSet("gemini_hidden", emptySet()).orEmpty()

    fun setGeminiHidden(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet("gemini_hidden", ids).apply()
    }

    /** The Gemini models the key could use when last checked, as JSON. */
    fun geminiModels(context: Context): String? = prefs(context).getString("gemini_models", null)

    fun setGeminiModels(context: Context, json: String?) {
        prefs(context).edit().putString("gemini_models", json).apply()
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

    /** How creative replies are: low is focused and repeatable, high is varied. */
    fun temperature(context: Context): Float = prefs(context).getFloat(KEY_TEMPERATURE, DEFAULT_TEMPERATURE)

    fun setTemperature(context: Context, value: Float) {
        prefs(context).edit().putFloat(KEY_TEMPERATURE, value).apply()
    }

    /** How many tokens of the chat the model remembers. Takes effect on the next model load. */
    fun contextSize(context: Context): Int = prefs(context).getInt(KEY_CONTEXT, DEFAULT_CONTEXT)

    fun setContextSize(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_CONTEXT, value).apply()
    }

    /** The longest a reply may be, in tokens. */
    fun maxReplyTokens(context: Context): Int = prefs(context).getInt(KEY_MAX_REPLY, DEFAULT_MAX_REPLY)

    fun setMaxReplyTokens(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_MAX_REPLY, value).apply()
    }

    /** Whether logs are sent to the logs repository on GitHub. On by default. */
    fun logUpload(context: Context): Boolean = prefs(context).getBoolean(KEY_LOG_UPLOAD, true)

    fun setLogUpload(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOG_UPLOAD, on).apply()
    }

    /** The Linux the Terminal opens and the model uses (a [com.owlex.ai.linux.Distro] id). */
    fun linuxDistro(context: Context): String? = prefs(context).getString(KEY_LINUX_DISTRO, null)

    fun setLinuxDistro(context: Context, id: String?) {
        prefs(context).edit().putString(KEY_LINUX_DISTRO, id).apply()
    }

    /** Whether the chat model may run commands in the selected Linux. On by default. */
    fun linuxForModel(context: Context): Boolean = prefs(context).getBoolean(KEY_LINUX_FOR_MODEL, true)

    fun setLinuxForModel(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_LINUX_FOR_MODEL, on).apply()
    }
}
