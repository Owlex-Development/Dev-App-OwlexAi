package com.owlex.ai.llm

import android.content.Context
import com.owlex.ai.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Keeps the app inside Google's free limits for each model, so a long task never hits a
 * limit error halfway: requests per minute (RPM), tokens per minute (TPM) and requests per
 * day (RPD). Before a request it waits, if needed, until the last minute has room; the day's
 * count is saved and starts again at midnight Pacific time, as Google's does.
 */
object Quota {
    private const val TAG = "Quota"

    data class Limits(val rpm: Int, val tpm: Int, val rpd: Int)

    /** The free tier's limits (Google AI Studio, Dec 2026). */
    fun limitsOf(modelId: String): Limits {
        val id = modelId.lowercase()
        val base = when {
            "flash-lite" in id -> Limits(rpm = 15, tpm = 250_000, rpd = 500)
            "flash" in id -> Limits(rpm = 10, tpm = 250_000, rpd = 250)
            "gemma" in id -> Limits(rpm = 30, tpm = 15_000, rpd = 14_400)
            else -> Limits(rpm = 5, tpm = 125_000, rpd = 100)
        }
        // What Google said the limits of this key are, when it refused a request: newer models
        // often allow far fewer (20 a day) than the older ones of the same name.
        if (!::app.isInitialized) return base
        val rpd = prefs.getInt("rpd|$modelId", 0).takeIf { it > 0 } ?: base.rpd
        val rpm = prefs.getInt("rpm|$modelId", 0).takeIf { it > 0 } ?: base.rpm
        return base.copy(rpm = rpm, rpd = rpd)
    }

    /**
     * Learns from Google's 429 [message] for [modelId] ("limit: 20 … per day"): the limit is
     * kept, and when the day's is reached no more requests go to it until tomorrow.
     */
    fun learn(modelId: String, message: String) {
        if (!::app.isInitialized) return
        val limit = Regex("""limit:\s*(\d+)""").find(message)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return
        val perDay = message.contains("per day", true) || message.contains("PerDay")
        val perMinute = message.contains("per minute", true) || message.contains("PerMinute")
        val edit = prefs.edit()
        if (perDay) {
            edit.putInt("rpd|$modelId", limit)
            // Today's count is set to the limit: the app stops asking it until Google's day ends.
            edit.putString(modelId, "${today()}|${maxOf(usedToday(modelId), limit)}")
        } else if (perMinute) edit.putInt("rpm|$modelId", limit)
        edit.apply()
        AppLog.i(TAG, "$modelId: Google's limit is $limit ${if (perDay) "a day" else if (perMinute) "a minute" else ""}")
        changes.value++
    }

    /** Stays this far under each per-minute limit, for requests from elsewhere with the same key. */
    private const val MARGIN = 0.85

    /** The model's requests for today are used up. */
    class DailyLimit(message: String) : Gemini.Busy(message)

    private class Request(val at: Long, var tokens: Int)

    private val mutex = Mutex()
    private val recent = mutableMapOf<String, ArrayDeque<Request>>()
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    private val prefs get() = app.getSharedPreferences("quota", Context.MODE_PRIVATE)

