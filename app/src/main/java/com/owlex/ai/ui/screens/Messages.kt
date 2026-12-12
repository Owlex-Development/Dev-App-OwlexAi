package com.owlex.ai.ui.screens

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll

import com.owlex.ai.ui.theme.Iconsax
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.owlex.ai.llm.ChatMessage
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.OwlexRadius
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints

/** What the list shows: the user's messages, and one answer after each. */
private sealed interface Item {
    val key: Any

    class User(val message: ChatMessage) : Item { override val key: Any = message.id }

    /**
     * Everything Owly did for one message of the user's, in one place and in order: its words,
     * the commands and tools between them, notes. Its buttons come once, when it is all done.
     */
    class Answer(
        val messages: List<ChatMessage>,
        val running: Boolean,
        val isLast: Boolean,
        val canRegenerate: Boolean,
        /** The first message of this answer: writing it again starts there. */
        val answerStart: Long,
        override val key: Any
    ) : Item
}

/** Groups each answer as one: the steps stay where they happened, between its words. */
private fun rowsOf(messages: List<ChatMessage>, busy: Boolean): List<Item> {
    val out = mutableListOf<Item>()
    var i = 0
    while (i < messages.size) {
        val m = messages[i]
        if (m.fromUser) { out += Item.User(m); i++; continue }
        var end = i
        while (end < messages.size && !messages[end].fromUser) end++
        val answer = messages.subList(i, end).toList()
        val isLast = end == messages.size
        // Keyed by the user's message before it: the answer's own first message can go (an empty
        // reply is removed at the end), and the row must not be made again when it does.
        val key = "answer-" + (if (i > 0) messages[i - 1].id else answer.first().id)
        out += Item.Answer(answer, running = isLast && busy, isLast = isLast, canRegenerate = isLast && !busy && !answer.first().note,
            answerStart = answer.first().id, key = key)
        i = end
    }
    // While Owly starts, before its first message exists: its answer is already there.
    if (busy && messages.lastOrNull()?.fromUser == true) {
        out += Item.Answer(emptyList(), running = true, isLast = true, canRegenerate = false, answerStart = 0L, key = "answer-" + messages.last().id)
    }
    return out
}

/** The messages of a chat, newest at the bottom, following the reply as it is written. */
@Composable
internal fun Conversation(
    messages: List<ChatMessage>, busy: Boolean, onRegenerate: (fromId: Long) -> Unit, onOpenCode: (() -> Unit)? = null,
    onRetry: () -> Unit = {},
    onUndo: (Long) -> Unit = {},
    onAnswer: (id: Long, answer: com.owlex.ai.llm.ChatController.Answer) -> Unit = { _, _ -> },
    onAnswerQuestions: (id: Long, answers: String?) -> Unit = { _, _ -> }
) {
    val listState = rememberLazyListState()
    val last = messages.lastOrNull { it.tasks == null }
    val lastLength = (last?.text?.length ?: 0) + (last?.output?.length ?: 0)
    // Task lists show above the input, not in the conversation.
    val rows = rowsOf(messages.filter { it.tasks == null }, busy)
    var following by remember { mutableStateOf(true) }
    // Follow the reply as it grows, unless the user scrolled up to read.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) following = false
        else if (!listState.canScrollForward) following = true
    }
    // A message of the user's goes back to following; Owly's steps do not move the page
    // while the user reads them.
    LaunchedEffect(messages.size) { if (last?.fromUser == true) following = true }
    LaunchedEffect(messages.size, lastLength, rows.size) {
        if (rows.isNotEmpty() && following) listState.scrollToItem(rows.lastIndex, Int.MAX_VALUE)
    }
    // The words of a reply come in gradually: keep the bottom in view while they do.
    LaunchedEffect(busy) {
        while (true) {
            kotlinx.coroutines.delay(if (busy) 50 else 120)
            if (following && !listState.isScrollInProgress && listState.canScrollForward) {
                val n = listState.layoutInfo.totalItemsCount
                if (n > 0) listState.scrollToItem(n - 1, Int.MAX_VALUE)
            } else if (!busy && (!following || !listState.canScrollForward)) break
        }
    }

    val scope = rememberCoroutineScope()
    val asking = messages.lastOrNull { it.permission == "ask" }
    val questioning = messages.lastOrNull { it.questions != null && it.streaming }
    CompositionLocalProvider(LocalFileActions provides remember(onUndo, onOpenCode) { FileActions(onUndo, onOpenCode) }) {
    Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().edgeFade(),
        contentPadding = PaddingValues(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.lg)
    ) {
        items(rows, key = { it.key }) { item ->
            when (item) {
                is Item.User -> UserMessage(item.message)
                is Item.Answer -> AnswerView(
                    item, onOpenCode,
                    onRegenerate = { onRegenerate(item.answerStart) },
                    onRetry = onRetry,
                    onOpened = { following = false }
                )
            }
        }
    }
    // Back down to the newest message, once scrolled away from it.
    androidx.compose.animation.AnimatedVisibility(
        visible = listState.canScrollForward && !following,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = OwlexSpace.md),
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.8f)
    ) {
        ScrollDownButton({
            following = true
            scope.launch {
                if (rows.isNotEmpty()) {
                    listState.animateScrollToItem(rows.lastIndex)
                    listState.scrollToItem(rows.lastIndex, Int.MAX_VALUE)
                }
            }
        })
    }
    }
    // A step waiting for the user's OK, or Owly's questions: fixed just above the input, never
    // in the middle of the conversation, whatever is scrolled.
    val card = asking ?: questioning
    androidx.compose.animation.AnimatedVisibility(
        visible = card != null,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom),
        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom)
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.lg).padding(bottom = OwlexSpace.sm)
        ) {
            when {
                asking != null -> androidx.compose.runtime.key(asking.id) { PermissionCard(asking, onAnswer) }
                questioning != null -> androidx.compose.runtime.key(questioning.id) { QuestionsCard(questioning, onAnswerQuestions) }
            }
        }
    }
    }
    }
}

/**
 * A reply as shown: its words up to the first step (the ```run, ```mcp or ```ask block is drawn
 * as a step instead, and what follows it was written before its result). Task lists are left
 * out, and so is a fence still being written ("``", "```m"), so no block flashes up and goes.
 */
private fun shownText(text: String): String {
    var t = TASK_LIST.replace(text, "")
    val at = listOf(t.indexOf("```run"), t.indexOf("```mcp"), t.indexOf("```ask"), t.indexOf("```tasks")).filter { it >= 0 }.minOrNull()
    if (at != null) t = t.substring(0, at)
    PARTIAL_FENCE.find(t)?.let { m -> if (STEP_FENCES.any { it.startsWith(m.groupValues[2]) }) t = t.substring(0, m.range.first) }
    // What older versions put in a reply in place of a tool, and the model copied: not shown.
    return t.replace(Regex("""\[(?:called [^\]\n]{1,80}|asked the user)\]"""), "").replace(Regex("\n{3,}"), "\n\n").trimEnd()
}

