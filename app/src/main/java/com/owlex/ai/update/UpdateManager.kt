package com.owlex.ai.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.owlex.ai.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app updates from GitHub releases.
 *
 * The update is always downloaded in the background. Then:
 * - when Android allows it (12+, and this app installed its current version itself), and
 *   auto-install is on, it is installed silently and the app restarts on the new version;
 * - otherwise it waits in [State.Ready] until the user taps Install, which shows the
 *   system confirmation dialog.
 *
 * The very first update of a sideloaded copy always needs that confirmation: Android only
 * lets an app update itself silently once it is its own "installer of record", which it
 * becomes after installing one update through this class.
 */
object UpdateManager {
    private const val TAG = "UpdateManager"
    private const val PREFS = "updates"
    private const val KEY_AUTO_INSTALL = "auto_install"
    private const val UPDATES_DIR = "updates"

    sealed interface State {
        object Idle : State
        object Checking : State
        object UpToDate : State
        data class Downloading(val version: String, val progress: Int) : State
        data class Ready(val info: UpdateChecker.UpdateInfo, val file: File) : State
        data class Installing(val version: String) : State
        data class Failed(val reason: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private lateinit var app: Context
    private var job: Job? = null
    private var lastReady: State.Ready? = null

    fun init(context: Context) {
        app = context.applicationContext
        // APKs of the version now installed (or older) are no longer needed.
        val current = UpdateChecker.currentVersionName(app)
        updatesDir().listFiles()?.forEach { file ->
            val version = file.name.removePrefix("owlexai-").substringBefore(".apk").removeSuffix(".part")
            if (UpdateChecker.compareVersions(version, current) <= 0 || file.name.endsWith(".part")) file.delete()
        }
    }

    var autoInstall: Boolean
        get() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_INSTALL, true)
        set(value) = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_AUTO_INSTALL, value).apply()

    /** Whether "Install unknown apps" is granted to this app. */
    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    /** Whether Android will install our update without showing a dialog. */
    fun canInstallSilently(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !canInstall()) return false
        val installer = runCatching {
            app.packageManager.getInstallSourceInfo(app.packageName).installingPackageName
        }.getOrNull()
        return installer == app.packageName
    }

    /** Checks GitHub and, when there is a newer version, downloads it. Safe to call often. */
    fun checkAndDownload() {
        if (job?.isActive == true) return
        if (_state.value is State.Installing) return
        job = scope.launch {
            _state.value = State.Checking
            when (val result = UpdateChecker.check(app)) {
                is UpdateChecker.CheckResult.UpToDate -> _state.value = State.UpToDate
                is UpdateChecker.CheckResult.Failed -> _state.value = State.Failed(result.reason)
                is UpdateChecker.CheckResult.Available -> download(result.info)
            }
        }
    }

    private fun download(info: UpdateChecker.UpdateInfo) {
        val target = File(updatesDir(), "owlexai-${info.versionName}.apk")
        try {
            if (target.exists() && (info.sizeBytes <= 0 || target.length() == info.sizeBytes)) {
                AppLog.d(TAG, "Update ${info.versionName} was already downloaded")
            } else {
                val part = File(target.path + ".part")
                AppLog.i(TAG, "Downloading ${info.versionName} from ${info.downloadUrl}")
                _state.value = State.Downloading(info.versionName, 0)
                val connection = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30_000
                    readTimeout = 30_000
                }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read = 0L
                        var lastProgress = -1
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            val progress = if (total > 0) (read * 100 / total).toInt() else 0
                            if (progress != lastProgress) {
                                lastProgress = progress
                                _state.value = State.Downloading(info.versionName, progress)
                            }
                        }
                    }
                }
                if (!part.renameTo(target)) error("Could not save the downloaded file")
                AppLog.i(TAG, "Downloaded ${target.length() / 1024} KB")
            }
            _state.value = State.Ready(info, target)
            if (autoInstall && canInstallSilently()) {
                AppLog.i(TAG, "Installing ${info.versionName} silently")
                install()
            } else {
                AppLog.i(TAG, "Update ${info.versionName} is ready; waiting for the user")
            }
        } catch (e: Exception) {
            AppLog.e(TAG, "Download failed", e)
            _state.value = State.Failed("Download failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Installs the downloaded update. Returns an intent the caller must start when the user
     * first has to allow "Install unknown apps" for this app; null when installation started.
     */
    fun install(): Intent? {
        val ready = _state.value as? State.Ready ?: return null
        lastReady = ready
        if (!canInstall()) {
            return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        _state.value = State.Installing(ready.info.versionName)
        scope.launch {
            try {
                commit(ready.file)
            } catch (e: Exception) {
                AppLog.e(TAG, "Install failed to start", e)
                _state.value = State.Failed("Install failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        return null
    }

    private fun commit(apk: File) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val callback = PendingIntent.getBroadcast(
                app,
                sessionId,
                Intent(app, InstallResultReceiver::class.java),
                // Mutable: the installer adds the status extras to this intent.
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            AppLog.d(TAG, "Committing install session $sessionId")
            session.commit(callback.intentSender)
        }
    }

    /** Called by [InstallResultReceiver] with what the system installer reported. */
    internal fun onInstallResult(status: Int, message: String?) {
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Unit // The confirmation dialog is up.
            PackageInstaller.STATUS_SUCCESS -> AppLog.i(TAG, "Update installed")
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppLog.w(TAG, "The user cancelled the update")
                restoreReady()
            }
            else -> {
                AppLog.e(TAG, "Install failed: status $status, $message")
                _state.value = State.Failed("Install failed: ${message ?: "status $status"}")
            }
        }
    }

    /** Puts a cancelled install back in Ready, so the Install button is offered again. */
    private fun restoreReady() {
        val ready = lastReady
        _state.value = if (ready != null && ready.file.exists()) ready else State.Idle
    }

    private fun updatesDir(): File = File(app.filesDir, UPDATES_DIR).apply { mkdirs() }
}
