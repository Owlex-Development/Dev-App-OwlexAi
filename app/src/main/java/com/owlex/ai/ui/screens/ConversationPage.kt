package com.owlex.ai.ui.screens

import com.owlex.ai.ui.theme.Iconsax
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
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
import com.owlex.ai.llm.ChatModel
import com.owlex.ai.llm.Gemini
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
    val cloud by Gemini.models.collectAsState()
    // The models on the phone, then Google's when a key is set.
    val downloaded: List<ChatModel> =
        ModelCatalog.models.filter { states[it.id] == ModelDownloader.State.Downloaded }.map { ChatModel.Local(it) } +
            cloud.map { ChatModel.Cloud(it) }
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
                        HintText("First, download a model to run on your phone, or add a free Google AI key in Settings.")
                        Spacer(Modifier.height(OwlexSpace.md))
                        PrimaryButton("Get a model", onManageModels, Modifier.width(200.dp))
                    }
                }
            } else {
                Conversation(chat.messages, busy = chat.busy, onRegenerate = { chat.regenerate(selected) })
            }
        }
        Composer(
            value = input,
            onValueChange = { input = it },
            model = selected?.name ?: "No model",
            models = downloaded.map { it.name },
            onModelChange = { name ->
                val model = downloaded.firstOrNull { it.name == name }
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

/** What the list shows: the user's messages, replies, and the work between them. */
private sealed interface Item {
    val key: Any

    class User(val message: ChatMessage) : Item { override val key: Any = message.id }

    class Reply(
        val message: ChatMessage,
        val showActions: Boolean,
        val canRegenerate: Boolean,
        val fullText: String
    ) : Item { override val key: Any = message.id }

    /** The steps of one answer, before its final text: what it said and the commands it ran. */
    class Activity(val steps: List<ChatMessage>, val running: Boolean) : Item {
        override val key: Any = "activity-" + steps.first().id
    }
}

/**
 * Groups each answer the way Claude's app does: the commands and the words between them
 * fold into one line that opens on a tap; the final text stays on the page.
 */
private fun rowsOf(messages: List<ChatMessage>, busy: Boolean): List<Item> {
    val out = mutableListOf<Item>()
    var i = 0
    while (i < messages.size) {
        val m = messages[i]
        if (m.fromUser) { out += Item.User(m); i++; continue }
        var end = i
        while (end < messages.size && !messages[end].fromUser) end++
        val answer = messages.subList(i, end)
        val isLastAnswer = end == messages.size
        // A step is a command, or a reply that asked for one (its command row comes next).
        val lastStep = answer.indexOfLast { it.tool || (!it.note && it.text.contains("```run")) }
        if (lastStep >= 0) {
            val steps = answer.subList(0, lastStep + 1).filter { !it.note }
            if (steps.isNotEmpty()) {
                val running = isLastAnswer && busy && answer.drop(lastStep + 1).none { !it.tool && it.text.isNotBlank() }
                out += Item.Activity(steps, running)
            }
        }
        val full = answer.filter { !it.tool && !it.note }.joinToString("\n\n") { shownText(it.text) }.trim()
        // After a command, the line above already shows that Owly is working: no second "Working".
        val rest = (answer.drop(lastStep + 1) + answer.subList(0, lastStep + 1).filter { it.note })
            .filterNot { lastStep >= 0 && it.streaming && shownText(it.text).isBlank() }
        rest.forEachIndexed { k, r ->
            out += Item.Reply(
                r,
                showActions = k == rest.lastIndex,
                canRegenerate = isLastAnswer && k == rest.lastIndex,
                fullText = full
            )
        }
        i = end
    }
    return out
}

@Composable
private fun Conversation(messages: List<ChatMessage>, busy: Boolean, onRegenerate: () -> Unit) {
    val listState = rememberLazyListState()
    val last = messages.lastOrNull()
    val lastLength = (last?.text?.length ?: 0) + (last?.output?.length ?: 0)
    val rows = rowsOf(messages, busy)
    var following by remember { mutableStateOf(true) }
    // Follow the reply as it grows, unless the user scrolled up to read.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) following = false
        else if (!listState.canScrollForward) following = true
    }
    LaunchedEffect(messages.size) { following = true }
    LaunchedEffect(messages.size, lastLength, rows.size) {
        if (rows.isNotEmpty() && following) listState.scrollToItem(rows.lastIndex, Int.MAX_VALUE)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().edgeFade(),
        contentPadding = PaddingValues(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)
    ) {
        items(rows, key = { it.key }) { item ->
            when (item) {
                is Item.User -> UserMessage(item.message.text)
                is Item.Activity -> Activity(item.steps, item.running)
                is Item.Reply -> AssistantMessage(
                    item.message,
                    showActions = item.showActions,
                    canRegenerate = item.canRegenerate,
                    fullText = { item.fullText },
                    onRegenerate = onRegenerate
                )
            }
        }
    }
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

/** What a command does, read from its text, to show it the way it reads best. */
private sealed interface Action {
    data class WriteFile(val path: String, val content: String, val append: Boolean) : Action
    data class MakeDir(val path: String) : Action
    data object Command : Action
}

private val HEREDOC = Regex("""^\s*(?:cat|tee)\s*(>>?)?\s*([^\s<>|;&]+)\s*<<-?\s*['"]?(\w+)['"]?[ \t]*\n([\s\S]*?)\n\3\s*$""")
private val ECHO = Regex("""^\s*(?:echo|printf)\s+(['"])([\s\S]*)\1\s*(>>?)\s*([^\s<>|;&]+)\s*$""")
private val MKDIR = Regex("""^\s*mkdir\s+(?:-p\s+)?([^\s;&|]+)\s*$""")

private fun actionOf(command: String): Action {
    HEREDOC.find(command)?.let { return Action.WriteFile(it.groupValues[2], it.groupValues[4], it.groupValues[1] == ">>") }
    ECHO.find(command)?.let { return Action.WriteFile(it.groupValues[4], it.groupValues[2].replace("\\n", "\n"), it.groupValues[3] == ">>") }
    MKDIR.find(command)?.let { return Action.MakeDir(it.groupValues[1]) }
    return Action.Command
}

/** "Ran 3 commands, wrote 2 files, created a folder". */
private fun summary(tools: List<ChatMessage>): String {
    var commands = 0; var files = 0; var folders = 0
    tools.forEach {
        when (actionOf(it.command.orEmpty())) {
            is Action.WriteFile -> files++
            is Action.MakeDir -> folders++
            Action.Command -> commands++
        }
    }
    fun count(n: Int, one: String, many: String) = if (n == 1) one else "$n $many"
    val parts = buildList {
        if (commands > 0) add("ran " + count(commands, "a command", "commands"))
        if (files > 0) add("wrote " + count(files, "a file", "files"))
        if (folders > 0) add("created " + count(folders, "a folder", "folders"))
    }
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Worked" }
}

/** One step's line while it happens: "Running `python3 app.py`", "Writing app.py". */
private fun liveLabel(step: ChatMessage): String = when {
    step.tool -> when (val a = actionOf(step.command.orEmpty())) {
        is Action.WriteFile -> "Writing ${a.path.substringAfterLast('/')}"
        is Action.MakeDir -> "Creating ${a.path}"
        Action.Command -> "Running ${step.command.orEmpty().lineSequence().first().take(60)}"
    }
    else -> "Thinking"
}

/**
 * The work behind one answer, folded into a line: while it runs, what it is doing now;
 * afterwards, a summary. A tap opens the timeline of everything it said, ran and wrote.
 */
@Composable
private fun Activity(steps: List<ChatMessage>, running: Boolean) {
    var open by rememberSaveable(steps.first().id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val tools = steps.filter { it.tool }
    val failed = tools.count { !it.streaming && it.exitCode != null && it.exitCode != 0 }
    val current = steps.lastOrNull { it.streaming }
    val title = if (running) current?.let(::liveLabel) ?: "Thinking" else summary(tools)

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { open = !open }
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (running) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = OwlexColors.TextTertiary)
            } else {
                Icon(Iconsax.Terminal, null, Modifier.size(16.dp), tint = OwlexColors.TextTertiary)
            }
            Spacer(Modifier.width(OwlexSpace.xs))
            Text(
                title + if (running) "…" else "",
                Modifier.weight(1f, fill = false),
                style = OwlexType.Body,
                color = OwlexColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!running && failed > 0) {
                Spacer(Modifier.width(6.dp))
                Text("$failed failed", style = OwlexType.Hint, color = OwlexColors.Error)
            }
            Spacer(Modifier.width(4.dp))
            Icon(Iconsax.ChevronDown, if (open) "Hide" else "Show", Modifier.size(16.dp).rotate(rotation), tint = OwlexColors.TextTertiary)
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(top = OwlexSpace.xs)) {
                steps.forEachIndexed { index, step -> Step(step, isLast = index == steps.lastIndex) }
            }
        }
    }
}

