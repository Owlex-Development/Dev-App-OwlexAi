package com.owlex.ai.models

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.owlex.ai.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads offline models into the app's own folder, with pause and resume.
 *
 * A download writes to `<name>.part`. Pausing cancels the transfer but keeps that file;
 * resuming asks the server only for the missing bytes (HTTP Range) and appends them.
 * When the last byte arrives the file is renamed to its final name.
 */
object ModelDownloader {
    private const val MAX_RETRIES = 8
    private const val TAG = "ModelDownloader"

    sealed interface State {
        object NotDownloaded : State
        data class Downloading(val bytes: Long, val total: Long) : State
        data class Paused(val bytes: Long, val total: Long) : State
        object Downloaded : State
        data class Exporting(val bytes: Long, val total: Long) : State
        data class Failed(val reason: String, val bytes: Long, val total: Long) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    private lateinit var dir: File

    fun init(context: Context) {
        // App-specific storage: no permission needed, removed with the app. External when
        // available, since models are large.
        dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "models").apply { mkdirs() }
        _states.value = ModelCatalog.models.associate { it.id to stateOnDisk(it) }
    }

    fun folder(): File = dir

    fun fileOf(model: OfflineModel) = File(dir, model.fileName)
    private fun partOf(model: OfflineModel) = File(dir, model.fileName + ".part")

    private fun stateOnDisk(model: OfflineModel): State = when {
        fileOf(model).exists() -> State.Downloaded
        partOf(model).exists() -> State.Paused(partOf(model).length(), model.sizeBytes)
        else -> State.NotDownloaded
    }

    private fun set(model: OfflineModel, state: State) = _states.update { it + (model.id to state) }

    /** Starts the download, or resumes it from where it stopped. */
    fun start(model: OfflineModel) {
        if (jobs[model.id]?.isActive == true) return
        jobs[model.id] = scope.launch {
            val part = partOf(model)
            // Phone networks drop long downloads now and then: resume on our own a few times.
            var attempt = 0
            while (true) {
                val error: Exception = try {
                    download(model, part)
                    break
                } catch (e: CancellationException) {
                    AppLog.i(TAG, "${model.id}: paused at ${part.length()} bytes")
                    set(model, State.Paused(part.length(), model.sizeBytes))
                    throw e
                } catch (e: Exception) {
                    e
                }
                attempt++
                if (attempt > MAX_RETRIES || error is IllegalStateException) {
                    AppLog.e(TAG, "${model.id}: download failed", error)
                    set(model, State.Failed(error.message ?: error.javaClass.simpleName, part.length(), model.sizeBytes))
                    break
                }
                val wait = 2_000L shl (attempt - 1).coerceAtMost(4)
                AppLog.w(TAG, "${model.id}: connection lost at ${part.length()} bytes (${error.javaClass.simpleName}); retry $attempt of $MAX_RETRIES in ${wait / 1000} s")
                set(model, State.Downloading(part.length(), model.sizeBytes))
                delay(wait)
            }
        }
    }

    /** One attempt: resumes from the part file; returns when the model is complete. */
    private suspend fun download(model: OfflineModel, part: File): Unit = coroutineScope {
            run {
                var have = if (part.exists()) part.length() else 0L
                AppLog.i(TAG, "${model.id}: ${if (have > 0) "resuming at $have bytes" else "starting"}")
                set(model, State.Downloading(have, model.sizeBytes))

                val connection = (URL(model.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    if (have > 0) setRequestProperty("Range", "bytes=$have-")
                }
                val code = connection.responseCode
                val append = when (code) {
                    HttpURLConnection.HTTP_PARTIAL -> true
                    HttpURLConnection.HTTP_OK -> {
                        // The server ignored the range: start over.
                        if (have > 0) AppLog.w(TAG, "${model.id}: server ignored the range, restarting")
                        have = 0
                        false
                    }
                    416 -> {
                        // Range past the end: the part file is already complete.
                        connection.disconnect()
                        finish(model, part)
                        return@coroutineScope
                    }
                    // A server hiccup is worth another try; a missing file is not.
                    in 500..599 -> throw java.io.IOException("HTTP $code")
                    else -> error("HTTP $code")
                }
                val length = connection.contentLengthLong
                val total = if (length > 0) (if (append) have + length else length) else model.sizeBytes

                connection.inputStream.use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var lastReport = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            have += n
                            // Report every ~1 MB, not on every read.
                            if (have - lastReport >= 1_000_000) {
                                lastReport = have
                                set(model, State.Downloading(have, total))
                            }
                        }
                    }
                }
                finish(model, part)
            }
    }

    private fun finish(model: OfflineModel, part: File) {
        if (!part.renameTo(fileOf(model))) error("Could not save ${model.fileName}")
        AppLog.i(TAG, "${model.id}: downloaded (${fileOf(model).length()} bytes)")
        set(model, State.Downloaded)
    }

    /** Stops the download and keeps what was received, so it can resume later. */
    fun pause(model: OfflineModel) {
        jobs[model.id]?.cancel()
    }

    /** Removes the model, finished or partial. */
    fun delete(model: OfflineModel) {
        jobs[model.id]?.cancel()
        scope.launch {
            jobs[model.id]?.join()
            fileOf(model).delete()
            partOf(model).delete()
            AppLog.i(TAG, "${model.id}: deleted")
            set(model, State.NotDownloaded)
        }
    }

    /**
     * Copies a downloaded model into a folder the user picked ([treeUri], from the system
     * folder picker). The model stays in the app as well.
     */
    fun export(model: OfflineModel, resolver: ContentResolver, treeUri: Uri, onDone: (Boolean) -> Unit) {
        if (jobs[model.id]?.isActive == true) return
        val source = fileOf(model)
        jobs[model.id] = scope.launch {
            try {
                val total = source.length()
                set(model, State.Exporting(0, total))
                val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
                val target = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", model.fileName)
                    ?: error("Could not create the file in that folder")
                resolver.openOutputStream(target)?.use { output ->
                    source.inputStream().use { input ->
                        val buffer = ByteArray(256 * 1024)
                        var copied = 0L
                        var lastReport = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            copied += n
                            if (copied - lastReport >= 4_000_000) {
                                lastReport = copied
                                set(model, State.Exporting(copied, total))
                            }
                        }
                    }
                } ?: error("Could not write to that folder")
                AppLog.i(TAG, "${model.id}: exported to $target")
                set(model, State.Downloaded)
                launch(Dispatchers.Main) { onDone(true) }
            } catch (e: Exception) {
                AppLog.e(TAG, "${model.id}: export failed", e)
                set(model, State.Downloaded)
                launch(Dispatchers.Main) { onDone(false) }
            }
        }
    }
}
