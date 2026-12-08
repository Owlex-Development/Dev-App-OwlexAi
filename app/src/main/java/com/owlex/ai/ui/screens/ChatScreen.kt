package com.owlex.ai.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.owlex.ai.ui.components.GreetingHeader
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.NoticeCard
import com.owlex.ai.ui.components.PromptBar
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.Tab
import com.owlex.ai.ui.components.TabBar
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.update.UpdateManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

data class ChatMessage(val id: Long, val fromUser: Boolean, val text: String)

/** No model is wired in yet; this is what Owly says until one is. */
private const val PLACEHOLDER_REPLY =
    "I'm not connected to an AI model yet. Once I am, I'll answer right here."

/**
 * The home screen: empty, it greets you with a card; once you write, it becomes the
 * conversation. The menu button opens Design System, Log and the update check.
 */
@Composable
fun ChatScreen(
    messages: SnapshotStateList<ChatMessage>,
    updateState: UpdateManager.State,
    onInstallUpdate: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onOpenLog: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var menuOpen by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        tab = Tab.Home
        messages += ChatMessage(System.nanoTime(), fromUser = true, text = text)
        scope.launch {
            waiting = true
            delay(900)
            messages += ChatMessage(System.nanoTime(), fromUser = false, text = PLACEHOLDER_REPLY)
            waiting = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top corners: menu (left) and voice (right).
        Row(
            Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                RoundIconButton(Iconsax.Menu, "Menu", onClick = { menuOpen = true })
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = OwlexColors.Surface,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    MenuRow("Design System", Iconsax.ColorSwatch) { menuOpen = false; onOpenDesignSystem() }
                    MenuRow("Log", Iconsax.Document) { menuOpen = false; onOpenLog() }
                    MenuRow("Check for updates", Iconsax.Import) { menuOpen = false; onCheckUpdates() }
                }
            }
            Spacer(Modifier.weight(1f))
            RoundIconButton(Iconsax.Sound, "Voice", onClick = {})
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab != Tab.Home -> ComingSoon(tab)
                messages.isEmpty() -> EmptyState(updateState, onInstallUpdate)
                else -> Conversation(messages, waiting)
            }
        }

        Column(Modifier.padding(horizontal = OwlexSpace.lg)) {
            PromptBar(input, { input = it }, onSend = ::send)
            Spacer(Modifier.height(OwlexSpace.xs))
            TabBar(tab, { tab = it })
        }
    }
}

@Composable
private fun MenuRow(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, style = OwlexType.Body, color = OwlexColors.TextPrimary) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp), tint = OwlexColors.Icon) },
        onClick = onClick
    )
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** Greeting and one card in the middle, like the reference home screen. */
@Composable
private fun EmptyState(updateState: UpdateManager.State, onInstallUpdate: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = OwlexSpace.lg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GreetingHeader("${greeting()} 👋", "What are we tackling today?", Modifier.fillMaxWidth())
        Spacer(Modifier.height(OwlexSpace.xl))
        when (updateState) {
            is UpdateManager.State.Ready -> NoticeCard(
                "🎁", "Update ${updateState.info.versionName} is ready", "Tap to install it now",
                onClick = onInstallUpdate
            )
            is UpdateManager.State.Downloading, is UpdateManager.State.Installing -> NoticeCard(
                "⬇️", "Updating OwlexAi", describe(updateState)
            )
            else -> NoticeCard("🦉", "Hi, I'm Owly", "Ask me anything to get started")
        }
        // Room for the card stack's shadow below.
        Spacer(Modifier.height(OwlexSpace.lg))
    }
}

@Composable
private fun Conversation(messages: List<ChatMessage>, waiting: Boolean) {
    val listState = rememberLazyListState()
    val count = messages.size + if (waiting) 1 else 0
    LaunchedEffect(count) { if (count > 0) listState.animateScrollToItem(count - 1) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().edgeFade(),
        contentPadding = PaddingValues(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)
    ) {
        items(messages, key = { it.id }) { message ->
            if (message.fromUser) UserBubble(message.text) else AssistantText(message.text)
        }
        if (waiting) item(key = "typing") { TypingDots() }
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

/** Owly's answer: plain text on the page, no bubble. */
@Composable
private fun AssistantText(text: String) {
    SelectionContainer {
        Text(text, Modifier.fillMaxWidth().padding(end = OwlexSpace.xl), style = OwlexType.Body, color = OwlexColors.TextPrimary)
    }
}

/** Three dots that pulse while Owly is "thinking". */
@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = OwlexSpace.xs)) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse),
                label = "dot$i"
            )
            Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(OwlexColors.TextTertiary))
        }
    }
}

@Composable
private fun ComingSoon(tab: Tab) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        HintText(if (tab == Tab.Assistant) "Owly's space is coming soon" else "Apps are coming soon")
    }
}
