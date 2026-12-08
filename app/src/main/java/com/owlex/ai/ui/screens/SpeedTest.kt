package com.owlex.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.owlex.ai.AppLog
import com.owlex.ai.llm.Chats
import com.owlex.ai.llm.LlmEngine
import com.owlex.ai.models.ModelCatalog
import com.owlex.ai.models.ModelDownloader
import com.owlex.ai.ui.components.Chip
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import com.owlex.ai.ui.theme.softShadow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Measures a downloaded model with a few thread counts and keeps the fastest for chat.
 * Shows which CPU engine llama.cpp picked and what the processor supports.
 */
@Composable
fun SpeedTest() {
    val scope = rememberCoroutineScope()
    val states by ModelDownloader.states.collectAsState()
    val downloaded = ModelCatalog.models.filter { states[it.id] == ModelDownloader.State.Downloaded }
    var chosenId by remember { mutableStateOf(Chats.modelId) }
    val model = downloaded.firstOrNull { it.id == chosenId } ?: downloaded.firstOrNull()
    val results = remember { mutableStateListOf<LlmEngine.BenchResult>() }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var engineInfo by remember { mutableStateOf<String?>(null) }
    var threadsInUse by remember { mutableStateOf(LlmEngine.threads) }

    LaunchedEffect(Unit) { engineInfo = runCatching { LlmEngine.systemInfo() }.getOrNull() }

    val cores = Runtime.getRuntime().availableProcessors()
    val candidates = remember {
        listOf(2, 4, LlmEngine.fastCores(), cores).filter { it in 1..cores }.distinct().sorted()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(OwlexRadius.CardShape, 6.dp)
            .clip(OwlexRadius.CardShape)
            .background(OwlexColors.Surface)
            .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
            .padding(OwlexSpace.lg)
    ) {
        engineInfo?.let { info ->
            Text("CPU engine", style = OwlexType.CardTitle, color = OwlexColors.TextPrimary)
            Text(describeEngine(info), style = OwlexType.Hint, color = OwlexColors.TextTertiary)
            Spacer(Modifier.height(OwlexSpace.md))
        }

        if (model == null) {
            Text("Download a model to test how fast it runs here.", style = OwlexType.Body, color = OwlexColors.TextSecondary)
            return@Column
        }

        Text(
            "Runs the model with ${candidates.joinToString(", ")} threads and keeps the fastest. " +
                "Now using $threadsInUse threads.",
            style = OwlexType.Hint,
            color = OwlexColors.TextTertiary
        )
        if (downloaded.size > 1) {
            Spacer(Modifier.height(OwlexSpace.sm))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
            ) {
                downloaded.forEach { m ->
                    Chip(m.name.substringBefore(" Instruct"), onClick = { if (!running) chosenId = m.id }, selected = m.id == model.id)
                }
            }
        }

        if (results.isNotEmpty()) {
            Spacer(Modifier.height(OwlexSpace.md))
            val best = if (running) null else results.maxBy { it.genPerSecond }
            Row(Modifier.fillMaxWidth()) {
                Cell("Threads", Modifier.weight(1f), header = true)
                Cell("Reading", Modifier.weight(1f), header = true)
                Cell("Writing", Modifier.weight(1f), header = true)
            }
            results.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Cell("${r.threads}", Modifier, bold = r == best)
                        if (r == best) {
                            Spacer(Modifier.width(OwlexSpace.xxs))
                            Icon(Iconsax.TickCircleBold, "Fastest", Modifier.size(14.dp), tint = OwlexColors.Success)
                        }
                    }
                    Cell(String.format(Locale.US, "%.1f t/s", r.promptPerSecond), Modifier.weight(1f), bold = r == best)
                    Cell(String.format(Locale.US, "%.1f t/s", r.genPerSecond), Modifier.weight(1f), bold = r == best)
                }
            }
            Text(
                "Reading: how fast it takes in your message. Writing: how fast it answers.",
                Modifier.padding(top = OwlexSpace.xs),
                style = OwlexType.Hint,
                color = OwlexColors.TextHint
            )
        }
        error?.let {
            Spacer(Modifier.height(OwlexSpace.sm))
            Text(it, style = OwlexType.Hint, color = OwlexColors.Error)
        }

        Spacer(Modifier.height(OwlexSpace.md))
        PrimaryButton(
            if (running) "Testing ${model.name.substringBefore(" Instruct")}…" else "Run speed test",
            onClick = {
                running = true
                error = null
                results.clear()
                scope.launch {
                    try {
                        LlmEngine.speedTest(model, candidates) { r -> scope.launch { results += r } }
                        threadsInUse = LlmEngine.threads
                    } catch (e: Exception) {
                        AppLog.e("SpeedTest", "Speed test failed", e)
                        error = "The test failed: ${e.message}"
                    } finally {
                        running = false
                    }
                }
            },
            enabled = !running
        )
    }
}

@Composable
private fun Cell(text: String, modifier: Modifier, header: Boolean = false, bold: Boolean = false) {
    Text(
        text,
        modifier,
        style = (if (header) OwlexType.Hint else OwlexType.Body).copy(
            fontWeight = if (bold || header) FontWeight.Bold else FontWeight.Normal
        ),
        color = if (header) OwlexColors.TextTertiary else OwlexColors.TextPrimary
    )
}

/** "armv9.2 build · NEON, DOTPROD, I8MM, …" from llama.cpp's system info. */
private fun describeEngine(info: String): String {
    val variant = Regex("""libggml-cpu-([\w.]+)\.so""").find(info)?.groupValues?.get(1)
        ?.removePrefix("android_")?.replace('_', ' ')
    val features = Regex("""(\w+) = 1""").findAll(info).map { it.groupValues[1] }
        .filter { it !in setOf("LLAMAFILE", "OPENMP", "REPACK") }.toList()
    return listOfNotNull(
        variant?.let { "Build for $it" },
        features.takeIf { it.isNotEmpty() }?.joinToString(", ")
    ).joinToString(" · ").ifEmpty { "Not loaded yet" }
}