/** A whole task list, as text or as a call: taken out of the words. */
private val TASK_LIST = Regex("```(?:tasks[ \\t]*\\n[\\s\\S]*?|mcp[ \\t]*\\n\\s*\\{\\s*\"tool\"\\s*:\\s*\"update_tasks\"[\\s\\S]*?)\\n?```")
/** The end of a reply that is the start of a fence: "`", "```", "```mc". */
private val PARTIAL_FENCE = Regex("(^|\\n)[ \\t]*(`{1,3}[a-z]*)$")
private val STEP_FENCES = listOf("```run", "```mcp", "```ask", "```tasks")

/** The user's message: a grey bubble on the right, at most four fifths of the width. */
@Composable
private fun UserMessage(message: ChatMessage) {
    val text = message.text
    val context = LocalContext.current
    if (message.voice) { VoiceBubble(message); return }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        // Attached pictures and documents, above the words, as square tiles.
        if (message.attachments.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
            ) {
                message.attachments.forEach { a -> AttachmentTile(a, 112.dp, onClick = { openAttachment(context, a) }) }
            }
            if (text.isNotEmpty()) Spacer(Modifier.height(OwlexSpace.xs))
        }
        if (text.isNotEmpty()) {
            UserBubble(text)
            Row(Modifier.offset(x = 8.dp)) {
                ReplyAction(Iconsax.Copy, "Copy") {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Message", text))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

/** A voice message: a microphone and the words that were said. A tap plays the recording. */
@Composable
private fun VoiceBubble(message: ChatMessage) {
    val audio = message.attachments.firstOrNull()
    val playing = audio != null && VoicePlayer.playing == audio.path
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Row(
            Modifier
                .widthIn(max = maxWidth * 0.82f)
                .clip(OwlexRadius.BubbleShape)
                .background(OwlexColors.UserBubble)
                .clickable(enabled = audio != null) { audio?.let { VoicePlayer.toggle(it.path) } }
                .padding(horizontal = OwlexSpace.md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
        ) {
            Icon(
                if (playing) Iconsax.VolumeHigh else Iconsax.Microphone,
                contentDescription = if (playing) "Playing" else "Voice message",
                Modifier.size(18.dp),
                tint = OwlexColors.TextPrimary
            )
            Text(
                message.status ?: message.text,
                style = OwlexType.Body,
                color = if (message.status != null) OwlexColors.TextSecondary else OwlexColors.TextPrimary
            )
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    // A long message folds to its first lines; a tap on "Show more" opens it.
    var open by rememberSaveable(text.hashCode()) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    val long = cut || open
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .widthIn(max = maxWidth * 0.82f)
                .clip(OwlexRadius.BubbleShape)
                .background(OwlexColors.UserBubble)
                .animateContentSize()
                .padding(horizontal = OwlexSpace.md, vertical = 10.dp)
        ) {
            SelectionContainer {
                Text(
                    text,
                    style = OwlexType.Body,
                    color = OwlexColors.TextPrimary,
                    maxLines = if (open) Int.MAX_VALUE else USER_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!open) cut = it.hasVisualOverflow }
                )
            }
            if (long) {
                Row(
                    Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { open = !open }
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (open) "Show less" else "Show more", style = OwlexType.Hint, color = OwlexColors.TextSecondary)
                    Spacer(Modifier.width(4.dp))
                    Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(if (open) 180f else 0f), tint = OwlexColors.TextSecondary)
                }
            }
        }
    }
}

/** How many lines of a long message of the user's show before "Show more". */
private const val USER_LINES = 8

/** One part of an answer: some of its words, steps done one after the other, or a note. */
private sealed interface Part {
    class Words(val message: ChatMessage) : Part
    class Steps(val steps: List<ChatMessage>) : Part
    class Note(val message: ChatMessage) : Part
}

private fun partsOf(messages: List<ChatMessage>): List<Part> {
    val out = mutableListOf<Part>()
    val run = mutableListOf<ChatMessage>()
    fun flush() { if (run.isNotEmpty()) { out += Part.Steps(run.toList()); run.clear() } }
    for (m in messages) when {
        m.note -> { flush(); out += Part.Note(m) }
        m.tool -> run += m
        else -> { flush(); out += Part.Words(m) }
    }
    flush()
    return out
}

/**
 * Owly's answer, all of it in one place: its words as Markdown on the page (no bubble), the
 * steps between them where they happened, and at the end, once everything is done, copy and
 * write again, or "Try again" when it stopped on a problem.
 */
@Composable
private fun AnswerView(
    item: Item.Answer,
    onOpenCode: (() -> Unit)?,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit,
    onOpened: () -> Unit
) {
    val context = LocalContext.current
    val parts = partsOf(item.messages)
    val current = item.messages.lastOrNull()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
        parts.forEachIndexed { index, part ->
            when (part) {
                is Part.Words -> androidx.compose.runtime.key(part.message.id) { Words(part.message, onOpenCode) }
                is Part.Note -> Text(part.message.text, Modifier.fillMaxWidth(), style = OwlexType.Body,
                    color = if (part.message.failed) OwlexColors.Error else OwlexColors.TextTertiary)
                is Part.Steps -> androidx.compose.runtime.key("steps-" + part.steps.first().id) {
                    val live = item.running && index == parts.lastIndex
                    // One step shows as itself; more go in a group that is open while it runs
                    // and closes to one line once done.
                    if (part.steps.size == 1) Step(part.steps.first(), onOpenCode)
                    else StepGroup(part.steps, live, onOpenCode, onOpened)
                }
            }
        }
        // Waiting for Google, or between steps: one line that says what is going on.
        // (While words are on their way, the words' own place shows it.)
        if (item.running && (current == null || !current.streaming || current.note)) Working(current?.id ?: item.messages.size.toLong())
        // What this answer changed in files: a card that opens to the list, and Review.
        val changes = item.messages.filter { it.mcpTool in com.owlex.ai.llm.FileTools.CHANGES && it.exitCode == 0 && !it.undone }
        if (!item.running && changes.isNotEmpty()) ChangesCard(changes, onOpenCode)
        if (!item.running && item.messages.isNotEmpty()) {
            val failed = item.isLast && item.messages.last().failed
            val words = item.messages.filter { !it.tool && !it.note }.joinToString("\n\n") { shownText(it.text) }.trim()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (failed) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(OwlexColors.Fill).clickable(onClick = onRetry)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Iconsax.Refresh, null, Modifier.size(16.dp), tint = OwlexColors.TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("Try again", style = OwlexType.Body, color = OwlexColors.TextPrimary)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (words.isNotBlank()) ReplyAction(Iconsax.Copy, "Copy") {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Owly", words))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
                if (item.canRegenerate && !failed) ReplyAction(Iconsax.Refresh, "Write again", onRegenerate)
            }
        }
    }
}

