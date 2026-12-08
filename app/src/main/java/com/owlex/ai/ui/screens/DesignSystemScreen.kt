package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.FeatureTile
import com.owlex.ai.ui.components.GreetingHeader
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.Mascot
import com.owlex.ai.ui.components.NoticeCard
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.PromptBar
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.SearchBar
import com.owlex.ai.ui.components.SecondaryButton
import com.owlex.ai.ui.components.SpeechBubble
import com.owlex.ai.ui.components.Tab
import com.owlex.ai.ui.components.TabBar
import com.owlex.ai.ui.components.skyBackground
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexIcons
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import com.owlex.ai.update.UpdateManager

/** The one page of the app for now: every token and component, live. */
@Composable
fun DesignSystemScreen(
    versionName: String,
    updateState: UpdateManager.State,
    autoInstall: Boolean,
    onAutoInstallChange: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenLog: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
    ) {
        // Top bar: the two round corner buttons, as on the home screen.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                RoundIconButton(OwlexIcons.Menu, "Menu", onClick = { menuOpen = true })
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = OwlexColors.Surface,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    MenuRow("Log", OwlexIcons.Log) { menuOpen = false; onOpenLog() }
                    MenuRow("Check for updates", OwlexIcons.Download) { menuOpen = false; onCheckUpdates() }
                }
            }
            Text(
                "Design System",
                Modifier.weight(1f),
                style = OwlexType.CardTitle,
                color = OwlexColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            RoundIconButton(OwlexIcons.Voice, "Voice", onClick = {})
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = OwlexSpace.lg)
                .padding(bottom = OwlexSpace.xxxl)
        ) {
            UpdateBanner(updateState, onInstallUpdate)

            Spacer(Modifier.height(OwlexSpace.lg))
            Text("Owlex", style = OwlexType.Display, color = OwlexColors.TextPrimary)
            Text("Design system · v$versionName", style = OwlexType.Body, color = OwlexColors.TextTertiary)

            Section("Colors") { ColorsSection() }
            Section("Typography") { TypographySection() }
            Section("Spacing & radius") { SpacingSection() }
            Section("Buttons") { ButtonsSection() }
            Section("Icons") { IconsSection() }
            Section("Home") { HomePreview() }
            Section("Apps grid") { AppsPreview() }
            Section("Onboarding") { OnboardingPreview() }
            Section("Updates") {
                UpdatesSection(versionName, updateState, autoInstall, onAutoInstallChange, onCheckUpdates, onInstallUpdate, onOpenLog)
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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(OwlexSpace.xxl))
    Text(title.uppercase(), style = OwlexType.Label, color = OwlexColors.TextTertiary)
    Spacer(Modifier.height(OwlexSpace.sm))
    content()
}

// ---------------------------------------------------------------------------------------

private data class Swatch(val name: String, val color: Color)

