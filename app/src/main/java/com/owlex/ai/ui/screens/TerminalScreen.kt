package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.owlex.ai.AppLog
import com.owlex.ai.linux.LinuxEnv
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.IconBlob
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import java.util.Locale

/** The terminal as its own page, opened from the Apps grid. */
@Composable
fun TerminalScreen(onBack: () -> Unit) {
    var confirmRemove by remember { mutableStateOf(false) }
    val state by LinuxEnv.state.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ScreenTopBar(
            "Terminal", onBack,
            action = Iconsax.Trash.takeIf { state is LinuxEnv.State.Ready },
            actionDescription = "Remove Linux",
            onAction = { confirmRemove = true }
        )
        Box(Modifier.weight(1f)) { TerminalContent() }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = OwlexColors.Surface,
            title = { Text("Remove Linux?", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = {
                Text(
                    "Deletes Alpine Linux and everything you installed or saved in it. You can install it again later.",
                    style = OwlexType.Body,
                    color = OwlexColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; LinuxEnv.uninstall() }) {
                    Text("Remove", color = OwlexColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Cancel", color = OwlexColors.TextPrimary) }
            }
        )
    }
}

/**
 * The app's Linux environment: install Alpine Linux once, then type commands. Shown by
 * [TerminalScreen], and inside the main screen when Terminal is pinned to the tab bar.
 */
@Composable
fun TerminalContent() {
    val state by LinuxEnv.state.collectAsState()
    LaunchedEffect(Unit) { AppLog.i("Linux", "Terminal opened: ${LinuxEnv.state.value}") }
    when (val s = state) {
        is LinuxEnv.State.Ready -> Shell()
        is LinuxEnv.State.Installing -> Centered {
            IconBlob(OwlexColors.Graphite, Iconsax.Terminal)
            Spacer(Modifier.height(OwlexSpace.lg))
            Text(s.step, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(OwlexSpace.md))
            Bar(if (s.total > 0) s.bytes.toFloat() / s.total else 0f)
            Spacer(Modifier.height(OwlexSpace.xs))
            if (s.bytes > 0) {
                HintText(
                    if (s.total > 0) String.format(Locale.US, "%.1f of %.1f MB", s.bytes / 1e6, s.total / 1e6)
                    else String.format(Locale.US, "%.1f MB", s.bytes / 1e6)
                )
            }
        }
        else -> Centered {
            IconBlob(OwlexColors.Graphite, Iconsax.Terminal)
            Spacer(Modifier.height(OwlexSpace.lg))
            Text("Linux on your phone", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Spacer(Modifier.height(OwlexSpace.xs))
            HintText(
                "A private Alpine Linux that runs inside OwlexAi, without root. " +
                    "Install programs with apk, run scripts, use Python, git and more. " +
                    "It downloads about 4 MB once."
            )
            if (s is LinuxEnv.State.Failed) {
                Spacer(Modifier.height(OwlexSpace.sm))
                Text("Install failed: ${s.reason}", style = OwlexType.Hint, color = OwlexColors.Error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(OwlexSpace.lg))
            PrimaryButton(if (s is LinuxEnv.State.Failed) "Try again" else "Install Linux", { LinuxEnv.install() }, Modifier.width(220.dp))
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = OwlexSpace.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}

@Composable
private fun Bar(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(OwlexRadius.PillShape)
            .background(OwlexColors.Fill)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(OwlexRadius.PillShape)
                .background(OwlexColors.Primary)
        )
    }
}

/** Common commands, one tap away. */
private val SHORTCUTS = listOf(
    "ls -la",
    "apk update",
    "apk add python3",
    "apk add git",
    "uname -a",
    "cat /etc/os-release"
)

@Composable
private fun Shell() {
    var input by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    val output = LinuxEnv.output

    LaunchedEffect(Unit) { LinuxEnv.start() }
    // Follow the newest output.
    LaunchedEffect(output.length, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    fun send() {
        LinuxEnv.send(input)
        input = ""
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = OwlexSpace.md)
                .clip(OwlexRadius.CardShape)
                .background(OwlexColors.Surface)
                .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
        ) {
            SelectionContainer(Modifier.edgeFade(OwlexSpace.md, OwlexSpace.md).verticalScroll(scroll)) {
                Text(
                    output.ifEmpty { if (LinuxEnv.running) "Starting Linux…" else "" },
                    Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.sm, vertical = OwlexSpace.md),
                    style = OwlexType.Mono.copy(fontSize = OwlexType.Mono.fontSize * 1.1f),
                    color = OwlexColors.TextPrimary
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
        ) {
            Chip(if (LinuxEnv.running) "Restart" else "Start", onClick = { LinuxEnv.restart() })
            Chip("Clear", onClick = { LinuxEnv.clear() })
            SHORTCUTS.forEach { command -> Chip(command, onClick = { LinuxEnv.send(command) }) }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = OwlexSpace.md, end = OwlexSpace.md, bottom = OwlexSpace.xs)
                .height(OwlexSize.Bar)
                .clip(OwlexRadius.PillShape)
                .background(OwlexColors.Fill)
                .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.PillShape)
                .padding(start = OwlexSpace.md, end = OwlexSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$", style = OwlexType.Bar, color = OwlexColors.TextTertiary)
            Spacer(Modifier.width(OwlexSpace.xs))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (input.isEmpty()) Text("Type a command", style = OwlexType.Bar, color = OwlexColors.TextPlaceholder)
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = OwlexType.Bar.copy(color = OwlexColors.TextPrimary),
                    cursorBrush = SolidColor(OwlexColors.TextPrimary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                Modifier
                    .size(OwlexSize.SendButton)
                    .clip(CircleShape)
                    .background(OwlexColors.Primary)
                    .clickable(enabled = LinuxEnv.running) { send() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Iconsax.ArrowUp, "Run", Modifier.size(18.dp), tint = OwlexColors.OnPrimary)
            }
        }
    }
}
