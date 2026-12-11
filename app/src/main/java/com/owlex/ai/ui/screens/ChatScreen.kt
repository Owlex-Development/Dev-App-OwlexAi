package com.owlex.ai.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.DisposableEffect

import androidx.core.content.ContextCompat

import android.content.pm.PackageManager

import android.Manifest

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.semantics

import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import com.owlex.ai.AppLog
import com.owlex.ai.llm.Attachment
import com.owlex.ai.llm.Attachments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.movableContentOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.owlex.ai.Settings
import com.owlex.ai.llm.ChatController
import com.owlex.ai.llm.Chats
import com.owlex.ai.llm.Gemini
import com.owlex.ai.llm.Quota
import com.owlex.ai.ui.components.Badge
import com.owlex.ai.ui.components.GroupCard
import com.owlex.ai.ui.components.IconStyle
import com.owlex.ai.ui.components.ListRow
import com.owlex.ai.ui.components.MenuEntry
import com.owlex.ai.ui.components.MoreButton
import com.owlex.ai.ui.components.OwlexMenu
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.RowDivider
import com.owlex.ai.ui.components.TopBar
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import java.util.Calendar

/** The model picked in the composer, or the first one the key can use. */
@Composable
fun selectedModel(): Gemini.Model? {
    val models by Gemini.models.collectAsState()
    return models.firstOrNull { it.id == Chats.modelId || "gemini:" + it.id == Chats.modelId } ?: models.firstOrNull()
}

/** "How can I help you this evening?" */
fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val part = when (hour) {
        in 5..11 -> "this morning"
        in 12..17 -> "this afternoon"
        else -> "this evening"
    }
    return "How can I help you\n$part?"
}

/**
 * The one page of the app: a chat. The menu button opens the drawer (chats, projects and
 * the apps), the title says which chat this is, and the composer sits at the bottom.
 */