/** "2 files changed +309 −0", and Review: a tap lists each file with its counts. */
@Composable
private fun ChangesCard(changes: List<ChatMessage>, onOpenCode: (() -> Unit)?) {
    var open by rememberSaveable(changes.first().id) { mutableStateOf(false) }
    val files = changes.groupBy { it.file.orEmpty() }
    val shape = RoundedCornerShape(12.dp)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth().clip(shape).border(OwlexSize.Hairline, OwlexColors.Border, shape).animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(start = OwlexSpace.md, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (files.size == 1) "1 file changed" else "${files.size} files changed", style = OwlexType.Body, color = OwlexColors.TextSecondary)
                Spacer(Modifier.width(6.dp))
                Counts(changes.sumOf { it.added }, changes.sumOf { it.removed })
                Spacer(Modifier.width(4.dp))
                val turn by animateFloatAsState(if (open) 0f else -90f, label = "chevron")
                Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(turn), tint = OwlexColors.TextTertiary)
                Spacer(Modifier.weight(1f))
                if (onOpenCode != null) SmallPill(Iconsax.Document, "Review", onOpenCode)
            }
            if (open) files.forEach { (path, list) ->
                Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
                Row(Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconsax.Document, null, Modifier.size(14.dp), tint = OwlexColors.TextTertiary)
                    Spacer(Modifier.width(6.dp))
                    Text(path.substringAfterLast('/'), style = MonoStyle.copy(fontSize = 13.sp), color = OwlexColors.TextPrimary, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    Text(path.substringBeforeLast('/', ""), Modifier.weight(1f), style = MonoStyle, color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Counts(list.sumOf { it.added }, list.sumOf { it.removed })
                }
            }
        }
    }
}

/** Some of Owly's words, coming in at a steady pace; a file it is writing shows as it comes. */
@Composable
private fun Words(message: ChatMessage, onOpenCode: (() -> Unit)?) {
    val shown = smoothText(message.id, shownText(message.text), message.streaming)
    val live = if (message.streaming) remember(message.text) { liveWriteOf(message.text) } else null
    Column(Modifier.fillMaxWidth()) {
        // "Thinking for 4s" while it thinks, then "Thought for 6s" above what it wrote.
        ThoughtRow(message)
        if (shown.isBlank() && live == null) {
            // Words on their way (not yet shown): the line keeps saying it is working.
            if (message.streaming && message.text.isNotBlank()) Working(message.id, message.status)
            return@Column
        }
        if (shown.isNotBlank()) SelectionContainer { MarkdownView(shown) }
        if (live != null) LiveFile(message.id, live.first, live.second, message.cwd, onOpenCode)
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

/** "Explored 2 files, ran commands, edited app.py": what a group of steps did, once done. */
private fun summary(steps: List<ChatMessage>): String {
    val tools = steps.filter { it.tool && it.mcpTool != "undo" }
    val looked = mutableSetOf<String>(); val edited = mutableSetOf<String>()
    var commands = 0; var folders = 0
    val used = tools.mapNotNull { it.mcpTool }.filter { it !in com.owlex.ai.llm.FileTools.NAMES }.map(::connectorName).distinct()
    val asked = tools.filter { it.questions != null }.sumOf { q -> runCatching { org.json.JSONArray(q.questions).length() }.getOrDefault(1) }
    tools.filter { it.mcpTool in com.owlex.ai.llm.FileTools.NAMES }.forEach {
        val name = it.file?.substringAfterLast('/')?.ifEmpty { null } ?: it.command.orEmpty()
        if (it.mcpTool in com.owlex.ai.llm.FileTools.CHANGES) edited += name else looked += name
    }
    tools.filter { it.mcpTool == null && it.questions == null }.forEach {
        when (val a = actionOf(it.command.orEmpty())) {
            is Action.WriteFile -> edited += a.path.substringAfterLast('/')
            is Action.MakeDir -> folders++
            Action.Command -> commands++
        }
    }
    fun files(names: Set<String>) = if (names.size == 1) names.first() else "${names.size} files"
    val parts = buildList {
        if (looked.isNotEmpty()) add("explored " + files(looked))
        if (commands > 0) add("ran " + if (commands == 1) "a command" else "commands")
        if (edited.isNotEmpty()) add("edited " + files(edited))
        if (folders > 0) add("created " + if (folders == 1) "a folder" else "$folders folders")
        if (used.isNotEmpty()) add("used " + used.joinToString(", "))
        if (asked > 0) add("asked " + if (asked == 1) "a question" else "$asked questions")
    }
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Done" }
}

/** One step's line while it happens: "Running `python3 app.py`", "Writing app.py". */
private fun liveLabel(step: ChatMessage): String = when {
    step.permission == "ask" -> "Waiting for your permission"
    step.questions != null -> "Waiting for your answers"
    step.tool && step.mcpTool?.endsWith(".add_connector") == true -> step.status ?: "Adding ${connectorName(step.mcpTool)}"
    step.tool && step.mcpTool in com.owlex.ai.llm.FileTools.CHANGES -> "Editing ${step.file?.substringAfterLast('/') ?: "files"}"
    step.tool && step.mcpTool in com.owlex.ai.llm.FileTools.NAMES -> "Exploring"
    step.tool && step.mcpTool != null -> "Using ${connectorName(step.mcpTool)}"
    step.tool -> when (val a = actionOf(step.command.orEmpty())) {
        is Action.WriteFile -> "Writing ${a.path.substringAfterLast('/')}"
        is Action.MakeDir -> "Creating ${a.path}"
        Action.Command -> "Running ${step.command.orEmpty().lineSequence().first().take(60)}"
    }
    else -> liveWriteOf(step.text)?.let { "Writing ${it.first.substringAfterLast('/')}" } ?: step.status ?: "Thinking"
}

/** One step: its title line, and what it did when opened. */
@Composable
private fun Step(step: ChatMessage, onOpenCode: (() -> Unit)?) {
    if (step.mcpTool == "undo") return
    if (step.tool) { ToolStep(step); return }
    val said = smoothText(step.id, shownText(step.text), step.streaming)
    val live = if (step.streaming) remember(step.text) { liveWriteOf(step.text) } else null
    if (said.isBlank() && live == null) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        if (said.isNotBlank()) SelectionContainer { MarkdownView(said, color = OwlexColors.TextSecondary) }
        if (live != null) LiveFile(step.id, live.first, live.second, step.cwd, onOpenCode)
    }
}


/** "12s", "1m 3s", "1h 2m 5s": how long something took or has been going. */
internal fun elapsed(ms: Long): String {
    val s = maxOf(0L, ms / 1000)
    val h = s / 3600; val m = s % 3600 / 60; val r = s % 60
    return when { h > 0 -> "${h}h ${m}m ${r}s"; m > 0 -> "${m}m ${r}s"; else -> "${r}s" }
}

/** Seconds since this first showed, ticking once a second while [live]. */
@Composable
private fun secondsSince(key: Any, live: Boolean): Long {
    val start = remember(key) { System.currentTimeMillis() }
    var now by remember(key) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(key, live) {
        while (live) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }
    }
    return (now - start) / 1000
}

