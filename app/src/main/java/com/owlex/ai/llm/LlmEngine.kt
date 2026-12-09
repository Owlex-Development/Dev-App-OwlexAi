package com.owlex.ai.llm

import android.content.Context
import com.owlex.ai.AppLog
import com.owlex.ai.Settings
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.models.OfflineModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Runs a downloaded model on the phone. One model is loaded at a time; asking for another
 * unloads the first. All native work happens on one background thread.
 */
object LlmEngine {
    private const val TAG = "LlmEngine"

    sealed interface Status {
        object Idle : Status
        data class Loading(val model: OfflineModel) : Status
        data class Ready(val model: OfflineModel) : Status
        data class Failed(val reason: String) : Status
    }

    data class Turn(val role: String, val text: String)

    /** How a reply went: tokens written, time to read the prompt, writing speed. */
    data class ReplyStats(val tokens: Int, val promptMillis: Long, val tokensPerSecond: Double) {
        override fun toString(): String = String.format(
            Locale.US, "%d tokens · %.1f tokens/s · started in %.1f s", tokens, tokensPerSecond, promptMillis / 1000.0
        )
    }

    /** One speed test measurement. */
    data class BenchResult(val threads: Int, val promptPerSecond: Double, val genPerSecond: Double)

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "llm") }.asCoroutineDispatcher()
    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    private lateinit var app: Context

    /** The creativity picked in Settings, for every model. */
    fun temperature(): Float = Settings.temperature(app)
    private var nativeReady = false
    private var handle = 0L
    private var loadedId: String? = null
    private var loadedContext = 0

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** Threads to run with: the speed test's pick, or the phone's fast cores. */
    val threads: Int
        get() = Settings.llmThreads(app).takeIf { it > 0 } ?: fastCores()

    /**
     * Cores whose top speed is close to the fastest one. Phones mix fast and slow
     * ("efficiency") cores, and a thread on a slow core holds back all the others.
     */
    fun fastCores(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        val speeds = (0 until cores).mapNotNull { i ->
            runCatching {
                File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
            }.getOrNull()
        }
        val fast = if (speeds.size == cores) speeds.count { it >= speeds.max() * 0.8 } else cores - 2
        return fast.coerceIn(2, 8)
    }

    private fun ensureNative() {
        if (!nativeReady) {
            LlamaNative.init(app.applicationInfo.nativeLibraryDir)
            nativeReady = true
        }
    }

    /** The CPU backend in use and the CPU features it found. */
    suspend fun systemInfo(): String = withContext(thread) {
        ensureNative()
        LlamaNative.systemInfo().trim()
    }

    /** Loads [model] unless it is the one already loaded. Throws when it cannot. */
    suspend fun ensureLoaded(model: OfflineModel) = withContext(thread) {
        val contextSize = Settings.contextSize(app)
        if (loadedId == model.id && handle != 0L && loadedContext == contextSize) return@withContext
        ensureNative()
        if (handle != 0L) {
            LlamaNative.free(handle)
            handle = 0L
            loadedId = null
        }
        _status.value = Status.Loading(model)
        val file = ModelDownloader.fileOf(model)
        AppLog.i(TAG, "Loading ${model.id} with $threads threads, context $contextSize")
        val started = System.currentTimeMillis()
        handle = LlamaNative.load(file.absolutePath, contextSize, threads)
        if (handle == 0L) {
            _status.value = Status.Failed("Could not load ${model.name}")
            error("Could not load ${model.name}")
        }
        loadedId = model.id
        loadedContext = contextSize
        AppLog.i(TAG, "Loaded ${model.id} in ${System.currentTimeMillis() - started} ms, context ${LlamaNative.contextSize(handle)}")
        _status.value = Status.Ready(model)
    }

    /**
     * Measures [model] with each thread count in [threadCounts], keeps the fastest for
     * writing replies, and returns all the measurements. [onProgress] gets each result as
     * it comes.
     */
    suspend fun speedTest(
        model: OfflineModel,
        threadCounts: List<Int>,
        onProgress: (BenchResult) -> Unit
    ): List<BenchResult> {
        ensureLoaded(model)
        return withContext(thread) {
            AppLog.i(TAG, "Speed test of ${model.id}. ${LlamaNative.systemInfo().trim().replace('\n', ' ')}")
            // A short warm-up, so the first measurement does not pay for page faults.
            LlamaNative.benchmark(handle, 16, 4)
            val results = threadCounts.map { n ->
                ensureActive()
                LlamaNative.setThreads(handle, n)
                val speeds = LlamaNative.benchmark(handle, 64, 16)
                BenchResult(n, speeds[0], speeds[1]).also {
                    AppLog.i(TAG, String.format(Locale.US, "  %d threads: prompt %.1f t/s, writing %.1f t/s", n, it.promptPerSecond, it.genPerSecond))
                    onProgress(it)
                }
            }
            val best = results.maxBy { it.genPerSecond }
            Settings.setLlmThreads(app, best.threads)
            LlamaNative.setThreads(handle, best.threads)
            AppLog.i(TAG, "Using ${best.threads} threads from now on")
            results
        }
    }

    /**
     * Writes the assistant's next reply to [turns] (the first may be "system"). [onText]
     * gets the whole reply so far, from the engine's thread. When the chat is too long for
     * the context, the oldest turns after the system prompt are dropped. Cancelling the
     * calling coroutine stops the reply.
     */
    suspend fun generate(
        turns: List<Turn>,
        maxTokens: Int = Settings.maxReplyTokens(app),
        temperature: Float = Settings.temperature(app),
        stopWhen: (String) -> Boolean = { false },
        onText: (String) -> Unit
    ): ReplyStats = withContext(thread) {
        check(handle != 0L) { "No model loaded" }
        val job = coroutineContext[Job]
        // A reply never takes more than half the context, so the chat itself still fits.
        val replyTokens = minOf(maxTokens, LlamaNative.contextSize(handle) / 2)
        var window = turns
        while (true) {
            val bytes = ByteArrayOutputStream()
            val started = System.currentTimeMillis()
            var firstPieceAt = 0L
            var pieces = 0
            val result = LlamaNative.generate(
                handle,
                window.map { it.role }.toTypedArray(),
                window.map { it.text }.toTypedArray(),
                replyTokens,
                temperature
            ) { piece ->
                if (pieces == 0) firstPieceAt = System.currentTimeMillis()
                bytes.write(piece)
                pieces++
                val all = bytes.toByteArray()
                val text = String(all, 0, completeUtf8Length(all), Charsets.UTF_8)
                onText(text)
                job?.isActive != false && !stopWhen(text)
            }
            if (result == LlamaNative.RESULT_TOO_LONG) {
                // Drop the oldest turn after the system prompt and try again.
                val first = if (window.firstOrNull()?.role == "system") 1 else 0
                if (window.size - first <= 1) error("This message is too long for the model")
                window = window.take(first) + window.drop(first + 1)
                continue
            }
            if (result == LlamaNative.RESULT_FAILED) error("The model could not answer")
            val ended = System.currentTimeMillis()
            val promptMillis = (if (pieces > 0) firstPieceAt else ended) - started
            val writing = (ended - (if (pieces > 0) firstPieceAt else ended)) / 1000.0
            val stats = ReplyStats(pieces, promptMillis, if (writing > 0 && pieces > 1) (pieces - 1) / writing else 0.0)
            AppLog.i(TAG, "Reply: $stats, result $result")
            return@withContext stats
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    /** Length of [bytes] without a character cut in half at the end. */
    private fun completeUtf8Length(bytes: ByteArray): Int {
        var i = bytes.size - 1
        var continuation = 0
        while (i >= 0 && continuation < 4) {
            val b = bytes[i].toInt() and 0xFF
            if (b and 0xC0 != 0x80) {
                val needed = when {
                    b and 0x80 == 0 -> 1
                    b and 0xE0 == 0xC0 -> 2
                    b and 0xF0 == 0xE0 -> 3
                    b and 0xF8 == 0xF0 -> 4
                    else -> 1
                }
                return if (continuation + 1 >= needed) bytes.size else i
            }
            continuation++
            i--
        }
        return bytes.size
    }
}
