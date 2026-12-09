package com.owlex.ai

import androidx.compose.runtime.remember
import com.owlex.ai.ui.screens.ProjectScreen
import com.owlex.ai.linux.LinuxEnv
import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import com.owlex.ai.ui.screens.DesignSystemScreen
import com.owlex.ai.ui.screens.LogScreen
import com.owlex.ai.ui.screens.MainScreen
import com.owlex.ai.ui.screens.ModelsHelpScreen
import com.owlex.ai.ui.screens.ModelsScreen
import com.owlex.ai.ui.screens.SideChatScreen
import com.owlex.ai.ui.screens.SettingsScreen
import com.owlex.ai.ui.screens.TerminalScreen
import com.owlex.ai.ui.screens.LinuxScreen
import com.owlex.ai.ui.theme.OwlexTheme
import com.owlex.ai.ui.theme.ThemeMode
import com.owlex.ai.update.UpdateManager

/** Main holds Home, Chat and Apps; the other screens open from its menu and buttons. */
private enum class Screen { Main, Settings, Models, ModelsHelp, SideChat, DesignSystem, Log, Terminal, Linux, Project }

class MainActivity : ComponentActivity() {

    private var themeMode by mutableStateOf(ThemeMode.System)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeMode = Settings.themeMode(this)
        // Look for an update on every launch; it downloads in the background.
        if (savedInstanceState == null) UpdateManager.checkAndDownload()

        val versionName = AppLog.versionName(this)
        setContent {
            val dark = when (themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Status and navigation bar icons follow the app's theme, not the system's:
            // black on the light pages, white on the dark ones.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                // No grey scrim behind the 3-button navigation bar.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
                onDispose {}
            }

            OwlexTheme(dark) {
                // A small back stack: Log opens from Main, Settings or Design System.
                var stack by rememberSaveable { mutableStateOf(listOf(Screen.Main)) }
                val updateState by UpdateManager.state.collectAsState()
                // The project open on the Project screen, and the Linux the Terminal opens in
                // (a project's own, or null for the Linux in use).
                var projectId by rememberSaveable { mutableStateOf<String?>(null) }
                var terminalEnv by remember { mutableStateOf<LinuxEnv.Env?>(null) }

                // Keeps each screen's state (the tab you were on, scroll positions) while
                // another screen is on top, so back returns to exactly where you were.
                val saved = rememberSaveableStateHolder()

                fun open(screen: Screen) { stack = stack + screen }
                fun back() {
                    saved.removeState(stack.last().name)
                    stack = stack.dropLast(1)
                }

                if (stack.size > 1) BackHandler { back() }

                saved.SaveableStateProvider(stack.last().name) {
                    when (stack.last()) {
                        Screen.Main -> MainScreen(
                            updateState = updateState,
                            onInstallUpdate = ::installUpdate,
                            onOpenSettings = { open(Screen.Settings) },
                            onOpenLog = { open(Screen.Log) },
                            onCheckUpdates = { UpdateManager.checkAndDownload() },
                            onOpenApp = { id ->
                                when (id) {
                                    "models" -> open(Screen.Models)
                                    "sidechat" -> open(Screen.SideChat)
                                    "terminal" -> { terminalEnv = null; open(Screen.Terminal) }
                                    "linux" -> open(Screen.Linux)
                                    else -> Toast.makeText(this, "Coming soon", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenModelsHelp = { open(Screen.ModelsHelp) },
                            onOpenProject = { id -> projectId = id; open(Screen.Project) }
                        )
                        Screen.Project -> ProjectScreen(
                            projectId = projectId.orEmpty(),
                            onBack = ::back,
                            onOpenTerminal = { env -> terminalEnv = env; open(Screen.Terminal) },
                            onManageModels = { open(Screen.Models) }
                        )
                        Screen.Models -> ModelsScreen(onBack = ::back, onHelp = { open(Screen.ModelsHelp) })
                        Screen.ModelsHelp -> ModelsHelpScreen(onBack = ::back)
                        Screen.SideChat -> SideChatScreen(onBack = ::back, onManageModels = { open(Screen.Models) })
                        Screen.Settings -> SettingsScreen(
                            themeMode = themeMode,
                            onThemeModeChange = {
                                themeMode = it
                                Settings.setThemeMode(this, it)
                            },
                            versionName = versionName,
                            updateState = updateState,
                            onCheckUpdates = { UpdateManager.checkAndDownload() },
                            onInstallUpdate = ::installUpdate,
                            onOpenLog = { open(Screen.Log) },
                            onOpenDesignSystem = { open(Screen.DesignSystem) },
                            onBack = ::back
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
                        Screen.Terminal -> TerminalScreen(onBack = ::back, onOpenLinux = { open(Screen.Linux) }, env = terminalEnv)
                        Screen.Linux -> LinuxScreen(onBack = ::back, onOpenTerminal = { terminalEnv = null; open(Screen.Terminal) })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: make sure GitHub has the latest log.
        LogUploader.uploadNow()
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
