package com.owlex.ai.ui.components

import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------

/** The 44 dp white circle in the top corners (menu, voice, settings). */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = OwlexColors.Surface,
    tint: Color = OwlexColors.Icon,
    bordered: Boolean = true
) {
    Box(
        modifier = modifier
            .size(OwlexSize.RoundButton)
            .then(if (bordered) Modifier.softShadow(CircleShape, 6.dp) else Modifier)
            .clip(CircleShape)
            .background(container)
            .then(if (bordered) Modifier.border(OwlexSize.Hairline, OwlexColors.Border, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, Modifier.size(OwlexSize.RoundButtonIcon), tint = tint)
    }
}

/** Top bar of an inner page: round back button, bold centered title, optional action. */
@Composable
fun ScreenTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    action: ImageVector? = null,
    actionDescription: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundIconButton(Iconsax.ArrowLeft, "Back", onClick = onBack)
        Text(
            title,
            Modifier.weight(1f),
            style = OwlexType.TopTitle,
            color = OwlexColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            RoundIconButton(action, actionDescription, onClick = onAction)
        } else {
            Spacer(Modifier.size(OwlexSize.RoundButton))
        }
    }
}

/** The black "Continue" capsule. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(OwlexSize.PrimaryButton)
            .clip(OwlexRadius.PillShape)
            .background(if (enabled) OwlexColors.Primary else OwlexColors.Primary.copy(alpha = 0.3f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = OwlexType.Button, color = OwlexColors.OnPrimary)
    }
}

/** White capsule with a hairline border: the quiet partner of [PrimaryButton]. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .height(OwlexSize.PrimaryButton)
            .clip(OwlexRadius.PillShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.PillShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = OwlexSpace.lg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = OwlexType.Button,
            color = if (enabled) OwlexColors.TextPrimary else OwlexColors.TextPlaceholder
        )
    }
}

/** Small grey pill, as used for chips and compact actions. */
@Composable
fun Chip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(OwlexRadius.PillShape)
            .background(if (selected) OwlexColors.Primary else OwlexColors.Fill)
            .clickable(onClick = onClick)
            .padding(horizontal = OwlexSpace.md),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = OwlexType.CardTitle, color = if (selected) OwlexColors.OnPrimary else OwlexColors.TextPrimary)
    }
}

// ---------------------------------------------------------------------------------------
// Text blocks
// ---------------------------------------------------------------------------------------

/** "Good morning 👋 / What are we tackling today?" */
@Composable
fun GreetingHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = OwlexType.Greeting, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
        Text(subtitle, style = OwlexType.GreetingSub, color = OwlexColors.TextSecondary, textAlign = TextAlign.Center)
    }
}

/** Centered grey helper line: "Tap and hold an item to pin it to the tab bar". */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth(),
        style = OwlexType.Hint,
        color = OwlexColors.TextHint,
        textAlign = TextAlign.Center
    )
}

// ---------------------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------------------

/**
 * The notification card. With [stacked], a second card peeks out underneath, the way
 * several waiting notices are shown on the home screen.
 */
