package com.owlex.ai.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.owlex.ai.llm.Gemini
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.AppLog
import com.owlex.ai.LogUploader
import com.owlex.ai.Settings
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
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var temperature by remember { mutableFloatStateOf(Settings.temperature(context)) }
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
                ThemeRow(Iconsax.Moon, "Dark", "Warm dark grey", ThemeMode.Dark, themeMode, onThemeModeChange)
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Google AI")
            GoogleAiGroup()

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Floating Owly")
            FloatingGroup()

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
            }

            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Developer")
            Group {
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
        text,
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
            Icon(Iconsax.TickCircleBold, "Selected", Modifier.size(22.dp), tint = OwlexColors.Check)
        }
    }
}

/** Owly floating over other apps when the user leaves, and keeping on in the background. */
@Composable
private fun FloatingGroup() {
    val context = LocalContext.current
    val F = com.owlex.ai.background.Floating
    var on by remember { mutableStateOf(F.enabled(context)) }
    // Read again when the user comes back from the system's settings.
    var checks by remember { mutableStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) checks++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    val allowed = remember(checks) { F.bubblesAllowed(context) }
    val overlay = remember(checks) { com.owlex.ai.background.ChatHead.allowed(context) }
    val notify = remember(checks) { F.canNotify(context) }
    Group {
        Row(
            Modifier.fillMaxWidth().clickable { on = !on; F.setEnabled(context, on) }.padding(OwlexSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RowIcon(Iconsax.MessageText)
            Column(Modifier.weight(1f)) {
                Text("Bubble over other apps", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                Text(
                    "When you leave the app, Owly floats like a chat head; tap it to talk in a floating window",
                    style = OwlexType.Hint, color = OwlexColors.TextTertiary
                )
            }
            Switch(
                checked = on, onCheckedChange = { on = it; F.setEnabled(context, it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OwlexColors.OnPrimary, checkedTrackColor = OwlexColors.Primary,
                    uncheckedThumbColor = OwlexColors.IconMuted, uncheckedTrackColor = OwlexColors.Fill, uncheckedBorderColor = OwlexColors.Border
                )
            )
        }
        if (on) {
            Divider()
            ActionRow(
                Iconsax.Setting,
                if (overlay) "Chat head is allowed" else "Allow the chat head",
                if (overlay) "Owly floats over other apps like Messenger's chat heads; drag it to the × to put it away"
                else "Turn on \"Display over other apps\" for Owlex, so Owly floats like Messenger's chat heads"
            ) { runCatching { context.startActivity(com.owlex.ai.background.ChatHead.permissionIntent(context)) } }
        }
        if (on && !overlay && android.os.Build.VERSION.SDK_INT >= 30) {
            Divider()
            if (!notify) {
                ActionRow(Iconsax.InfoCircle, "Allow notifications", "Bubbles are notifications: Android needs your OK first") {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        )
                    }
                }
            } else {
                ActionRow(
                    Iconsax.Setting,
                    if (allowed) "Bubbles are allowed" else "Allow bubbles",
                    if (allowed) "Change it in Android's settings" else "Android shows them only once you choose \"All conversations can bubble\" for Owlex"
                ) { runCatching { context.startActivity(F.bubbleSettings(context)) } }
            }
        }
        Divider()
        Text(
            "Owly keeps working in the background (a small notice shows it) and stops when you swipe the app away from the recent apps.",
            Modifier.padding(OwlexSpace.md), style = OwlexType.Hint, color = OwlexColors.TextTertiary
        )
    }
}

/** Tries every model once and removes the ones that do not work, showing each result. */
@Composable
private fun TestModelsDialog(onDismiss: () -> Unit) {
    val results = remember { androidx.compose.runtime.mutableStateListOf<Gemini.Tried>() }
    var current by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        Gemini.testModels(
            onModel = { i, total, name -> current = name; progress = i / total.toFloat() },
            onResult = { results += it }
        )
        current = null
        progress = 1f
        done = true
    }
    AlertDialog(
        onDismissRequest = { if (done) onDismiss() },
        containerColor = OwlexColors.Surface,
        title = { Text("Test the models", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
        text = {
            Column {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { progress }, Modifier.fillMaxWidth(),
                    color = OwlexColors.Primary, trackColor = OwlexColors.Fill
                )
                Spacer(Modifier.height(OwlexSpace.sm))
                Text(
                    current?.let { "Trying $it…" } ?: run {
                        val removed = results.count { !it.kept }
                        "${results.count { it.works }} work · " + if (removed == 0) "none removed" else "$removed removed"
                    },
                    style = OwlexType.Hint, color = OwlexColors.TextSecondary
                )
                Spacer(Modifier.height(OwlexSpace.sm))
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    results.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.padding(top = 5.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(
                                    when { r.works -> androidx.compose.ui.graphics.Color(0xFF34A853); !r.kept -> OwlexColors.Error; else -> androidx.compose.ui.graphics.Color(0xFFF2A600) }
                                )
                            )
                            Spacer(Modifier.width(OwlexSpace.sm))
                            Column {
                                Text(r.model.name, style = OwlexType.Label, color = OwlexColors.TextPrimary)
                                Text(r.note, style = OwlexType.Hint, color = OwlexColors.TextTertiary, maxLines = 2)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = done, onClick = onDismiss) {
                Text(if (done) "Done" else "Testing…", style = OwlexType.CardTitle, color = if (done) OwlexColors.TextPrimary else OwlexColors.TextPlaceholder)
            }
        }
    )
}

/**
 * The user's Google AI key: with it, Google's free Gemini models join the model picker,
 * and programs in projects can use it as GEMINI_API_KEY.
 */
@Composable
private fun GoogleAiGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val models by Gemini.models.collectAsState()
    var hasKey by remember { mutableStateOf(Gemini.key() != null) }
    var editing by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    if (testing) TestModelsDialog { testing = false }
    Group {
        if (hasKey) {
            ActionRow(Iconsax.Global, "Connected", "${models.size} free Google models in the model picker · tap to change the key") { editing = true }
            Divider()
            ActionRow(Iconsax.Cpu, "Test the models", "Tries each model once and removes the ones that do not work") { testing = true }
            Divider()
            val hidden = remember(models) { Gemini.hiddenCount() }
            if (hidden > 0) {
                ActionRow(Iconsax.Refresh, "Show hidden models", "$hidden had no free use on your key and were hidden") {
                    scope.launch { Gemini.unhideAll() }
                }
                Divider()
            }
            ActionRow(Iconsax.Trash, "Remove the key", "Google's models leave the picker") {
                Gemini.removeKey()
                hasKey = false
                Toast.makeText(context, "Key removed", Toast.LENGTH_SHORT).show()
            }
        } else {
            ActionRow(Iconsax.Global, "Add a Google AI key", "Use Google's free Gemini models in every chat and project") { editing = true }
            Divider()
            ActionRow(Iconsax.Export, "Get a free key", "Opens Google AI Studio (aistudio.google.com/apikey)") {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/apikey"))
                    )
                }
            }
        }
    }
    if (editing) {
        var key by remember { mutableStateOf("") }
        var checking by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!checking) editing = false },
            containerColor = OwlexColors.Surface,
            title = { Text("Google AI key", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = {
                Column {
                    Text(
                        "Paste the key from Google AI Studio. It stays on this phone, goes only to Google, " +
                            "and programs in your projects can use it as GEMINI_API_KEY.",
                        style = OwlexType.Hint, color = OwlexColors.TextSecondary
                    )
                    Spacer(Modifier.height(OwlexSpace.sm))
                    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(OwlexColors.Fill)
                            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
                            .padding(horizontal = OwlexSpace.md, vertical = 12.dp)
                    ) {
                        if (key.isEmpty()) Text("AIza…", style = OwlexType.Body, color = OwlexColors.TextPlaceholder)
                        BasicTextField(
                            value = key,
                            onValueChange = { key = it.trim(); error = null },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            textStyle = OwlexType.Body.copy(color = OwlexColors.TextPrimary),
                            cursorBrush = SolidColor(OwlexColors.TextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    error?.let {
                        Spacer(Modifier.height(OwlexSpace.xs))
                        Text(it, style = OwlexType.Hint, color = OwlexColors.Error)
                    }
                    if (checking) {
                        Spacer(Modifier.height(OwlexSpace.xs))
                        Text("Checking with Google…", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = key.isNotBlank() && !checking,
                    onClick = {
                        checking = true
                        scope.launch {
                            val problem = Gemini.setKey(key)
                            checking = false
                            if (problem == null) {
                                hasKey = true
                                editing = false
                                Toast.makeText(context, "Google AI connected", Toast.LENGTH_SHORT).show()
                            } else {
                                error = problem
                            }
                        }
                    }
                ) { Text("Save", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }, enabled = !checking) {
                    Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary)
                }
            }
        )
    }
}
