package com.owlex.ai.ui.screens

import com.owlex.ai.ui.theme.Iconsax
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
            onManageModels = onManageModels,
            modifier = Modifier.padding(start = OwlexSpace.md, end = OwlexSpace.md, top = OwlexSpace.xs)
        )
    }
}

@Composable
private fun Conversation(messages: List<ChatMessage>, onRegenerate: () -> Unit) {
    val listState = rememberLazyListState()
    val lastLength = messages.lastOrNull()?.text?.length ?: 0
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
            when {
                message.fromUser -> UserBubble(message.text)
                message.streaming && message.text.isEmpty() -> Thinking()
                else -> AssistantMessage(message, isLast = index == messages.lastIndex, onRegenerate = onRegenerate)
            }
        }
    }
}

/** The user's message: grey bubble on the right. */
@Composable
private fun UserBubble(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer {
            Text(
                text,
                Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(OwlexColors.Fill)
                    .padding(horizontal = OwlexSpace.md, vertical = 10.dp),
                style = OwlexType.Body,
                color = OwlexColors.TextPrimary
            )
        }
    }
}

/**
 * Owly's answer: Markdown on the page, no bubble. Once written, a row below it copies it,
 * writes it again (last reply only) and shows the model and its speed. Notes from the app
 * are plain grey text.
 */
@Composable
private fun AssistantMessage(message: ChatMessage, isLast: Boolean, onRegenerate: () -> Unit) {
    if (message.note) {
        Text(message.text, Modifier.fillMaxWidth(), style = OwlexType.Body, color = OwlexColors.TextTertiary)
        return
    }
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        SelectionContainer { MarkdownView(message.text) }
        if (!message.streaming) {
            Spacer(Modifier.height(OwlexSpace.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReplyAction(Iconsax.Copy, "Copy") {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Owly", message.text))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
                if (isLast) ReplyAction(Iconsax.Refresh, "Write again", onRegenerate)
                message.stats?.let {
                    Spacer(Modifier.width(OwlexSpace.xs))
                    Text(it, Modifier.weight(1f), style = OwlexType.Hint, color = OwlexColors.TextHint, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ReplyAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

/** Pulsing dots while the model loads or thinks, with what it is doing. */
@Composable
private fun Thinking() {
    val status by LlmEngine.status.collectAsState()
    val transition = rememberInfiniteTransition(label = "typing")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = OwlexSpace.xs)) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse),
                label = "dot$i"
            )
            Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(OwlexColors.TextTertiary))
            Spacer(Modifier.width(6.dp))
        }
        val loading = status as? LlmEngine.Status.Loading
        if (loading != null) {
            Spacer(Modifier.width(OwlexSpace.xxs))
            Text("Loading ${loading.model.name}…", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        }
    }
}