/** One entry of the timeline: an icon on a thin line, then the step. */
@Composable
private fun Step(step: ChatMessage, isLast: Boolean) {
    val said = if (step.tool) "" else shownText(step.text)
    if (!step.tool && said.isBlank()) return
    val icon = when {
        !step.tool -> Iconsax.MessageText
        else -> when (actionOf(step.command.orEmpty())) {
            is Action.WriteFile -> Iconsax.Document
            is Action.MakeDir -> Iconsax.Folder
            Action.Command -> Iconsax.Terminal
        }
    }
    val line = OwlexColors.Border
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(22.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (!isLast) Box(Modifier.padding(top = 22.dp).width(1.dp).fillMaxHeight().background(line))
            Box(
                Modifier.padding(top = 2.dp).size(20.dp).clip(CircleShape).background(OwlexColors.Fill),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(12.dp), tint = OwlexColors.TextTertiary)
            }
        }
        Spacer(Modifier.width(OwlexSpace.sm))
        Column(Modifier.weight(1f).padding(bottom = OwlexSpace.md)) {
            if (step.tool) ToolStep(step)
            else SelectionContainer { MarkdownView(said, color = OwlexColors.TextSecondary) }
        }
    }
}

/** A command in the timeline: its line, and a tap shows the file it wrote or the terminal. */
@Composable
private fun ToolStep(step: ChatMessage) {
    val command = step.command ?: return
    val action = remember(command) { actionOf(command) }
    val running = step.streaming
    val failed = !running && step.exitCode != null && step.exitCode != 0
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    val expanded = open || running
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !running) { open = !open }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (verb, target) = when (action) {
                    is Action.WriteFile -> (if (running) "Writing" else if (action.append) "Added to" else "Wrote") to action.path
                    is Action.MakeDir -> (if (running) "Creating" else "Created") to action.path
                    Action.Command -> (when { running -> "Running"; step.exitCode == null -> "Stopped"; else -> "Ran" }) to
                        command.lineSequence().first().let { if (command.contains('\n')) "$it …" else it }
                }
                Text(verb, style = OwlexType.Body, color = OwlexColors.TextSecondary)
                Spacer(Modifier.width(6.dp))
                Text(
                    target,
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
                    Iconsax.ChevronDown, null,
                    Modifier.size(14.dp).rotate(if (expanded) 0f else -90f),
                    tint = OwlexColors.TextTertiary
                )
            }
            AnimatedVisibility(expanded) {
                when (action) {
                    is Action.WriteFile -> FileBox(step, action)
                    else -> Terminal(step, command, running)
                }
            }
        }
    }
}

