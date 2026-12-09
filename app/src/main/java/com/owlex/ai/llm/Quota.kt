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
        return when {
            "flash-lite" in id -> Limits(rpm = 15, tpm = 250_000, rpd = 500)
            "flash" in id -> Limits(rpm = 10, tpm = 250_000, rpd = 250)
            "gemma" in id -> Limits(rpm = 30, tpm = 15_000, rpd = 14_400)
            else -> Limits(rpm = 5, tpm = 125_000, rpd = 100)
        }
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
        val saved = prefs.getString(modelId, null) ?: return 0
        val (day, count) = saved.split('|').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        return if (day == today()) count else 0
    }

    private fun countToday(modelId: String) {
        prefs.edit().putString(modelId, "${today()}|${usedToday(modelId) + 1}").apply()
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
            if (!waited) AppLog.i(TAG, "$modelId: waiting ${wait / 1000} s to stay under the free limit")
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
    }
}
