package com.owlex.ai.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import com.owlex.ai.AppLog
import com.owlex.ai.ui.components.PrimaryButton
import com.owlex.ai.ui.components.ScreenTopBar
import com.owlex.ai.ui.components.SecondaryButton
import com.owlex.ai.ui.components.edgeFade
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexRadius
import com.owlex.ai.ui.theme.OwlexSize
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "LogScreen"

/** A very long text makes the view slow, so only the end is drawn; copying takes it all. */
private const val SHOWN_CHARS = 200_000
private const val FALLBACK_CHARS = 400_000

/** Shows the whole log and copies all of it. */
@Composable
fun LogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var fullReport by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var reloads by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloads) {
        loading = true
        fullReport = withContext(Dispatchers.IO) { AppLog.buildReport(context) }
        loading = false
        scroll.scrollTo(scroll.maxValue)
    }
    // Keep the newest lines in view once the text has been laid out.
    LaunchedEffect(scroll.maxValue) { if (!loading) scroll.scrollTo(scroll.maxValue) }

    val shown = when {
        loading -> "Loading…"
        fullReport.length > SHOWN_CHARS ->
            "… (showing the last ${SHOWN_CHARS / 1000}k characters; \"Copy all\" copies everything)\n" +
                fullReport.takeLast(SHOWN_CHARS)
        else -> fullReport
    }

    fun copyAll() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val lines = fullReport.count { it == '\n' }
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("OwlexAi log", fullReport))
            Toast.makeText(context, "Copied $lines lines", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            // The clipboard has a size limit; the newest part is the one that matters.
            AppLog.w(TAG, "Full log was too large for the clipboard", e)
            clipboard.setPrimaryClip(ClipData.newPlainText("OwlexAi log", fullReport.takeLast(FALLBACK_CHARS)))
            Toast.makeText(context, "Too large: copied the last part", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(OwlexColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ScreenTopBar("Log", onBack)

        Row(
            Modifier.fillMaxWidth().padding(horizontal = OwlexSpace.md, vertical = OwlexSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(OwlexSpace.xs)
        ) {
            PrimaryButton("Copy all", onClick = { copyAll() }, modifier = Modifier.weight(1f), enabled = !loading)
            SecondaryButton("Refresh", onClick = { reloads++ }, modifier = Modifier.weight(1f))
            SecondaryButton(
                "Clear",
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { AppLog.clear() }
                        reloads++
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(OwlexSpace.xs))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = OwlexSpace.md, end = OwlexSpace.md, bottom = OwlexSpace.md)
                .clip(OwlexRadius.CardShape)
                .background(OwlexColors.Surface)
                .border(OwlexSize.Hairline, OwlexColors.Border, OwlexRadius.CardShape)
        ) {
            SelectionContainer(Modifier.edgeFade(OwlexSpace.md, OwlexSpace.md).verticalScroll(scroll)) {
                Text(
                    shown,
                    Modifier.padding(horizontal = OwlexSpace.sm, vertical = OwlexSpace.md),
                    style = OwlexType.Mono,
                    color = OwlexColors.TextPrimary
                )
            }
        }
    }
}