@Composable
fun NoticeCard(
    emoji: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    stacked: Boolean = true,
    onClick: () -> Unit = {}
) {
    Box(modifier.fillMaxWidth()) {
        if (stacked) {
            Box(
                Modifier
                    .padding(horizontal = OwlexSpace.sm)
                    .offset(y = 10.dp)
                    .fillMaxWidth()
                    .height(OwlexSize.NoticeCard)
                    .softShadow(OwlexRadius.CardShape, 6.dp)
                    .clip(OwlexRadius.CardShape)
                    .background(OwlexColors.Surface)
                    .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(OwlexSize.NoticeCard)
                .softShadow(OwlexRadius.CardShape)
                .clip(OwlexRadius.CardShape)
                .background(OwlexColors.Surface)
                .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
                .clickable(onClick = onClick)
                .padding(horizontal = OwlexSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(emoji, style = OwlexType.Title.copy(fontSize = OwlexType.Title.fontSize * 1.25f))
            Spacer(Modifier.width(OwlexSpace.sm))
            Column(Modifier.weight(1f)) {
                Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Clip)
                Text(body, style = OwlexType.Body, color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** A tile of the feature grid: label top-left, colored blob icon bottom-left. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeatureTile(
    label: String,
    color: Color,
    glyph: ImageVector?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .height(OwlexSize.Tile)
            .softShadow(OwlexRadius.TileShape, 8.dp)
            .clip(OwlexRadius.TileShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.TileShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        it()
                    }
                }
            )
            .padding(OwlexSpace.lg),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = OwlexType.Tile, color = OwlexColors.TextPrimary)
        IconBlob(color, glyph)
    }
}

/** Eight soft lobes, the shape behind every feature icon. */
val FlowerShape: Shape = GenericShape { size, _ ->
    val cx = size.width / 2
    val cy = size.height / 2
    val radius = minOf(cx, cy)
    val steps = 120
    for (i in 0..steps) {
        val t = 2 * PI * i / steps
        val r = radius * (0.94 + 0.06 * cos(8 * t))
        val x = cx + (r * cos(t)).toFloat()
        val y = cy + (r * sin(t)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** A colored blob with a lighter top-left sheen and a small white glyph. */
@Composable
fun IconBlob(color: Color, glyph: ImageVector?, modifier: Modifier = Modifier, size: Dp = OwlexSize.TileIcon) {
    Box(
        modifier
            .size(size)
            .clip(FlowerShape)
            // Default start/end run corner to corner: light top-left, full color bottom-right.
            .background(Brush.linearGradient(listOf(lerpWhite(color, 0.35f), color))),
        contentAlignment = Alignment.Center
    ) {
        if (glyph != null) {
            Icon(glyph, null, Modifier.size(size * 0.6f), tint = Color.White)
        }
    }
}

private fun lerpWhite(c: Color, t: Float) = Color(
    red = c.red + (1f - c.red) * t,
    green = c.green + (1f - c.green) * t,
    blue = c.blue + (1f - c.blue) * t,
    alpha = c.alpha
)

// ---------------------------------------------------------------------------------------
// Bars
// ---------------------------------------------------------------------------------------

/**
 * The "Ask anything" pill: plus on the left, mic on the right, centered placeholder.
 * Once there is text, the mic turns into a black send button.
 */
@Composable
fun PromptBar(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask anything",
    onPlus: () -> Unit = {},
    onMic: () -> Unit = {},
    onSend: () -> Unit = {}
) {
    InputPill(
        value, onValueChange, placeholder, Iconsax.Add, onPlus, Iconsax.Microphone, onMic, modifier,
        onSend = onSend
    )
}

/** The "Search" pill on the apps screen. */
@Composable
fun SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    onMic: () -> Unit = {}
) {
    InputPill(value, onValueChange, placeholder, Iconsax.Search, {}, Iconsax.Microphone, onMic, modifier)
}

@Composable
private fun InputPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leading: ImageVector,
    onLeading: () -> Unit,
    trailing: ImageVector,
    onTrailing: () -> Unit,
    modifier: Modifier,
    onSend: (() -> Unit)? = null
) {
    val canSend = onSend != null && value.isNotBlank()
    Row(
        modifier
            .fillMaxWidth()
            .height(OwlexSize.Bar)
            .softShadow(OwlexRadius.PillShape, 4.dp)
            .clip(OwlexRadius.PillShape)
            .background(OwlexColors.Fill)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.PillShape)
            .padding(horizontal = OwlexSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            leading, null,
            Modifier.size(OwlexSize.BarIcon).clip(CircleShape).clickable(onClick = onLeading),
            tint = OwlexColors.Icon
        )
        Box(Modifier.weight(1f).padding(horizontal = OwlexSpace.sm), contentAlignment = Alignment.Center) {
            if (value.isEmpty()) {
                Text(placeholder, style = OwlexType.Bar, color = OwlexColors.TextPlaceholder)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = OwlexType.Bar.copy(
                    color = OwlexColors.TextPrimary,
                    textAlign = if (value.isEmpty()) TextAlign.Center else TextAlign.Start
                ),
                cursorBrush = SolidColor(OwlexColors.TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = if (onSend != null) ImeAction.Send else ImeAction.Search),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend?.invoke() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (canSend) {
            Box(
                Modifier
                    .size(OwlexSize.SendButton)
                    .clip(CircleShape)
                    .background(OwlexColors.Primary)
                    .clickable { onSend?.invoke() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Iconsax.ArrowUp, "Send", Modifier.size(18.dp), tint = OwlexColors.OnPrimary)
            }
        } else {
            Icon(
                trailing, null,
                Modifier.size(OwlexSize.BarIcon).clip(CircleShape).clickable(onClick = onTrailing),
                tint = OwlexColors.Icon
            )
        }
    }
}

/**
 * The chat composer: a white rounded card with the text on top and a row of actions
 * below — attach on the left; model picker, mic and the round black action on the right.
 * The black button starts voice mode when empty and sends once there is text.
 */
@Composable
fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    model: String,
    models: List<String>,
    onModelChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "How can I help you today?",
    busy: Boolean = false,
    onStop: () -> Unit = {},
    onAttach: () -> Unit = {},
    onMic: () -> Unit = {},
    onVoice: () -> Unit = {}
) {
    val canSend = value.isNotBlank()
    var modelMenu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .softShadow(shape, 4.dp)
            .clip(shape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
            .padding(start = OwlexSpace.xs, end = OwlexSpace.xs, top = OwlexSpace.md, bottom = OwlexSpace.xs)
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.xs)) {
            if (value.isEmpty()) {
                Text(placeholder, style = OwlexType.Bar, color = OwlexColors.TextPlaceholder)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                maxLines = 6,
                textStyle = OwlexType.Bar.copy(color = OwlexColors.TextPrimary),
                cursorBrush = SolidColor(OwlexColors.TextPrimary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(OwlexSpace.sm))
        // Attach and the model on the left; dictate and send on the right.
        Row(verticalAlignment = Alignment.CenterVertically) {
            ComposerIcon(Iconsax.Add, "Attach", onAttach)
            Box {
                Row(
                    Modifier
                        .clip(OwlexRadius.PillShape)
                        .clickable { modelMenu = true }
                        .padding(horizontal = OwlexSpace.xs, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(model, style = OwlexType.Hint.copy(fontSize = 14.sp), color = OwlexColors.TextSecondary, maxLines = 1)
                    Spacer(Modifier.width(OwlexSpace.xxs))
                    Icon(Iconsax.ChevronDown, null, Modifier.size(14.dp).rotate(180f), tint = OwlexColors.TextSecondary)
                }
                DropdownMenu(
                    expanded = modelMenu,
                    onDismissRequest = { modelMenu = false },
                    containerColor = OwlexColors.Surface,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    models.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option,
                                    style = if (option == model) OwlexType.CardTitle else OwlexType.Body,
                                    color = OwlexColors.TextPrimary
                                )
                            },
                            onClick = { modelMenu = false; onModelChange(option) }
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            ComposerIcon(Iconsax.Microphone, "Dictate", onMic)
            Spacer(Modifier.width(OwlexSpace.xxs))
            // Grey until there is something to send, dark when there is, red while Owly works.
            Box(
                Modifier
                    .size(OwlexSize.ComposerAction)
                    .clip(CircleShape)
                    .background(
                        when {
                            busy -> OwlexColors.Error
                            canSend -> OwlexColors.Primary
                            else -> OwlexColors.FillSelected
                        }
                    )
                    .clickable { if (busy) onStop() else if (canSend) onSend() else onVoice() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (busy) Iconsax.StopBold else Iconsax.ArrowRight,
                    if (busy) "Stop" else "Send",
                    Modifier.size(18.dp),
                    tint = when {
                        busy -> Color.White
                        canSend -> OwlexColors.OnPrimary
                        else -> OwlexColors.TextTertiary
                    }
                )
            }
        }
    }
}

@Composable
private fun ComposerIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(OwlexSize.ComposerAction).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(OwlexSize.BarIcon), tint = OwlexColors.Icon)
    }
}

/**
 * The light fog at the top and bottom of a scrolling area, so content fades in and out
 * instead of being cut by the edge. Give the scrolling content matching padding so that,
 * at rest, nothing sits inside the fog.
 */
fun Modifier.edgeFade(top: Dp = OwlexSize.EdgeFade, bottom: Dp = OwlexSize.EdgeFade): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = top.toPx()
        val b = bottom.toPx()
        if (t > 0f) {
            drawRect(
                Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = t),
                size = Size(size.width, t),
                blendMode = BlendMode.DstIn
            )
        }
        if (b > 0f) {
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black, 1f to Color.Transparent,
                    startY = size.height - b, endY = size.height
                ),
                topLeft = Offset(0f, size.height - b),
                size = Size(size.width, b),
                blendMode = BlendMode.DstIn
            )
        }
    }

