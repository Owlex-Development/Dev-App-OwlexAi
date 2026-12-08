package com.owlex.ai.ui.screens

import android.widget.Toast
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.owlex.ai.Settings
import com.owlex.ai.ui.components.Composer
import com.owlex.ai.ui.components.FeatureTile
import com.owlex.ai.ui.components.GreetingHeader
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.NoticeCard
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

/** Models offered in the composer's picker. Only names for now. */
private val MODELS = listOf("Owly 1", "Owly 1 Mini")

/**
 * The app's main screen: three pages — Home, Chat, Apps — that switch with the tab bar
 * or by swiping. The composer lives on the Chat page only; the tab bar hides while the
 * keyboard is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    messages: SnapshotStateList<ChatMessage>,
    updateState: UpdateManager.State,
    onInstallUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onOpenLog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenModels: () -> Unit
) {
    val pager = rememberPagerState(initialPage = Tab.Home.ordinal) { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val keyboardOpen = WindowInsets.isImeVisible

    // The apps' order and the one pinned to the tab bar, both saved.
    var order by remember { mutableStateOf(Settings.appOrder(context, APPS.map { it.id })) }
    var pinnedId by remember { mutableStateOf(Settings.pinnedApp(context)) }
    val apps = order.mapNotNull { id -> APPS.firstOrNull { it.id == id } }
    val pinned = APPS.firstOrNull { it.id == pinnedId }

    // The pinned app opens as a tab of its own: it replaces the pages, the tab bar stays.
    var pinnedOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pinned) { if (pinned == null) pinnedOpen = false }
    val page = Tab.entries[pager.currentPage]

    // Where back goes: the tabs visited before this one, newest last.
    val history = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<Int>()
    }
    val current = if (pinnedOpen) PINNED_TAB else pager.settledPage
    var last by rememberSaveable { mutableIntStateOf(current) }
    var goingBack by remember { mutableStateOf(false) }
    LaunchedEffect(current) {
        if (current != last && !goingBack) history += last
        goingBack = false
        last = current
    }

    fun goTo(tab: Tab) {
        pinnedOpen = false
        scope.launch { pager.animateScrollToPage(tab.ordinal) }
    }
    fun open(app: AppEntry) {
        if (app.id == "models") onOpenModels()
        else Toast.makeText(context, "${app.name} is coming soon", Toast.LENGTH_SHORT).show()
    }
    fun moveFirst(app: AppEntry) {
        order = listOf(app.id) + order.filter { it != app.id }
        Settings.setAppOrder(context, order)
    }
    fun togglePin(app: AppEntry) {
        pinnedId = if (pinnedId == app.id) null else app.id
        Settings.setPinnedApp(context, pinnedId)
    }

    BackHandler(enabled = history.isNotEmpty()) {
        goingBack = true
        val previous = history.removeAt(history.lastIndex)
        if (previous == PINNED_TAB && pinned != null) {
            pinnedOpen = true
        } else {
            pinnedOpen = false
            scope.launch { pager.animateScrollToPage(previous.coerceIn(0, Tab.entries.lastIndex)) }
        }
    }

    // Leaving the chat closes the keyboard.
    LaunchedEffect(page, pinnedOpen) { if (page != Tab.Assistant || pinnedOpen) focus.clearFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        TopBar(
            title = if (pinnedOpen && pinned != null) pinned.name else page.title,
            settingsOnRight = pinnedOpen || page == Tab.Apps,
            onOpenDesignSystem = onOpenDesignSystem,
            onOpenLog = onOpenLog,
            onCheckUpdates = onCheckUpdates,
            onSettings = onOpenSettings
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1
            ) { index ->
                when (Tab.entries[index]) {
                    Tab.Home -> HomePage(updateState, onInstallUpdate, onStartChat = { goTo(Tab.Assistant) })
                    Tab.Assistant -> ChatPage(messages)
                    Tab.Apps -> AppsPage(apps, pinnedId, ::open, ::moveFirst, ::togglePin)
                }
            }
            if (pinnedOpen && pinned != null) {
                Box(Modifier.fillMaxSize().background(OwlexColors.Background)) {
                    AppContent(pinned)
                }
            }
        }

        // The tab bar hides for the keyboard only; with an app pinned it is always there.
        AnimatedVisibility(
            visible = !keyboardOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            TabBar(
                selected = if (pinnedOpen) null else page,
                onSelect = { goTo(it) },
                modifier = Modifier.padding(horizontal = OwlexSpace.lg),
                pinned = pinned?.icon,
                pinnedDescription = pinned?.name,
                pinnedSelected = pinnedOpen,
                onPinned = { pinnedOpen = true },
                onPinnedUnpin = { pinned?.let(::togglePin) }
            )
        }
    }
}

/** History entry for the pinned app's tab (the pager's pages are 0, 1, 2). */
private const val PINNED_TAB = -1

