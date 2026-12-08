package com.owlex.ai

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.owlex.ai.ui.screens.ChatMessage
import com.owlex.ai.ui.screens.MainScreen
import com.owlex.ai.ui.screens.DesignSystemScreen
import com.owlex.ai.ui.screens.LogScreen
import com.owlex.ai.ui.theme.OwlexTheme
import com.owlex.ai.update.UpdateManager

/** Main holds Home, Chat and Apps; Design System and Log open from its menu. */
private enum class Screen { Main, DesignSystem, Log }

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Look for an update on every launch; it downloads in the background.
        if (savedInstanceState == null) UpdateManager.checkAndDownload()

        val versionName = AppLog.versionName(this)
        setContent {
            OwlexTheme {
                // A small back stack: Log can be opened from Main or from Design System.
                var stack by rememberSaveable { mutableStateOf(listOf(Screen.Main)) }
                val messages = remember { mutableStateListOf<ChatMessage>() }
                val updateState by UpdateManager.state.collectAsState()

                fun open(screen: Screen) { stack = stack + screen }
                fun back() { stack = stack.dropLast(1) }

                if (stack.size > 1) BackHandler { back() }

                when (stack.last()) {
                    Screen.Main -> MainScreen(
                        messages = messages,
                        updateState = updateState,
                        onInstallUpdate = ::installUpdate,
                        onOpenDesignSystem = { open(Screen.DesignSystem) },
                        onOpenLog = { open(Screen.Log) },
                        onCheckUpdates = { UpdateManager.checkAndDownload() }
                    )
                    Screen.DesignSystem -> DesignSystemScreen(
                        versionName = versionName,
                        updateState = updateState,
                        onCheckUpdates = { UpdateManager.checkAndDownload() },
                        onInstallUpdate = ::installUpdate,
                        onOpenLog = { open(Screen.Log) },
                        onBack = ::back
                    )
                    Screen.Log -> LogScreen(onBack = ::back)
                }
            }
        }
    }

    /** Opens the downloaded update in an external installer app. */
    private fun installUpdate() {
        val intent = UpdateManager.installIntent() ?: return
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            AppLog.e("MainActivity", "No app can install APKs", e)
            Toast.makeText(this, "No installer app found", Toast.LENGTH_LONG).show()
        }
    }
}
