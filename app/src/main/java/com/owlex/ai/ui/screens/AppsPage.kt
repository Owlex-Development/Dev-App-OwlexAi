package com.owlex.ai.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.owlex.ai.ui.components.ContextMenu
import com.owlex.ai.ui.components.FeatureTile
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import kotlin.math.roundToInt

data class AppEntry(val id: String, val name: String, val color: Color, val icon: ImageVector)

/** Every app on the Apps page, in their default order. */
val APPS = listOf(
    AppEntry("models", "Models", OwlexColors.Orange, Iconsax.Cpu),
    AppEntry("sidechat", "Side chat", OwlexColors.Cobalt, Iconsax.MessageText),
    AppEntry("linux", "Linux", OwlexColors.Green, Iconsax.Driver),
    AppEntry("terminal", "Terminal", OwlexColors.Graphite, Iconsax.Terminal),
    AppEntry("files", "Files", OwlexColors.Sky, Iconsax.Folder),
    AppEntry("mcp", "MCP", OwlexColors.Purple, Iconsax.Hierarchy),
    AppEntry("skills", "Skills", OwlexColors.Yellow, Iconsax.MagicStar),
    AppEntry("plugins", "Plugins", OwlexColors.Teal, Iconsax.Plugin),
    AppEntry("browser", "Browser", OwlexColors.Blue, Iconsax.Global),
    AppEntry("code", "Code editor", OwlexColors.Pink, Iconsax.Code)
)

/**
 * The apps, as two-column tiles. Tap opens one; tap and hold dims the page, lifts the
 * tile and shows a menu to move it to the first place or pin it to the tab bar.
 */
@Composable
internal fun AppsPage(
    apps: List<AppEntry>,
    pinnedId: String?,
    onOpen: (AppEntry) -> Unit,
    onMoveFirst: (AppEntry) -> Unit,
    onTogglePin: (AppEntry) -> Unit
) {
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    val tileBounds = remember { mutableStateMapOf<String, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var menuHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    if (menuFor != null) BackHandler { menuFor = null }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Column(
            Modifier
                .fillMaxSize()
                .edgeFade()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade)
        ) {
            HintText("Tap and hold an app for more options")
            Spacer(Modifier.height(OwlexSpace.md))
            apps.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.md)) {
                    row.forEach { app ->
                        FeatureTile(
                            app.name, app.color, app.icon,
                            Modifier
                                .weight(1f)
                                .onGloballyPositioned { tileBounds[app.id] = it.boundsInRoot() },
                            onLongClick = { menuFor = app },
                            onClick = { onOpen(app) }
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(OwlexSpace.md))
            }
        }

        // Long-press overlay: dimmed page, the lifted tile and its menu.
        val target = menuFor
        val bounds = target?.let { tileBounds[it.id] }?.translate(-origin)
        AnimatedVisibility(visible = target != null && bounds != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(OwlexColors.Scrim)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        menuFor = null
                    }
            )
        }
        if (target != null && bounds != null) {
            with(density) {
                FeatureTile(
                    target.name, target.color, target.icon,
                    Modifier
                        .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                        .size(bounds.width.toDp(), bounds.height.toDp())
                        .graphicsLayer { scaleX = 1.04f; scaleY = 1.04f },
                    onClick = { menuFor = null; onOpen(target) }
                )
                val gap = OwlexSpace.xs.toPx()
                // Above the tile when it fits, otherwise below it.
                val menuTop = (bounds.top - menuHeight - gap).takeIf { it >= 0f } ?: (bounds.bottom + gap)
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    modifier = Modifier
                        .offset { IntOffset(bounds.left.roundToInt(), menuTop.roundToInt()) }
                        .onSizeChanged { menuHeight = it.height }
                ) {
                    val pinned = pinnedId == target.id
                    ContextMenu(
                        items = listOf(
                            Iconsax.DirectUp to "Move to first",
                            Iconsax.Bookmark to if (pinned) "Unpin from tab bar" else "Pin to tab bar"
                        ),
                        onSelect = { index ->
                            menuFor = null
                            if (index == 0) onMoveFirst(target) else onTogglePin(target)
                        }
                    )
                }
            }
        }
    }
}
