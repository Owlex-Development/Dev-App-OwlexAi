package com.owlex.ai.linux

import android.content.Context
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.owlex.ai.AppLog
import com.owlex.ai.LogUploader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * The app's own Linux: an Alpine Linux root file system in the app's storage, run with
 * proot (shipped as libproot.so, see tools/fetch_proot.sh), so no root is needed.
 *
 * Install downloads the official Alpine "mini root filesystem" (a few MB) once. The shell
 * talks through pipes, not a real terminal: commands and their output work, full-screen
 * programs (vi, top) do not.
 */
object LinuxEnv {
    private const val TAG = "Linux"
    private const val MIRROR = "https://dl-cdn.alpinelinux.org/alpine"
    private const val RELEASES = "$MIRROR/latest-stable/releases/aarch64/latest-releases.yaml"
    /** Used when the list of releases cannot be read. */
    private const val FALLBACK = "$MIRROR/v3.21/releases/aarch64/alpine-minirootfs-3.21.3-aarch64.tar.gz"
    private const val MAX_OUTPUT = 64_000

    sealed interface State {
        object NotInstalled : State
        data class Installing(val step: String, val bytes: Long, val total: Long) : State
        data class Ready(val release: String) : State
        data class Failed(val reason: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.NotInstalled)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Everything the shell printed, newest last (escape codes removed). */
    var output by mutableStateOf("")
        private set
    var running by mutableStateOf(false)
        private set

    private lateinit var app: Context
    private var process: Process? = null
    private var stdin: OutputStream? = null

    private val base get() = File(app.filesDir, "linux")
    private val rootfs get() = File(base, "alpine")
    private val marker get() = File(base, "installed")

    fun init(context: Context) {
        app = context.applicationContext
        _state.value = if (marker.exists()) State.Ready(marker.readText().trim()) else State.NotInstalled
        AppLog.i(TAG, "Linux: ${if (marker.exists()) "installed (${marker.readText().trim()})" else "not installed"}")
    }

    /** Downloads and unpacks Alpine Linux, then starts the shell. */
    fun install() {
        if (_state.value is State.Installing) return
        AppLog.i(TAG, "Install requested")
        scope.launch {
            try {
                _state.value = State.Installing("Finding the latest Alpine Linux", 0, 0)
                val url = latestRootfs()
                val release = url.substringAfterLast('/').removePrefix("alpine-minirootfs-").removeSuffix("-aarch64.tar.gz")
                AppLog.i(TAG, "Installing Alpine $release from $url")

                val staging = File(base, "staging")
                staging.deleteRecursively()
                staging.mkdirs()
                download(url) { stream, total ->
                    var read = 0L
                    val counting = object : FilterInputStream(stream) {
                        override fun read(b: ByteArray, off: Int, len: Int): Int =
                            super.read(b, off, len).also { n ->
                                if (n > 0) {
                                    read += n
                                    _state.value = State.Installing("Downloading and unpacking Alpine $release", read, total)
                                }
                            }
                    }
                    unpack(GZIPInputStream(counting.buffered()), staging)
                }
                configure(staging)

                rootfs.deleteRecursively()
                if (!staging.renameTo(rootfs)) error("Could not move the files into place")
                marker.writeText(release)
                AppLog.i(TAG, "Alpine $release installed")
                _state.value = State.Ready(release)
                withContext(Dispatchers.Main) { start() }
            } catch (e: Exception) {
                AppLog.e(TAG, "Install failed", e)
                _state.value = State.Failed(e.message ?: e.javaClass.simpleName)
            } finally {
                // So the result is on GitHub right away, without waiting a minute.
                LogUploader.uploadNow()
            }
        }
    }

    /** Stops the shell and deletes the Linux files. */
    fun uninstall() {
        stop()
        scope.launch {
            marker.delete()
            base.deleteRecursively()
            output = ""
            _state.value = State.NotInstalled
            AppLog.i(TAG, "Linux removed")
        }
    }

    private fun latestRootfs(): String = runCatching {
        val text = (URL(RELEASES).openConnection() as HttpURLConnection).run {
            connectTimeout = 15_000
            readTimeout = 30_000
            inputStream.bufferedReader().use { it.readText() }
        }
        val file = Regex("""alpine-minirootfs-[0-9.]+-aarch64\.tar\.gz""").find(text)?.value
            ?: error("No mini root filesystem in the release list")
        "$MIRROR/latest-stable/releases/aarch64/$file"
    }.getOrElse {
        AppLog.w(TAG, "Could not read the latest release, using ${FALLBACK.substringAfterLast('/')}", it)
        FALLBACK
    }

    private fun download(url: String, use: (InputStream, Long) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
        }
        if (connection.responseCode != 200) error("Download failed: HTTP ${connection.responseCode}")
        connection.inputStream.use { use(it, connection.contentLengthLong) }
    }

