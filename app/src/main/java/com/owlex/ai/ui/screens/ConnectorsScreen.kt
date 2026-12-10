package com.owlex.ai.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.owlex.ai.mcp.Mcp
import com.owlex.ai.mcp.McpCatalog
import com.owlex.ai.mcp.McpServer
import com.owlex.ai.projects.Projects
import com.owlex.ai.ui.components.GroupCard
import com.owlex.ai.ui.components.RowDivider
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.SectionLabel
import com.owlex.ai.ui.theme.Brands
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A service's logo on a white tile, in its own colour. */
@Composable
internal fun BrandTile(brand: String?, size: Dp = 40.dp) {
    val b = Brands.byName(brand) ?: Brands.Mcp
    val shape = RoundedCornerShape(size * 0.26f)
    Box(
        Modifier.size(size).clip(shape).background(Color.White).border(OwlexSize.Hairline, OwlexColors.Border, shape),
        contentAlignment = Alignment.Center
    ) {
        // Very light colours (Hugging Face's yellow) read better a little darker on white.
        val tint = if (b.color.luminance() > 0.6f) Color(0xFFE0A800) else b.color
        Icon(b.icon, b.name, Modifier.size(size * 0.56f), tint = tint)
    }
}

/** "12 tools", "Connecting…", "Failed: …", "Off" for [server]. */
@Composable
private fun statusLine(server: McpServer): Pair<String, Boolean> {
    val all by Mcp.status.collectAsState()
    all.size // read, so a change redraws
    val usage by Mcp.usage.collectAsState()
    val used = usage[server.id]?.calls ?: 0
    val where = when {
        server.enabledIn.isEmpty() -> "Off everywhere"
        else -> listOfNotNull(
            if (Mcp.CHATS in server.enabledIn) "chats" else null,
            server.enabledIn.count { it.startsWith("project-") }.takeIf { it > 0 }?.let { if (it == 1) "1 project" else "$it projects" }
        ).joinToString(" and ").replaceFirstChar { it.uppercase() }
    }
    return when (val s = Mcp.statusOf(server)) {
        is Mcp.Status.Ready -> "${s.tools.size} tools · $where${if (used > 0) " · used $used× today" else ""}" to false
        is Mcp.Status.Connecting -> s.line to false
        is Mcp.Status.Failed -> s.reason to true
        Mcp.Status.Off -> "$where${if (used > 0) " · used $used× today" else ""}" to false
    }
}

/**
 * Connectors: the user's MCP servers (with their tools, where each is on, and today's use),
 * and the ones that can be added with one tap or by address.
 */