private val Tab.title: String
    get() = when (this) {
        Tab.Home -> "Home"
        Tab.Assistant -> "Chat"
        Tab.Apps -> "Apps"
    }

/** An app's own page, shown inside the main screen when it is opened from the tab bar. */
@Composable
private fun AppContent(app: AppEntry) {
    when (app.id) {
        "models" -> ModelsContent()
        else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            HintText("${app.name} is coming soon")
        }
    }
}

/** Menu on the left, the page's title in the middle; voice on Home and Chat, settings on Apps. */
@Composable
private fun TopBar(
    title: String,
    settingsOnRight: Boolean,
    onOpenDesignSystem: () -> Unit,
    onOpenLog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSettings: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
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
                MenuRow("Settings", Iconsax.Setting) { menuOpen = false; onSettings() }
                MenuRow("Design System", Iconsax.ColorSwatch) { menuOpen = false; onOpenDesignSystem() }
                MenuRow("Log", Iconsax.Document) { menuOpen = false; onOpenLog() }
                MenuRow("Check for updates", Iconsax.Import) { menuOpen = false; onCheckUpdates() }
            }
        }
        AnimatedContent(
            targetState = title,
            modifier = Modifier.weight(1f),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "title"
        ) { shown ->
            Text(
                shown,
                Modifier.fillMaxWidth(),
                style = OwlexType.TopTitle,
                color = OwlexColors.TextPrimary,
                textAlign = TextAlign.Center
            )
        }
        AnimatedContent(
            targetState = settingsOnRight,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "topRight"
        ) { onApps ->
            if (onApps) {
                RoundIconButton(Iconsax.Setting, "Settings", onClick = onSettings)
            } else {
                RoundIconButton(Iconsax.Sound, "Voice", onClick = {})
            }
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

// ---------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** Greeting and one card in the middle, like the reference home screen. */
@Composable
private fun HomePage(updateState: UpdateManager.State, onInstallUpdate: () -> Unit, onStartChat: () -> Unit) {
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
            is UpdateManager.State.Downloading -> NoticeCard(
                "⬇️", "Updating OwlexAi", describe(updateState)
            )
            else -> NoticeCard(
                "🦉", "Hi, I'm Owly", "Tap to start a chat",
                onClick = onStartChat
            )
        }
        // Room for the card stack's shadow below.
        Spacer(Modifier.height(OwlexSpace.lg))
    }
}

// ---------------------------------------------------------------------------------------
// Chat
// ---------------------------------------------------------------------------------------

@Composable
private fun ChatPage(messages: SnapshotStateList<ChatMessage>) {
    var input by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf(MODELS.first()) }
    var waiting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        messages += ChatMessage(System.nanoTime(), fromUser = true, text = text)
        scope.launch {
            waiting = true
            delay(900)
            messages += ChatMessage(System.nanoTime(), fromUser = false, text = PLACEHOLDER_REPLY)
            waiting = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    HintText("Start a conversation with Owly")
                }
            } else {
                Conversation(messages, waiting)
            }
        }
        Composer(
            value = input,
            onValueChange = { input = it },
            model = model,
            models = MODELS,
            onModelChange = { model = it },
            onSend = ::send,
            modifier = Modifier.padding(start = OwlexSpace.md, end = OwlexSpace.md, top = OwlexSpace.xs)
        )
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

