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
 * in detail); the picture itself comes from Pollinations, a free image service that needs
 * no key (Google's own image models have no free use). Only that description is sent to it.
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

    /** Makes the picture; [onProgress] gets 0..1 while it downloads. Returns it as an attachment. */
    suspend fun create(request: Request, onProgress: (Float) -> Unit = {}): Attachment = withContext(Dispatchers.IO) {
        val seed = (0..999_999).random()
        val url = "https://image.pollinations.ai/prompt/" + URLEncoder.encode(request.prompt, "UTF-8").replace("+", "%20") +
            "?width=${request.width}&height=${request.height}&seed=$seed&nologo=true&model=flux"
        var lastError = ""
        for (attempt in 0 until 3) {
            currentCoroutineContext().ensureActive()
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 120_000
                setRequestProperty("User-Agent", "OwlexAi")
            }
            try {
                val code = c.responseCode
                if (code == 200 && c.contentType.orEmpty().startsWith("image")) {
                    val total = c.contentLengthLong
                    val folder = File(File(app.filesDir, "attachments"), UUID.randomUUID().toString().take(12)).apply { mkdirs() }
                    val ext = if (c.contentType.contains("png")) "png" else "jpg"
                    val out = File(folder, "image-${System.currentTimeMillis()}.$ext")
                    c.inputStream.use { input ->
                        out.outputStream().use { output ->
                            val buf = ByteArray(32 * 1024)
                            var done = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                done += n
                                if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                    // A real picture, not an error page.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(out.path, bounds)
                    if (bounds.outWidth <= 0) { out.delete(); error("The image service sent something that is not a picture") }
                    AppLog.i(TAG, "Made a ${bounds.outWidth}×${bounds.outHeight} picture, ${out.length() / 1024} KB")
                    return@withContext Attachment(out.path, out.name, if (ext == "png") "image/png" else "image/jpeg", out.length())
                }
                lastError = when (code) {
                    429 -> "the image service is busy (too many pictures at once)"
                    401, 402, 403 -> "the image service refused (HTTP $code)"
                    else -> "HTTP $code from the image service"
                }
                AppLog.w(TAG, "Attempt ${attempt + 1}: $lastError")
            } catch (e: java.io.IOException) {
                lastError = "could not reach the image service: ${e.message ?: e.javaClass.simpleName}"
                AppLog.w(TAG, "Attempt ${attempt + 1}: $lastError")
            } finally {
                c.disconnect()
            }
            kotlinx.coroutines.delay(4000L * (attempt + 1))
        }
        error(lastError.ifEmpty { "the picture could not be made" })
    }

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