/** Text with a light passing over it while [active]: something is happening now. */
@Composable
private fun ShimmerText(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    style: TextStyle = OwlexType.Body,
    color: androidx.compose.ui.graphics.Color = OwlexColors.TextTertiary
) {
    if (!active) {
        Text(text, modifier, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -1f, targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "x"
    )
    val light = OwlexColors.TextPrimary
    var width by remember { mutableStateOf(1f) }
    val brush = androidx.compose.ui.graphics.Brush.linearGradient(
        0f to color, 0.4f to color, 0.5f to light, 0.6f to color, 1f to color,
        start = androidx.compose.ui.geometry.Offset(x * width - width, 0f),
        end = androidx.compose.ui.geometry.Offset(x * width + width, 0f)
    )
    Text(
        text,
        modifier.onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) },
        style = style.copy(brush = brush),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** A label that changes softly: the old one fades as the new one comes. */
@Composable
private fun LiveLabel(text: String, modifier: Modifier = Modifier, active: Boolean = true) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        // A counter going up is not a new label: it changes in place.
        contentKey = { it.replace(Regex("\\d+"), "#") },
        label = "label"
    ) { ShimmerText(it, active = active) }
}

/**
 * The title of one step, the same for every kind: a grey verb ("Ran", "Edited"), what it
 * worked on in code letters, anything after it, and a chevron when there is more to see.
 */
@Composable
private fun StepTitle(
    verb: String,
    target: String,
    running: Boolean,
    failed: Boolean,
    expanded: Boolean,
    onToggle: (() -> Unit)?,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
            .heightIn(min = 32.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerText(verb, active = running, color = OwlexColors.TextTertiary)
        Spacer(Modifier.width(6.dp))
        Text(
            target,
            Modifier.weight(1f, fill = false),
            style = MonoStyle.copy(fontSize = 13.sp),
            color = if (failed) OwlexColors.Error else OwlexColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        trailing()
        if (onToggle != null) {
            Spacer(Modifier.width(4.dp))
            val turn by animateFloatAsState(if (expanded) 0f else -90f, label = "chevron")
            Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(turn), tint = OwlexColors.TextTertiary)
        }
    }
}

/**
 * What the model thought before it wrote: "Thinking for 4s" while it thinks, then
 * "Thought for 6s", which opens to Google's summary of the thinking.
 */
@Composable
private fun ThoughtRow(message: ChatMessage) {
    val thinking = message.streaming && message.text.isBlank()
    if (!thinking && message.thoughts.isNullOrBlank()) return
    var open by rememberSaveable(message.id) { mutableStateOf(false) }
    val seconds = secondsSince(message.id, thinking)
    val canOpen = !message.thoughts.isNullOrBlank()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .then(if (canOpen) Modifier.clickable { open = !open } else Modifier)
                .heightIn(min = 32.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val label = when {
                thinking && message.status != null -> message.status
                thinking -> if (seconds >= 1) "Thinking for ${seconds}s" else "Thinking"
                message.thoughtMs > 0 -> "Thought for ${maxOf(1, message.thoughtMs / 1000)}s"
                else -> "Thought process"
            }
            LiveLabel(label, active = thinking)
            if (canOpen) {
                Spacer(Modifier.width(4.dp))
                val turn by animateFloatAsState(if (open) 0f else -90f, label = "chevron")
                Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(turn), tint = OwlexColors.TextTertiary)
            }
        }
        AnimatedVisibility(open && canOpen) {
            Box(Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, bottom = 6.dp)) {
                SelectionContainer { MarkdownView(message.thoughts.orEmpty(), color = OwlexColors.TextTertiary) }
            }
        }
    }
}

/**
 * Steps done one after another, in one group as the app that inspired this does it:
 * while they run, the group is open, its title says what happens now with a light
 * passing over it and the time so far; once done it closes to one line, "Explored 2
 * files, ran commands, edited app.py", which opens again with a tap.
 */
@Composable
private fun StepGroup(steps: List<ChatMessage>, running: Boolean, onOpenCode: (() -> Unit)?, onOpened: () -> Unit) {
    var opened by rememberSaveable(steps.first().id) { mutableStateOf(false) }
    val open = running || opened
    val current = steps.lastOrNull { it.streaming }
    val waiting = steps.any { it.permission == "ask" || (it.streaming && it.questions != null) }
    val seconds = secondsSince(steps.first().id, running)
    val title = if (running) current?.let(::liveLabel) ?: "Working" else summary(steps)
    val failed = steps.count { !it.streaming && it.exitCode != null && it.exitCode != 0 }
    val scroll = rememberScrollState()
    // While it runs, the newest step stays in sight.
    LaunchedEffect(running, steps.size, current?.output?.length) { if (running) scroll.animateScrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !running) { opened = !opened; if (opened) onOpened() }
                .heightIn(min = 32.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveLabel(title, Modifier.weight(1f, fill = false), active = running && !waiting)
            if (running && seconds >= 1) {
                Spacer(Modifier.width(6.dp))
                Text(elapsed(seconds * 1000), style = OwlexType.Body, color = OwlexColors.TextTertiary)
            }
            if (!running && failed > 0) {
                Spacer(Modifier.width(6.dp))
                Text("$failed failed", style = OwlexType.Hint, color = OwlexColors.Error)
            }
            if (!running) {
                Spacer(Modifier.width(4.dp))
                val turn by animateFloatAsState(if (open) 0f else -90f, label = "chevron")
                Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(turn), tint = OwlexColors.TextTertiary)
            }
        }
        if (open) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(scroll)
                    .padding(start = 8.dp)
            ) {
                steps.forEach { step -> Step(step, onOpenCode) }
            }
        }
    }
}

/** A command in the timeline: its line, and a tap shows the file it wrote or the terminal. */
@Composable
private fun ToolStep(step: ChatMessage) {
    if (step.mcpTool in com.owlex.ai.llm.FileTools.NAMES) { FileToolStep(step); return }
    if (step.mcpTool != null) { ConnectorStep(step); return }
    if (step.questions != null) { QuestionsStep(step); return }
    val command = step.command ?: return
    val action = remember(command) { actionOf(command) }
    val running = step.streaming
    val failed = !running && step.exitCode != null && step.exitCode != 0
    // Open while it runs, closed once done (the next one opens), unless the user opened it.
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    val expanded = open || running
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            val (verb, target) = when (action) {
                is Action.WriteFile -> (if (running) "Writing" else if (action.append) "Added to" else "Wrote") to action.path
                is Action.MakeDir -> (if (running) "Creating" else "Created") to action.path
                Action.Command -> (when { running -> "Running"; step.exitCode == null -> "Stopped"; else -> "Ran" }) to
                    command.lineSequence().first().let { if (command.contains('\n')) "$it …" else it }
            }
            StepTitle(verb, target, running, failed, expanded, onToggle = if (running) null else ({ open = !open }))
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

internal val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)