@Composable
fun ChatScreen(
    chat: ChatController?,
    title: String,
    subtitle: String?,
    emptyTitle: String,
    placeholder: String,
    menu: List<MenuEntry>,
    plusMenu: List<MenuEntry>,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Shown instead of the conversation, for a project whose Linux is not ready. */
    blocker: (@Composable () -> Unit)? = null,
    /** Opens Code on the project, where a file Owly writes shows as it is written. */
    onOpenCode: (() -> Unit)? = null,
    /** Which connectors this chat uses ([com.owlex.ai.mcp.Mcp.CHATS] or "project-<id>"), and the page to manage them. */
    connectorsScope: String? = null,
    onOpenConnectors: () -> Unit = {}
) {
    val model = selectedModel()
    var input by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var connectorsOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Files picked for the next message, shown in the input box until it is sent.
    val pending = remember { mutableStateListOf<Attachment>() }

    fun attach(uris: List<Uri>, deleteAfter: java.io.File? = null) {
        if (uris.isEmpty()) return
        scope.launch {
            uris.forEach { uri ->
                val result = withContext(Dispatchers.IO) { runCatching { Attachments.import(uri) } }
                result.onSuccess { pending += it }.onFailure {
                    AppLog.w("Attachments", "Could not attach: ${it.message}")
                    Toast.makeText(context, it.message ?: "Could not attach that file", Toast.LENGTH_SHORT).show()
                }
            }
            deleteAfter?.delete()
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { attach(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { attach(it) }
    var cameraFile by remember { mutableStateOf<java.io.File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = cameraFile
        if (taken && file != null && file.length() > 0) attach(listOf(Uri.fromFile(file)), deleteAfter = file)
        else file?.delete()
    }

    // Voice: a recording for a voice message, and the live voice chat.
    val recorder = remember { VoiceRecorder(context) }
    var voiceMode by remember { mutableStateOf(VoiceMode.Off) }
    var voiceWorking by remember { mutableStateOf(false) }
    val levels = remember { mutableStateListOf<Float>() }
    var live by remember { mutableStateOf(false) }
    var usageOpen by remember { mutableStateOf(false) }
    var afterGrant by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterGrant?.invoke()
        else Toast.makeText(context, "OwlexAi needs the microphone for voice", Toast.LENGTH_SHORT).show()
        afterGrant = null
    }
    fun withMic(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) action()
        else { afterGrant = action; askMic.launch(Manifest.permission.RECORD_AUDIO) }
    }
    fun startRecording() = withMic {
        VoicePlayer.stop()
        levels.clear()
        if (recorder.start(Attachments.newVoiceFile())) voiceMode = VoiceMode.Recording
        else Toast.makeText(context, "Could not use the microphone", Toast.LENGTH_SHORT).show()
    }
    fun cancelRecording() {
        recorder.release()
        recorder.file?.delete()
        voiceMode = VoiceMode.Off
    }
    fun recorded(): java.io.File? = if (voiceMode == VoiceMode.Recording) recorder.stop() else recorder.file?.takeIf { it.length() > 0 }
    fun sendRecording() {
        val c = chat ?: return
        if (c.busy) { Toast.makeText(context, "Wait for Owly to finish", Toast.LENGTH_SHORT).show(); return }
        val file = recorded()
        voiceMode = VoiceMode.Off
        if (file == null) { Toast.makeText(context, "Nothing was recorded", Toast.LENGTH_SHORT).show(); return }
        c.sendVoice(Attachments.voice(file), model)
    }
    fun recordingToText() {
        val c = chat ?: return
        val m = model ?: run { Toast.makeText(context, "Pick a model first", Toast.LENGTH_SHORT).show(); return }
        val file = recorded() ?: run { cancelRecording(); return }
        voiceMode = VoiceMode.Stopped
        voiceWorking = true
        scope.launch {
            val text = runCatching { c.transcribe(Attachments.voice(file), m) }
                .onFailure { Toast.makeText(context, "Could not write it down: ${it.message}", Toast.LENGTH_SHORT).show() }
                .getOrNull()
            voiceWorking = false
            if (text != null) {
                input = listOf(input.trim(), text).filter { it.isNotEmpty() }.joinToString(" ")
                file.delete()
                voiceMode = VoiceMode.Off
            }
        }
    }
    RecordingLevels(recorder, voiceMode == VoiceMode.Recording) { level ->
        levels += level
        if (levels.size > 120) levels.removeAt(0)
    }
    DisposableEffect(Unit) { onDispose { recorder.release(); VoicePlayer.stop() } }

    fun send() {
        val text = input.trim()
        if (chat == null || (text.isEmpty() && pending.isEmpty()) || chat.busy) return
        input = ""
        val files = pending.toList()
        pending.clear()
        chat.send(text, model, files)
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        TopBar(
            title = title,
            subtitle = subtitle,
            leading = { RoundIconButton(Iconsax.Menu, "Open menu", onClick = onOpenDrawer) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // How much of the free limits is used; a tap shows the details.
                    if (chat != null) UsageRing(model) { usageOpen = true }
                    Box {
                        if (menu.isNotEmpty()) MoreButton({ menuOpen = true })
                        else if (chat == null) Spacer(Modifier.size(OwlexSize.RoundButton))
                        OwlexMenu(menuOpen, { menuOpen = false }, menu)
                    }
                }
            }
        )
        if (usageOpen) UsageSheet(chat, model) { usageOpen = false }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                blocker != null -> blocker()
                chat == null || chat.messages.isEmpty() -> EmptyChat(emptyTitle, hasKey = model != null, onOpenSettings)
                else -> Conversation(chat.messages, busy = chat.busy, onRegenerate = { from -> chat.regenerateFrom(from, model) }, onOpenCode = onOpenCode, onAnswer = chat::answer, onAnswerQuestions = chat::answerQuestions)
            }
        }
        if (blocker == null && voiceMode != VoiceMode.Off) {
            RecordingBar(
                levels = levels,
                recording = voiceMode == VoiceMode.Recording,
                working = voiceWorking,
                onCancel = ::cancelRecording,
                onStop = { recorder.stop(); voiceMode = VoiceMode.Stopped },
                onToText = ::recordingToText,
                onSend = ::sendRecording,
                modifier = Modifier.padding(start = OwlexSpace.sm, end = OwlexSpace.sm, bottom = OwlexSpace.xs)
            )
        } else if (blocker == null) {
            Composer(
                value = input,
                onValueChange = { new ->
                    // A long paste becomes a .txt file under the message, as in Claude's app.
                    val added = new.length - input.length
                    if (added >= PASTE_AS_FILE) {
                        var start = 0
                        while (start < input.length && input[start] == new[start]) start++
                        var end = 0
                        while (end < input.length - start && input[input.length - 1 - end] == new[new.length - 1 - end]) end++
                        val pasted = new.substring(start, new.length - end)
                        val n = pending.count { it.name.startsWith("Pasted text") }
                        runCatching { Attachments.fromText(pasted, if (n == 0) "Pasted text.txt" else "Pasted text ${n + 1}.txt") }
                            .onSuccess { pending += it; input = new.substring(0, start) + new.substring(new.length - end) }
                            .onFailure { input = new }
                    } else input = new
                },
                placeholder = placeholder,
                modelName = model?.let(::shortName) ?: "Add a model",
                onPickModel = { picking = true },
                onSend = ::send,
                busy = chat?.busy == true,
                onStop = { chat?.stop() },
                onAdd = { adding = true },
                onMic = ::startRecording,
                onTalk = { if (chat != null) withMic { live = true } },
                attachments = pending,
                onRemove = { a ->
                    pending.remove(a)
                    AppLog.i("Attachments", "Removed ${a.name} before sending")
                    Attachments.delete(listOf(a))
                },
                modifier = Modifier.padding(start = OwlexSpace.sm, end = OwlexSpace.sm, bottom = OwlexSpace.xs)
            )
        }
    }

    if (live && chat != null) LiveVoice(chat, model) { live = false }
    }

    if (picking) ModelSheet(onDismiss = { picking = false }, onOpenSettings = { picking = false; onOpenSettings() })
    if (adding) {
        AddContextSheet(
            onDismiss = { adding = false },
            onCamera = {
                adding = false
                try {
                    val (file, uri) = Attachments.cameraTarget()
                    cameraFile = file
                    camera.launch(uri)
                } catch (e: Exception) {
                    Toast.makeText(context, "No camera app on this phone", Toast.LENGTH_SHORT).show()
                }
            },
            onPhotos = {
                adding = false
                photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onFiles = {
                adding = false
                runCatching { files.launch(arrayOf("*/*")) }
            },
            permissionsScope = connectorsScope,
            more = plusMenu + listOfNotNull(
                connectorsScope?.let { MenuEntry(Iconsax.Plugin, "Connectors") { adding = false; connectorsOpen = true } }
            )
        )
    }
    if (connectorsOpen && connectorsScope != null) {
        ChatConnectorsSheet(connectorsScope, onDismiss = { connectorsOpen = false }, onManage = { connectorsOpen = false; onOpenConnectors() })
    }
}

