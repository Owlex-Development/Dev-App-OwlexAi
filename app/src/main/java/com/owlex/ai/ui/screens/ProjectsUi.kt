package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.owlex.ai.linux.Distro
import com.owlex.ai.linux.LinuxEnv
import com.owlex.ai.projects.Project
import com.owlex.ai.projects.Projects
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.GreetingHeader
import com.owlex.ai.ui.components.HintText
import com.owlex.ai.ui.components.NoticeCard
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.RoundIconButton
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import com.owlex.ai.update.UpdateManager
import java.text.DateFormat
import java.util.Date

// ---------------------------------------------------------------------------------------
// Home: the projects
// ---------------------------------------------------------------------------------------

/**
 * The home page, like Claude's projects: a greeting, then every project with its Linux,
 * and a button to start a new one. A tap opens the project's own chat.
 */
@Composable
fun ProjectsHome(
    greeting: String,
    updateState: UpdateManager.State,
    onInstallUpdate: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenLinux: () -> Unit
) {
    val projects by Projects.list.collectAsState()
    val states by Projects.states.collectAsState()
    var creating by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().edgeFade(),
        contentPadding = PaddingValues(horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade),
        verticalArrangement = Arrangement.spacedBy(OwlexSpace.sm)
    ) {
        item {
            GreetingHeader(greeting, "What are we building today?", Modifier.fillMaxWidth().padding(vertical = OwlexSpace.md))
        }
        when (updateState) {
            is UpdateManager.State.Ready -> item {
                NoticeCard("🎁", "Update ${updateState.info.versionName} is ready", "Tap to install it now", stacked = false, onClick = onInstallUpdate)
            }
            is UpdateManager.State.Downloading -> item {
                NoticeCard("⬇️", "Updating OwlexAi", describe(updateState), stacked = false)
            }
            else -> Unit
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = OwlexSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Text("Projects", Modifier.weight(1f), style = OwlexType.Title, color = OwlexColors.TextPrimary)
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(OwlexColors.Primary)
                        .clickable { creating = true }
                        .padding(horizontal = OwlexSpace.md, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Iconsax.Add, null, Modifier.size(16.dp), tint = OwlexColors.OnPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("New project", style = OwlexType.CardTitle, color = OwlexColors.OnPrimary)
                }
            }
        }
        if (projects.isEmpty()) {
            item {
                Spacer(Modifier.height(OwlexSpace.md))
                NoticeCard(
                    "📁", "Start your first project",
                    "Each project has its own chat and its own Linux, so its files and programs never mix with another's.",
                    stacked = false,
                    onClick = { creating = true }
                )
            }
        }
        items(projects, key = { it.id }) { project ->
            ProjectCard(project, states[project.id], onClick = { onOpenProject(project.id) })
        }
    }

    if (creating) {
        NewProjectDialog(
            onDismiss = { creating = false },
            onCreate = { name, distro ->
                creating = false
                onOpenProject(Projects.create(name, distro).id)
            },
            onOpenLinux = { creating = false; onOpenLinux() }
        )
    }
}

