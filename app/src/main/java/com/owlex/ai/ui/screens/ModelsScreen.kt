package com.owlex.ai.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import com.owlex.ai.models.ModelCatalog
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.models.ModelDownloader.State
import com.owlex.ai.models.OfflineModel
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

/** The Models app as its own page, opened from the Apps grid. */
@Composable
fun ModelsScreen(onBack: () -> Unit, onHelp: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar("Models", onBack, action = Iconsax.Question, actionDescription = "About models", onAction = onHelp)
        ModelsContent()
    }
}

/**
 * Offline models: what each one is and can do, with download, pause/resume and export.
 * Shown by [ModelsScreen], and inside the main screen when Models is pinned to the tab bar.
 */
@Composable
fun ModelsContent() {
    val context = LocalContext.current
    val states by ModelDownloader.states.collectAsState()
    var exporting by remember { mutableStateOf<OfflineModel?>(null) }
    var confirmDelete by remember { mutableStateOf<OfflineModel?>(null) }

    // Export: the system folder picker, then a copy into the chosen folder.
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val model = exporting
        exporting = null
        if (uri != null && model != null) {
            ModelDownloader.export(model, context.contentResolver, uri) { ok ->
                Toast.makeText(
                    context,
                    if (ok) "${model.name} exported" else "Export failed — see the log",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().edgeFade(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = OwlexSpace.lg, vertical = OwlexSize.EdgeFade
            ),
            verticalArrangement = Arrangement.spacedBy(OwlexSpace.md)
        ) {
            item {
                Text(
                    "Models run on your phone, without internet. They are saved in the app's folder " +
                        "(Android/data/${context.packageName}/files/models); export copies one anywhere you like.",
                    style = OwlexType.Hint,
                    color = OwlexColors.TextTertiary
                )
            }
            items(ModelCatalog.models, key = { it.id }) { model ->
                ModelCard(
                    model = model,
                    state = states[model.id] ?: State.NotDownloaded,
                    onDownload = { ModelDownloader.start(model) },
                    onPause = { ModelDownloader.pause(model) },
                    onExport = {
                        exporting = model
                        pickFolder.launch(null)
                    },
                    onDelete = { confirmDelete = model }
                )
            }
        }
    }

    confirmDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${model.name}?", style = OwlexType.TopTitle) },
            text = { Text("The file is removed from the app. You can download it again later.", style = OwlexType.Body) },
            confirmButton = {
                TextButton(onClick = { ModelDownloader.delete(model); confirmDelete = null }) {
                    Text("Delete", style = OwlexType.Button, color = OwlexColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("Cancel", style = OwlexType.Button, color = OwlexColors.TextPrimary)
                }
            },
            containerColor = OwlexColors.Surface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
    model: OfflineModel,
    state: State,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
            .padding(OwlexSpace.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(model.name, Modifier.weight(1f), style = OwlexType.TopTitle, color = OwlexColors.TextPrimary)
            Text(formatBytes(model.sizeBytes), style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        }
        Text("${model.maker} · ${model.license}", style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        Spacer(Modifier.height(OwlexSpace.xs))
        Text(model.description, style = OwlexType.Body, color = OwlexColors.TextSecondary)

        Spacer(Modifier.height(OwlexSpace.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs),
            verticalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
        ) {
            model.supports.forEach { tag ->
                Text(
                    tag,
                    Modifier
                        .clip(OwlexRadius.PillShape)
                        .background(OwlexColors.Fill)
                        .padding(horizontal = OwlexSpace.sm, vertical = OwlexSpace.xxs),
                    style = OwlexType.Hint,
                    color = OwlexColors.TextSecondary
                )
            }
        }

        Spacer(Modifier.height(OwlexSpace.md))
        Row(Modifier.fillMaxWidth()) {
            Stat("Parameters", model.parameters, Modifier.weight(1f))
            Stat("Context", "${model.contextTokens} tokens", Modifier.weight(1f))
            Stat("Quantization", model.quantization, Modifier.weight(1f))
        }

        val progress: Pair<Long, Long>? = when (state) {
            is State.Downloading -> state.bytes to state.total
            is State.Paused -> state.bytes to state.total
            is State.Failed -> state.bytes to state.total
            is State.Exporting -> state.bytes to state.total
            else -> null
        }
        if (progress != null) {
            Spacer(Modifier.height(OwlexSpace.md))
            ProgressBar(if (progress.second > 0) progress.first.toFloat() / progress.second else 0f)
            Spacer(Modifier.height(OwlexSpace.xxs))
            val percent = if (progress.second > 0) progress.first * 100 / progress.second else 0
            val label = when (state) {
                is State.Downloading -> "Downloading"
                is State.Paused -> "Paused"
                is State.Exporting -> "Exporting"
                is State.Failed -> "Stopped: ${state.reason}"
                else -> ""
            }
            Text(
                "$label · ${formatBytes(progress.first)} of ${formatBytes(progress.second)} · $percent%",
                style = OwlexType.Hint,
                color = if (state is State.Failed) OwlexColors.Error else OwlexColors.TextTertiary
            )
        }

        Spacer(Modifier.height(OwlexSpace.md))
        Row(horizontalArrangement = Arrangement.spacedBy(OwlexSpace.sm)) {
            when (state) {
                State.NotDownloaded -> PrimaryButton("Download", onDownload)
                is State.Downloading -> SecondaryButton("Pause", onPause, Modifier.weight(1f))
                is State.Paused, is State.Failed -> {
                    SecondaryButton("Delete", onDelete, Modifier.weight(1f))
                    PrimaryButton("Resume", onDownload, Modifier.weight(1f))
                }
                State.Downloaded -> {
                    SecondaryButton("Delete", onDelete, Modifier.weight(1f))
                    PrimaryButton("Export", onExport, Modifier.weight(1f))
                }
                is State.Exporting -> PrimaryButton("Exporting…", {}, enabled = false)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = OwlexType.Hint, color = OwlexColors.TextTertiary)
        Text(value, style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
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

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0)
    else -> String.format(Locale.US, "%.0f KB", bytes / 1_000.0)
}
