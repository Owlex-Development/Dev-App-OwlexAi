package com.owlex.ai.linux

import android.content.Context
import android.system.Os
import android.system.OsConstants
import com.owlex.ai.AppLog
import com.owlex.ai.LogUploader
import com.owlex.ai.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * The app's Linux distributions: each one is an official container image unpacked into
 * the app's storage and run with proot (shipped as libproot.so, see tools/fetch_proot.sh),
 * so no root is needed. Used by the Terminal and, when allowed, by the chat model.
 */
object LinuxEnv {
    private const val TAG = "Linux"

    sealed interface State {
        object NotInstalled : State
        data class Installing(val step: String, val bytes: Long, val total: Long) : State
        object Installed : State
        data class Failed(val reason: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    /** The distribution the Terminal opens and the chat model uses. */
    private val _selected = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = _selected.asStateFlow()

    private lateinit var app: Context

    private val base get() = File(app.filesDir, "linux")
    private fun dirOf(d: Distro) = File(base, d.id)
    fun rootfsOf(d: Distro) = File(dirOf(d), "rootfs")
    private fun markerOf(d: Distro) = File(dirOf(d), "installed")

    fun init(context: Context) {
        app = context.applicationContext
        migrateOldAlpine()
        _states.value = Distros.all.associate { it.id to if (markerOf(it).exists()) State.Installed else State.NotInstalled }
        val saved = Settings.linuxDistro(app)
        _selected.value = saved?.takeIf { isInstalled(it) } ?: installed().firstOrNull()?.id
        AppLog.i(TAG, "Installed: ${installed().joinToString { it.id }.ifEmpty { "none" }}; selected: ${_selected.value}")
    }

    /** Version 1.0.16 kept one Alpine in linux/alpine with linux/installed. */
    private fun migrateOldAlpine() {
        val oldMarker = File(base, "installed")
        if (!oldMarker.exists()) return
        val old = File(base, "alpine")
        val moved = File(base, "alpine-old")
        if (old.renameTo(moved) && File(base, "alpine").mkdirs() && moved.renameTo(File(base, "alpine/rootfs"))) {
            File(base, "alpine/installed").writeText("alpine")
            AppLog.i(TAG, "Moved the existing Alpine to the new layout")
        }
        oldMarker.delete()
    }

    fun isInstalled(id: String) = Distros.byId(id)?.let { markerOf(it).exists() } == true

    fun installed(): List<Distro> = Distros.all.filter { markerOf(it).exists() }

    fun selectedDistro(): Distro? = Distros.byId(_selected.value)?.takeIf { isInstalled(it.id) }

    /** The Linux the chat model may use: the selected one, when allowed in the Linux app. */
    fun modelDistro(): Distro? = if (::app.isInitialized && Settings.linuxForModel(app)) selectedDistro() else null

    fun select(id: String) {
        _selected.value = id
        Settings.setLinuxDistro(app, id)
        AppLog.i(TAG, "Selected $id")
    }

    private fun set(d: Distro, state: State) = _states.update { it + (d.id to state) }

    /** Downloads [d]'s image from Docker Hub and unpacks it. */
    fun install(d: Distro) {
        if (_states.value[d.id] is State.Installing) return
        AppLog.i(TAG, "Install requested: ${d.id} (${d.image}:${d.tag})")
        scope.launch {
            try {
                set(d, State.Installing("Finding ${d.name}", 0, 0))
                val (token, layers) = DockerPull.layers(d.image, d.tag)
                AppLog.i(TAG, "${d.id}: ${layers.size} layer(s), ${layers.sumOf { it.size } / 1_000_000} MB")
                val staging = File(dirOf(d), "staging").apply { deleteRecursively(); mkdirs() }
                val total = layers.sumOf { it.size }
                var done = 0L
                layers.forEach { layer ->
                    if (!layer.mediaType.contains("gzip") && !layer.mediaType.endsWith("tar")) {
                        error("Unsupported layer format: ${layer.mediaType}")
                    }
                    DockerPull.open(d.image, token, layer).use { raw ->
                        val counting = object : FilterInputStream(raw.buffered()) {
                            override fun read(b: ByteArray, off: Int, len: Int): Int =
                                super.read(b, off, len).also { n ->
                                    if (n > 0) {
                                        done += n
                                        set(d, State.Installing("Downloading and unpacking ${d.name}", done, total))
                                    }
                                }
                        }
                        val stream = if (layer.mediaType.contains("gzip")) GZIPInputStream(counting, 65536) else counting
                        unpack(stream, staging)
                    }
                }
                configure(staging)
                val rootfs = rootfsOf(d)
                rootfs.deleteRecursively()
                if (!staging.renameTo(rootfs)) error("Could not move the files into place")
                markerOf(d).writeText(d.id)
                set(d, State.Installed)
                if (_selected.value == null) select(d.id)
                AppLog.i(TAG, "${d.id} installed")
            } catch (e: Exception) {
                AppLog.e(TAG, "${d.id}: install failed", e)
                set(d, State.Failed(e.message ?: e.javaClass.simpleName))
            } finally {
                LogUploader.uploadNow()
            }
        }
    }

    fun uninstall(d: Distro) {
        // Sessions live on the main thread's list; their shells must end before the files go.
        TerminalSessions.closeAll(d.id)
        scope.launch {
            markerOf(d).delete()
            dirOf(d).deleteRecursively()
            set(d, State.NotInstalled)
            if (_selected.value == d.id) {
                _selected.value = installed().firstOrNull()?.id
                Settings.setLinuxDistro(app, _selected.value)
            }
            AppLog.i(TAG, "${d.id} removed")
        }
    }

    // -----------------------------------------------------------------------------------
    // Unpacking
    // -----------------------------------------------------------------------------------

    /**
     * The file for [path] inside [root], following links the way the distro would see
     * them: an absolute link points inside [root], never at the phone's own folders.
     */
    private fun resolve(root: File, path: String, followLast: Boolean, depth: Int = 0): File {
        if (depth > 40) error("Too many links at $path")
        val parts = path.split('/').filter { it.isNotEmpty() && it != "." }
        var current = ""
        parts.forEachIndexed { i, part ->
            if (part == "..") {
                current = current.substringBeforeLast('/', "")
                return@forEachIndexed
            }
            val candidate = if (current.isEmpty()) part else "$current/$part"
            val file = File(root, candidate)
            val isLast = i == parts.lastIndex
            val link = if (!isLast || followLast) readLink(file) else null
            current = if (link == null) {
                candidate
            } else {
                val target = if (link.startsWith("/")) link else "${current}/$link"
                resolve(root, target, followLast = true, depth = depth + 1).relativeTo(root).path
            }
        }
        return if (current.isEmpty()) root else File(root, current)
    }

    private fun readLink(file: File): String? = runCatching {
        if (OsConstants.S_ISLNK(Os.lstat(file.path).st_mode)) Os.readlink(file.path) else null
    }.getOrNull()

    /** Writes a layer's files, folders and links under [target], applying deletions. */
    private fun unpack(archive: InputStream, target: File) {
        val hardLinks = mutableListOf<Pair<File, String>>()
        val dirModes = mutableListOf<Pair<File, Int>>()
        TarReader(archive).forEach { entry, body ->
            if (entry.path.split('/').any { it == ".." }) return@forEach
            val name = entry.path.substringAfterLast('/')
            val parentPath = entry.path.substringBeforeLast('/', "")
            // Layer deletions (whiteouts): ".wh.name" removes name, ".wh..wh..opq" empties the folder.
            if (name.startsWith(".wh.")) {
                val parent = resolve(target, parentPath, followLast = true)
                if (name == ".wh..wh..opq") parent.listFiles()?.forEach { it.deleteRecursively() }
                else File(parent, name.removePrefix(".wh.")).let { gone -> deleteAny(gone) }
                return@forEach
            }
            val parent = resolve(target, parentPath, followLast = true).apply { mkdirs() }
            val file = File(parent, name)
            when (entry.type) {
                TarReader.Type.Directory -> {
                    if (readLink(file) == null) {
                        file.mkdirs()
                        dirModes += file to entry.mode
                    }
                }
                TarReader.Type.File -> {
                    deleteAny(file)
                    file.outputStream().use { body.copyTo(it) }
                    Os.chmod(file.path, (entry.mode and 0x1FF) or 0x180) // keep rw for the owner
                }
                TarReader.Type.Symlink -> {
                    deleteAny(file)
                    Os.symlink(entry.linkTarget, file.path)
                }
                TarReader.Type.HardLink -> hardLinks += file to entry.linkTarget
                TarReader.Type.Other -> Unit // device files: proot binds the real /dev
            }
        }
        // Android does not allow hard links in app storage: copy instead.
        hardLinks.forEach { (link, sourcePath) ->
            val source = resolve(target, sourcePath, followLast = false)
            if (source.isFile && readLink(source) == null) {
                deleteAny(link)
                source.copyTo(link, overwrite = true)
                Os.chmod(link.path, (Os.stat(source.path).st_mode and 0x1FF) or 0x180)
            }
        }
        dirModes.forEach { (dir, mode) -> runCatching { Os.chmod(dir.path, (mode and 0x1FF) or 0x1C0) } }
    }

    /** Deletes a file, a link (not what it points to) or a folder. */
    private fun deleteAny(file: File) {
        if (readLink(file) != null) file.delete() else if (file.isDirectory) file.deleteRecursively() else file.delete()
    }

    /** Network names, folders the shells expect, and fixes for running under proot. */
    private fun configure(root: File) {
        fun write(path: String, text: String) {
            val file = File(resolve(root, path.substringBeforeLast('/'), followLast = true).apply { mkdirs() }, path.substringAfterLast('/'))
            deleteAny(file)
            file.writeText(text)
        }
        write("etc/resolv.conf", "nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        write("etc/hosts", "127.0.0.1 localhost\n::1 localhost\n")
        listOf("root", "tmp", "dev/shm").forEach { resolve(root, it, followLast = true).mkdirs() }
        // apt drops to the "_apt" user to download; under proot that fails, so stay root.
        if (resolve(root, "etc/apt", followLast = true).isDirectory) {
            write("etc/apt/apt.conf.d/99owlexai", "APT::Sandbox::User \"root\";\n")
        }
        write(
            "etc/profile.d/owlexai.sh",
            "[ \"\$(id -u)\" = 0 ] && PS1='\\[\\e[1;32m\\]\\u@owlexai\\[\\e[0m\\]:\\[\\e[1;34m\\]\\w\\[\\e[0m\\]# '\n" +
                "export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin\n"
        )
        // Android hides some /proc files from apps; tools like top and ps need them.
        write("proc-fake/loadavg", "0.12 0.07 0.02 2/165 765\n")
        write("proc-fake/uptime", "124.08 932.80\n")
        write("proc-fake/stat", "cpu  1957 0 2877 93280 262 342 254 87 0 0\nintr 0\nctxt 140223\nbtime 1680020856\nprocesses 772\nprocs_running 2\nprocs_blocked 0\n")
        write("proc-fake/vmstat", "nr_free_pages 1743136\nnr_zone_inactive_anon 179281\nnr_zone_active_anon 7183\n")
    }

    // -----------------------------------------------------------------------------------
    // Running
    // -----------------------------------------------------------------------------------

    /** The shell to start in [d]: bash when it has one. */
    fun shellOf(d: Distro): String =
        if (resolve(rootfsOf(d), "bin/bash", followLast = true).isFile) "/bin/bash" else "/bin/sh"

    val libDir: String get() = app.applicationInfo.nativeLibraryDir

    /** Environment of the proot process itself (not of the programs inside). */
    fun hostEnv(): Map<String, String> {
        val tmp = File(app.cacheDir, "proot").apply { mkdirs() }
        return mapOf(
            "PROOT_LOADER" to "$libDir/libproot-loader.so",
            "PROOT_TMP_DIR" to tmp.path,
            "LD_LIBRARY_PATH" to libDir,
            "HOME" to app.filesDir.path,
            "TMPDIR" to tmp.path
        )
    }

    /** proot's arguments to run [command] (argv) inside [d], as root, in /root. */
    fun prootArgs(d: Distro, command: List<String>, term: String = "xterm-256color"): List<String> {
        val rootfs = rootfsOf(d).path
        val binds = mutableListOf("/dev", "/proc", "/sys", "/proc/self/fd:/dev/fd", "$rootfs/tmp:/dev/shm")
        listOf("loadavg", "uptime", "stat", "vmstat").forEach { name ->
            if (!File("/proc/$name").canRead()) binds += "$rootfs/proc-fake/$name:/proc/$name"
        }
        return buildList {
            add("$libDir/libproot.so")
            add("--kill-on-exit")
            add("--link2symlink")
            add("--sysvipc")
            add("-0")
            add("-r"); add(rootfs)
            binds.forEach { add("-b"); add(it) }
            add("-w"); add("/root")
            add("/usr/bin/env"); add("-i")
            add("HOME=/root")
            add("USER=root")
            add("LOGNAME=root")
            add("TERM=$term")
            add("COLORTERM=truecolor")
            add("LANG=C.UTF-8")
            add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
            addAll(command)
        }
    }

    /** Result of a command run for the chat model. */
    data class CommandResult(val exitCode: Int, val output: String, val timedOut: Boolean)

    /**
     * Runs [command] with the shell of the selected distro and returns what it printed
     * (stdout and stderr, cut to [maxChars]). Stops it after [timeoutSeconds].
     */
    suspend fun run(command: String, timeoutSeconds: Long = 180, maxChars: Int = 6000): CommandResult =
        withContext(Dispatchers.IO) {
            val d = selectedDistro() ?: error("No Linux is installed. Install one from Apps → Linux.")
            AppLog.i(TAG, "Model runs in ${d.id}: ${command.take(200)}")
            val process = ProcessBuilder(prootArgs(d, listOf(shellOf(d), "-c", command), term = "dumb"))
                .redirectErrorStream(true)
                .also { it.environment().putAll(hostEnv()) }
                .start()
            process.outputStream.close()
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { r ->
                        val buf = CharArray(4096)
                        while (true) {
                            val n = r.read(buf)
                            if (n < 0) break
                            synchronized(output) { if (output.length < maxChars * 4) output.append(buf, 0, n) }
                        }
                    }
                }
            }.apply { start() }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            reader.join(2000)
            val text = synchronized(output) { output.toString() }
            val cut = if (text.length > maxChars) "… (first part cut)\n" + text.takeLast(maxChars) else text
            val code = if (finished) process.exitValue() else -1
            AppLog.i(TAG, "Command finished: exit $code, ${text.length} chars${if (!finished) ", timed out" else ""}")
            // proot's own notices are not the command's output.
            val shown = clean(cut).lines().filterNot { it.startsWith("proot warning:") || it.startsWith("proot info:") }.joinToString("\n")
            CommandResult(code, shown, !finished)
        }

    private val escapes = Regex("""\u001B\[[0-?]*[ -/]*[@-~]|\u001B\][^\u0007\u001B]*(\u0007|\u001B\\)|\u001B[()][A-Za-z0-9]|\u001B[=>]""")

    /** Drops terminal colour and cursor codes. */
    internal fun clean(text: String): String = text.replace(escapes, "").replace("\r\n", "\n").replace("\r", "")
}
