package com.owlex.ai

import android.content.Context
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Keeps a copy of the log in a GitHub repository: one file per device, overwritten with
 * the current session's log (every launch starts a fresh one, see [AppLog.init]).
 *
 * It uploads a minute after something new was logged and when the app goes to the
 * background. The token comes from the build ([BuildConfig.LOG_TOKEN], set from the
 * LOG_UPLOAD_TOKEN repository secret); without it, uploading is off.
 *
 * The token ends up inside the APK, so it must only be able to write to the logs
 * repository, never to the app's own.
 */
object LogUploader {
    private const val TAG = "LogUploader"
    const val REPO = "Owlex-Development/Dev-App-OwlexAi-Logs"
    private const val INTERVAL_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _status = MutableStateFlow("Not uploaded yet")
    val status: StateFlow<String> = _status.asStateFlow()

    private lateinit var app: Context
    private lateinit var path: String
    private var uploadedRevision = -1L

    val enabled: Boolean get() = BuildConfig.LOG_TOKEN.isNotEmpty()

    fun init(context: Context) {
        app = context.applicationContext
        path = "logs/${deviceName()}-${deviceId()}.log"
        if (!enabled) {
            _status.value = "Upload to GitHub is off: this build has no log token"
            return
        }
        scope.launch {
            // A crash from the last session: upload it once, next to the live log.
            val crash = File(app.filesDir, AppLog.CRASH_FILE)
            if (crash.exists()) {
                if (put(path.removeSuffix(".log") + "-last-crash.log", crash.readText())) crash.delete()
            }
            while (true) {
                delay(INTERVAL_MS)
                if (AppLog.revision != uploadedRevision) uploadNow()
            }
        }
    }

    /** Uploads the current log now (in the background). */
    fun uploadNow() {
        if (!enabled) return
        scope.launch {
            lock.withLock {
                val revision = AppLog.revision
                if (put(path, AppLog.buildReport(app))) {
                    uploadedRevision = revision
                    val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                    _status.value = "Uploaded to GitHub at $time · $path"
                }
            }
        }
    }

    /** Creates or overwrites [filePath] in [REPO] through the GitHub contents API. */
    private fun put(filePath: String, text: String): Boolean = try {
        val api = "https://api.github.com/repos/$REPO/contents/$filePath"
        val body = JSONObject()
            .put("message", "Log from ${Build.MANUFACTURER} ${Build.MODEL}")
            .put("content", Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
        currentSha(api)?.let { body.put("sha", it) }

        val connection = open(api, "PUT").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val code = connection.responseCode
        if (code == 200 || code == 201) {
            true
        } else {
            val error = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty().take(200)
            // Logged to logcat only: writing it to the app log would trigger another upload.
            android.util.Log.w(TAG, "Upload failed: HTTP $code $error")
            _status.value = "Upload failed: HTTP $code"
            false
        }
    } catch (e: Exception) {
        android.util.Log.w(TAG, "Upload failed", e)
        _status.value = "Upload failed: ${e.message ?: e.javaClass.simpleName}"
        false
    }

    /** The file's current blob sha, needed to overwrite it; null when it does not exist yet. */
    private fun currentSha(api: String): String? {
        val connection = open(api, "GET")
        if (connection.responseCode != 200) return null
        return JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optString("sha", null)
    }

    private fun open(url: String, method: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("Authorization", "Bearer ${BuildConfig.LOG_TOKEN}")
        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
    }

    private fun deviceName(): String =
        "${Build.MANUFACTURER}-${Build.MODEL}".replace(Regex("[^A-Za-z0-9._-]"), "_")

    /** A random id kept for this install, so two phones of the same model get two files. */
    private fun deviceId(): String {
        val prefs = app.getSharedPreferences("log_upload", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().take(8).also {
            prefs.edit().putString("id", it).apply()
        }
    }
}