@Composable
fun ConnectorsScreen(onBack: () -> Unit) {
    val servers by Mcp.servers.collectAsState()
    var adding by remember { mutableStateOf<McpCatalog.Entry?>(null) }
    var custom by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().background(OwlexColors.Background).statusBarsPadding().navigationBarsPadding()
    ) {
        ScreenTopBar("Connectors", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = OwlexSpace.lg).padding(bottom = OwlexSpace.xxl)
        ) {
            Text(
                "Connectors (MCP) give Owly tools of other services: GitHub, Notion, search and more. " +
                    "Turn each on for chats or for chosen projects.",
                Modifier.padding(vertical = OwlexSpace.sm),
                style = OwlexType.Hint, color = OwlexColors.TextTertiary
            )
            if (servers.isNotEmpty()) {
                Spacer(Modifier.height(OwlexSpace.sm))
                SectionLabel("Yours")
                GroupCard {
                    servers.forEachIndexed { i, s ->
                        if (i > 0) RowDivider(OwlexSpace.md + 40.dp + OwlexSpace.sm)
                        val (line, bad) = statusLine(s)
                        ConnectorRow(s.brand, s.name, line, bad, onClick = { opened = s.id }) {
                            if (Mcp.statusOf(s) is Mcp.Status.Connecting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = OwlexColors.TextTertiary)
                            else Icon(Iconsax.ArrowRight, null, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(OwlexSpace.xl))
            SectionLabel("Add")
            GroupCard {
                val available = McpCatalog.entries.filter { e -> servers.none { it.id == e.id } }
                available.forEachIndexed { i, e ->
                    if (i > 0) RowDivider(OwlexSpace.md + 40.dp + OwlexSpace.sm)
                    val sub = e.description + if (e.local) " · runs in your Linux" else ""
                    ConnectorRow(e.brand, e.name, sub, false, onClick = { adding = e }) {
                        Icon(Iconsax.Add, "Add", Modifier.size(20.dp), tint = OwlexColors.Icon)
                    }
                }
                if (available.isNotEmpty()) RowDivider(OwlexSpace.md + 40.dp + OwlexSpace.sm)
                ConnectorRow("Mcp", "Custom connector", "Any MCP server: an address, or a command to run in Linux", false, onClick = { custom = true }) {
                    Icon(Iconsax.Add, "Add", Modifier.size(20.dp), tint = OwlexColors.Icon)
                }
            }
        }
    }
    adding?.let { e -> AddConnectorDialog(e, onDismiss = { adding = null }) { opened = e.id } }
    if (custom) CustomConnectorDialog(onDismiss = { custom = false }) { id -> opened = id }
    opened?.let { id -> ConnectorSheet(id, onDismiss = { opened = null }) }
}

@Composable
private fun ConnectorRow(brand: String, title: String, subtitle: String, bad: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandTile(brand)
        Spacer(Modifier.width(OwlexSpace.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(subtitle, style = OwlexType.Hint, color = if (bad) OwlexColors.Error else OwlexColors.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(OwlexSpace.xs))
        trailing()
    }
}

/** A text box of the dialogs, hidden for keys. */
@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(OwlexColors.Fill).border(OwlexSize.Hairline, OwlexColors.Border, shape)
            .padding(horizontal = OwlexSpace.md, vertical = 12.dp)
    ) {
        if (value.isEmpty()) Text(hint, style = OwlexType.Body, color = OwlexColors.TextPlaceholder, maxLines = 1)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = OwlexType.Body.copy(color = OwlexColors.TextPrimary),
            cursorBrush = SolidColor(OwlexColors.TextPrimary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Adds a connector from the list: its keys, if any, then it connects. On in chats and every project. */
@Composable
private fun AddConnectorDialog(entry: McpCatalog.Entry, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val context = LocalContext.current
    val values = remember { mutableStateOf(mapOf<String, String>()) }
    val ready = entry.fields.all { !it.required || !values.value[it.key].isNullOrBlank() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OwlexColors.Surface,
        icon = { BrandTile(entry.brand, 48.dp) },
        title = { Text("Add ${entry.name}", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
        text = {
            Column {
                Text(
                    entry.description + if (entry.local) ". It runs inside your Linux; the first start installs it, which takes a few minutes." else ".",
                    style = OwlexType.Hint, color = OwlexColors.TextSecondary
                )
                entry.fields.forEach { f ->
                    Spacer(Modifier.height(OwlexSpace.md))
                    Text(f.label, style = OwlexType.Label, color = OwlexColors.TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Field(values.value[f.key].orEmpty(), { v -> values.value = values.value + (f.key to v.trim()) }, f.hint, secret = true)
                    f.getAt?.let { url ->
                        Text(
                            "Get it", Modifier.padding(top = 4.dp).clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                            style = OwlexType.Hint, color = Color(0xFF2659A8)
                        )
                    }
                }
                if (entry.fields.isNotEmpty()) {
                    Spacer(Modifier.height(OwlexSpace.sm))
                    Text("Keys stay on this phone and go only to ${entry.name}.", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                val on = setOf(Mcp.CHATS) + Projects.list.value.map { "project-${it.id}" }
                Mcp.add(McpServer(entry.id, entry.name, entry.brand, entry.url, entry.command, entry.runtime, values.value.filterValues { it.isNotBlank() }, on))
                Mcp.check(entry.id)
                Toast.makeText(context, "${entry.name} added", Toast.LENGTH_SHORT).show()
                onDismiss()
                onAdded()
            }) { Text("Add", style = OwlexType.CardTitle, color = if (ready) OwlexColors.TextPrimary else OwlexColors.TextPlaceholder) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) } }
    )
}

/** Any MCP server: an HTTP address with an optional key, or a command to run in Linux. */
@Composable
private fun CustomConnectorDialog(onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var local by remember { mutableStateOf(false) }
    var where by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    val ready = name.isNotBlank() && (if (local) where.isNotBlank() else where.startsWith("https://") || where.startsWith("http://"))
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OwlexColors.Surface,
        icon = { BrandTile("Mcp", 48.dp) },
        title = { Text("Custom connector", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
        text = {
            Column {
                Field(name, { name = it }, "Name", secret = false)
                Spacer(Modifier.height(OwlexSpace.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)) {
                    com.owlex.ai.ui.components.Chip("Address", { local = false }, selected = !local)
                    com.owlex.ai.ui.components.Chip("Command in Linux", { local = true }, selected = local)
                }
                Spacer(Modifier.height(OwlexSpace.sm))
                Field(where, { where = it.trim() }, if (local) "npx -y some-mcp-server" else "https://example.com/mcp", secret = false)
                Spacer(Modifier.height(OwlexSpace.sm))
                if (!local) Field(key, { key = it.trim() }, "Key (optional, sent as Bearer)", secret = true)
                else Text("Node.js (npx) or uv (uvx) is installed on the first start when the command needs it.", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                val id = "custom-" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).ifEmpty { "server" }
                val runtime = when {
                    !local -> null
                    where.startsWith("npx") -> McpCatalog.Runtime.Node
                    where.startsWith("uvx") -> McpCatalog.Runtime.Uv
                    else -> null
                }
                val on = setOf(Mcp.CHATS) + Projects.list.value.map { "project-${it.id}" }
                Mcp.add(
                    McpServer(
                        id, name.trim(), "Mcp",
                        url = if (local) null else where, command = if (local) where else null, runtime = runtime,
                        values = if (key.isNotBlank()) mapOf("token" to key) else emptyMap(), enabledIn = on,
                        header = if (key.isNotBlank()) "Authorization" else null, prefix = if (key.isNotBlank()) "Bearer " else ""
                    )
                )
                Mcp.check(id)
                Toast.makeText(context, "${name.trim()} added", Toast.LENGTH_SHORT).show()
                onDismiss()
                onAdded(id)
            }) { Text("Add", style = OwlexType.CardTitle, color = if (ready) OwlexColors.TextPrimary else OwlexColors.TextPlaceholder) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) } }
    )
}

/** One connector: state, where it is on, its tools, today's use; check, change the key, remove. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectorSheet(id: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val servers by Mcp.servers.collectAsState()
    val server = servers.firstOrNull { it.id == id } ?: run { onDismiss(); return }
    val projects by Projects.list.collectAsState()
    val usage by Mcp.usage.collectAsState()
    val all by Mcp.status.collectAsState()
    all.size
    val status = Mcp.statusOf(server)
    var showTools by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = OwlexRadius.SheetShape,
        containerColor = OwlexColors.Background
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = OwlexSpace.lg).padding(bottom = OwlexSpace.xxl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandTile(server.brand, 52.dp)
                Spacer(Modifier.width(OwlexSpace.md))
                Column(Modifier.weight(1f)) {
                    Text(server.name, style = OwlexType.Title, color = OwlexColors.TextPrimary)
                    Text(
                        if (server.local) "Runs in your Linux · ${server.command}" else server.url.orEmpty(),
                        style = OwlexType.Hint, color = OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(OwlexSpace.md))
            // State.
            GroupCard {
                Row(Modifier.fillMaxWidth().padding(OwlexSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    val (dot, line) = when (status) {
                        is Mcp.Status.Ready -> Color(0xFF34A853) to "Connected · ${status.tools.size} tools"
                        is Mcp.Status.Connecting -> Color(0xFFF2A600) to status.line
                        is Mcp.Status.Failed -> OwlexColors.Error to status.reason
                        Mcp.Status.Off -> OwlexColors.TextHint to "Not connected yet: it connects when a chat uses it"
                    }
                    if (status is Mcp.Status.Connecting) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = dot)
                    else Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(dot))
                    Spacer(Modifier.width(OwlexSpace.sm))
                    Text(line, Modifier.weight(1f), style = OwlexType.Body, color = OwlexColors.TextPrimary)
                    Text("Check", Modifier.clip(RoundedCornerShape(8.dp)).clickable { Mcp.check(server.id) }.padding(6.dp), style = OwlexType.Hint, color = Color(0xFF2659A8))
                }
            }
            // Where it is on.
            Spacer(Modifier.height(OwlexSpace.lg))
            SectionLabel("Where it works")
            GroupCard {
                ScopeRow(Iconsax.MessageText, "All chats", Mcp.CHATS in server.enabledIn) { Mcp.setEnabled(server.id, Mcp.CHATS, it) }
                projects.forEach { p ->
                    RowDivider(OwlexSpace.md + 22.dp + OwlexSpace.sm)
                    val key = "project-${p.id}"
                    ScopeRow(Iconsax.Folder, p.name, key in server.enabledIn) { Mcp.setEnabled(server.id, key, it) }
                }
            }
            // Use today.
            Spacer(Modifier.height(OwlexSpace.lg))
            SectionLabel("Today")
            GroupCard {
                val u = usage[server.id] ?: Mcp.Usage()
                Row(Modifier.fillMaxWidth().padding(OwlexSpace.md)) {
                    Stat("${u.calls}", "tool calls", Modifier.weight(1f))
                    Stat("${u.errors}", "failed", Modifier.weight(1f))
                    Stat(if (u.chars > 0) "${(u.chars / 3 / 1000.0).let { if (it < 1) "<1" else String.format(Locale.US, "%.0f", it) }}k" else "0", "tokens back", Modifier.weight(1f))
                }
                if (u.last > 0) Text(
                    "Last used at ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(u.last))}",
                    Modifier.padding(start = OwlexSpace.md, bottom = OwlexSpace.md), style = OwlexType.Hint, color = OwlexColors.TextTertiary
                )
            }
            // Tools.
            (status as? Mcp.Status.Ready)?.let { ready ->
                Spacer(Modifier.height(OwlexSpace.lg))
                Row(Modifier.fillMaxWidth().clickable { showTools = !showTools }, verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Tools · ${ready.tools.size}", Modifier.weight(1f))
                    Text(if (showTools) "Hide" else "Show", Modifier.padding(bottom = OwlexSpace.xs), style = OwlexType.Hint, color = Color(0xFF2659A8))
                }
                if (showTools) GroupCard {
                    ready.tools.forEachIndexed { i, t ->
                        if (i > 0) RowDivider()
                        Column(Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.sm)) {
                            Text(t.name, style = MonoStyle, color = OwlexColors.TextPrimary)
                            if (t.description.isNotBlank()) Text(t.description.lineSequence().first().take(160), style = OwlexType.Hint, color = OwlexColors.TextTertiary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(OwlexSpace.lg))
            GroupCard {
                if (server.catalog?.fields?.isNotEmpty() == true || server.header != null) {
                    SheetAction(Iconsax.Lock, "Change the key") { editing = true }
                    RowDivider(OwlexSpace.md + 22.dp + OwlexSpace.sm)
                }
                SheetAction(Iconsax.Trash, "Remove", danger = true) { removing = true }
            }
        }
    }
    if (editing) {
        val entry = server.catalog
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = OwlexColors.Surface,
            title = { Text("New key for ${server.name}", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = { Field(value, { value = it.trim() }, entry?.fields?.firstOrNull()?.hint ?: "Key", secret = true) },
            confirmButton = {
                TextButton(enabled = value.isNotBlank(), onClick = {
                    val k = entry?.fields?.firstOrNull()?.key ?: "token"
                    Mcp.update(server.id) { it.copy(values = it.values + (k to value)) }
                    Mcp.check(server.id)
                    editing = false
                }) { Text("Save", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) } }
        )
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            containerColor = OwlexColors.Surface,
            title = { Text("Remove ${server.name}?", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary) },
            text = { Text("Owly will not use it anymore, and its key is deleted from this phone.", style = OwlexType.Hint, color = OwlexColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    Mcp.remove(server.id)
                    removing = false
                    Toast.makeText(context, "${server.name} removed", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) { Text("Remove", style = OwlexType.CardTitle, color = OwlexColors.Error) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel", style = OwlexType.Body, color = OwlexColors.TextSecondary) } }
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = OwlexType.Title, color = OwlexColors.TextPrimary)
        Text(label, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
    }
}

@Composable
private fun ScopeRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = OwlexSpace.md, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = OwlexColors.Icon)
        Spacer(Modifier.width(OwlexSpace.sm))
        Text(title, Modifier.weight(1f), style = OwlexType.Body, color = OwlexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = OwlexColors.Primary, checkedThumbColor = OwlexColors.OnPrimary)
        )
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = OwlexSpace.md, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (danger) OwlexColors.Error else OwlexColors.Icon)
        Spacer(Modifier.width(OwlexSpace.sm))
        Text(title, style = OwlexType.Body, color = if (danger) OwlexColors.Error else OwlexColors.TextPrimary)
    }
}

/**
 * From a chat's + sheet: the connectors, each with a switch for this chat (all chats) or this
 * project, and a way to the Connectors page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatConnectorsSheet(scope: String, onDismiss: () -> Unit, onManage: () -> Unit) {
    val servers by Mcp.servers.collectAsState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = OwlexRadius.SheetShape,
        containerColor = OwlexColors.Background
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.lg).padding(bottom = OwlexSpace.xxl)) {
            Text(
                if (scope == Mcp.CHATS) "Connectors in chats" else "Connectors in this project",
                Modifier.fillMaxWidth().padding(vertical = OwlexSpace.sm),
                style = OwlexType.TopTitle, color = OwlexColors.TextPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (servers.isEmpty()) {
                Text("No connectors yet.", Modifier.padding(vertical = OwlexSpace.md), style = OwlexType.Body, color = OwlexColors.TextSecondary)
            } else GroupCard {
                servers.forEachIndexed { i, s ->
                    if (i > 0) RowDivider(OwlexSpace.md + 40.dp + OwlexSpace.sm)
                    val (line, bad) = statusLine(s)
                    Row(
                        Modifier.fillMaxWidth().clickable { Mcp.setEnabled(s.id, scope, scope !in s.enabledIn) }
                            .padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrandTile(s.brand)
                        Spacer(Modifier.width(OwlexSpace.sm))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
                            Text(line, style = OwlexType.Hint, color = if (bad) OwlexColors.Error else OwlexColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(
                            checked = scope in s.enabledIn, onCheckedChange = { Mcp.setEnabled(s.id, scope, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = OwlexColors.Primary, checkedThumbColor = OwlexColors.OnPrimary)
                        )
                    }
                }
            }
            Spacer(Modifier.height(OwlexSpace.md))
            com.owlex.ai.ui.components.PrimaryButton("Manage connectors", onManage, icon = Iconsax.Plugin)
        }
    }
}