enum class Tab { Home, Assistant, Apps }

/**
 * Three tabs; the selected one sits in a grey pill and uses its filled icon. A [pinned]
 * app, when there is one, sits after them as a tab of its own; holding it offers to send
 * it back to the Apps page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TabBar(
    selected: Tab?,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    pinned: ImageVector? = null,
    pinnedDescription: String? = null,
    pinnedSelected: Boolean = false,
    onPinned: () -> Unit = {},
    onPinnedUnpin: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var pinnedMenu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().height(OwlexSize.TabBarHeight),
        horizontalArrangement = Arrangement.spacedBy(OwlexSpace.lg, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tab.entries.forEach { tab ->
            val isSelected = tab == selected
            val icon = when (tab) {
                Tab.Home -> if (isSelected) Iconsax.HomeBold else Iconsax.Home
                Tab.Assistant -> if (isSelected) Iconsax.EmojiBold else Iconsax.Emoji
                Tab.Apps -> if (isSelected) Iconsax.AppsBold else Iconsax.Apps
            }
            Box(
                Modifier
                    .size(OwlexSize.TabPillWidth, OwlexSize.TabPillHeight)
                    .clip(OwlexRadius.PillShape)
                    .background(if (isSelected) OwlexColors.FillSelected else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(tab) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, tab.name, Modifier.size(OwlexSize.TabIcon),
                    tint = if (isSelected) OwlexColors.Icon else OwlexColors.IconMuted
                )
            }
        }
        if (pinned != null) {
            Box(
                Modifier
                    .size(OwlexSize.TabPillWidth, OwlexSize.TabPillHeight)
                    .clip(OwlexRadius.PillShape)
                    .background(if (pinnedSelected) OwlexColors.FillSelected else Color.Transparent)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPinned,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            pinnedMenu = true
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    pinned, pinnedDescription, Modifier.size(OwlexSize.TabIcon),
                    tint = if (pinnedSelected) OwlexColors.Icon else OwlexColors.IconMuted
                )
                if (pinnedMenu) {
                    Popup(
                        popupPositionProvider = AboveAnchor(with(LocalDensity.current) { OwlexSpace.xs.roundToPx() }),
                        onDismissRequest = { pinnedMenu = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        ContextMenu(
                            items = listOf(Iconsax.Apps to "Return to Apps"),
                            onSelect = {
                                pinnedMenu = false
                                onPinnedUnpin()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Places a popup just above its anchor, centered on it and kept on screen. */
