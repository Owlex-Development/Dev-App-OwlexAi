package com.owlex.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.owlex.ai.ui.screens.DesignSystemScreen
import com.owlex.ai.ui.screens.LogScreen
import com.owlex.ai.ui.theme.OwlexTheme
import com.owlex.ai.update.UpdateManager

class MainActivity : ComponentActivity() {

    private var autoInstall by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        autoInstall = UpdateManager.autoInstall
        // Look for an update on every launch; it downloads in the background.
        if (savedInstanceState == null) UpdateManager.checkAndDownload()

        val versionName = AppLog.versionName(this)
        setContent {
            OwlexTheme {
                var showLog by rememberSaveable { mutableStateOf(false) }
                val updateState by UpdateManager.state.collectAsState()

                if (showLog) {
                    BackHandler { showLog = false }
                    LogScreen(onBack = { showLog = false })
                } else {
                    DesignSystemScreen(
                        versionName = versionName,
                        updateState = updateState,
                        autoInstall = autoInstall,
                        onAutoInstallChange = {
                            autoInstall = it
                            UpdateManager.autoInstall = it
                        },
                        onCheckUpdates = { UpdateManager.checkAndDownload() },
                        onInstallUpdate = ::installUpdate,
                        onOpenLog = { showLog = true }
                    )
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

    private var pendingPermission = false

    private fun installUpdate() {
        val permissionIntent = UpdateManager.install() ?: return
        AppLog.i("MainActivity", "Asking for the install-unknown-apps permission")
        pendingPermission = true
        startActivity(permissionIntent)
    }
}