private enum class VoiceMode { Off, Recording, Stopped }

/** "Gemini Flash-Lite" → "Flash-Lite", as the composer shows it. */
private fun shortName(model: Gemini.Model): String = model.name.removePrefix("Gemini ").ifBlank { model.name }

/** Before the first message: the clay star and a greeting, in the middle of the page. */
@Composable
private fun EmptyChat(title: String, hasKey: Boolean, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = OwlexSpace.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Iconsax.MagicStar, null, Modifier.size(36.dp), tint = OwlexColors.Accent)
        Spacer(Modifier.height(OwlexSpace.md))
        Text(title, style = OwlexType.Display, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
        if (!hasKey) {
            Spacer(Modifier.height(OwlexSpace.xl))
            Text(
                "OwlexAi runs on Google's free Gemini models. Add your free Google AI key to start.",
                style = OwlexType.Hint, color = OwlexColors.TextSecondary, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(OwlexSpace.md))
            PrimaryButton("Add a Google AI key", onOpenSettings, Modifier.width(240.dp))
        }
    }
}

/**
 * The input bar, as in the reference. At rest it is one white capsule: +, "Reply or hold to
 * talk", the mic and a black voice button. Once tapped (or holding text) it opens into a
 * card: the message on top; under it +, the model pill, the mic and the clay send button.
 * While a reply is written, a black stop button takes the send button's place.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modelName: String,
    onPickModel: () -> Unit,
    onSend: () -> Unit,
    busy: Boolean,
    onStop: () -> Unit,
    onAdd: () -> Unit,
    onMic: () -> Unit,
    onTalk: () -> Unit,
    attachments: List<Attachment>,
    onRemove: (Attachment) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(value.isNotEmpty()) }
    // Attached files open the box, so they show above the message.
    LaunchedEffect(attachments.size) { if (attachments.isNotEmpty()) expanded = true }
    val focus = remember { FocusRequester() }
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    // Closes back into the capsule when the keyboard goes away with nothing written.
    LaunchedEffect(imeVisible) {
        if (imeWasVisible && !imeVisible && value.isEmpty() && attachments.isEmpty()) expanded = false
        imeWasVisible = imeVisible
    }
    LaunchedEffect(expanded) { if (expanded) runCatching { focus.requestFocus() } }

    // Speech to text with the phone's own recognizer: the mic writes what was said into the
    // message; the black voice button sends it at once.
    var sendSpoken by remember { mutableStateOf(false) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (result.resultCode == Activity.RESULT_OK && !text.isNullOrEmpty()) {
            val joined = if (value.isBlank()) text else value.trimEnd() + " " + text
            onValueChange(joined)
            if (sendSpoken) onSend() else expanded = true
        }
    }
    fun listen(send: Boolean) {
        sendSpoken = send
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Owly")
        try {
            speech.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No speech recognizer on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    val field = remember {
        movableContentOf { modifier: Modifier, value: String, onValueChange: (String) -> Unit ->
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = OwlexType.Bar.copy(color = OwlexColors.TextPrimary),
                cursorBrush = SolidColor(OwlexColors.Accent),
                maxLines = 7,
                modifier = modifier
                    .focusRequester(focus)
                    .onFocusChanged { if (it.isFocused) expanded = true }
            )
        }
    }

    @Composable
    fun Plus() = RoundIconButton(Iconsax.Add, "Add photos, files and more", onAdd, style = IconStyle.Filled, size = OwlexSize.ComposerAction)

    @Composable
    fun Mic() = RoundIconButton(Iconsax.Microphone, "Record a voice message", onMic, style = IconStyle.Filled, size = OwlexSize.ComposerAction, tint = OwlexColors.IconMuted)

    /** Stop while busy, send once there is text, otherwise the black voice button. */
    @Composable
    fun Action() {
        when {
            busy -> CircleAction(null, "Stop", OwlexColors.Primary, OwlexColors.OnPrimary, onStop)
            value.isNotBlank() || attachments.isNotEmpty() -> CircleAction(Iconsax.ArrowUp, "Send", OwlexColors.Accent, OwlexColors.OnAccent, onSend)
            else -> CircleAction(Iconsax.Sound, "Talk with Owly", OwlexColors.Primary, OwlexColors.OnPrimary, onTalk)
        }
    }

    val shape = if (expanded) OwlexRadius.ComposerShape else OwlexRadius.PillShape
    Column(
        modifier
            .fillMaxWidth()
            .softShadow(shape, 8.dp)
            .clip(shape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, shape)
            .animateContentSize()
            .padding(OwlexSpace.xs)
    ) {
        // The model's icon sits in the capsule; once it opens, the icon glides to the model's
        // place under the message and opens into a pill with the model's name.
        SharedTransitionLayout {
            val shared = this
            AnimatedContent(
                expanded,
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) using null },
                label = "composer"
            ) { open ->
                val modelBounds = with(shared) {
                    Modifier.sharedBounds(
                        rememberSharedContentState("model"), this@AnimatedContent,
                        enter = fadeIn(tween(1)), exit = fadeOut(tween(1)),
                        boundsTransform = { _, _ -> spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow) },
                        resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds
                    )
                }
                if (open) {
                    Column {
                        if (attachments.isNotEmpty()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = OwlexSpace.xs, end = OwlexSpace.xs, top = OwlexSpace.xs),
                                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
                            ) {
                                attachments.forEach { a ->
                                    AttachmentTile(a, 76.dp, onRemove = { onRemove(a) })
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(start = OwlexSpace.md, end = OwlexSpace.md, top = OwlexSpace.md, bottom = OwlexSpace.sm).heightIn(min = 26.dp)) {
                            if (value.isEmpty()) Text(placeholder, style = OwlexType.Bar, color = OwlexColors.TextPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            field(Modifier.fillMaxWidth(), value, onValueChange)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Plus()
                            Spacer(Modifier.width(OwlexSpace.xs))
                            ModelPill(modelName, onPickModel, Modifier.weight(1f, fill = false).then(modelBounds))
                            Spacer(Modifier.weight(1f))
                            Mic()
                            Spacer(Modifier.width(OwlexSpace.xs))
                            Action()
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Plus()
                        Spacer(Modifier.width(OwlexSpace.xs))
                        Box(
                            modelBounds
                                .size(OwlexSize.ComposerAction)
                                .clip(OwlexRadius.PillShape)
                                .background(OwlexColors.Fill)
                                .clickable(onClick = onPickModel)
                                .semantics { contentDescription = "Models: $modelName" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Iconsax.MagicStar, null, Modifier.size(20.dp), tint = OwlexColors.Icon)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .clickable(interactionSource = null, indication = null) { expanded = true }
                                .padding(horizontal = OwlexSpace.sm)
                        ) {
                            Text(placeholder, style = OwlexType.Bar, color = OwlexColors.TextPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Mic()
                        Spacer(Modifier.width(OwlexSpace.xs))
                        Action()
                    }
                }
            }
        }
    }
}

