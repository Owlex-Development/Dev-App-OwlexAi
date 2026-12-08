package com.owlex.ai.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * The icon set: 24-unit grid, 1.8 stroke, round caps — thin line icons like the reference.
 * Drawn in code so the app carries no icon library. Tint them with Icon(tint = …).
 */
object OwlexIcons {
    private const val STROKE = 1.8f

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.line(width: Float = STROKE, pathBuilder: PathBuilder.() -> Unit) =
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathBuilder
        )

    private fun ImageVector.Builder.fill(pathBuilder: PathBuilder.() -> Unit) =
        path(fill = SolidColor(Color.Black), pathBuilder = pathBuilder)

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx + r, y1 = cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx - r, y1 = cy)
        close()
    }

    /** Two lines, the lower one shorter. */
    val Menu: ImageVector by lazy {
        icon("Menu") {
            line(2f) { moveTo(5f, 9f); lineTo(19f, 9f); moveTo(5f, 15f); lineTo(13f, 15f) }
        }
    }

    /** Voice waveform bars. */
    val Voice: ImageVector by lazy {
        icon("Voice") {
            line(2f) {
                moveTo(5f, 10.5f); lineTo(5f, 13.5f)
                moveTo(8.5f, 7f); lineTo(8.5f, 17f)
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(15.5f, 8f); lineTo(15.5f, 16f)
                moveTo(19f, 10.5f); lineTo(19f, 13.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus") { line(2f) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) } }
    }

    val Mic: ImageVector by lazy {
        icon("Mic") {
            line {
                moveTo(9f, 6.5f)
                arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15f, y1 = 6.5f)
                lineTo(15f, 11.5f)
                arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 9f, y1 = 11.5f)
                close()
                moveTo(5.5f, 11f)
                arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, x1 = 18.5f, y1 = 11f)
                moveTo(12f, 17.5f); lineTo(12f, 21f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            line { circle(10.8f, 10.8f, 6.3f); moveTo(15.5f, 15.5f); lineTo(20f, 20f) }
        }
    }

    private fun PathBuilder.house() {
        moveTo(4.5f, 10.2f)
        lineTo(12f, 4f)
        lineTo(19.5f, 10.2f)
        lineTo(19.5f, 18.5f)
        arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 18f, y1 = 20f)
        lineTo(6f, 20f)
        arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 4.5f, y1 = 18.5f)
        close()
    }

    val Home: ImageVector by lazy { icon("Home") { line { house() } } }
    val HomeFilled: ImageVector by lazy {
        icon("HomeFilled") {
            line { house() }
            fill { house() }
        }
    }

    private fun PathBuilder.fourDots() {
        circle(7.5f, 7.5f, 3f); circle(16.5f, 7.5f, 3f)
        circle(7.5f, 16.5f, 3f); circle(16.5f, 16.5f, 3f)
    }

    val Apps: ImageVector by lazy { icon("Apps") { line { fourDots() } } }
    val AppsFilled: ImageVector by lazy { icon("AppsFilled") { fill { fourDots() } } }

    /** Owly's face: the middle tab. */
    val Owl: ImageVector by lazy {
        icon("Owl") {
            line {
                moveTo(6f, 8f); lineTo(5.5f, 4.5f); lineTo(9f, 6f)
                moveTo(18f, 8f); lineTo(18.5f, 4.5f); lineTo(15f, 6f)
                circle(12f, 13f, 7.5f)
            }
            fill { circle(9.3f, 12.3f, 1.2f); circle(14.7f, 12.3f, 1.2f) }
        }
    }
    val OwlFilled: ImageVector by lazy {
        icon("OwlFilled") {
            line { moveTo(6f, 8f); lineTo(5.5f, 4.5f); lineTo(9f, 6f); moveTo(18f, 8f); lineTo(18.5f, 4.5f); lineTo(15f, 6f) }
            fill { circle(12f, 13f, 8.4f) }
        }
    }

    /** A gear with eight rounded teeth, built point by point. */
    val Settings: ImageVector by lazy {
        icon("Settings") {
            line {
                val teeth = 8
                val outer = 9f
                val inner = 7f
                for (i in 0 until teeth * 4) {
                    val angle = Math.toRadians((i * 360.0 / (teeth * 4)) - 90 + 360.0 / (teeth * 8))
                    // Two points high, two low, per tooth.
                    val r = if ((i / 2) % 2 == 0) outer else inner
                    val x = 12f + r * cos(angle).toFloat()
                    val y = 12f + r * sin(angle).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
                circle(12f, 12f, 3f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") { line(2f) { moveTo(9.5f, 6f); lineTo(15.5f, 12f); lineTo(9.5f, 18f) } }
    }

    val Back: ImageVector by lazy {
        icon("Back") { line(2f) { moveTo(14.5f, 6f); lineTo(8.5f, 12f); lineTo(14.5f, 18f) } }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            line(2f) { moveTo(12f, 4f); lineTo(12f, 15f); moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f); moveTo(5f, 20f); lineTo(19f, 20f) }
        }
    }

    val Log: ImageVector by lazy {
        icon("Log") {
            line {
                moveTo(7f, 3.5f); lineTo(14.5f, 3.5f); lineTo(19f, 8f); lineTo(19f, 20.5f); lineTo(7f, 20.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 5f, y1 = 18.5f)
                lineTo(5f, 5.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 7f, y1 = 3.5f)
                close()
                moveTo(8.5f, 12f); lineTo(15.5f, 12f)
                moveTo(8.5f, 16f); lineTo(13.5f, 16f)
            }
        }
    }
}
