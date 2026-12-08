package com.owlex.ai.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.owlex.ai.Settings
import com.owlex.ai.llm.Chats
import com.owlex.ai.ui.components.GreetingHeader
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.NoticeCard
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.Tab
import com.owlex.ai.ui.components.TabBar
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.update.UpdateManager
import kotlinx.coroutines.launch
import java.util.Calendar

/** Index of the pinned app's page: it comes after Home, Chat and Apps. */
private val PINNED_PAGE = Tab.entries.size

/**
 * The app's main screen: the pages Home, Chat, Apps — and the pinned app, when there is
 * one — that switch with the tab bar or by swiping. The tab bar hides only while the
 * keyboard is open.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    updateState: UpdateManager.State,
    onInstallUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onOpenLog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenModelsHelp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val keyboardOpen = WindowInsets.isImeVisible

    // The apps' order and the one pinned to the tab bar, both saved.
    var order by remember { mutableStateOf(Settings.appOrder(context, APPS.map { it.id })) }
    var pinnedId by remember { mutableStateOf(Settings.pinnedApp(context)) }
    val apps = order.mapNotNull { id -> APPS.firstOrNull { it.id == id } }
    val pinned = APPS.firstOrNull { it.id == pinnedId }

    val pager = rememberPagerState(initialPage = Tab.Home.ordinal) {
        Tab.entries.size + if (pinned != null) 1 else 0
    }
    val page = pager.currentPage
    val onPinnedPage = pinned != null && page == PINNED_PAGE

    // Unpinned while its page was showing: go to the Apps page it went back to.
    LaunchedEffect(pinned) {
        if (pinned == null && pager.currentPage >= PINNED_PAGE) pager.scrollToPage(Tab.Apps.ordinal)
    }

    // Where back goes: the pages visited before this one, newest last.
    val history = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<Int>()
    }
    var last by rememberSaveable { mutableIntStateOf(pager.settledPage) }
    var goingBack by remember { mutableStateOf(false) }
    LaunchedEffect(pager.settledPage) {
        val current = pager.settledPage
        if (current != last && !goingBack) history += last
        goingBack = false
        last = current
    }

    fun goTo(index: Int) {
        scope.launch { pager.animateScrollToPage(index) }
    }
    fun moveFirst(app: AppEntry) {
        order = listOf(app.id) + order.filter { it != app.id }
        Settings.setAppOrder(context, order)
    }
    fun togglePin(app: AppEntry) {
        pinnedId = if (pinnedId == app.id) null else app.id
        Settings.setPinnedApp(context, pinnedId)
        history.removeAll { it >= PINNED_PAGE }
    }

    BackHandler(enabled = history.isNotEmpty()) {
        goingBack = true
        val previous = history.removeAt(history.lastIndex)
        goTo(previous.coerceIn(0, pager.pageCount - 1))
    }

    // Leaving a chat closes the keyboard.
    LaunchedEffect(page) { focus.clearFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        val title = when {
            onPinnedPage -> pinned!!.name
            else -> Tab.entries[page.coerceIn(0, Tab.entries.lastIndex)].title
        }
        val (rightIcon, rightAction) = when {
            onPinnedPage && pinned!!.id == "models" -> Iconsax.Question to onOpenModelsHelp
            onPinnedPage || page == Tab.Apps.ordinal -> Iconsax.Setting to onOpenSettings
            else -> Iconsax.Sound to {}
        }
        TopBar(
            title = title,
            rightIcon = rightIcon,
            onRight = rightAction,
            onOpenSettings = onOpenSettings,
            onOpenDesignSystem = onOpenDesignSystem,
            onOpenLog = onOpenLog,
            onCheckUpdates = onCheckUpdates
        )

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            beyondViewportPageCount = 1
        ) { index ->
            when (index) {
                Tab.Home.ordinal -> HomePage(updateState, onInstallUpdate, onStartChat = { goTo(Tab.Assistant.ordinal) })
                Tab.Assistant.ordinal -> ConversationPage(
                    chat = Chats.main,
                    emptyHint = "Start a conversation with Owly",
                    onManageModels = { onOpenApp("models") }
                )
                Tab.Apps.ordinal -> AppsPage(apps, pinnedId, { onOpenApp(it.id) }, ::moveFirst, ::togglePin)
                else -> pinned?.let { AppContent(it, onManageModels = { onOpenApp("models") }) }
            }
        }

        AnimatedVisibility(
            visible = !keyboardOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            TabBar(
                selected = Tab.entries.getOrNull(page).takeUnless { onPinnedPage },
                onSelect = { goTo(it.ordinal) },
                modifier = Modifier.padding(horizontal = OwlexSpace.lg),
                pinned = pinned?.icon,
                pinnedDescription = pinned?.name,
                pinnedSelected = onPinnedPage,
                onPinned = { goTo(PINNED_PAGE) },
                onPinnedUnpin = { pinned?.let(::togglePin) }
            )
        }
    }
}

private val Tab.title: String
    get() = when (this) {
        Tab.Home -> "Home"
        Tab.Assistant -> "Chat"
        Tab.Apps -> "Apps"
    }

/** An app's own page. Also shown, with its top bar, as a separate screen from the Apps grid. */
@Composable
fun AppContent(app: AppEntry, onManageModels: () -> Unit) {
    when (app.id) {
        "models" -> ModelsContent()
        "sidechat" -> ConversationPage(
            chat = Chats.side,
            emptyHint = "Ask about anything in your chat with Owly: a word, an idea, a step you didn't get.",
            placeholder = "What should I explain?",
            onManageModels = onManageModels
        )
        else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            HintText("${app.name} is coming soon")
        }
    }
}

/** Menu on the left, the page's title in the middle, the page's own button on the right. */
@Composable
private fun TopBar(
    title: String,
    rightIcon: ImageVector,
    onRight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onOpenLog: () -> Unit,
    onCheckUpdates: () -> Unit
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
                MenuRow("Settings", Iconsax.Setting) { menuOpen = false; onOpenSettings() }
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
            targetState = rightIcon,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "topRight"
        ) { icon ->
            RoundIconButton(icon, icon.name, onClick = onRight)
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