private fun hex(c: Color): String {
    val argb = (c.alpha * 255).toInt() shl 24 or ((c.red * 255).toInt() shl 16) or
        ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt()
    return "#" + Integer.toHexString(argb).padStart(8, '0').substring(2).uppercase()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorsSection() {
    val groups = listOf(
        "Neutrals" to listOf(
            Swatch("Background", OwlexColors.Background), Swatch("Surface", OwlexColors.Surface),
            Swatch("Fill", OwlexColors.Fill), Swatch("Fill selected", OwlexColors.FillSelected),
            Swatch("Border", OwlexColors.Border)
        ),
        "Text" to listOf(
            Swatch("Primary", OwlexColors.TextPrimary), Swatch("Secondary", OwlexColors.TextSecondary),
            Swatch("Tertiary", OwlexColors.TextTertiary), Swatch("Placeholder", OwlexColors.TextPlaceholder)
        ),
        "Sky" to listOf(
            Swatch("Sky top", OwlexColors.SkyTop), Swatch("Sky glow", OwlexColors.SkyGlow),
            Swatch("Bubble", OwlexColors.Bubble), Swatch("On sky", OwlexColors.OnSkyButton)
        ),
        "Accents" to listOf(
            Swatch("Yellow", OwlexColors.Yellow), Swatch("Sky", OwlexColors.Sky), Swatch("Blue", OwlexColors.Blue),
            Swatch("Purple", OwlexColors.Purple), Swatch("Cobalt", OwlexColors.Cobalt), Swatch("Teal", OwlexColors.Teal),
            Swatch("Green", OwlexColors.Green), Swatch("Pink", OwlexColors.Pink)
        )
    )
    Column(verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)) {
        groups.forEach { (group, swatches) ->
            Text(group, style = OwlexType.CardTitle, color = OwlexColors.TextSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm),
                verticalArrangement = Arrangement.spacedBy(OwlexSpace.sm)
            ) {
                swatches.forEach { s ->
                    Column(Modifier.width(76.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(s.color)
                                .border(OwlexSize.Hairline, OwlexColors.Border, RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(OwlexSpace.xxs))
                        Text(s.name, style = OwlexType.Hint, color = OwlexColors.TextPrimary, maxLines = 1)
                        Text(hex(s.color), style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TypographySection() {
    val styles = listOf<Pair<String, TextStyle>>(
        "Display 28" to OwlexType.Display,
        "Title 22" to OwlexType.Title,
        "Greeting 18" to OwlexType.Greeting,
        "Tile 17" to OwlexType.Tile,
        "Button 17" to OwlexType.Button,
        "Card title 15" to OwlexType.CardTitle,
        "Body 15" to OwlexType.Body,
        "Hint 13" to OwlexType.Hint
    )
    Card {
        styles.forEach { (name, style) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = OwlexSpace.xxs)) {
                Text(name, Modifier.weight(1f), style = style, color = OwlexColors.TextPrimary)
                Text("${style.fontSize.value.toInt()} / ${style.lineHeight.value.toInt()}", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
        }
    }
}

@Composable
private fun SpacingSection() {
    Card {
        listOf(
            "xxs" to OwlexSpace.xxs, "xs" to OwlexSpace.xs, "sm" to OwlexSpace.sm, "md" to OwlexSpace.md,
            "lg" to OwlexSpace.lg, "xl" to OwlexSpace.xl, "xxl" to OwlexSpace.xxl, "xxxl" to OwlexSpace.xxxl
        ).forEach { (name, value) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                Text(name, Modifier.width(48.dp), style = OwlexType.Hint, color = OwlexColors.TextSecondary)
                Box(Modifier.size(value, 10.dp).clip(RoundedCornerShape(3.dp)).background(OwlexColors.SkyTop))
                Spacer(Modifier.width(OwlexSpace.xs))
                Text("${value.value.toInt()} dp", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
        }
        Spacer(Modifier.height(OwlexSpace.md))
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            RadiusSample("Tile ${OwlexRadius.Tile.value.toInt()}", OwlexRadius.Tile)
            RadiusSample("Card ${OwlexRadius.Card.value.toInt()}", OwlexRadius.Card)
            RadiusSample("Pill", 32.dp)
        }
    }
}

@Composable
private fun RadiusSample(label: String, radius: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(radius))
                .background(OwlexColors.Fill)
                .border(OwlexSize.Hairline, OwlexColors.Border, RoundedCornerShape(radius))
        )
        Text(label, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
    }
}

@Composable
private fun ButtonsSection() {
    var chip by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
        PrimaryButton("Continue", onClick = {})
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            SecondaryButton("Cancel", onClick = {}, modifier = Modifier.weight(1f))
            PrimaryButton("Done", onClick = {}, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)) {
            listOf("All", "Today", "Pinned").forEachIndexed { i, label ->
                Chip(label, onClick = { chip = i }, selected = chip == i)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            RoundIconButton(OwlexIcons.Menu, "Menu", onClick = {})
            RoundIconButton(OwlexIcons.Voice, "Voice", onClick = {})
            RoundIconButton(OwlexIcons.Settings, "Settings", onClick = {})
            RoundIconButton(
                OwlexIcons.Menu, "Menu on sky", onClick = {},
                container = OwlexColors.OnSkyButton, bordered = false
            )
        }
    }
}

@Composable
private fun IconsSection() {
    val icons = listOf(
        OwlexIcons.Menu, OwlexIcons.Voice, OwlexIcons.Plus, OwlexIcons.Mic, OwlexIcons.Search,
        OwlexIcons.Home, OwlexIcons.HomeFilled, OwlexIcons.Owl, OwlexIcons.OwlFilled, OwlexIcons.Apps,
        OwlexIcons.AppsFilled, OwlexIcons.Settings, OwlexIcons.ChevronRight, OwlexIcons.Download, OwlexIcons.Log
    )
    Card {
        icons.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = OwlexSpace.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { Icon(it, it.name, Modifier.size(24.dp), tint = OwlexColors.Icon) }
            }
        }
    }
}

/** The home screen, in a frame: greeting, notice card, prompt bar and tab bar. */
@Composable
private fun HomePreview() {
    var prompt by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(Tab.Home) }
    Frame(OwlexColors.Background) {
        Column(Modifier.padding(horizontal = OwlexSpace.lg)) {
            Spacer(Modifier.height(OwlexSpace.xxxl))
            GreetingHeader("Good morning 👋", "What are we tackling today?", Modifier.fillMaxWidth())
            Spacer(Modifier.height(OwlexSpace.xl))
            NoticeCard("📦", "Your package needs a signature", "The courier is waiting for your release")
            Spacer(Modifier.height(OwlexSpace.xxxl + OwlexSpace.xxl))
            PromptBar(prompt, { prompt = it })
            Spacer(Modifier.height(OwlexSpace.xs))
            TabBar(tab, { tab = it })
        }
    }
}

/** The apps screen, in a frame: hint, two-column tiles and the search bar. */
@Composable
private fun AppsPreview() {
    var query by remember { mutableStateOf("") }
    val tiles = listOf(
        Triple("Space", OwlexColors.Yellow, "✎"),
        Triple("Projects", OwlexColors.Sky, "▤"),
        Triple("Images", OwlexColors.Blue, "◐"),
        Triple("Scheduled", OwlexColors.Purple, "◷"),
        Triple("Code", OwlexColors.Cobalt, ">"),
        Triple("Plugins", OwlexColors.Teal, "@"),
        Triple("Finance", OwlexColors.Green, "$"),
        Triple("Health", OwlexColors.Pink, "♥︎")
    ).filter { query.isBlank() || it.first.contains(query, ignoreCase = true) }

    Frame(OwlexColors.Background) {
        Column(Modifier.padding(OwlexSpace.lg)) {
            HintText("Tap and hold an item to pin it to the tab bar")
            Spacer(Modifier.height(OwlexSpace.md))
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.md)) {
                    row.forEach { (label, color, glyph) ->
                        FeatureTile(label, color, glyph, Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(OwlexSpace.md))
            }
            SearchBar(query, { query = it })
        }
    }
}

