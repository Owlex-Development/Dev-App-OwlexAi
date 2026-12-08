package com.owlex.ai

import android.os.Bundle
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
import com.owlex.ai.ui.screens.ChatScreen
import com.owlex.ai.ui.screens.DesignSystemScreen
import com.owlex.ai.ui.screens.LogScreen
import com.owlex.ai.ui.theme.OwlexTheme
import com.owlex.ai.update.UpdateManager

/** Chat is home; Design System and Log are opened from its menu. */
private enum class Screen { Chat, DesignSystem, Log }

class MainActivity : ComponentActivity() {

    private var autoInstall by mutableStateOf(true)
    private var pendingPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        autoInstall = UpdateManager.autoInstall
        // Look for an update on every launch; it downloads in the background.
        if (savedInstanceState == null) UpdateManager.checkAndDownload()

        val versionName = AppLog.versionName(this)
        setContent {
            OwlexTheme {
                // A small back stack: Log can be opened from Chat or from Design System.
                var stack by rememberSaveable { mutableStateOf(listOf(Screen.Chat)) }
                val messages = remember { mutableStateListOf<ChatMessage>() }
                val updateState by UpdateManager.state.collectAsState()

                fun open(screen: Screen) { stack = stack + screen }
                fun back() { stack = stack.dropLast(1) }

                if (stack.size > 1) BackHandler { back() }

                when (stack.last()) {
                    Screen.Chat -> ChatScreen(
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
                        autoInstall = autoInstall,
                        onAutoInstallChange = {
                            autoInstall = it
                            UpdateManager.autoInstall = it
                        },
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

    override fun onResume() {
        super.onResume()
        // Back from "Install unknown apps" with the permission granted: carry on installing.
        if (pendingPermission && UpdateManager.canInstall()) {
            pendingPermission = false
            installUpdate()
        }
    }

    private fun installUpdate() {
        val permissionIntent = UpdateManager.install() ?: return
        AppLog.i("MainActivity", "Asking for the install-unknown-apps permission")
        pendingPermission = true
        startActivity(permissionIntent)
    }
}
