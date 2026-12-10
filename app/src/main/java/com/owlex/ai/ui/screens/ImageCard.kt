package com.owlex.ai.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.owlex.ai.llm.Attachments
import com.owlex.ai.llm.ChatMessage
import com.owlex.ai.llm.Images
import com.owlex.ai.ui.theme.Iconsax
import com.owlex.ai.ui.theme.OwlexColors
import com.owlex.ai.ui.theme.OwlexSpace
import com.owlex.ai.ui.theme.OwlexType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * A picture Owly makes, the way ChatGPT shows one: a frame of the picture's shape that
 * comes alive with soft moving colour while it is made ("Creating image"), then the picture
 * appears from the top down, sharp above a soft blurred edge. A tap opens it full size.
 */
@Composable
internal fun ImageCard(message: ChatMessage) {
    val context = LocalContext.current
    val ratio = message.imageSize?.split('x')?.mapNotNull { it.toFloatOrNull() }
        ?.takeIf { it.size == 2 && it[1] > 0f }?.let { it[0] / it[1] } ?: 1f
    val file = message.attachments.firstOrNull()
    // Seen while it was made: it is revealed; an old picture simply shows.
    val sawMaking = remember(message.id) { message.streaming }
    val shape = RoundedCornerShape(20.dp)

    Column(Modifier.fillMaxWidth()) {
        if (message.streaming) {
            CreatingLabel(message.progress, message.status)
            Spacer(Modifier.height(OwlexSpace.xs))
        }
        Box(
            Modifier
                .fillMaxWidth(if (ratio < 0.8f) 0.66f else 0.86f)
                .aspectRatio(ratio)
                .clip(shape)
                .background(OwlexColors.Fill)
                .clickable(enabled = file != null) { file?.let { openAttachment(context, it) } }
        ) {
            val bitmap by produceState<Bitmap?>(null, file?.path) {
                value = file?.let { f -> withContext(Dispatchers.IO) { decodeScaled(f.path, 1280) } }
            }
            val picture = bitmap
            if (picture == null) Forming(Modifier.fillMaxSize())
            else Reveal(picture, animate = sawMaking)
        }
    }
}

/** "Creating image" with light running across it, and the seconds so far. */
@Composable
private fun CreatingLabel(progress: Float?, status: String?) {
    val started = remember { System.currentTimeMillis() }
    var seconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { seconds = (System.currentTimeMillis() - started) / 1000; delay(500) } }
    val t = rememberInfiniteTransition(label = "label")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "shine")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            status ?: if ((progress ?: 0f) > 0f) "Getting image" else "Creating image",
            Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.45f),
                        0.5f to Color.Black,
                        1f to Color.Black.copy(alpha = 0.45f),
                        startX = size.width * (x - 0.6f), endX = size.width * (x + 0.6f)
                    ),
                    blendMode = BlendMode.DstIn
                )
            },
            style = OwlexType.Body, color = OwlexColors.TextSecondary
        )
        if (seconds >= 3 && status == null) {
            Spacer(Modifier.size(8.dp))
            Text("${seconds}s", style = OwlexType.Hint, color = OwlexColors.TextHint)
        }
    }
}

/** Soft colours drifting in the frame while the picture is made. */
@Composable
private fun Forming(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "forming")
    val phase by t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "phase")
    val breathe by t.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val colors = listOf(Color(0xFFBFD3F2), Color(0xFFE9C9D9), Color(0xFFCDE6D6), Color(0xFFF1E0C0))
    Canvas(modifier.then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(36.dp) else Modifier)) {
        drawRect(Color(0xFFEDEDEA))
        colors.forEachIndexed { i, c ->
            val a = phase + i * 1.6f
            val center = Offset(
                size.width * (0.5f + 0.32f * cos(a * (1f + i * 0.15f))),
                size.height * (0.5f + 0.32f * sin(a * (0.8f + i * 0.2f)))
            )
            val r = size.minDimension * (0.42f + 0.08f * i) * breathe
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.95f), c.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

/** The picture, uncovered from the top down over a blurred copy of itself. */
@Composable
private fun Reveal(picture: Bitmap, animate: Boolean) {
    val image = remember(picture) { picture.asImageBitmap() }
    val progress = remember(picture) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(picture) { if (animate) progress.animateTo(1f, tween(2600, easing = FastOutSlowInEasing)) }
    val p = progress.value
    Box(Modifier.fillMaxSize()) {
        if (p < 1f) {
            Image(
                image, null,
                Modifier.fillMaxSize().then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(28.dp) else Modifier)
                    .graphicsLayer(alpha = 0.9f),
                contentScale = ContentScale.Crop
            )
        }
        Image(
            image, "Picture",
            Modifier.fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (p < 1f) {
                        val feather = 0.18f
                        val edge = p * (1f + feather)
                        // Stops must rise from 0 to 1: kept apart without ever passing 1.
                        val top = (edge - feather).coerceIn(0f, 0.999f)
                        val bottom = maxOf(edge, top + 0.0005f).coerceAtMost(1f)
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black, top to Color.Black, bottom to Color.Transparent, 1f to Color.Transparent,
                                startY = 0f, endY = size.height
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                },
            contentScale = ContentScale.Crop
        )
    }
}

/** Under a finished picture: save it to the gallery, share it, make it again. */
@Composable
internal fun ImageActions(message: ChatMessage, canRegenerate: Boolean, onRegenerate: () -> Unit) {
    val context = LocalContext.current
    val file = message.attachments.firstOrNull() ?: return
    Row(Modifier.offset(x = (-8).dp), verticalAlignment = Alignment.CenterVertically) {
        SmallAction(Iconsax.Receive, "Save to gallery") {
            val ok = Images.saveToGallery(file)
            Toast.makeText(context, if (ok) "Saved to Pictures/OwlexAi" else "Could not save the picture", Toast.LENGTH_SHORT).show()
        }
        SmallAction(Iconsax.Share, "Share") {
            runCatching {
                val send = Intent(Intent.ACTION_SEND).setType(file.mime)
                    .putExtra(Intent.EXTRA_STREAM, Attachments.shareUri(file))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Share picture"))
            }
        }
        if (canRegenerate) SmallAction(Iconsax.Refresh, "Make again", onRegenerate)
    }
}

@Composable
private fun SmallAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(18.dp), tint = OwlexColors.IconMuted)
    }
}

/** A picture made smaller to at most [max] pixels a side, for the screen. */
private fun decodeScaled(path: String, max: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= max || bounds.outHeight / (sample * 2) >= max) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()
