package com.owlex.ai.llm

import android.content.Context
import com.owlex.ai.AppLog
import com.owlex.ai.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Google's Gemini API, with the user's own key (free from Google AI Studio). Its models sit
 * in the model picker and work everywhere: chats and projects with their Linux. The key never goes in a URL or the log.
 */
object Gemini {
    private const val TAG = "Gemini"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

    data class Model(val id: String, val name: String)

    /** Used until the key's own list arrives. */
    private val DEFAULTS = listOf(Model("gemini-flash-lite-latest", "Gemini Flash-Lite"), Model("gemini-flash-latest", "Gemini Flash"))

    /**
     * Text models with no free use (limit 0 in AI Studio's free tier, Dec 2026). Others
     * found to have none are hidden when Google says so (see [hide]).
     */
    private val PAID = Regex("""\b(neon|carbon|argon)\b|-pro\b| pro\b""", RegexOption.IGNORE_CASE)

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _models = MutableStateFlow<List<Model>>(emptyList())
    /** The models the key can use; empty without a key. */
    val models: StateFlow<List<Model>> = _models.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        Quota.init(app)
        if (key() == null) return
        _models.value = Settings.geminiModels(app)?.let(::parseCached) ?: DEFAULTS
        scope.launch { runCatching { refresh() } }
    }

    /** The creativity picked in Settings. */
    fun temperature(): Float = Settings.temperature(app)

    fun key(): String? = if (::app.isInitialized) Settings.googleKey(app) else null

    /** Checks [key] with Google, saves it and loads its models; returns an error, or null. */
    suspend fun setKey(key: String): String? = withContext(Dispatchers.IO) {
        val list = try {
            listModels(key.trim())
        } catch (e: Exception) {
            return@withContext e.message ?: "Could not reach Google"
        }
        Settings.setGoogleKey(app, key.trim())
        save(list)
        com.owlex.ai.linux.LinuxEnv.stopAllModelShells()
        AppLog.i(TAG, "Key saved; ${list.size} models")
        null
    }

    /** Hides [modelId] from the picker for good: Google said it is not free on this key. */
    private fun hide(modelId: String) {
        Settings.setGeminiHidden(app, Settings.geminiHidden(app) + modelId)
        _models.value = _models.value.filter { it.id != modelId }
        Settings.setGeminiModels(app, JSONArray(_models.value.map { JSONObject().put("id", it.id).put("name", it.name) }).toString())
        AppLog.w(TAG, "$modelId has no free use; hidden")
    }

    /** How many models were hidden as not free. */
    fun hiddenCount(): Int = Settings.geminiHidden(app).size

    /** Shows the hidden models again (for a key with billing, or a new free tier). */
    suspend fun unhideAll() {
        Settings.setGeminiHidden(app, emptySet())
        runCatching { refresh() }
    }

    fun removeKey() {
        Settings.setGoogleKey(app, null)
        Settings.setGeminiModels(app, null)
        Settings.setGeminiHidden(app, emptySet())
        _models.value = emptyList()
        com.owlex.ai.linux.LinuxEnv.stopAllModelShells()
        AppLog.i(TAG, "Key removed")
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val key = key() ?: return@withContext
        save(listModels(key))
    }

    private fun save(list: List<Model>) {
        val chosen = list.ifEmpty { DEFAULTS }
        _models.value = chosen
        Settings.setGeminiModels(app, JSONArray(chosen.map { JSONObject().put("id", it.id).put("name", it.name) }).toString())
    }

    private fun parseCached(json: String): List<Model>? = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Model(o.getString("id"), o.getString("name")) } }
    }.getOrNull()

    private fun open(path: String, key: String, post: String? = null): HttpURLConnection =
        (URL("$BASE/$path").openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 120_000
            setRequestProperty("x-goog-api-key", key)
            if (post != null) {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(post.toByteArray()) }
            }
        }

    /** Google's servers are overloaded or failed for a moment: worth trying again. */
    open class Busy(message: String) : Exception(message)

    /** Waits before each new try when Google is busy. */
    private val RETRY_SECONDS = listOf(3, 6, 12)

    /** The text Google sends with a failed request, made readable. */
    private fun failure(c: HttpURLConnection, modelId: String? = null): Exception {
        val code = c.responseCode
        val body = runCatching { c.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        val message = runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrNull()
        if (code == 429 && modelId != null) {
            Quota.hit(modelId, if (message?.contains("per day", true) == true || message?.contains("PerDay") == true) "Requests per day" else "Per minute")
        }
        val text = when (code) {
            400 -> if (message?.contains("API key", true) == true) "Google says this key is not valid." else message ?: "Bad request"
            401, 403 -> "Google refused this key: ${message ?: "permission denied"}"
            429 -> if (modelId != null && message != null && Regex("""limit:\s*0\b""").containsMatchIn(message)) {
                hide(modelId)
                "This model has no free use on your key, so it was removed from the list. Pick another model."
            } else if (message?.contains("per day", true) == true || message?.contains("PerDay") == true) {
                "Today's free requests for this model are used up. Pick another model (Flash-Lite allows the most), or try tomorrow."
            } else {
                "Too many requests to this model in a minute (Google's free limit). Wait a minute, or pick another model."
            }
            else -> "Google answered $code${message?.let { ": $it" } ?: ""}"
        }
        AppLog.w(TAG, "HTTP $code: ${message ?: body.take(200)}")
        if (code == 500 || code == 502 || code == 503 || code == 504) return Busy("Google's servers are busy right now ($code). Try again in a moment.")
        return IllegalStateException(text)
    }

    /** Text models that can chat: Gemini and Gemma, without embeddings, speech or images. */
    private fun listModels(key: String): List<Model> {
        val c = open("models?pageSize=200", key)
        if (c.responseCode != 200) throw failure(c)
        val models = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("models") ?: JSONArray()
        val skip = listOf("embedding", "tts", "image", "audio", "live", "vision", "aqa", "robotics", "computer-use", "learnlm")
        return (0 until models.length()).map { models.getJSONObject(it) }.filter { m ->
            val id = m.getString("name").removePrefix("models/")
            val methods = m.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()
            "generateContent" in methods && (id.startsWith("gemini") || id.startsWith("gemma")) && skip.none { it in id }
        }.map { m ->
            val id = m.getString("name").removePrefix("models/")
            Model(id, m.optString("displayName").ifBlank { id })
        }.filter { m ->
            // Free models only: not the paid ones, nor any Google said has no free use.
            !PAID.containsMatchIn(m.id) && !PAID.containsMatchIn(m.name) && m.id !in Settings.geminiHidden(app)
        }.sortedWith(
            // Flash-Lite first: by far the most free requests a day (500 against 20).
            compareBy({ !(it.id.contains("flash-lite") || it.id.contains("flash_lite")) }, { !it.id.startsWith("gemini") }, { !it.id.contains("flash") }, { it.id })
        )
    }

    /** What was said in [audio], written down in its own language, by [modelId]. */
    suspend fun transcribe(modelId: String, audio: Attachment, hint: String? = null): String {
        var text = ""
        generate(
            modelId,
            listOf(
                Turn("system", "Write down exactly what is said in the recording, in the language it is spoken in. " +
                    "Reply with the words only: no quotes, no notes, no translation. If nothing is said, reply with nothing." +
                    (hint?.let { "\n\n$it" } ?: "")),
                Turn("user", "", listOf(audio))
            ),
            0f, { false }, { text = it }
        )
        return text.trim()
    }

    /**
     * Writes the reply to [turns] with [modelId], streaming: [onText] gets the whole reply so
     * far; it ends early when [stopWhen] says so. Returns a short line about it.
     */
    suspend fun generate(
        modelId: String,
        turns: List<Turn>,
        temperature: Float,
        stopWhen: (String) -> Boolean,
        onText: (String) -> Unit,
        /** A line about waiting for Google (busy, trying again), or null once it answers. */
        onWait: (String?) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val key = key() ?: error("Add your Google AI key in Settings first.")
        val body = JSONObject()
        turns.firstOrNull { it.role == "system" }?.let { body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", it.text)))) }
        // Gemini wants user and model turns; two in a row of the same role are joined.
        val contents = JSONArray()
        var lastRole = ""
        var lastText = StringBuilder()
        var lastFiles = mutableListOf<Attachment>()
        var fileTokens = 0
        var fileChars = 0
        fun flush() {
            if (lastRole.isEmpty()) return
            val parts = JSONArray()
            // Files first, then the words about them.
            lastFiles.forEach { a ->
                Attachments.partsOf(a).forEach { p ->
                    p.optJSONObject("inlineData")?.let { fileChars += it.optString("data").length; fileTokens += Attachments.tokensOf(a) }
                    parts.put(p)
                }
            }
            if (lastText.isNotBlank() || lastFiles.isEmpty()) parts.put(JSONObject().put("text", lastText.toString()))
            contents.put(JSONObject().put("role", lastRole).put("parts", parts))
        }
        turns.filter { it.role != "system" }.forEach { t ->
            val role = if (t.role == "assistant") "model" else "user"
            if (role == lastRole) { lastText.append("\n\n").append(t.text); lastFiles += t.attachments }
            else { flush(); lastRole = role; lastText = StringBuilder(t.text); lastFiles = t.attachments.toMutableList() }
        }
        flush()
        body.put("contents", contents)
        body.put("generationConfig", JSONObject().put("temperature", temperature.toDouble()).put("maxOutputTokens", 8192))

        val started = System.currentTimeMillis()
        // Busy servers and dropped connections are tried again a few times, waiting longer
        // each time, before giving up.
        var attempt = 0
        var ok: HttpURLConnection? = null
        val payload = body.toString()
        // About 3 characters a token (fewer for Arabic): the real count replaces it afterwards.
        // Pictures and PDFs are sent as data: they count by Google's own measure, not by size.
        val estimate = (payload.length - fileChars) / 3 + fileTokens + 2000
        var ticket = 0L
        while (ok == null) {
            ticket = Quota.acquire(modelId, estimate, onWait)
            val problem: Exception = try {
                val conn = open("models/$modelId:streamGenerateContent?alt=sse", key, payload)
                if (conn.responseCode == 200) { ok = conn; continue }
                failure(conn, modelId).also { conn.disconnect() }
            } catch (e: java.io.IOException) {
                AppLog.w(TAG, "$modelId: connection failed: ${e.message}")
                Busy("Could not reach Google: ${e.message ?: e.javaClass.simpleName}")
            }
            if (problem !is Busy || attempt >= RETRY_SECONDS.size) { onWait(null); throw problem }
            val wait = RETRY_SECONDS[attempt++]
            AppLog.i(TAG, "$modelId busy; try ${attempt + 1} of ${RETRY_SECONDS.size + 1} in $wait s")
            for (left in wait downTo 1) {
                onWait("Google is busy, trying again in $left s (${attempt}/${RETRY_SECONDS.size})")
                kotlinx.coroutines.delay(1000)
            }
            onWait("Trying again…")
        }
        onWait(null)
        val c: HttpURLConnection = ok
        val text = StringBuilder()
        var firstAt = 0L
        var stopped = false
        var usedTokens = 0
        try {
            c.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    currentCoroutineContext().ensureActive()
                    if (!line.startsWith("data:")) continue
                    val chunk = runCatching { JSONObject(line.removePrefix("data:").trim()) }.getOrNull() ?: continue
                    chunk.optJSONObject("usageMetadata")?.optInt("totalTokenCount")?.takeIf { it > 0 }?.let { usedTokens = it }
                    val parts = chunk.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                    for (i in 0 until parts.length()) {
                        val part = parts.getJSONObject(i)
                        if (part.optBoolean("thought")) continue
                        text.append(part.optString("text"))
                    }
                    if (text.isNotEmpty()) {
                        if (firstAt == 0L) firstAt = System.currentTimeMillis()
                        val all = text.toString()
                        onText(all)
                        if (stopWhen(all)) { stopped = true; break }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        if (usedTokens > 0) Quota.record(modelId, ticket, usedTokens)
        val ended = System.currentTimeMillis()
        val line = String.format(
            Locale.US, "%d characters · %d tokens · started in %.1f s · %.1f s in all · %d/%d today",
            text.length, usedTokens, ((if (firstAt > 0) firstAt else ended) - started) / 1000.0, (ended - started) / 1000.0,
            Quota.usedToday(modelId), Quota.limitsOf(modelId).rpd
        )
        AppLog.i(TAG, "Reply from $modelId: $line${if (stopped) ", stopped at a command" else ""}")
        line
    }
}