@Composable
private fun ProjectCard(project: Project, state: Projects.State?, onClick: () -> Unit) {
    val chat = remember(project.id) { Projects.chatOf(project) }
    val last = chat.messages.lastOrNull { !it.tool && !it.note && it.text.isNotBlank() }
    val subtitle = when (state) {
        is Projects.State.Creating -> "Setting up ${project.distro?.name ?: "Linux"}… ${state.files} files"
        is Projects.State.Failed -> "Linux could not be set up"
        else -> listOfNotNull(
            project.distro?.name,
            if (chat.messages.isEmpty()) "No messages yet" else "${chat.messages.count { it.fromUser }} messages",
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(project.created))
        ).joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadiusCard, 6.dp)
            .clip(OwlexRadiusCard)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadiusCard)
            .clickable(onClick = onClick)
            .padding(OwlexSpace.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(OwlexColors.Fill),
            contentAlignment = Alignment.Center
        ) {
            if (state is Projects.State.Creating) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = OwlexColors.TextTertiary)
            } else {
                Icon(Iconsax.Folder, null, Modifier.size(20.dp), tint = OwlexColors.Icon)
            }
        }
        Spacer(Modifier.width(OwlexSpace.md))
        Column(Modifier.weight(1f)) {
            Text(project.name, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle, style = OwlexType.Hint,
                color = if (state is Projects.State.Failed) OwlexColors.Error else OwlexColors.TextTertiary,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (last != null) {
                Text(
                    last.text.replace(Regex("```[\\s\\S]*?(```|$)"), "").replace('\n', ' ').trim(),
                    style = OwlexType.Hint, color = OwlexColors.TextSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(Iconsax.ArrowRight, null, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

private val OwlexRadiusCard = RoundedCornerShape(20.dp)

/** A name and the Linux to copy; without an installed Linux, a way to install one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewProjectDialog(onDismiss: () -> Unit, onCreate: (String, Distro) -> Unit, onOpenLinux: () -> Unit) {
    val installed = remember { LinuxEnv.installed() }
    var name by remember { mutableStateOf("") }
    var distro by remember { mutableStateOf(LinuxEnv.selectedDistro() ?: installed.firstOrNull()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OwlexColors.Surface,
        title = { Text("New project", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
        text = {
            Column {
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(OwlexColors.Fill)
                        .border(OwlexSize.Hairline, OwlexColors.Border, shape)
                        .padding(horizontal = OwlexSpace.md, vertical = 12.dp)
                ) {
                    if (name.isEmpty()) Text("Project name", style = OwlexType.Body, color = OwlexColors.TextPlaceholder)
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        singleLine = true,
                        textStyle = OwlexType.Body.copy(color = OwlexColors.TextPrimary),
                        cursorBrush = SolidColor(OwlexColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(OwlexSpace.md))
                Text("Linux for this project", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                Spacer(Modifier.height(OwlexSpace.xs))
                if (installed.isEmpty()) {
                    Text(
                        "No Linux is installed yet. Install one first; each project then gets its own copy.",
                        style = OwlexType.Body, color = OwlexColors.TextSecondary
                    )
                    Spacer(Modifier.height(OwlexSpace.sm))
                    PrimaryButton("Install a Linux", onOpenLinux, Modifier.fillMaxWidth())
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs), verticalArrangement = Arrangement.spacedBy(OwlexSpace.xs)) {
                        installed.forEach { d -> Chip(d.name, { distro = d }, selected = d == distro) }
                    }
                    Spacer(Modifier.height(OwlexSpace.sm))
                    HintText("Its own copy: what this project installs or changes stays in it.")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { distro?.let { onCreate(name, it) } },
                enabled = distro != null
            ) { Text("Create", style = OwlexType.CardTitle, color = if (distro != null) OwlexColors.TextPrimary else OwlexColors.TextPlaceholder) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) }
        }
    )
}

// ---------------------------------------------------------------------------------------
// A project
// ---------------------------------------------------------------------------------------

/**
 * One project: its conversation (with its own Linux), the terminal of that Linux, and
 * deleting it.
 */
@Composable
fun ProjectScreen(
    projectId: String,
    onBack: () -> Unit,
    onOpenTerminal: (LinuxEnv.Env) -> Unit,
    onManageModels: () -> Unit
) {
    val projects by Projects.list.collectAsState()
    val states by Projects.states.collectAsState()
    val project = projects.firstOrNull { it.id == projectId }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(Iconsax.ArrowLeft, "Back", onClick = onBack)
            Column(Modifier.weight(1f).padding(horizontal = OwlexSpace.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(project?.name ?: "Project", style = OwlexType.TopTitle, color = OwlexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                project?.distro?.let { Text("${it.name} · own Linux", style = OwlexType.Hint, color = OwlexColors.TextTertiary) }
            }
            val env = project?.let(Projects::envOf)
            if (env != null) RoundIconButton(Iconsax.Terminal, "Terminal", onClick = { onOpenTerminal(env) })
            Spacer(Modifier.width(OwlexSpace.xs))
            RoundIconButton(Iconsax.Trash, "Delete project", onClick = { confirmDelete = true })
        }

        if (project == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { HintText("This project was deleted.") }
            return@Column
        }
        when (val state = states[project.id]) {
            is Projects.State.Creating -> Column(
                Modifier.weight(1f).fillMaxWidth().padding(OwlexSpace.xxl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = OwlexColors.TextTertiary)
                Spacer(Modifier.height(OwlexSpace.md))
                Text("Setting up ${project.distro?.name ?: "Linux"} for this project", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
                Text("${state.files} files copied", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
            is Projects.State.Failed -> Column(
                Modifier.weight(1f).fillMaxWidth().padding(OwlexSpace.xxl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("This project's Linux could not be set up", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(OwlexSpace.xs))
                HintText(state.reason)
                Spacer(Modifier.height(OwlexSpace.md))
                PrimaryButton("Delete project", { confirmDelete = true }, Modifier.width(200.dp))
            }
            else -> Box(Modifier.weight(1f).fillMaxWidth()) {
                ConversationPage(
                    chat = remember(project.id, project.name) { Projects.chatOf(project) },
                    emptyHint = "Ask Owly to build something in ${project.name}.\nIt works in this project's own ${project.distro?.name ?: "Linux"}.",
                    onManageModels = onManageModels,
                    placeholder = "Ask anything about ${project.name}…"
                )
            }
        }
    }

    if (confirmDelete && project != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = OwlexColors.Surface,
            title = { Text("Delete ${project.name}?", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = {
                Text(
                    "Deletes its chat, its Linux and every file and program in it. This cannot be undone.",
                    style = OwlexType.Body, color = OwlexColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; Projects.delete(project); onBack() }) {
                    Text("Delete", style = OwlexType.CardTitle, color = OwlexColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) }
            }
        )
    }
}