private class AboveAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = (anchorBounds.top - popupContentSize.height - gap).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/**
 * The frosted menu that opens over a long-pressed tile: rows of icon and label on a
 * translucent panel.
 */
@Composable
fun ContextMenu(items: List<Pair<ImageVector, String>>, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(OwlexRadius.Tile)
    Column(
        modifier
            .width(IntrinsicSize.Max)
            .softShadow(shape, 16.dp)
            .clip(shape)
            .background(OwlexColors.Menu)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
            .padding(vertical = OwlexSpace.xs)
    ) {
        items.forEachIndexed { index, (icon, label) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(index) }
                    .padding(horizontal = OwlexSpace.lg, vertical = OwlexSpace.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, Modifier.size(20.dp), tint = OwlexColors.Icon)
                Spacer(Modifier.width(OwlexSpace.md))
                Text(label, style = OwlexType.Body, color = OwlexColors.TextPrimary)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Hero
// ---------------------------------------------------------------------------------------

/** The blue sky that fades into the page, with a glow behind the mascot. */
@Composable
fun Modifier.skyBackground(): Modifier = this
    .background(
        Brush.verticalGradient(
            0f to OwlexColors.SkyTop,
            0.42f to OwlexColors.SkyGlow,
            0.68f to OwlexColors.SkyFade,
            0.8f to OwlexColors.Surface
        )
    )

/** The light-blue speech bubble with a small tail dot. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(OwlexColors.Bubble)
                .padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs)
        ) {
            Text(text, style = OwlexType.Body, color = OwlexColors.BubbleText)
        }
        Spacer(Modifier.height(OwlexSpace.xxs))
        Box(Modifier.size(8.dp).clip(CircleShape).background(OwlexColors.Bubble))
    }
}

/** Owly, the mascot: a soft white round owl with two dark eyes. */
@Composable
fun Mascot(modifier: Modifier = Modifier, size: Dp = 168.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        // Soft contact shadow
        drawOval(
            Color.Black.copy(alpha = 0.08f),
            topLeft = Offset(w * 0.22f, w * 0.88f),
            size = Size(w * 0.56f, w * 0.08f)
        )
        val shading = Brush.radialGradient(
            0f to Color.White,
            0.65f to Color(0xFFF5F8FC),
            1f to Color(0xFFD9E3EE),
            center = Offset(w * 0.42f, w * 0.40f),
            radius = w * 0.55f
        )
        // Ear tufts
        drawPath(
            Path().apply {
                moveTo(w * 0.22f, w * 0.34f); lineTo(w * 0.24f, w * 0.19f); lineTo(w * 0.38f, w * 0.25f); close()
                moveTo(w * 0.78f, w * 0.34f); lineTo(w * 0.76f, w * 0.19f); lineTo(w * 0.62f, w * 0.25f); close()
            },
            shading
        )
        drawCircle(shading, radius = w * 0.38f, center = Offset(w * 0.5f, w * 0.52f))
        // Eyes with a small highlight
        listOf(0.40f, 0.60f).forEach { x ->
            drawOval(Color(0xFF151515), topLeft = Offset(w * (x - 0.045f), w * 0.44f), size = Size(w * 0.09f, w * 0.12f))
            drawCircle(Color.White.copy(alpha = 0.8f), radius = w * 0.012f, center = Offset(w * (x - 0.012f), w * 0.47f))
        }
        // Small beak
        drawPath(
            Path().apply {
                moveTo(w * 0.47f, w * 0.585f); lineTo(w * 0.53f, w * 0.585f); lineTo(w * 0.5f, w * 0.63f); close()
            },
            OwlexColors.Orange
        )
    }
}