/** A file Owly wrote: its name on top, then its content, highlighted for its language. */
@Composable
private fun FileBox(step: ChatMessage, file: Action.WriteFile) {
    val colors = if (LocalOwlexPalette.current.isDark) CodeColors.Dark else CodeColors.Light
    val language = file.path.substringAfterLast('.', "").lowercase().let {
        when (it) { "py" -> "python"; "js" -> "javascript"; "ts" -> "typescript"; "sh" -> "bash"; "kt" -> "kotlin"; "md" -> "markdown"; else -> it }
    }
    val highlighted = remember(file.content, language, colors) { CodeHighlighter.highlight(file.content, language, colors) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .padding(top = OwlexSpace.xs)
            .fillMaxWidth()
            .clip(shape)
            .background(OwlexColors.Fill)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
    ) {
        Row(Modifier.padding(horizontal = OwlexSpace.md, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconsax.Document, null, Modifier.size(14.dp), tint = OwlexColors.TextTertiary)
            Spacer(Modifier.width(6.dp))
            Text(
                absolute(file.path, step.cwd), Modifier.weight(1f),
                style = MonoStyle, color = OwlexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("${file.content.lines().size} lines", style = OwlexType.Hint, color = OwlexColors.TextHint)
        }
        Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
        SelectionContainer {
            Text(
                highlighted,
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                style = MonoStyle
            )
        }
        val out = step.output?.takeIf { it.isNotBlank() && it != "(no output)" }
        if (out != null || (step.exitCode != null && step.exitCode != 0)) {
            Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
            Text(
                out ?: "exit code ${step.exitCode}",
                Modifier.padding(horizontal = OwlexSpace.md, vertical = 8.dp),
                style = MonoStyle,
                color = if (step.exitCode != 0) OwlexColors.Error else OwlexColors.TextSecondary
            )
        }
    }
}

private fun absolute(path: String, cwd: String?): String =
    if (path.startsWith("/") || path.startsWith("~")) path else "${(cwd ?: "/root").trimEnd('/')}/$path"

/** "~/app $" for /root/app. */
private fun promptOf(cwd: String?): String {
    val dir = (cwd ?: "/root").let { if (it == "/root") "~" else if (it.startsWith("/root/")) "~/" + it.removePrefix("/root/") else it }
    return "$dir $ "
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
                    withStyle(SpanStyle(color = prompt)) { append(promptOf(message.cwd)) }
                    append(highlighted)
                },
                Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                style = MonoStyle,
                color = OwlexColors.TextPrimary
            )
        }
        Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
        if (running) {
            // What it printed so far: the last lines, as they come.
            message.output?.takeIf { it.isNotBlank() }?.let { partial ->
                Text(
                    partial.lines().takeLast(14).joinToString("\n"),
                    Modifier.fillMaxWidth().padding(start = OwlexSpace.md, end = OwlexSpace.md, top = 10.dp),
                    style = MonoStyle,
                    color = OwlexColors.TextSecondary
                )
            }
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
