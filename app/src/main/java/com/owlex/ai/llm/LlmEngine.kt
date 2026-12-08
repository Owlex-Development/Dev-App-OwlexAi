package com.owlex.ai.llm

import android.content.Context
import com.owlex.ai.AppLog
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.models.OfflineModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

/**
 * Runs a downloaded model on the phone. One model is loaded at a time; asking for another
 * unloads the first. All native work happens on one background thread.
 */
object LlmEngine {
    private const val TAG = "LlmEngine"
    private const val CONTEXT_SIZE = 4096

    sealed interface Status {
        object Idle : Status
        data class Loading(val model: OfflineModel) : Status
        data class Ready(val model: OfflineModel) : Status
        data class Failed(val reason: String) : Status
    }

    data class Turn(val role: String, val text: String)

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "llm") }.asCoroutineDispatcher()
    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    private lateinit var nativeLibDir: String
    private var nativeReady = false
    private var handle = 0L
    private var loadedId: String? = null

    fun init(context: Context) {
        nativeLibDir = context.applicationInfo.nativeLibraryDir
    }

    /** Loads [model] unless it is the one already loaded. Throws when it cannot. */
    suspend fun ensureLoaded(model: OfflineModel) = withContext(thread) {
        if (loadedId == model.id && handle != 0L) return@withContext
        if (!nativeReady) {
            LlamaNative.init(nativeLibDir)
            nativeReady = true
        }
        if (handle != 0L) {
            LlamaNative.free(handle)
            handle = 0L
            loadedId = null
        }
        _status.value = Status.Loading(model)
        val file = ModelDownloader.fileOf(model)
        val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 6)
        AppLog.i(TAG, "Loading ${model.id} with $threads threads")
        val started = System.currentTimeMillis()
        handle = LlamaNative.load(file.absolutePath, CONTEXT_SIZE, threads)
        if (handle == 0L) {
            _status.value = Status.Failed("Could not load ${model.name}")
            error("Could not load ${model.name}")
        }
        loadedId = model.id
        AppLog.i(TAG, "Loaded ${model.id} in ${System.currentTimeMillis() - started} ms, context ${LlamaNative.contextSize(handle)}")
        _status.value = Status.Ready(model)
    }

    /**
     * Writes the assistant's next reply to [turns] (the first may be "system"). [onText]
     * gets the whole reply so far, from the engine's thread. When the chat is too long for
     * the context, the oldest turns after the system prompt are dropped. Cancelling the
     * calling coroutine stops the reply.
     */
    suspend fun generate(
        turns: List<Turn>,
        maxTokens: Int = 1024,
        temperature: Float = 0.7f,
        onText: (String) -> Unit
    ): Int = withContext(thread) {
        check(handle != 0L) { "No model loaded" }
        val job = coroutineContext[Job]
        var window = turns
        while (true) {
            val bytes = ByteArrayOutputStream()
            val started = System.currentTimeMillis()
            var pieces = 0
            val result = LlamaNative.generate(
                handle,
                window.map { it.role }.toTypedArray(),
                window.map { it.text }.toTypedArray(),
                maxTokens,
                temperature
            ) { piece ->
                bytes.write(piece)
                pieces++
                val all = bytes.toByteArray()
                onText(String(all, 0, completeUtf8Length(all), Charsets.UTF_8))
                job?.isActive != false
            }
            if (result == LlamaNative.RESULT_TOO_LONG) {
                // Drop the oldest turn after the system prompt and try again.
                val first = if (window.firstOrNull()?.role == "system") 1 else 0
                if (window.size - first <= 1) error("This message is too long for the model")
                window = window.take(first) + window.drop(first + 1)
                continue
            }
            val seconds = (System.currentTimeMillis() - started) / 1000.0
            AppLog.i(TAG, "Reply: $pieces tokens in ${"%.1f".format(seconds)} s, result $result")
            if (result == LlamaNative.RESULT_FAILED) error("The model could not answer")
            return@withContext result
        }
        @Suppress("UNREACHABLE_CODE")
        LlamaNative.RESULT_FAILED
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