    /** Google's day: it ends at midnight in California. */
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("America/Los_Angeles") }
        .format(Date())

    /** Requests sent to [modelId] today. */
    fun usedToday(modelId: String): Int {
        if (!::app.isInitialized) return 0
        // Read as whatever it is: a number kept under another key must not stop the app.
        val saved = prefs.all[modelId] as? String ?: return 0
        val (day, count) = saved.split('|').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        return if (day == today()) count else 0
    }

    private fun countToday(modelId: String) {
        prefs.edit().putString(modelId, "${today()}|${usedToday(modelId) + 1}").apply()
        changes.value++
    }

    /** Bumped whenever a count changes, so the usage sheet can follow. */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Tokens [modelId] used today (Google's own count). */
    fun tokensToday(modelId: String): Long {
        if (!::app.isInitialized) return 0
        val saved = prefs.all["t:$modelId"] as? String ?: return 0
        val parts = saved.split('|')
        return if (parts[0] == today()) parts.getOrNull(1)?.toLongOrNull() ?: 0 else 0
    }

    private fun addTokens(modelId: String, tokens: Int) {
        prefs.edit().putString("t:$modelId", "${today()}|${tokensToday(modelId) + tokens}").apply()
    }

    /** Every model used today, with its requests. */
    fun modelsToday(): Map<String, Int> {
        if (!::app.isInitialized) return emptyMap()
        // Only the day's counts ("day|count"): Google's limits are kept as numbers beside them.
        return prefs.all.filter { (k, v) -> v is String && !k.startsWith("t:") && k != "hits" && '|' !in k }.keys
            .associateWith { usedToday(it) }.filterValues { it > 0 }
    }

    /** This minute's requests and tokens for [modelId], and when the oldest leaves it. */
    data class Minute(val requests: Int, val tokens: Int, val freeAt: Long?)

    fun minute(modelId: String): Minute {
        val now = System.currentTimeMillis()
        val list = runCatching { synchronized(recent) { recent[modelId]?.toList() } }.getOrNull().orEmpty().filter { now - it.at < 60_000 }
        return Minute(list.size, list.sumOf { it.tokens }, list.minOfOrNull { it.at }?.plus(60_000))
    }

    /** When Google's day ends: midnight in California, in the phone's time. */
    fun resetAt(): Long {
        val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"))
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** A limit Google (or the app) stopped a request for. */
    data class Hit(val at: Long, val modelId: String, val what: String)

    fun hit(modelId: String, what: String) {
        if (!::app.isInitialized) return
        val kept = hits().filter { System.currentTimeMillis() - it.at < 86_400_000 }.takeLast(19) + Hit(System.currentTimeMillis(), modelId, what)
        prefs.edit().putString("hits", kept.joinToString("\n") { "${it.at}|${it.modelId}|${it.what}" }).apply()
        changes.value++
    }

    fun hits(): List<Hit> {
        if (!::app.isInitialized) return emptyList()
        return (prefs.all["hits"] as? String).orEmpty().split('\n').mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 3) null else p[0].toLongOrNull()?.let { Hit(it, p[1], p.drop(2).joinToString("|")) }
        }.filter { System.currentTimeMillis() - it.at < 86_400_000 }
    }

    /** The context window of [modelId], in tokens. */
    fun contextOf(modelId: String): Int {
        Gemini.inputLimitOf(modelId)?.let { return it }
        val id = modelId.lowercase()
        return when {
            "gemma-3n" in id || "gemma3n" in id -> 32_768
            "gemma-3-1b" in id -> 32_768
            "gemma" in id -> 131_072
            else -> 1_048_576
        }
    }

    /**
     * How much of a chat [modelId] is sent each time, in characters (about 3 a token): an
     * eighth of its free tokens a minute, so several requests fit in a minute, and never more
     * than half of what it can read.
     */
    fun historyChars(modelId: String): Int {
        val tokens = minOf(contextOf(modelId) / 2, limitsOf(modelId).tpm / 8).coerceAtLeast(4_000)
        return tokens * 3
    }

    /**
     * Waits until a request of about [tokens] to [modelId] fits in this minute's limits, then
     * counts it. [onWait] tells the user why it waits. Throws [DailyLimit] when today's
     * requests are used up.
     */
    suspend fun acquire(modelId: String, tokens: Int, onWait: (String?) -> Unit): Long {
        val limits = limitsOf(modelId)
        val rpm = (limits.rpm * MARGIN).toInt().coerceAtLeast(1)
        val tpm = (limits.tpm * MARGIN).toInt()
        var waited = false
        while (true) {
            val wait = mutex.withLock {
                val used = usedToday(modelId)
                if (used >= limits.rpd) {
                    hit(modelId, "Requests per day")
                    throw DailyLimit("Today's ${limits.rpd} free requests for this model are used up.")
                }
                val now = System.currentTimeMillis()
                val list = recent.getOrPut(modelId) { ArrayDeque() }
                while (list.isNotEmpty() && now - list.first().at >= 60_000) list.removeFirst()
                val inMinute = list.sumOf { it.tokens }
                // A request bigger than the whole minute's budget still goes, once the minute is empty.
                val fits = list.size < rpm && (inMinute + tokens <= tpm || list.isEmpty())
                if (fits) {
                    val request = Request(now, tokens)
                    list.addLast(request)
                    countToday(modelId)
                    return@withLock -request.at
                }
                // Wait until enough of the oldest requests leave the minute.
                var freed = inMinute
                var until = list.first().at
                for ((i, r) in list.withIndex()) {
                    until = r.at
                    freed -= r.tokens
                    if (list.size - (i + 1) < rpm && freed + tokens <= tpm) break
                }
                (until + 60_000 - now).coerceAtLeast(500)
            }
            if (wait < 0) {
                if (waited) onWait(null)
                return -wait
            }
            if (!waited) { AppLog.i(TAG, "$modelId: waiting ${wait / 1000} s to stay under the free limit"); hit(modelId, "Per minute (waited ${wait / 1000} s)") }
            waited = true
            var left = wait
            while (left > 0) {
                onWait("Staying under Google's free limit: ${(left + 999) / 1000} s")
                delay(minOf(1000L, left))
                left -= 1000
            }
        }
    }

    /** Puts the real token count of the request [ticket] (from [acquire]) in its place. */
    suspend fun record(modelId: String, ticket: Long, tokens: Int) = mutex.withLock {
        recent[modelId]?.firstOrNull { it.at == ticket }?.tokens = tokens
        addTokens(modelId, tokens)
        changes.value++
    }
}
