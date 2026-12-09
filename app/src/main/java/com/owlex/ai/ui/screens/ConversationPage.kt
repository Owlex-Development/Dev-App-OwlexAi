package com.owlex.ai.ui.screens

import com.owlex.ai.ui.theme.Iconsax
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.owlex.ai.ui.markdown.CodeColors
import com.owlex.ai.ui.markdown.CodeHighlighter
import com.owlex.ai.ui.theme.LocalOwlexPalette
import com.owlex.ai.ui.markdown.MarkdownView
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import androidx.compose.material3.Icon
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import android.widget.Toast
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.Settings
import com.owlex.ai.llm.ChatController
import com.owlex.ai.llm.ChatMessage
import com.owlex.ai.llm.Chats
import com.owlex.ai.llm.LlmEngine
import com.owlex.ai.models.ModelCatalog
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.ui.components.Composer
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType

/**
 * A conversation with the on-device model: the messages, and the composer whose picker
 * lists the downloaded models. Used by the main chat and by the side chat.
 */
@Composable
fun ConversationPage(
    chat: ChatController,
    emptyHint: String,
    onManageModels: () -> Unit,
    placeholder: String = "How can I help you today?"
) {
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    val states by ModelDownloader.states.collectAsState()
    val downloaded = ModelCatalog.models.filter { states[it.id] == ModelDownloader.State.Downloaded }
    val selected = downloaded.firstOrNull { it.id == Chats.modelId } ?: downloaded.firstOrNull()

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || chat.busy) return
        input = ""
        chat.send(text, selected)
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (chat.messages.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = OwlexSpace.xxl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HintText(emptyHint)
                    if (downloaded.isEmpty()) {
                        Spacer(Modifier.height(OwlexSpace.md))
                        HintText("First, download a model to run on your phone.")
                        Spacer(Modifier.height(OwlexSpace.md))
                        PrimaryButton("Get a model", onManageModels, Modifier.width(200.dp))
                    }
                }
            } else {
                Conversation(chat.messages, onRegenerate = { chat.regenerate(selected) })
            }
        }
        Composer(
            value = input,
            onValueChange = { input = it },
            model = selected?.name?.substringBefore(" Instruct") ?: "No model",
            models = downloaded.map { it.name.substringBefore(" Instruct") },
            onModelChange = { name ->
                val model = downloaded.firstOrNull { it.name.substringBefore(" Instruct") == name }
                Chats.modelId = model?.id
                Settings.setChatModel(context, model?.id)
            },
            onSend = ::send,
            placeholder = placeholder,
            busy = chat.busy,
            onStop = chat::stop,
            modifier = Modifier.padding(start = OwlexSpace.md, end = OwlexSpace.md, top = OwlexSpace.xs)
        )
    }
}

@Composable
private fun Conversation(messages: List<ChatMessage>, onRegenerate: () -> Unit) {
    val listState = rememberLazyListState()
    val last = messages.lastOrNull()
    val lastLength = (last?.text?.length ?: 0) + (last?.output?.length ?: 0)
    var following by remember { mutableStateOf(true) }
    // Follow the reply as it grows, unless the user scrolled up to read.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) following = false
        else if (!listState.canScrollForward) following = true
    }
    LaunchedEffect(messages.size) { following = true }
    LaunchedEffect(messages.size, lastLength) {
        if (messages.isNotEmpty() && following) listState.scrollToItem(messages.lastIndex, Int.MAX_VALUE)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().edgeFade(),
        contentPadding = PaddingValues(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)
    ) {
        itemsIndexed(messages, key = { _, it -> it.id }) { index, message ->
            // The reply's actions sit under the last part of an answer, after its commands.
            val endOfAnswer = index == messages.lastIndex || messages[index + 1].fromUser
            when {
                message.fromUser -> UserMessage(message.text)
                message.tool -> CommandRun(message)
                else -> AssistantMessage(
                    message,
                    showActions = endOfAnswer,
                    canRegenerate = index == messages.lastIndex,
                    fullText = { answerText(messages, index) },
                    onRegenerate = onRegenerate
                )
            }
        }
    }
}

/** The text of the whole answer that ends at [end]: its replies, without the commands. */
private fun answerText(messages: List<ChatMessage>, end: Int): String {
    var start = end
    while (start > 0 && !messages[start - 1].fromUser) start--
    return (start..end).map { messages[it] }
        .filter { !it.tool && !it.fromUser }
        .joinToString("\n\n") { shownText(it.text) }
        .trim()
}

/** A reply as shown: the ```run block it ends with is drawn as a command row instead. */
private fun shownText(text: String): String {
    val at = text.indexOf("```run")
    return if (at < 0) text else text.substring(0, at).trimEnd()
}

/** The user's message: a full-width box with a thin border. */
@Composable
private fun UserMessage(text: String) {
    val shape = RoundedCornerShape(14.dp)
    SelectionContainer {
        Text(
            text,
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(OwlexColors.Surface)
                .border(OwlexSize.Hairline, OwlexColors.Border, shape)
                .padding(horizontal = OwlexSpace.md, vertical = 12.dp),
            style = OwlexType.Body,
            color = OwlexColors.TextPrimary
        )
    }
}

