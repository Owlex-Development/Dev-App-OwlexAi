package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.AppLog
import com.owlex.ai.LogUploader
import com.owlex.ai.Settings
import com.owlex.ai.llm.Chats
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.ThemeMode
import com.owlex.ai.ui.theme.softShadow
import com.owlex.ai.update.UpdateManager

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    versionName: String,
    updateState: UpdateManager.State,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenDesignSystem: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var temperature by remember { mutableFloatStateOf(Settings.temperature(context)) }
    var contextSize by remember { mutableIntStateOf(Settings.contextSize(context)) }
    var maxReply by remember { mutableIntStateOf(Settings.maxReplyTokens(context)) }
    var logUpload by remember { mutableStateOf(Settings.logUpload(context)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar("Settings", onBack)

        Column(
            Modifier
                .fillMaxSize()
                .edgeFade()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade)
        ) {
            SectionLabel("Appearance")
            Group {
                ThemeRow(Iconsax.Mobile, "System", "Follow the phone's setting", ThemeMode.System, themeMode, onThemeModeChange)
                Divider()
                ThemeRow(Iconsax.Sun, "Light", "Always light", ThemeMode.Light, themeMode, onThemeModeChange)
                Divider()
                ThemeRow(Iconsax.Moon, "Dark", "Pure black, made for OLED screens", ThemeMode.Dark, themeMode, onThemeModeChange)
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Replies")
            Group {
                ChoiceRow(
                    Iconsax.MagicStar, "Creativity",
                    "Low gives focused, repeatable answers; high gives more varied ones",
                    Settings.TEMPERATURES, temperature,
                    label = { t ->
                        when (t) {
                            0.2f -> "Precise"
                            0.5f -> "Balanced"
                            0.7f -> "Default"
                            else -> "Creative"
                        }
                    }
                ) {
                    temperature = it
                    Settings.setTemperature(context, it)
                }
                Divider()
                ChoiceRow(
                    Iconsax.Document, "Reply length",
                    "The longest a reply may be, in tokens (about ¾ of a word each)",
                    Settings.MAX_REPLIES, maxReply,
                    label = { it.toString() }
                ) {
                    maxReply = it
                    Settings.setMaxReplyTokens(context, it)
                }
                Divider()
                ChoiceRow(
                    Iconsax.Ram, "Chat memory",
                    "How much of the chat the model remembers. More uses more RAM and is slower to start",
                    Settings.CONTEXT_SIZES, contextSize,
                    label = { "${it / 1024}K" }
                ) {
                    contextSize = it
                    Settings.setContextSize(context, it)
                }
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Chats")
            Group {
                ActionRow(Iconsax.Trash, "Clear the chat", "Deletes every message in Chat") {
                    Chats.main.clear()
                    Toast.makeText(context, "Chat cleared", Toast.LENGTH_SHORT).show()
                }
                Divider()
                ActionRow(Iconsax.Trash, "Clear the side chat", "Deletes every message in Side chat") {
                    Chats.side.clear()
                    Toast.makeText(context, "Side chat cleared", Toast.LENGTH_SHORT).show()
                }
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Developer")
            Group {
                ActionRow(Iconsax.ColorSwatch, "Design System", "Every color, font and component of the app", onOpenDesignSystem)
                Divider()
                ActionRow(Iconsax.Document, "Log", "The logs of the last ${AppLog.KEEP_SESSIONS} launches", onOpenLog)
                Divider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = LogUploader.hasToken) {
                            logUpload = !logUpload
                            Settings.setLogUpload(context, logUpload)
                            LogUploader.refresh()
                        }
                        .padding(OwlexSpace.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RowIcon(Iconsax.Export)
                    Column(Modifier.weight(1f)) {
                        Text("Upload logs to GitHub", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                        Text(
                            if (LogUploader.hasToken) "Helps find bugs. Logs stay private in the logs repository"
                            else "Not available in this build",
                            style = OwlexType.Hint,
                            color = OwlexColors.TextTertiary
                        )
                    }
                    Switch(
                        checked = logUpload && LogUploader.hasToken,
                        enabled = LogUploader.hasToken,
                        onCheckedChange = {
                            logUpload = it
                            Settings.setLogUpload(context, it)
                            LogUploader.refresh()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OwlexColors.OnPrimary,
                            checkedTrackColor = OwlexColors.Primary,
                            uncheckedThumbColor = OwlexColors.IconMuted,
                            uncheckedTrackColor = OwlexColors.Fill,
                            uncheckedBorderColor = OwlexColors.Border
                        )
                    )
                }
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("About")
            Group {
                Row(Modifier.padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Iconsax.InfoCircle)
                    Text("Version", Modifier.weight(1f), style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                    Text(versionName, style = OwlexType.Body, color = OwlexColors.TextTertiary)
                }
                Divider()
                val ready = updateState is UpdateManager.State.Ready
                ActionRow(
                    Iconsax.Import,
                    if (ready) "Install update" else "Check for updates",
                    describe(updateState)
                ) { if (ready) onInstallUpdate() else onCheckUpdates() }
            }
        }
    }
}

/** A row that does something when tapped, with an arrow at the end. */
@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(OwlexSpace.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(subtitle, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        }
        Icon(Iconsax.ArrowRight, null, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

/** A setting with a few fixed values, picked with chips under its title. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(OwlexSpace.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                Text(subtitle, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
        }
        Spacer(Modifier.height(OwlexSpace.sm))
        FlowRow(
            Modifier.padding(start = 24.dp + OwlexSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs),
            verticalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
        ) {
            values.forEach { value -> Chip(label(value), onClick = { onSelect(value) }, selected = value == selected) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        Modifier.padding(start = OwlexSpace.xxs, bottom = OwlexSpace.xs),
        style = OwlexType.Label,
        color = OwlexColors.TextTertiary
    )
}

/** White rounded group of rows, as in iOS settings. */
@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
    ) { content() }
}

@Composable
private fun Divider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = OwlexSpace.md + 24.dp + OwlexSpace.sm)
            .height(OwlexSize.Hairline)
            .background(OwlexColors.Divider)
    )
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(icon, null, Modifier.size(24.dp), tint = OwlexColors.Icon)
    Spacer(Modifier.width(OwlexSpace.sm))
}

@Composable
private fun ThemeRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    mode: ThemeMode,
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onSelect(mode) }
            .padding(OwlexSpace.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(subtitle, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        }
        if (mode == selected) {
            Icon(Iconsax.TickCircleBold, "Selected", Modifier.size(22.dp), tint = OwlexColors.Primary)
        }
    }
}