/** The onboarding screen, in a frame: sky, bubble, mascot, copy and Continue. */
@Composable
private fun OnboardingPreview() {
    Frame(OwlexColors.Surface) {
        Column(Modifier.fillMaxWidth().height(560.dp).skyBackground()) {
            RoundIconButton(
                OwlexIcons.Menu, "Menu", onClick = {},
                modifier = Modifier.padding(OwlexSpace.md),
                container = OwlexColors.OnSkyButton,
                bordered = false
            )
            Spacer(Modifier.height(OwlexSpace.xl))
            SpeechBubble("Hey there!", Modifier.padding(start = 64.dp))
            Mascot(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.weight(1f))
            Text(
                "Meet Owly",
                Modifier.fillMaxWidth(),
                style = OwlexType.Title,
                color = OwlexColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(OwlexSpace.xs))
            Text(
                "A proactive, always-on assistant that saves you time, money and hassle.",
                Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.xxl),
                style = OwlexType.Body,
                color = OwlexColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(OwlexSpace.xxl))
            PrimaryButton("Continue", onClick = {}, modifier = Modifier.padding(horizontal = OwlexSpace.lg))
            Spacer(Modifier.height(OwlexSpace.lg))
        }
    }
}

@Composable
private fun UpdatesSection(
    versionName: String,
    state: UpdateManager.State,
    autoInstall: Boolean,
    onAutoInstallChange: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onOpenLog: () -> Unit
) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Version $versionName", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                Text(describe(state), style = OwlexType.Body, color = OwlexColors.TextTertiary)
            }
        }
        Spacer(Modifier.height(OwlexSpace.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Install automatically", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                Text("When Android allows it, without asking", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
            Switch(
                checked = autoInstall,
                onCheckedChange = onAutoInstallChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = OwlexColors.Success,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = OwlexColors.FillSelected,
                    uncheckedThumbColor = Color.White,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
        Spacer(Modifier.height(OwlexSpace.md))
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            SecondaryButton("Open log", onClick = onOpenLog, modifier = Modifier.weight(1f))
            if (state is UpdateManager.State.Ready) {
                PrimaryButton("Install", onClick = onInstall, modifier = Modifier.weight(1f))
            } else {
                val busy = state is UpdateManager.State.Checking || state is UpdateManager.State.Downloading ||
                    state is UpdateManager.State.Installing
                PrimaryButton("Check now", onClick = onCheck, modifier = Modifier.weight(1f), enabled = !busy)
            }
        }
    }
}

private fun describe(state: UpdateManager.State): String = when (state) {
    UpdateManager.State.Idle -> "Not checked yet"
    UpdateManager.State.Checking -> "Checking for updates…"
    UpdateManager.State.UpToDate -> "You're up to date"
    is UpdateManager.State.Downloading -> "Downloading ${state.version}… ${state.progress}%"
    is UpdateManager.State.Ready -> "Version ${state.info.versionName} is ready to install"
    is UpdateManager.State.Installing -> "Installing ${state.version}…"
    is UpdateManager.State.Failed -> state.reason
}

/** Shown at the top of the page only while an update is on its way or waiting. */
@Composable
private fun UpdateBanner(state: UpdateManager.State, onInstall: () -> Unit) {
    when (state) {
        is UpdateManager.State.Downloading, is UpdateManager.State.Installing -> {
            Spacer(Modifier.height(OwlexSpace.sm))
            NoticeCard("⬇️", "Updating OwlexAi", describe(state), stacked = false)
        }
        is UpdateManager.State.Ready -> {
            Spacer(Modifier.height(OwlexSpace.sm))
            NoticeCard(
                "🎁", "Update ready: ${state.info.versionName}", "Tap to install",
                stacked = false, onClick = onInstall
            )
        }
        else -> Unit
    }
}

// ---------------------------------------------------------------------------------------

/** White rounded card used to group samples. */
@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
            .padding(OwlexSpace.lg)
    ) { content() }
}

/** A screen-shaped frame for full screen previews. */
@Composable
private fun Frame(background: Color, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(36.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
    ) { content() }
}
