package com.owlex.ai.llm

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.owlex.ai.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Pictures Owly makes. The chat model writes what to draw in a ```image block (in English,
 * in detail); the picture itself comes from Pollinations, a free image service (with the user's own key
 * if they added one). Google's own image models have no free use. Only that description is sent to it.
 */
object Images {
    private const val TAG = "Images"

    private lateinit var app: Context
    fun init(context: Context) { app = context.applicationContext }

    /** What the model asks for: a description, and the shape of the picture. */
    data class Request(val prompt: String, val width: Int, val height: Int)

    /** Reads a ```image block: an optional first line "size: wide|tall|square|WxH", then the description. */
    fun parse(block: String): Request? {
        var lines = block.trim().lines()
        var w = 1024
        var h = 1024
        val first = lines.firstOrNull()?.trim()?.lowercase().orEmpty()
        if (first.startsWith("size:") || first.startsWith("shape:")) {
            val v = first.substringAfter(':').trim()
            Regex("""(\d{3,4})\s*[x×]\s*(\d{3,4})""").find(v)?.let { m ->
                w = m.groupValues[1].toInt().coerceIn(256, 1536)
                h = m.groupValues[2].toInt().coerceIn(256, 1536)
            } ?: when {
                "wide" in v || "landscape" in v || "16:9" in v -> { w = 1344; h = 768 }
                "tall" in v || "portrait" in v || "9:16" in v -> { w = 768; h = 1344 }
                else -> {}
            }
            lines = lines.drop(1)
        }
        val prompt = lines.joinToString(" ").trim()
        return if (prompt.isEmpty()) null else Request(prompt.take(1500), w, h)
    }

    /** The user's own key, if any: pictures at full size with no logo. */
    private fun key(): String? = com.owlex.ai.Settings.imagesKey(app)

    /** Long side of a picture made with a key. */
    private const val FULL = 2048
    /** The free service draws at most this many pixels (768 × 768). */
    private const val FREE_AREA = 768 * 768
    /** Share of the free picture's height at the bottom that holds the service's logo. */
    private const val LOGO_STRIP = 0.075f
    /** Long side a free picture is enlarged to. */
    private const val SHOWN = 2048

    /**
     * Makes the picture; [onProgress] gets 0..1 while it downloads and [onStatus] a line
     * while it waits for the service. Returns it as an attachment.
     * With the user's key: drawn at full size ([FULL] on the long side), no logo. Without:
     * the free service draws at most 768 × 768 with a small logo at the bottom; it is asked
     * for a slightly taller picture, the strip with the logo is cut off, and the rest is
     * enlarged smoothly to [SHOWN] on the long side.
     */
    suspend fun create(
        request: Request,
        onProgress: (Float) -> Unit = {},
        onStatus: (String?) -> Unit = {}
    ): Attachment = withContext(Dispatchers.IO) {
        val seed = (0..999_999).random()
        val key = key()
        val prompt = URLEncoder.encode(request.prompt, "UTF-8").replace("+", "%20")
        val aspect = request.width.toFloat() / request.height
        // The size asked for.
        val (w, h) = if (key != null) {
            if (aspect >= 1f) FULL to (FULL / aspect).toInt() else (FULL * aspect).toInt() to FULL
        } else {
            // Taller by the logo strip, all within the free area.
            val tall = aspect / (1f + LOGO_STRIP)
            val hh = kotlin.math.sqrt(FREE_AREA / tall)
            (hh * tall).toInt() to hh.toInt()
        }
        val url = if (key != null) "https://gen.pollinations.ai/image/$prompt?width=$w&height=$h&seed=$seed&model=flux&nologo=true&private=true"
            else "https://image.pollinations.ai/prompt/$prompt?width=$w&height=$h&seed=$seed&nologo=true&private=true"
        var lastError = ""
        for (attempt in 0 until 4) {
            currentCoroutineContext().ensureActive()
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 180_000
                setRequestProperty("User-Agent", "OwlexAi")
                // The key goes in a header, never in the address.
                if (key != null) setRequestProperty("Authorization", "Bearer $key")
            }
            var wait = 0L
            try {
                val code = c.responseCode
                if (code == 200 && c.contentType.orEmpty().startsWith("image")) {
                    onStatus(null)
                    val total = c.contentLengthLong
                    val raw = java.io.ByteArrayOutputStream()
                    c.inputStream.use { input ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            raw.write(buf, 0, n)
                            if (total > 0) onProgress((raw.size().toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                    val drawn = BitmapFactory.decodeByteArray(raw.toByteArray(), 0, raw.size())
                        ?: error("The image service sent something that is not a picture")
                    val picture = if (key != null) drawn else finishFree(drawn, aspect)
                    val folder = File(File(app.filesDir, "attachments"), UUID.randomUUID().toString().take(12)).apply { mkdirs() }
                    val out = File(folder, nameFor(request.prompt) + ".jpg")
                    out.outputStream().use { picture.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
                    AppLog.i(TAG, "Made a ${drawn.width}×${drawn.height} picture${if (key == null) ", shown at ${picture.width}×${picture.height} without the logo" else ""}, ${out.length() / 1024} KB")
                    if (picture !== drawn) picture.recycle()
                    drawn.recycle()
                    return@withContext Attachment(out.path, out.name, "image/jpeg", out.length())
                }
                // Free pictures are one at a time, 45 seconds apart: wait for the next slot.
                wait = (c.getHeaderField("Retry-After")?.trim()?.toLongOrNull() ?: 0L).coerceIn(0, 90)
                lastError = when (code) {
                    402, 429 -> "the free image service allows one picture every 45 seconds"
                    401, 403 -> if (key != null) "the image key was refused (HTTP $code)" else "the image service refused (HTTP $code)"
                    else -> "HTTP $code from the image service"
                }
                if ((code == 402 || code == 429) && wait == 0L) wait = 45
                AppLog.w(TAG, "Attempt ${attempt + 1}: $lastError${if (wait > 0) ", next try in $wait s" else ""}")
                if (code == 401 || code == 403) break
            } catch (e: java.io.IOException) {
                lastError = "could not reach the image service: ${e.message ?: e.javaClass.simpleName}"
                AppLog.w(TAG, "Attempt ${attempt + 1}: $lastError")
                wait = 4L * (attempt + 1)
            } finally {
                c.disconnect()
            }
            for (left in wait downTo 1) {
                onStatus("Waiting for the image service · $left s")
                kotlinx.coroutines.delay(1000)
            }
            onStatus(null)
        }
        error(lastError.ifEmpty { "the picture could not be made" })
    }

    /** A free picture: the logo strip cut off the bottom, then enlarged smoothly. */
    private fun finishFree(drawn: android.graphics.Bitmap, aspect: Float): android.graphics.Bitmap {
        val keepH = minOf(drawn.height, (drawn.width / aspect).toInt().coerceAtMost((drawn.height * (1f - LOGO_STRIP)).toInt()))
        val cropped = android.graphics.Bitmap.createBitmap(drawn, 0, 0, drawn.width, keepH)
        val scale = SHOWN.toFloat() / maxOf(cropped.width, cropped.height)
        if (scale <= 1f) return cropped
        // In two steps, each with filtering, for a softer, cleaner enlargement.
        val mid = android.graphics.Bitmap.createScaledBitmap(cropped, (cropped.width * kotlin.math.sqrt(scale)).toInt(), (cropped.height * kotlin.math.sqrt(scale)).toInt(), true)
        val big = android.graphics.Bitmap.createScaledBitmap(mid, (cropped.width * scale).toInt(), (cropped.height * scale).toInt(), true)
        if (mid !== cropped) mid.recycle()
        if (cropped !== drawn) cropped.recycle()
        return big
    }

    /** "misty-mountain-lake-0412": a file name from the first words of what it shows. */
    fun nameFor(prompt: String): String {
        val words = prompt.lowercase().replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.length > 2 }.take(4)
        val stamp = java.text.SimpleDateFormat("HHmmss", java.util.Locale.US).format(java.util.Date())
        return (words.joinToString("-").ifEmpty { "picture" } + "-" + stamp).take(60)
    }

    /**
     * Puts a copy of [image] in the Linux [env] at /root/images, so programs and Owly can use
     * it. Returns its path there, or null.
     */
    fun saveToLinux(image: Attachment, env: com.owlex.ai.linux.LinuxEnv.Env): String? = runCatching {
        val path = "/root/images/${image.name}"
        val target = com.owlex.ai.linux.LinuxEnv.hostFile(env, path)
        target.parentFile?.mkdirs()
        image.file.copyTo(target, overwrite = true)
        AppLog.i(TAG, "Saved ${image.name} in ${env.distro.name} at $path")
        path
    }.getOrElse { AppLog.w(TAG, "Could not save the picture in Linux: ${it.message}"); null }

    /** Copies [image] into the phone's Pictures/OwlexAi, where the gallery shows it. */
    fun saveToGallery(image: Attachment): Boolean = runCatching {
        val resolver = app.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, image.name)
                put(MediaStore.Images.Media.MIME_TYPE, image.mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/OwlexAi")
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no place in the gallery")
            resolver.openOutputStream(uri)!!.use { out -> image.file.inputStream().use { it.copyTo(out) } }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.insertImage(resolver, image.path, image.name, null) ?: error("no place in the gallery")
        }
        AppLog.i(TAG, "Saved ${image.name} to the gallery")
        true
    }.getOrElse { AppLog.w(TAG, "Could not save to the gallery: ${it.message}"); false }

    /** Told to every chat: how to make a picture. */
    const val PROMPT =
        "\n\nYou can make pictures. When the user asks for an image, drawing, photo, logo, illustration or " +
            "wallpaper, write one fenced block marked image with a detailed description in English (subject, style, " +
            "colours, light, composition), optionally starting with a line size: square, wide or tall, then stop:\n" +
            "```image\nsize: wide\nA misty mountain lake at sunrise, pine trees, soft golden light, photorealistic\n```\n" +
            "The app makes the picture and shows it under your words; do not describe it again or add links. " +
            "Write a short line before the block in the user's language. To change a picture, write a new block."
}
