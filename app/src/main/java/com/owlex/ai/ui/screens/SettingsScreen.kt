package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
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
    onBack: () -> Unit
) {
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
            SectionLabel("About")
            Group {
                Row(Modifier.padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    RowIcon(Iconsax.InfoCircle)
                    Text("Version", Modifier.weight(1f), style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                    Text(versionName, style = OwlexType.Body, color = OwlexColors.TextTertiary)
                }
                Divider()
                val ready = updateState is UpdateManager.State.Ready
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (ready) onInstallUpdate() else onCheckUpdates() }
                        .padding(OwlexSpace.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RowIcon(Iconsax.Import)
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (ready) "Install update" else "Check for updates",
                            style = OwlexType.CardTitle,
                            color = OwlexColors.TextPrimary
                        )
                        Text(describe(updateState), style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                    }
                    Icon(Iconsax.ArrowRight, null, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
                }
            }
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