/**
 * The model's pill in the open composer: its icon, then its name, which unrolls from the
 * icon with a little spring and fades in; a new model's name slides in over the old one.
 */
@Composable
private fun ModelPill(modelName: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(140)
        shown = true
    }
    Row(
        modifier
            .height(OwlexSize.ComposerAction)
            .clip(OwlexRadius.PillShape)
            .background(OwlexColors.Fill)
            .clickable(onClick = onClick)
            .padding(start = 13.dp, end = if (shown) OwlexSpace.md else 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Iconsax.MagicStar, null, Modifier.size(18.dp), tint = OwlexColors.Icon)
        AnimatedVisibility(
            shown,
            enter = expandHorizontally(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow), expandFrom = Alignment.Start) +
                fadeIn(tween(320, delayMillis = 80)) +
                slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)) { -it / 3 },
            exit = fadeOut(tween(80))
        ) {
            AnimatedContent(
                modelName,
                transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 0.8f)) { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                },
                label = "model name"
            ) { name ->
                Text(
                    name, Modifier.padding(start = 8.dp),
                    style = OwlexType.Bar, color = OwlexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** A round button filled with [container]: send, stop or talk. */
@Composable
private fun CircleAction(icon: ImageVector?, description: String, container: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(OwlexSize.SendButton)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        // No icon: the stop sign, a plain rounded square (the icon set's one has a seam).
        if (icon == null) Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(tint))
        else Icon(icon, null, Modifier.size(20.dp), tint = tint)
    }
}