/**
 * Owly's answer: Markdown on the page, no bubble. Under the end of an answer, its model
 * and speed, then copy and write again (last answer only). Notes from the app are grey.
 */
@Composable
private fun AssistantMessage(
    message: ChatMessage,
    showActions: Boolean,
    canRegenerate: Boolean,
    fullText: () -> String,
    onRegenerate: () -> Unit
) {
    if (message.note) {
        Text(message.text, Modifier.fillMaxWidth(), style = OwlexType.Body, color = OwlexColors.TextTertiary)
        return
    }
    val context = LocalContext.current
    val shown = shownText(message.text)
    Column(Modifier.fillMaxWidth()) {
        if (shown.isNotBlank()) SelectionContainer { MarkdownView(shown) }
        if (message.streaming && (shown.isBlank() || message.text.contains("```run"))) {
            if (shown.isNotBlank()) Spacer(Modifier.height(OwlexSpace.xs))
            Working()
        }
        if (!message.streaming && showActions) {
            Spacer(Modifier.height(OwlexSpace.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    message.stats.orEmpty(), Modifier.weight(1f),
                    style = OwlexType.Hint, color = OwlexColors.TextHint, maxLines = 2
                )
                ReplyAction(Iconsax.Copy, "Copy") {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Owly", fullText()))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
                if (canRegenerate) ReplyAction(Iconsax.Refresh, "Write again", onRegenerate)
            }
        }
    }
}

/**
 * A command Owly ran: one line, "Ran `command` ›", that opens into a terminal box with
 * the command after a prompt and what it printed. Open while it runs.
 */
@Composable
private fun CommandRun(message: ChatMessage) {
    val command = message.command ?: return
    val running = message.streaming
    val failed = !running && message.exitCode != null && message.exitCode != 0
    var open by rememberSaveable(message.id) { mutableStateOf(false) }
    val expanded = open || running
    val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "chevron")
    val firstLine = command.lineSequence().first().let { if (command.contains('\n')) "$it …" else it }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !running) { open = !open }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    when { running -> "Running"; message.exitCode == null -> "Stopped"; else -> "Ran" },
                    style = OwlexType.Body,
                    color = OwlexColors.TextSecondary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    firstLine,
                    Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .background(OwlexColors.Fill)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    style = MonoStyle.copy(fontSize = 13.sp),
                    color = if (failed) OwlexColors.Error else OwlexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Iconsax.ChevronDown, if (expanded) "Hide" else "Show",
                    Modifier.size(16.dp).rotate(rotation - 90f),
                    tint = OwlexColors.TextTertiary
                )
            }
            AnimatedVisibility(expanded) {
                Terminal(message, command, running)
            }
        }
    }
}

/** The command after a "~/ $" prompt, highlighted, then its output in grey. */
@Composable
private fun Terminal(message: ChatMessage, command: String, running: Boolean) {
    val colors = if (LocalOwlexPalette.current.isDark) CodeColors.Dark else CodeColors.Light
    val highlighted = remember(command, colors) { CodeHighlighter.highlight(command, "bash", colors) }
    val prompt = OwlexColors.TextTertiary
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .padding(top = OwlexSpace.xs)
            .fillMaxWidth()
            .clip(shape)
            .background(OwlexColors.Fill)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
    ) {
        SelectionContainer {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = prompt)) { append("~/ $ ") }
                    append(highlighted)
                },
                Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                style = MonoStyle,
                color = OwlexColors.TextPrimary
            )
        }
        Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
        if (running) {
            Row(Modifier.padding(horizontal = OwlexSpace.md, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = OwlexColors.TextTertiary)
                Spacer(Modifier.width(OwlexSpace.xs))
                Text("Running in ${message.distro ?: "Linux"}…", style = MonoStyle, color = OwlexColors.TextTertiary)
            }
        } else {
            SelectionContainer {
                Text(
                    message.output ?: "(stopped)",
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                    style = MonoStyle,
                    color = OwlexColors.TextSecondary
                )
            }
            val code = message.exitCode
            Text(
                listOfNotNull(
                    message.distro,
                    when (code) { null -> "stopped"; -1 -> "did not finish"; else -> "exit code $code" }
                ).joinToString(" · "),
                Modifier.padding(start = OwlexSpace.md, end = OwlexSpace.md, bottom = OwlexSpace.xs),
                style = OwlexType.Hint,
                color = if (code != null && code != 0) OwlexColors.Error else OwlexColors.TextHint
            )
        }
    }
}

private val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)

@Composable
private fun ReplyAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

/** "Working" with dots that come and go, or which model is loading. */
@Composable
private fun Working() {
    val status by LlmEngine.status.collectAsState()
    val loading = status as? LlmEngine.Status.Loading
    val transition = rememberInfiniteTransition(label = "working")
    val dots by transition.animateFloat(
        initialValue = 0f, targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(1400)), label = "dots"
    )
    val label = if (loading != null) "Loading ${loading.model.name}" else "Working"
    Text(
        label + ".".repeat(dots.toInt().coerceAtMost(3)),
        Modifier.padding(vertical = OwlexSpace.xxs),
        style = OwlexType.Body,
        color = OwlexColors.TextTertiary
    )
}
