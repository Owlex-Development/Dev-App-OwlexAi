package com.owlex.ai.llm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.owlex.ai.AppLog
import com.owlex.ai.models.OfflineModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    /** True while the reply is still being written. */
    val streaming: Boolean = false,
    /** A note from the app (no model, an error), not a real reply: left out of the history. */
    val note: Boolean = false,
    /** Model and speed of a finished reply, shown under it. */
    val stats: String? = null
)

/** One conversation: its messages, and sending to the selected on-device model. */
class ChatController(
    private val name: String,
    private val scope: CoroutineScope,
    private val systemPrompt: () -> String
) {
    val messages = mutableStateListOf<ChatMessage>()
    var busy by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun send(text: String, model: OfflineModel?) {
        if (busy) return
        messages += ChatMessage(System.nanoTime(), fromUser = true, text = text)
        reply(model)
    }

    /** Writes the last reply again (the model samples, so it comes out different). */
    fun regenerate(model: OfflineModel?) {
        if (busy) return
        val last = messages.lastOrNull() ?: return
        if (last.fromUser) return
        messages.removeAt(messages.lastIndex)
        reply(model)
    }

    private fun reply(model: OfflineModel?) {
        val replyId = System.nanoTime()
        if (model == null) {
            messages += ChatMessage(
                replyId, fromUser = false, note = true,
                text = "No model yet. Download one on the Models page (Apps → Models), then pick it below."
            )
            return
        }
        val history = listOf(LlmEngine.Turn("system", systemPrompt())) +
            messages.filter { !it.note }.map {
                LlmEngine.Turn(if (it.fromUser) "user" else "assistant", it.text)
            }
        messages += ChatMessage(replyId, fromUser = false, text = "", streaming = true)
        job = scope.launch {
            busy = true
            try {
                LlmEngine.ensureLoaded(model)
                val stats = LlmEngine.generate(history) { text ->
                    scope.launch { update(replyId) { it.copy(text = text) } }
                }
                update(replyId) { it.copy(stats = "${model.name} · $stats") }
            } catch (e: CancellationException) {
                AppLog.i(TAG, "$name: reply stopped")
            } catch (e: Exception) {
                AppLog.e(TAG, "$name: reply failed", e)
                update(replyId) {
                    it.copy(text = it.text.ifEmpty { "Something went wrong: ${e.message}" }, note = it.text.isEmpty())
                }
            } finally {
                withContext(Dispatchers.Main.immediate + NonCancellable) {
                    update(replyId) { it.copy(streaming = false) }
                    busy = false
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun clear() {
        stop()
        messages.clear()
    }

    private fun update(id: Long, change: (ChatMessage) -> ChatMessage) {
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) messages[index] = change(messages[index])
    }

    /** The conversation as plain text, newest last, at most [maxChars] long. */
    fun transcript(maxChars: Int): String =
        messages.filter { !it.note && it.text.isNotBlank() }
            .joinToString("\n\n") { (if (it.fromUser) "User: " else "Assistant: ") + it.text }
            .takeLast(maxChars)

    private companion object {
        const val TAG = "Chat"
    }
}

/** The app's two conversations: the main chat and the side chat that explains it. */
object Chats {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The model picked in the composer (shared by both chats); saved in Settings. */
    var modelId by mutableStateOf<String?>(null)

    val main = ChatController("main", scope) {
        "You are Owly, a helpful assistant in the OwlexAi app, running offline on the user's phone. " +
            "Answer in the language the user writes in. Be clear and concise. Format answers with " +
            "Markdown when it helps: headings, lists, tables, and fenced code blocks with the language."
    }

    val side: ChatController = ChatController("side", scope) {
        val transcript = main.transcript(6000)
        "You are Owly's side helper in the OwlexAi app. The user is reading their main conversation " +
            "with Owly and comes to you to understand it better: terms, ideas or parts of the replies " +
            "they did not get. Explain simply, with short examples when useful, and answer in the " +
            "language the user writes in. Use Markdown when it helps. Use the conversation below as context." +
            if (transcript.isBlank()) "\n\n(The main conversation is empty so far.)"
            else "\n\n--- Main conversation ---\n$transcript\n--- End ---"
    }
}