/** One line about a model, from its id. */
private fun describe(model: Gemini.Model): String {
    val id = model.id.lowercase()
    return when {
        "flash-lite" in id -> "Fastest, with the most free use each day"
        "flash" in id -> "Smart and fast for everyday tasks and code"
        "gemma" in id -> "Google's open model"
        else -> "A Gemini model"
    }
}

/** One model in the list: name, what it is, its skills as small labels, today's use. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelRow(m: Gemini.Model, selected: Boolean, onClick: () -> Unit) {
    val limits = Quota.limitsOf(m.id)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(m.name, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(describe(m) + " · ${limits.rpm} a minute", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Gemini.skillsOf(m.id).forEach { SkillChip(it) }
            }
        }
        Spacer(Modifier.width(OwlexSpace.xs))
        Column(horizontalAlignment = Alignment.End) {
            Badge("${Quota.usedToday(m.id)}/${limits.rpd} today")
            Spacer(Modifier.height(6.dp))
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (selected) Icon(Iconsax.TickCircleBold, "Selected", Modifier.size(22.dp), tint = OwlexColors.Check)
            }
        }
    }
}

/** A small grey label with an icon: "Code", "Images", "Sees pictures"… */
@Composable
private fun SkillChip(skill: Gemini.Skill) {
    val icon = when (skill) {
        Gemini.Skill.Chat -> Iconsax.MessageText
        Gemini.Skill.Code -> Iconsax.Code
        Gemini.Skill.Images -> Iconsax.ImageIcon
        Gemini.Skill.Video -> Iconsax.VideoPlay
        Gemini.Skill.Translate -> Iconsax.Translate
        Gemini.Skill.Vision -> Iconsax.Eye
        Gemini.Skill.Voice -> Iconsax.Microphone
        Gemini.Skill.Reasoning -> Iconsax.Lamp
        Gemini.Skill.Linux -> Iconsax.Terminal
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(OwlexColors.Fill).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(12.dp), tint = OwlexColors.TextSecondary)
        Spacer(Modifier.width(3.dp))
        Text(skill.label, style = OwlexType.Badge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = OwlexColors.TextSecondary)
    }
}