    /** Writes the archive's files, folders and links under [target]. */
    private fun unpack(archive: InputStream, target: File) {
        val hardLinks = mutableListOf<Pair<File, File>>()
        val dirModes = mutableListOf<Pair<File, Int>>()
        TarReader(archive).forEach { entry, body ->
            // Never write outside the target folder.
            if (entry.path.startsWith("/") || entry.path.split('/').any { it == ".." }) return@forEach
            val file = File(target, entry.path)
            when (entry.type) {
                TarReader.Type.Directory -> {
                    file.mkdirs()
                    dirModes += file to entry.mode
                }
                TarReader.Type.File -> {
                    file.parentFile?.mkdirs()
                    file.delete()
                    file.outputStream().use { body.copyTo(it) }
                    Os.chmod(file.path, (entry.mode and 0x1FF) or 0x180) // keep rw for the owner
                }
                TarReader.Type.Symlink -> {
                    file.parentFile?.mkdirs()
                    file.delete()
                    Os.symlink(entry.linkTarget, file.path)
                }
                TarReader.Type.HardLink -> hardLinks += file to File(target, entry.linkTarget.removePrefix("./"))
                TarReader.Type.Other -> Unit // device files: proot binds the real /dev
            }
        }
        // Android does not allow hard links in app storage: copy instead.
        hardLinks.forEach { (link, source) ->
            if (source.isFile) {
                link.parentFile?.mkdirs()
                source.copyTo(link, overwrite = true)
                Os.chmod(link.path, (Os.stat(source.path).st_mode and 0x1FF) or 0x180)
            }
        }
        dirModes.forEach { (dir, mode) -> runCatching { Os.chmod(dir.path, (mode and 0x1FF) or 0x1C0) } }
    }

    /** Network names, and folders the shell expects. */
    private fun configure(root: File) {
        File(root, "etc").mkdirs()
        File(root, "etc/resolv.conf").apply { delete() }.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(root, "etc/hosts").apply { delete() }.writeText("127.0.0.1 localhost\n::1 localhost\n")
        listOf("root", "tmp", "dev/shm").forEach { File(root, it).mkdirs() }
        File(root, "etc/profile.d").mkdirs()
        File(root, "etc/profile.d/owlex.sh").writeText(
            "export PS1='\\w # '\n" +
                "echo 'Welcome to Alpine Linux in OwlexAi. Install programs with: apk add <name>'\n"
        )
    }

    /** Starts the shell, unless it is already running. */
    fun start() {
        if (running || _state.value !is State.Ready) return
        AppLog.i(TAG, "Starting the shell")
        val libs = app.applicationInfo.nativeLibraryDir
        val tmp = File(app.cacheDir, "proot").apply { mkdirs() }
        val command = listOf(
            "$libs/libproot.so",
            "--kill-on-exit",
            "--link2symlink",
            "-0",
            "-r", rootfs.path,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "${rootfs.path}/tmp:/dev/shm",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root",
            "USER=root",
            "TERM=dumb",
            "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "/bin/sh", "-l", "-i"
        )
        try {
            val started = ProcessBuilder(command)
                .redirectErrorStream(true)
                .also {
                    it.environment().apply {
                        put("PROOT_LOADER", "$libs/libproot-loader.so")
                        put("PROOT_TMP_DIR", tmp.path)
                        put("LD_LIBRARY_PATH", libs)
                    }
                }
                .start()
            process = started
            stdin = started.outputStream
            running = true
            AppLog.i(TAG, "Shell started")
            scope.launch { readOutput(started) }
        } catch (e: Exception) {
            AppLog.e(TAG, "Could not start the shell", e)
            append("Could not start Linux: ${e.message}\n")
        }
    }

    private suspend fun readOutput(shell: Process) {
        val buffer = ByteArray(8192)
        val input = shell.inputStream
        while (true) {
            val n = runCatching { input.read(buffer) }.getOrDefault(-1)
            if (n < 0) break
            val text = clean(String(buffer, 0, n, Charsets.UTF_8))
            withContext(Dispatchers.Main) { append(text) }
        }
        val code = runCatching { shell.waitFor() }.getOrDefault(-1)
        AppLog.i(TAG, "Shell exited with $code")
        withContext(Dispatchers.Main) {
            if (process === shell) {
                running = false
                process = null
                stdin = null
                append("\n[Linux stopped (exit code $code). Tap restart to start it again.]\n")
            }
        }
    }

    /** Sends [line] to the shell, as if typed and followed by Enter. */
    fun send(line: String) {
        val out = stdin ?: return
        append(line + "\n")
        scope.launch {
            runCatching {
                out.write((line + "\n").toByteArray())
                out.flush()
            }.onFailure { AppLog.w(TAG, "Could not write to the shell", it) }
        }
    }

    fun stop() {
        val shell = process ?: return
        process = null
        stdin = null
        running = false
        shell.destroy()
        AppLog.i(TAG, "Shell stopped")
    }

    fun restart() {
        stop()
        output = ""
        start()
    }

    fun clear() {
        output = ""
    }

    private fun append(text: String) {
        val all = output + text
        output = if (all.length > MAX_OUTPUT) all.takeLast(MAX_OUTPUT) else all
    }

    private val escapes = Regex("""\u001B\[[0-?]*[ -/]*[@-~]|\u001B\][^\u0007\u001B]*(\u0007|\u001B\\)|\u001B[()][A-Za-z0-9]|\u001B[=>]""")

    /** Drops terminal colour and cursor codes, which a plain text view cannot show. */
    internal fun clean(text: String): String = text.replace(escapes, "").replace("\r\n", "\n").replace("\r", "")
}
