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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Keeps a copy of the logs in a GitHub repository: one folder per device, holding one file
 * per launch, for the last [AppLog.KEEP_SESSIONS] launches (older files are deleted).
 *
 * It uploads a minute after something new was logged and when the app goes to the
 * background. At start it also uploads the previous launch once more, so a crash at its
 * end is not lost. The token comes from the build ([BuildConfig.LOG_TOKEN], set from the
 * LOG_UPLOAD_TOKEN repository secret); without it, or when turned off in Settings,
 * uploading is off.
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
    private lateinit var folder: String
    private var uploadedRevision = -1L
    private var started = false

    val hasToken: Boolean get() = BuildConfig.LOG_TOKEN.isNotEmpty()

    /** Uploading needs a token in the build and the Settings switch on. */
    val enabled: Boolean get() = hasToken && Settings.logUpload(app)

    fun init(context: Context) {
        app = context.applicationContext
        folder = "logs/${deviceName()}-${deviceId()}"
        refresh()
    }

    /** Starts or stops uploading after the Settings switch changed. */
    fun refresh() {
        if (!hasToken) {
            _status.value = "Upload to GitHub is off: this build has no log token"
            return
        }
        if (!Settings.logUpload(app)) {
            _status.value = "Upload to GitHub is off in Settings"
            return
        }
        _status.value = "Not uploaded yet"
        if (started) {
            uploadNow()
            return
        }
        started = true
        scope.launch {
            lock.withLock {
                // The previous launch, as it ended (a crash may have been written after its
                // last upload), then remove what is beyond the kept launches.
                AppLog.sessions().getOrNull(1)?.let { put(pathOf(it), AppLog.report(app, it)) }
                runCatching { prune() }.onFailure { android.util.Log.w(TAG, "Could not remove old logs", it) }
            }
            while (true) {
                delay(INTERVAL_MS)
                if (enabled && AppLog.revision != uploadedRevision) uploadNow()
            }
        }
    }

    private fun pathOf(session: AppLog.Session) = "$folder/${session.name}"

    /** Uploads this launch's log now (in the background). */
    fun uploadNow() {
        if (!enabled) return
        val session = AppLog.current() ?: return
        scope.launch {
            lock.withLock {
                val revision = AppLog.revision
                val path = pathOf(session)
                if (put(path, AppLog.buildReport(app))) {
                    uploadedRevision = revision
                    val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                    _status.value = "Uploaded to GitHub at $time · $path"
                }
            }
        }
    }

    /**
     * Deletes this device's files that are not one of the kept launches, and the single
     * file per device that older versions wrote.
     */
    private fun prune() {
        val keep = AppLog.sessions().map { it.name }.toSet()
        val listing = open(api(folder), "GET")
        if (listing.responseCode == 200) {
            val files = JSONArray(listing.inputStream.bufferedReader().use { it.readText() })
            for (i in 0 until files.length()) {
                val entry = files.getJSONObject(i)
                val name = entry.getString("name")
                if (name !in keep) delete("$folder/$name", entry.getString("sha"))
            }
        }
        listOf("$folder.log", "$folder-last-crash.log").forEach { legacy ->
            currentSha(api(legacy))?.let { delete(legacy, it) }
        }
    }

    private fun api(path: String) = "https://api.github.com/repos/$REPO/contents/$path"

    private fun delete(path: String, sha: String) {
        runCatching {
            val body = JSONObject().put("message", "Remove old log").put("sha", sha)
            val connection = open(api(path), "DELETE").apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            android.util.Log.i(TAG, "Deleted $path: HTTP ${connection.responseCode}")
        }.onFailure { android.util.Log.w(TAG, "Could not delete $path", it) }
    }

    /** Creates or overwrites [filePath] in [REPO] through the GitHub contents API. */
    private fun put(filePath: String, text: String): Boolean = try {
        val api = api(filePath)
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