/** The "Select model" sheet: the key's free models, the picked one with a blue check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSheet(onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val models by Gemini.models.collectAsState()
    val selected = selectedModel()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = OwlexRadius.SheetShape,
        containerColor = OwlexColors.Background,
        scrimColor = OwlexColors.Scrim,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = OwlexSpace.sm, bottom = OwlexSpace.xs)
                    .size(OwlexSize.SheetHandle, 5.dp)
                    .clip(OwlexRadius.PillShape)
                    .background(OwlexColors.FillSelected)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OwlexSpace.md)
                .padding(bottom = OwlexSpace.xl)
        ) {
            Text(
                "Select model", Modifier.fillMaxWidth().padding(vertical = OwlexSpace.sm),
                style = OwlexType.TopTitle, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(OwlexSpace.xs))
            if (models.isEmpty()) {
                GroupCard {
                    ListRow(
                        "Add a Google AI key",
                        subtitle = "It is free, and unlocks Google's Gemini models in every chat and project",
                        icon = Iconsax.Global,
                        onClick = onOpenSettings
                    ) { Icon(Iconsax.ArrowRight, null, Modifier.size(18.dp), tint = OwlexColors.IconMuted) }
                }
            } else {
                GroupCard {
                    models.forEachIndexed { i, m ->
                        if (i > 0) RowDivider()
                        ModelRow(m, selected = m.id == selected?.id) {
                            Chats.modelId = m.id
                            Settings.setChatModel(context, m.id)
                            onDismiss()
                        }
                    }
                }
                Spacer(Modifier.height(OwlexSpace.sm))
                Text(
                    "Free models from your Google AI key. OwlexAi keeps each one under its free limits, waiting a little when needed; the day starts again at midnight in California.",
                    Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md),
                    style = OwlexType.Hint, color = OwlexColors.TextTertiary, textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Centered progress for a project whose Linux is being copied, or why it failed. */
@Composable
fun ProjectBlocker(title: String, detail: String, working: Boolean, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(OwlexSpace.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (working) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = OwlexColors.Accent)
            Spacer(Modifier.height(OwlexSpace.md))
        }
        Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(OwlexSpace.xxs))
        Text(detail, style = OwlexType.Hint, color = OwlexColors.TextTertiary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(OwlexSpace.md))
            action()
        }
    }
}

/** Text pasted at once from this many characters on is attached as a .txt file instead. */
private const val PASTE_AS_FILE = 1500
