package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.Settings
import com.owlex.ai.linux.Distro
import com.owlex.ai.linux.Distros
import com.owlex.ai.linux.LinuxEnv
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.SecondaryButton
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import java.util.Locale

/** The Linux app as its own page, opened from the Apps grid. */
@Composable
fun LinuxScreen(onBack: () -> Unit, onOpenTerminal: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar("Linux", onBack, action = Iconsax.Terminal, actionDescription = "Terminal", onAction = onOpenTerminal)
        LinuxContent(onOpenTerminal)
    }
}

/**
 * Linux distributions to download and install, the one in use, and whether the chat
 * model may use it. Also shown when Linux is pinned to the tab bar.
 */
@Composable
fun LinuxContent(onOpenTerminal: () -> Unit) {
    val context = LocalContext.current
    val states by LinuxEnv.states.collectAsState()
    val selected by LinuxEnv.selected.collectAsState()
    var forModel by remember { mutableStateOf(Settings.linuxForModel(context)) }
    var confirmRemove by remember { mutableStateOf<Distro?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().edgeFade(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade
        ),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)
    ) {
        item {
            HintText("Each Linux runs inside OwlexAi without root. Install one, then open the Terminal.")
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .softShadow(OwlexRadius.CardShape, 6.dp)
                    .clip(OwlexRadius.CardShape)
                    .background(OwlexColors.Surface)
                    .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
                    .padding(OwlexSpace.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Iconsax.MagicStar, null, Modifier.size(24.dp), tint = OwlexColors.Icon)
                Spacer(Modifier.size(OwlexSpace.sm))
                Column(Modifier.weight(1f)) {
                    Text("Owly can use Linux", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                    Text(
                        "The chat model runs any command it needs in the Linux in use, as root, without asking",
                        style = OwlexType.Hint,
                        color = OwlexColors.TextTertiary
                    )
                }
                Switch(
                    checked = forModel,
                    onCheckedChange = {
                        forModel = it
                        Settings.setLinuxForModel(context, it)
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
        items(Distros.all, key = { it.id }) { distro ->
            DistroCard(
                distro,
                states[distro.id] ?: LinuxEnv.State.NotInstalled,
                inUse = selected == distro.id,
                onInstall = { LinuxEnv.install(distro) },
                onUse = { LinuxEnv.select(distro.id) },
                onOpen = { LinuxEnv.select(distro.id); onOpenTerminal() },
                onRemove = { confirmRemove = distro }
            )
        }
    }

    confirmRemove?.let { distro ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            containerColor = OwlexColors.Surface,
            title = { Text("Remove ${distro.name}?", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = {
                Text(
                    "Deletes it and everything you installed or saved in it.",
                    style = OwlexType.Body,
                    color = OwlexColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmRemove = null; LinuxEnv.uninstall(distro) }) {
                    Text("Remove", color = OwlexColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = OwlexColors.TextPrimary) }
            }
        )
    }
}

@Composable
private fun DistroCard(
    distro: Distro,
    state: LinuxEnv.State,
    inUse: Boolean,
    onInstall: () -> Unit,
    onUse: () -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(
                if (inUse) 1.5.dp else OwlexSize.Hairline,
                if (inUse) OwlexColors.Primary else OwlexColors.Border,
                OwlexRadius.CardShape
            )
            .padding(OwlexSpace.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(distro.name, Modifier.weight(1f), style = OwlexType.TopTitle, color = OwlexColors.TextPrimary)
            if (inUse) {
                Text(
                    "In use",
                    Modifier
                        .clip(OwlexRadius.PillShape)
                        .background(OwlexColors.Primary)
                        .padding(horizontal = OwlexSpace.sm, vertical = OwlexSpace.xxs),
                    style = OwlexType.Hint,
                    color = OwlexColors.OnPrimary
                )
            } else {
                Text("~${distro.approxMb} MB", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
        }
        Text("${distro.image}:${distro.tag} · ARM64", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        Spacer(Modifier.height(OwlexSpace.xs))
        Text(distro.description, style = OwlexType.Body, color = OwlexColors.TextSecondary)
        Spacer(Modifier.height(OwlexSpace.xs))
        Text(
            distro.installHint,
            Modifier
                .clip(OwlexRadius.PillShape)
                .background(OwlexColors.Fill)
                .padding(horizontal = OwlexSpace.sm, vertical = OwlexSpace.xxs),
            style = OwlexType.Mono,
            color = OwlexColors.TextSecondary
        )

        if (state is LinuxEnv.State.Installing) {
            Spacer(Modifier.height(OwlexSpace.md))
            val fraction = if (state.total > 0) state.bytes.toFloat() / state.total else 0f
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(OwlexRadius.PillShape).background(OwlexColors.Fill)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(OwlexRadius.PillShape)
                        .background(OwlexColors.Primary)
                )
            }
            Spacer(Modifier.height(OwlexSpace.xxs))
            Text(
                if (state.total > 0) String.format(Locale.US, "%s · %.1f of %.1f MB", state.step, state.bytes / 1e6, state.total / 1e6)
                else state.step,
                style = OwlexType.Hint,
                color = OwlexColors.TextTertiary
            )
        }
        if (state is LinuxEnv.State.Failed) {
            Spacer(Modifier.height(OwlexSpace.sm))
            Text("Install failed: ${state.reason}", style = OwlexType.Hint, color = OwlexColors.Error)
        }

        Spacer(Modifier.height(OwlexSpace.md))
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            when (state) {
                LinuxEnv.State.NotInstalled -> PrimaryButton("Download and install", onInstall)
                is LinuxEnv.State.Failed -> PrimaryButton("Try again", onInstall)
                is LinuxEnv.State.Installing -> PrimaryButton("Installing…", {}, enabled = false)
                LinuxEnv.State.Installed -> {
                    SecondaryButton("Remove", onRemove, Modifier.weight(1f))
                    if (!inUse) SecondaryButton("Use", onUse, Modifier.weight(1f))
                    PrimaryButton("Terminal", onOpen, Modifier.weight(1f))
                }
            }
        }
    }
}
