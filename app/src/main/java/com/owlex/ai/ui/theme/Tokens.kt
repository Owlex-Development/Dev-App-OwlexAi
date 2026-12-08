package com.owlex.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Owlex design tokens. Values were measured from the reference screens (an iPhone at
 * 393 pt wide), 1 pt = 1 dp. Every screen and component reads from here; nothing
 * hard-codes a color or a size of its own.
 */

object OwlexColors {
    // Neutrals
    val Background = Color(0xFFF9F9F9)       // page
    val Surface = Color(0xFFFFFFFF)          // cards, tiles, round buttons
    val Fill = Color(0xFFF3F3F3)             // prompt and search bars
    val FillSelected = Color(0xFFECECEC)     // selected tab pill
    val Border = Color(0xFFEBEBEB)           // 1 dp hairlines around white surfaces
    val Divider = Color(0xFFF0F0F0)

    // Text
    val TextPrimary = Color(0xFF0D0D0D)      // "Good morning", titles, labels
    val TextSecondary = Color(0xFF5D5D5D)    // "What are we tackling today?"
    val TextTertiary = Color(0xFF8F8F8F)     // card subtitles
    val TextPlaceholder = Color(0xFFA3A3A3)  // "Ask anything", "Search"
    val TextHint = Color(0xFF9B9B9B)         // "Tap and hold an item…"
    val Icon = Color(0xFF1A1A1A)
    val IconMuted = Color(0xFF6B6B6B)        // unselected tab icons

    // Actions
    val Primary = Color(0xFF0D0D0D)          // "Continue" capsule
    val OnPrimary = Color(0xFFFFFFFF)

    // Hero (onboarding sky)
    val SkyTop = Color(0xFF0B98F5)
    val SkyGlow = Color(0xFF5CC3FF)
    val SkyFade = Color(0xFFEAF6FF)
    val Bubble = Color(0xFF6CCDFB)
    val BubbleText = Color(0xFFE8F8FF)
    val OnSkyButton = Color(0xFF33D1F7)      // the round menu button on blue

    // Feature accents (icon blobs on tiles)
    val Yellow = Color(0xFFFFC400)
    val Orange = Color(0xFFFF9F0A)
    val Sky = Color(0xFF2BB8F2)
    val Blue = Color(0xFF2E9BFF)
    val Purple = Color(0xFF8A3FFC)
    val Cobalt = Color(0xFF0A64F0)
    val Teal = Color(0xFF12C5B4)
    val Green = Color(0xFF8ED11C)
    val Pink = Color(0xFFF01D5C)

    // Status
    val Success = Color(0xFF1DB954)
    val Error = Color(0xFFE5484D)
}

object OwlexSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp      // top round buttons inset
    val lg = 20.dp      // page side margin for cards and bars
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

object OwlexSize {
    val RoundButton = 44.dp          // menu / voice / settings circles
    val RoundButtonIcon = 20.dp
    val Bar = 48.dp                  // "Ask anything" and "Search" pills
    val BarIcon = 22.dp
    val TabPillWidth = 64.dp
    val TabPillHeight = 40.dp
    val TabIcon = 22.dp
    val TabBarHeight = 56.dp
    val NoticeCard = 68.dp
    val NoticeEmoji = 36.dp
    val Tile = 112.dp                // feature grid tiles
    val TileIcon = 30.dp
    val PrimaryButton = 52.dp        // "Continue"
    val SendButton = 32.dp           // black circle that replaces the mic once there is text
    val ComposerAction = 36.dp       // round actions in the composer's bottom row
    val ComposerRadius = 26.dp
    val EdgeFade = 28.dp             // fog height at the top and bottom of scrolling areas
    val Hairline = 1.dp
}

object OwlexRadius {
    val Tile = 22.dp
    val Card = 24.dp
    val Pill = 999.dp

    val TileShape: Shape = RoundedCornerShape(Tile)
    val CardShape: Shape = RoundedCornerShape(Card)
    val PillShape: Shape = RoundedCornerShape(50)
}

object OwlexType {
    // The reference uses the iOS system font; the Android system sans is its closest
    // freely usable match, so text keeps its look without bundling a font.
    private val Family = FontFamily.SansSerif

    val Display = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp)
    val Title = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp)
    val Greeting = TextStyle(fontFamily = Family, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp)
    val GreetingSub = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 24.sp)
    val Tile = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp)
    val Button = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val CardTitle = TextStyle(fontFamily = Family, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp)
    val Body = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp)
    val Bar = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 20.sp)
    val Hint = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
}

/** The soft, wide shadow under white cards and round buttons. */
fun Modifier.softShadow(shape: Shape, elevation: Dp = 10.dp): Modifier = shadow(
    elevation = elevation,
    shape = shape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.04f),
    spotColor = Color.Black.copy(alpha = 0.10f)
)