@Composable
private fun ReplyAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

/**
 * The line at the end while Owly works and nothing else shows it: "Working", then after a
 * few seconds "Thinking…", then "Thinking (12s)…", with a light passing over it. A line from
 * the app (Google busy, trying again) shows instead.
 */
@Composable
private fun Working(key: Any, status: String? = null) {
    val seconds = secondsSince(key, true)
    val label = status ?: when {
        seconds >= 10 -> "Thinking (${seconds}s)…"
        seconds >= 4 -> "Thinking…"
        else -> "Working"
    }
    Box(Modifier.heightIn(min = 32.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        LiveLabel(label)
    }
}

/**
 * A reply's text as it is shown. What Google sends is kept by the app as it arrives, and
 * shown from there at a steady, calm pace that does not follow the jumps of the network:
 * it starts a moment late, so it has some in hand and does not stop and start. Words keep
 * one pace (25 letters a second); only files catch up when far behind. Replies already written when they appear show whole.
 * [pace] is letters a second; files go faster than words.
 */
@Composable
private fun smoothText(id: Long, text: String, streaming: Boolean, pace: Float = 25f): String {
    val animate = remember(id) { streaming }
    if (!animate) return text
    var shown by remember(id) { mutableStateOf(Revealed.of(id)) }
    val target by androidx.compose.runtime.rememberUpdatedState(text)
    LaunchedEffect(id) {
        // A little in hand before the first letter.
        if (shown == 0) {
            while (target.isEmpty()) kotlinx.coroutines.delay(30)
            kotlinx.coroutines.delay(1200)
        }
        var last = 0L
        var carry = 0f
        var speed = pace
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                val left = target.length - shown
                if (left > 0) {
                    // Words: always the same pace, however much is waiting. A file being written
                    // (a much faster pace) may catch up when far behind.
                    val wanted = if (pace > 50f) pace + maxOf(0f, left - pace * 12f) * 0.35f else pace
                    speed += (wanted - speed) * minOf(1f, dt * 2f)
                    carry += speed * dt
                    val step = carry.toInt()
                    if (step > 0) { carry -= step; shown = minOf(target.length, shown + step); Revealed.set(id, shown) }
                } else {
                    carry = 0f
                    if (left < 0) shown = target.length
                }
            }
        }
    }
    val cut = text.take(shown.coerceAtMost(text.length)).let { c ->
        // Do not stop in the middle of a surrogate pair.
        if (c.isNotEmpty() && c.last().isHighSurrogate()) c.dropLast(1) else c
    }
    return if (cut.length < text.length || streaming) closeMarkdown(cut) else cut
}

private val FENCE_LINE = Regex("(?m)^\\s*```")
private val BULLET_STAR = Regex("(?m)^\\s*\\* ")
private val CODE_SPAN = Regex("`[^`\n]*`")

/**
 * Text cut in the middle, made to read as Markdown already: an open **bold**, *italic*,
 * ~~strike~~, `code` or code block is closed for now, and a half-typed marker at the end
 * is held back, so bold shows bold while it is typed, not only once it is done.
 */
internal fun closeMarkdown(text: String): String {
    if (FENCE_LINE.findAll(text).count() % 2 == 1) return text + (if (text.endsWith("\n")) "" else "\n") + "```"
    val s = text.trimEnd('*', '`', '~')
    val para = s.substring(s.lastIndexOf("\n\n") + 1)
    if (para.count { it == '`' } % 2 == 1) return s + "`"
    val plain = CODE_SPAN.replace(BULLET_STAR.replace(para, ""), "")
    val bold = Regex("\\*\\*").findAll(plain).count()
    val single = plain.replace("**", "").count { it == '*' }
    val strike = Regex("~~").findAll(plain).count()
    val close = StringBuilder()
    if (single % 2 == 1) close.append('*')
    if (bold % 2 == 1) close.append("**")
    if (strike % 2 == 1) close.append("~~")
    return s + close
}

/** How much of each reply has been shown, so a reply moving into the timeline goes on where it was. */
private object Revealed {
    private val shown = HashMap<Long, Int>()
    fun of(id: Long): Int = synchronized(shown) { shown[id] ?: 0 }
    fun set(id: Long, n: Int) = synchronized(shown) { if (shown.size > 200) shown.clear(); shown[id] = n }
}

