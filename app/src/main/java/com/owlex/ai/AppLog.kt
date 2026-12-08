package com.owlex.ai

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's own log: everything is still sent to logcat, and also kept in a file so it
 * survives a restart or a crash and can be read and copied from the Log screen.
 *
 * The file is capped; when it grows past [MAX_BYTES] only the newest part is kept.
 */
object AppLog {
    private const val FILE_NAME = "app.log"
    const val CRASH_FILE = "last-crash.log"
    private const val MAX_BYTES = 300 * 1024L
    private const val KEEP_BYTES = 150 * 1024L
    private const val LOGCAT_LINES = 1500

    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "AppLog").apply { isDaemon = true } }
    private val lock = Any()

    @Volatile
    private var file: File? = null

    private val timestamp = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    /** Bumped on every line, so the uploader can tell whether there is anything new. */
    @Volatile
    var revision = 0L
        private set

    /**
     * Starts a fresh log and records uncaught exceptions. Call once, from Application.
     *
     * Every launch starts from an empty log, so logs never pile up. If the last session
     * ended in a crash, its log is kept once in [CRASH_FILE] so it can still be uploaded.
     */
    fun init(context: Context) {
        val dir = context.applicationContext.filesDir
        val target = File(dir, FILE_NAME)
        val lastSession = runCatching { target.readText() }.getOrDefault("")
        if (lastSession.contains(" E/CRASH: ")) runCatching { File(dir, CRASH_FILE).writeText(lastSession) }
        runCatching { target.writeText("") }
        file = target
        i("App", "---- start: ${context.packageName} ${versionName(context)} ----")

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written directly: the process may be gone before the writer thread runs.
            append(format("E", "CRASH", "Uncaught exception on ${thread.name}", error))
            previous?.uncaughtException(thread, error)
        }
    }

    fun v(tag: String, msg: String) { Log.v(tag, msg); record("V", tag, msg, null) }
    fun d(tag: String, msg: String) { Log.d(tag, msg); record("D", tag, msg, null) }
    fun i(tag: String, msg: String) { Log.i(tag, msg); record("I", tag, msg, null) }
    fun w(tag: String, msg: String) { Log.w(tag, msg); record("W", tag, msg, null) }
    fun e(tag: String, msg: String) { Log.e(tag, msg); record("E", tag, msg, null) }

    fun d(tag: String, msg: String, tr: Throwable?) { Log.d(tag, msg, tr); record("D", tag, msg, tr) }
    fun w(tag: String, msg: String, tr: Throwable?) { Log.w(tag, msg, tr); record("W", tag, msg, tr) }
    fun e(tag: String, msg: String, tr: Throwable?) { Log.e(tag, msg, tr); record("E", tag, msg, tr) }

    private fun record(level: String, tag: String, msg: String, tr: Throwable?) {
        val line = format(level, tag, msg, tr)
        revision++
        writer.execute { append(line) }
    }

    private fun format(level: String, tag: String, msg: String, tr: Throwable?): String {
        val sb = StringBuilder()
        sb.append(timestamp.get()!!.format(Date())).append(' ').append(level).append('/').append(tag)
            .append(": ").append(msg).append('\n')
        if (tr != null) sb.append(Log.getStackTraceString(tr)).append('\n')
        return sb.toString()
    }

    private fun append(text: String) {
        val target = file ?: return
        synchronized(lock) {
            runCatching {
                target.appendText(text)
                if (target.length() > MAX_BYTES) {
                    val bytes = target.readBytes()
                    val tail = bytes.copyOfRange((bytes.size - KEEP_BYTES).toInt().coerceAtLeast(0), bytes.size)
                    // Start at a line boundary so the first line is not cut in half.
                    val start = tail.indexOf('\n'.code.toByte()).let { if (it < 0) 0 else it + 1 }
                    target.writeBytes(tail.copyOfRange(start, tail.size))
                }
            }
        }
    }

    /** The app's own log, oldest first. */
    fun readOwn(): String {
        // Wait for lines queued so far, so what was just logged is in what is read.
        runCatching { writer.submit { }.get() }
        val target = file ?: return ""
        return synchronized(lock) { runCatching { target.readText() }.getOrDefault("") }
    }

    /**
     * Everything in one text: a summary of the device and the app's state, the app's own log,
     * and the system log lines of this app's process (Android only lets an app read its own).
     */
    fun buildReport(context: Context): String = buildString {
        append("=== OwlexAi log ===\n")
        append(summary(context))
        append("\n=== App log ===\n")
        append(readOwn().ifBlank { "(empty)\n" })
        append("\n=== System log (this app only, last $LOGCAT_LINES lines) ===\n")
        append(readLogcat())
    }

    private fun summary(context: Context): String = buildString {
        fun line(name: String, value: Any?) = append(name).append(": ").append(value).append('\n')
        line("Time", timestamp.get()!!.format(Date()))
        line("App", "${context.packageName} ${versionName(context)}")
        line("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
        line("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        line("ABIs", Build.SUPPORTED_ABIS.joinToString())
        line("Locale", Locale.getDefault())
        line("Can install updates", runCatching { context.packageManager.canRequestPackageInstalls() }.getOrNull())
        line("Installed by", runCatching { installerOf(context) }.getOrNull())
    }

    private fun readLogcat(): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", LOGCAT_LINES.toString())
            .redirectErrorStream(true)
            .start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        process.destroy()
        text.ifBlank { "(empty)\n" }
    }.getOrElse { "(could not read the system log: ${it.message})\n" }

    private fun installerOf(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }

    fun versionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"
}