/** The file Owly is writing, as it is written: its newest lines, and Code to watch it there. */
@Composable
private fun LiveFile(key: Long, path: String, written: String, cwd: String?, onOpenCode: (() -> Unit)?) {
    val content = smoothText(key.inv() xor path.hashCode().toLong(), written, true, pace = 100f)
    val colors = if (LocalOwlexPalette.current.isDark) CodeColors.Dark else CodeColors.Light
    val language = path.substringAfterLast('.', "").lowercase().let {
        when (it) { "py" -> "python"; "js" -> "javascript"; "ts" -> "typescript"; "sh" -> "bash"; "kt" -> "kotlin"; "md" -> "markdown"; else -> it }
    }
    val lines = content.count { it == '\n' } + 1
    // Only the end is drawn: highlighting a long file on every letter would be slow.
    val tail = content.lines().takeLast(14).joinToString("\n")
    val highlighted = remember(tail, language, colors) { CodeHighlighter.highlight(tail, language, colors) }
    val shape = RoundedCornerShape(12.dp)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            Modifier
                .padding(top = OwlexSpace.xs)
                .fillMaxWidth()
                .clip(shape)
                .background(OwlexColors.Fill)
                .border(OwlexSize.Hairline, OwlexColors.Border, shape)
        ) {
            Row(Modifier.padding(start = OwlexSpace.md, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = OwlexColors.TextTertiary)
                Spacer(Modifier.width(6.dp))
                Text(
                    absolute(path, cwd), Modifier.weight(1f),
                    style = MonoStyle, color = OwlexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text("$lines lines", style = OwlexType.Hint, color = OwlexColors.TextHint)
                if (onOpenCode != null) {
                    Spacer(Modifier.width(4.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenCode).padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Iconsax.Code, null, Modifier.size(14.dp), tint = OwlexColors.TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Code", style = OwlexType.Hint, color = OwlexColors.TextSecondary)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
            Text(
                highlighted + androidx.compose.ui.text.AnnotatedString("▌"),
                Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                style = MonoStyle
            )
        }
    }
}


/** "GitHub" for "github.search_repositories": the connector's own name. */
internal fun connectorName(fullName: String): String {
    val id = fullName.substringBefore('.')
    return com.owlex.ai.mcp.Mcp.byId(id)?.name ?: com.owlex.ai.mcp.McpCatalog.byId(id)?.name ?: id
}

private fun brandOf(fullName: String): com.owlex.ai.ui.theme.Brands.Brand {
    val id = fullName.substringBefore('.')
    val name = com.owlex.ai.mcp.Mcp.byId(id)?.brand ?: com.owlex.ai.mcp.McpCatalog.byId(id)?.brand
    return com.owlex.ai.ui.theme.Brands.byName(name) ?: com.owlex.ai.ui.theme.Brands.Mcp
}

/** What a chat lets its file steps do: put a change back, open the Code editor. */
internal class FileActions(val undo: (Long) -> Unit = {}, val openCode: (() -> Unit)? = null)
internal val LocalFileActions = androidx.compose.runtime.staticCompositionLocalOf { FileActions() }

private val AddedColor = androidx.compose.ui.graphics.Color(0xFF2EA043)
private val RemovedColor = androidx.compose.ui.graphics.Color(0xFFE5534B)

/** "+12 −3" in green and red. */
@Composable
private fun Counts(added: Int, removed: Int) {
    Text("+$added", style = MonoStyle.copy(fontSize = 12.sp), color = AddedColor)
    Spacer(Modifier.width(4.dp))
    Text("−$removed", style = MonoStyle.copy(fontSize = 12.sp), color = RemovedColor)
}

/**
 * One of Owly's file tools in the timeline: "Edited app.py +12 −3". A tap opens what changed,
 * line by line in red and green with the line numbers, and a change can be undone.
 */
@Composable
private fun FileToolStep(step: ChatMessage) {
    val tool = step.mcpTool.orEmpty()
    val running = step.streaming
    val failed = !running && step.exitCode != null && step.exitCode != 0
    val change = tool in com.owlex.ai.llm.FileTools.CHANGES
    val actions = LocalFileActions.current
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    val path = step.file.orEmpty()
    val verb = when (tool) {
        com.owlex.ai.llm.FileTools.READ -> if (running) "Reading" else "Read"
        com.owlex.ai.llm.FileTools.WRITE -> if (running) "Writing" else if (!failed && step.removed == 0 && step.output?.startsWith("Created") == true) "Created" else "Wrote"
        com.owlex.ai.llm.FileTools.EDIT -> if (running) "Editing" else "Edited"
        com.owlex.ai.llm.FileTools.LIST -> if (running) "Listing" else "Listed"
        else -> if (running) "Searching" else "Searched"
    }
    val target = when (tool) {
        com.owlex.ai.llm.FileTools.SEARCH -> runCatching { org.json.JSONObject(step.command.orEmpty()).optString("pattern") }.getOrNull()?.ifEmpty { null } ?: "files"
        else -> path.substringAfterLast('/').ifEmpty { path.ifEmpty { "." } }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            StepTitle(verb, target, running, failed, open, onToggle = if (running) null else ({ open = !open })) {
                if (change && !running && !failed) {
                    Spacer(Modifier.width(6.dp))
                    Counts(step.added, step.removed)
                }
                if (step.undone) {
                    Spacer(Modifier.width(6.dp))
                    Text("undone", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                }
            }
            AnimatedVisibility(open) {
                Column(Modifier.fillMaxWidth().padding(top = OwlexSpace.xs)) {
                    val versions = remember(step.id, open) { if (change && !failed) com.owlex.ai.llm.FileTools.versions(step.id) else null }
                    if (versions != null) {
                        DiffView(path, versions.first.orEmpty(), versions.second)
                        Row(Modifier.padding(top = OwlexSpace.xs), horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)) {
                            if (!step.undone) SmallPill(Iconsax.Refresh, "Undo") { actions.undo(step.id) }
                            actions.openCode?.let { SmallPill(Iconsax.Code, "Open in Code", it) }
                        }
                    } else {
                        Text(
                            step.output.orEmpty().take(6000),
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(OwlexColors.Fill).padding(OwlexSpace.sm),
                            style = MonoStyle, color = if (failed) OwlexColors.Error else OwlexColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(OwlexColors.Fill).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = OwlexColors.TextPrimary)
        Spacer(Modifier.width(4.dp))
        Text(label, style = OwlexType.Hint, color = OwlexColors.TextPrimary)
    }
}

/** A change, line by line: removed lines in red, added in green, with their numbers; long unchanged parts fold. */
@Composable
private fun DiffView(path: String, before: String, after: String) {
    val lines = remember(before, after) { com.owlex.ai.llm.Diff.lines(before, after) }
    // Only the changed lines and three around each.
    val keep = remember(lines) {
        val near = BooleanArray(lines.size)
        lines.forEachIndexed { i, l -> if (l.kind != com.owlex.ai.llm.Diff.Kind.Same) for (k in maxOf(0, i - 3)..minOf(lines.lastIndex, i + 3)) near[k] = true }
        near
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(OwlexColors.Fill)) {
        Text(path, Modifier.padding(horizontal = OwlexSpace.sm, vertical = 6.dp), style = MonoStyle.copy(fontSize = 12.sp), color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            var shown = 0
            var gap = false
            for (i in lines.indices) {
                if (!keep[i]) { gap = true; continue }
                if (shown >= 400) { Text("  …", style = MonoStyle, color = OwlexColors.TextTertiary); break }
                if (gap) { Text("  ⋯", style = MonoStyle, color = OwlexColors.TextTertiary); gap = false }
                val l = lines[i]
                val (sign, bg, fg) = when (l.kind) {
                    com.owlex.ai.llm.Diff.Kind.Added -> Triple("+", AddedColor.copy(alpha = 0.16f), OwlexColors.TextPrimary)
                    com.owlex.ai.llm.Diff.Kind.Removed -> Triple("−", RemovedColor.copy(alpha = 0.16f), OwlexColors.TextPrimary)
                    com.owlex.ai.llm.Diff.Kind.Same -> Triple(" ", androidx.compose.ui.graphics.Color.Transparent, OwlexColors.TextSecondary)
                }
                Row(Modifier.background(bg).padding(end = OwlexSpace.sm)) {
                    Text(((l.newNo ?: l.oldNo)?.toString() ?: "").padStart(4), style = MonoStyle, color = OwlexColors.TextTertiary)
                    Text(" $sign ", style = MonoStyle, color = if (sign == "+") AddedColor else if (sign == "−") RemovedColor else OwlexColors.TextTertiary)
                    Text(l.text.ifEmpty { " " }, style = MonoStyle, color = fg, softWrap = false)
                }
                shown++
            }
        }
    }
}

/** A connector's tool in the timeline: "Used GitHub · search_repositories"; a tap shows what went in and came back. */
@Composable
private fun ConnectorStep(step: ChatMessage) {
    val full = step.mcpTool ?: return
    val running = step.streaming
    val failed = !running && step.exitCode != null && step.exitCode != 0
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    val expanded = open || running
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            StepTitle(if (running) "Using" else "Used", connectorName(full) + " · " + full.substringAfter('.'), running, failed, expanded,
                onToggle = if (running) null else ({ open = !open }))
            AnimatedVisibility(expanded) {
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier
                        .padding(top = OwlexSpace.xs)
                        .fillMaxWidth()
                        .clip(shape)
                        .background(OwlexColors.Fill)
                        .border(OwlexSize.Hairline, OwlexColors.Border, shape)
                ) {
                    val args = step.command?.takeIf { it.isNotBlank() && it != "{}" }
                    if (args != null) {
                        Text("Arguments", Modifier.padding(start = OwlexSpace.md, top = 8.dp), style = OwlexType.Hint, color = OwlexColors.TextHint)
                        Text(args, Modifier.padding(horizontal = OwlexSpace.md, vertical = 6.dp), style = MonoStyle, color = OwlexColors.TextSecondary)
                        Box(Modifier.fillMaxWidth().height(OwlexSize.Hairline).background(OwlexColors.Border))
                    }
                    if (running) {
                        Row(Modifier.padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = OwlexColors.TextTertiary)
                            Spacer(Modifier.width(6.dp))
                            Text(if (step.permission == "ask") "Waiting for your permission…" else "Waiting for ${connectorName(full)}…", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                        }
                    } else {
                        Text(if (failed) "Error" else "Result", Modifier.padding(start = OwlexSpace.md, top = 8.dp), style = OwlexType.Hint, color = OwlexColors.TextHint)
                        SelectionContainer {
                            Text(
                                (step.output ?: step.text).take(20_000),
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = OwlexSpace.md, vertical = 6.dp),
                                style = MonoStyle,
                                color = if (failed) OwlexColors.Error else OwlexColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}


/**
 * Owly asks before it uses a connector's tool, changes a file or runs a command: what it
 * wants to do, and Allow once, Always allow or Deny.
 */
@Composable
private fun PermissionCard(step: ChatMessage, onAnswer: (Long, com.owlex.ai.llm.ChatController.Answer) -> Unit) {
    step.install?.let { id -> com.owlex.ai.mcp.McpCatalog.byId(id) }?.let { entry -> InstallCard(step, entry, onAnswer); return }
    val tool = step.mcpTool
    val action = remember(step.command) { if (tool == null) actionOf(step.command.orEmpty()) else null }
    val (title, always) = when {
        tool != null -> "Allow Owly to use ${connectorName(tool)}?" to "Always allow this tool"
        action is Action.WriteFile -> "Allow Owly to ${if (action.append) "add to" else "write"} ${action.path.substringAfterLast('/')}?" to "Always allow edits here"
        else -> "Allow Owly to run this command?" to "Always allow commands here"
    }
    val detail = when {
        tool != null -> step.command?.takeIf { it.isNotBlank() && it != "{}" }
        action is Action.WriteFile -> action.path + "\n" + action.content.lineSequence().take(8).joinToString("\n")
        else -> step.command
    }?.let { if (it.length > 600) it.take(600) + "…" else it }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(OwlexColors.Surface).border(OwlexSize.Hairline, OwlexColors.Border, shape).padding(OwlexSpace.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tool != null) BrandTile(com.owlex.ai.mcp.Mcp.byId(tool.substringBefore('.'))?.brand, 32.dp, connectorName(tool))
            else Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(OwlexColors.Fill), contentAlignment = Alignment.Center) {
                Icon(if (action is Action.WriteFile) Iconsax.Document else Iconsax.Terminal, null, Modifier.size(18.dp), tint = OwlexColors.Icon)
            }
            Spacer(Modifier.width(OwlexSpace.sm))
            Column(Modifier.weight(1f)) {
                Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                if (tool != null) Text(tool.substringAfter('.'), style = MonoStyle.copy(fontSize = 12.sp), color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (detail != null) {
            val box = RoundedCornerShape(10.dp)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    detail,
                    Modifier.padding(top = OwlexSpace.sm).fillMaxWidth().heightIn(max = 180.dp).clip(box).background(OwlexColors.Fill)
                        .verticalScroll(rememberScrollState()).padding(horizontal = OwlexSpace.sm, vertical = 6.dp),
                    style = MonoStyle.copy(fontSize = 12.sp), color = OwlexColors.TextSecondary
                )
            }
        }
        Spacer(Modifier.height(OwlexSpace.sm))
        PermissionButton("Allow once", primary = true) { onAnswer(step.id, com.owlex.ai.llm.ChatController.Answer.Once) }
        Spacer(Modifier.height(6.dp))
        PermissionButton(always, primary = false) { onAnswer(step.id, com.owlex.ai.llm.ChatController.Answer.Always) }
        Spacer(Modifier.height(6.dp))
        PermissionButton("Deny", primary = false, danger = true) { onAnswer(step.id, com.owlex.ai.llm.ChatController.Answer.Deny) }
    }
}

/** Owly asks to add a connector that needs no key: what it is, why, and Add or Not now. */
@Composable
private fun InstallCard(step: ChatMessage, entry: com.owlex.ai.mcp.McpCatalog.Entry, onAnswer: (Long, com.owlex.ai.llm.ChatController.Answer) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(OwlexColors.Surface).border(OwlexSize.Hairline, OwlexColors.Border, shape).padding(OwlexSpace.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandTile(entry.brand, 36.dp, entry.name)
            Spacer(Modifier.width(OwlexSpace.sm))
            Column(Modifier.weight(1f)) {
                Text("Add the ${entry.name} connector?", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                Text(
                    entry.category.label + (if (entry.local) " · runs in Linux" else "") + " · no key needed",
                    style = OwlexType.Hint, color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        step.command?.takeIf { it.isNotBlank() }?.let { reason ->
            Text(reason, Modifier.padding(top = OwlexSpace.sm), style = OwlexType.Body, color = OwlexColors.TextPrimary)
        }
        Text(entry.description, Modifier.padding(top = 6.dp), style = OwlexType.Hint, color = OwlexColors.TextSecondary)
        Spacer(Modifier.height(OwlexSpace.sm))
        PermissionButton("Add ${entry.name}", primary = true) { onAnswer(step.id, com.owlex.ai.llm.ChatController.Answer.Once) }
        Spacer(Modifier.height(6.dp))
        PermissionButton("Not now", primary = false) { onAnswer(step.id, com.owlex.ai.llm.ChatController.Answer.Deny) }
    }
}

@Composable
private fun PermissionButton(label: String, primary: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (primary) OwlexColors.Primary else OwlexColors.Fill)
            .clickable(onClick = onClick).padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, style = OwlexType.CardTitle,
            color = when { primary -> OwlexColors.OnPrimary; danger -> OwlexColors.Error; else -> OwlexColors.TextPrimary }
        )
    }
}


/** One of Owly's questions: what it asks, its suggestions, and whether several may be picked. */
private class Question(val text: String, val options: List<String>, val multiple: Boolean)

private fun questionsOf(json: String?): List<Question> = runCatching {
    val a = org.json.JSONArray(json ?: "[]")
    (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val opts = o.optJSONArray("options")?.let { x -> (0 until x.length()).map { x.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
        Question(o.optString("question"), opts.take(6), o.optBoolean("multiple"))
    }
}.getOrDefault(emptyList())

/**
 * Owly's questions, one page each: its suggestions to tap (one, or several where it allows),
 * or the user's own words; Back and Next between them, Send at the end, or Skip.
 */
@Composable
private fun QuestionsCard(step: ChatMessage, onAnswer: (Long, String?) -> Unit) {
    val questions = remember(step.questions) { questionsOf(step.questions) }
    if (questions.isEmpty()) return
    var page by rememberSaveable(step.id) { mutableStateOf(0) }
    val picked = remember(step.id) { androidx.compose.runtime.mutableStateMapOf<Int, Set<String>>() }
    val own = remember(step.id) { androidx.compose.runtime.mutableStateMapOf<Int, String>() }
    fun answered(i: Int) = picked[i].orEmpty().isNotEmpty() || own[i].orEmpty().isNotBlank()
    val q = questions[page]
    val last = page == questions.lastIndex
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(OwlexColors.Surface).border(OwlexSize.Hairline, OwlexColors.Border, shape).padding(OwlexSpace.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconsax.Question, null, Modifier.size(18.dp), tint = OwlexColors.TextTertiary)
            Spacer(Modifier.width(6.dp))
            Text(
                if (questions.size > 1) "Owly asks · ${page + 1} of ${questions.size}" else "Owly asks",
                Modifier.weight(1f), style = OwlexType.Hint, color = OwlexColors.TextTertiary
            )
            if (questions.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                questions.indices.forEach { i ->
                    Box(
                        Modifier.size(if (i == page) 16.dp else 6.dp, 6.dp).clip(RoundedCornerShape(50))
                            .background(if (i == page || answered(i)) OwlexColors.TextPrimary else OwlexColors.Border)
                    )
                }
            }
        }
        Spacer(Modifier.height(OwlexSpace.sm))
        AnimatedContent(
            page,
            transitionSpec = {
                val forward = targetState > initialState
                (androidx.compose.animation.slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
            },
            label = "question"
        ) { at ->
            val shown = questions[at]
            Column {
                Text(shown.text, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                if (shown.multiple) Text("Pick any", style = OwlexType.Hint, color = OwlexColors.TextHint)
                Spacer(Modifier.height(OwlexSpace.sm))
                shown.options.forEach { option ->
                    val on = option in picked[at].orEmpty()
                    val row = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(row)
                            .background(if (on) OwlexColors.FillSelected else OwlexColors.Fill)
                            .border(OwlexSize.Hairline, if (on) OwlexColors.TextPrimary else androidx.compose.ui.graphics.Color.Transparent, row)
                            .clickable {
                                val now = picked[at].orEmpty()
                                picked[at] = if (shown.multiple) { if (on) now - option else now + option } else { if (on) emptySet() else setOf(option) }
                                // One pick answers a single-choice question: on to the next.
                                if (!shown.multiple && !on && at < questions.lastIndex) page = at + 1
                            }
                            .padding(horizontal = OwlexSpace.md, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(18.dp).clip(if (shown.multiple) RoundedCornerShape(5.dp) else CircleShape)
                                .background(if (on) OwlexColors.Primary else OwlexColors.Surface)
                                .border(1.5.dp, if (on) OwlexColors.Primary else OwlexColors.Border, if (shown.multiple) RoundedCornerShape(5.dp) else CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) Box(Modifier.size(6.dp).clip(CircleShape).background(OwlexColors.OnPrimary))
                        }
                        Spacer(Modifier.width(OwlexSpace.sm))
                        Text(option, style = OwlexType.Body, color = OwlexColors.TextPrimary)
                    }
                }
                // The user's own answer.
                val box = RoundedCornerShape(12.dp)
                Box(
                    Modifier.fillMaxWidth().clip(box).background(OwlexColors.Fill).padding(horizontal = OwlexSpace.md, vertical = 11.dp)
                ) {
                    val text = own[at].orEmpty()
                    if (text.isEmpty()) Text(if (shown.options.isEmpty()) "Your answer" else "Something else…", style = OwlexType.Body, color = OwlexColors.TextPlaceholder)
                    androidx.compose.foundation.text.BasicTextField(
                        value = text, onValueChange = { own[at] = it },
                        textStyle = OwlexType.Body.copy(color = OwlexColors.TextPrimary),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(OwlexColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Spacer(Modifier.height(OwlexSpace.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Skip", Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAnswer(step.id, null) }.padding(horizontal = 8.dp, vertical = 8.dp),
                style = OwlexType.Body, color = OwlexColors.TextSecondary
            )
            Spacer(Modifier.weight(1f))
            if (page > 0) {
                Text(
                    "Back", Modifier.clip(RoundedCornerShape(8.dp)).clickable { page-- }.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = OwlexType.CardTitle, color = OwlexColors.TextPrimary
                )
                Spacer(Modifier.width(6.dp))
            }
            val ready = if (last) questions.indices.any { answered(it) } else answered(page) || q.options.isEmpty()
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (ready) OwlexColors.Primary else OwlexColors.Fill)
                    .clickable(enabled = ready) {
                        if (!last) page++
                        else onAnswer(step.id, questions.mapIndexed { i, x ->
                            val parts = picked[i].orEmpty().toList() + listOfNotNull(own[i]?.trim()?.takeIf { it.isNotEmpty() })
                            "${i + 1}. ${x.text}\n   Answer: ${parts.joinToString(", ").ifEmpty { "(no answer)" }}"
                        }.joinToString("\n"))
                    }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text(if (last) "Send" else "Next", style = OwlexType.CardTitle, color = if (ready) OwlexColors.OnPrimary else OwlexColors.TextPlaceholder)
            }
        }
    }
}

/** Owly's questions in the timeline, with the user's answers once given. */
@Composable
private fun QuestionsStep(step: ChatMessage) {
    val questions = remember(step.questions) { questionsOf(step.questions) }
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !step.streaming) { open = !open }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    step.streaming -> "Waiting for your answers"
                    step.exitCode == 1 -> "Asked ${if (questions.size == 1) "a question" else "${questions.size} questions"} · skipped"
                    else -> "Asked ${if (questions.size == 1) "a question" else "${questions.size} questions"}"
                },
                style = OwlexType.Body, color = OwlexColors.TextSecondary
            )
            if (!step.streaming) {
                Spacer(Modifier.width(4.dp))
                Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(if (open) 0f else -90f), tint = OwlexColors.TextTertiary)
            }
        }
        AnimatedVisibility(open && !step.streaming) {
            val shape = RoundedCornerShape(12.dp)
            Text(
                step.text,
                Modifier.padding(top = OwlexSpace.xs).fillMaxWidth().clip(shape).background(OwlexColors.Fill).padding(OwlexSpace.md),
                style = OwlexType.Body, color = OwlexColors.TextPrimary
            )
        }
    }
}
