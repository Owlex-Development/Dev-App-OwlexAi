package com.owlex.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.owlex.ai.R

/*
 * Owlex design tokens. Values were measured from the reference screens (an iPhone at
 * 393 pt wide), 1 pt = 1 dp. Every screen and component reads from here; nothing
 * hard-codes a color or a size of its own.
 */

/** The colors that change between light and dark mode. */
@Immutable
data class OwlexPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val fill: Color,
    val fillSelected: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textPlaceholder: Color,
    val textHint: Color,
    val icon: Color,
    val iconMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val skyFade: Color,
    val menu: Color,
    val scrim: Color
)

/** Light: measured from the reference screens. */
val LightPalette = OwlexPalette(
    isDark = false,
    background = Color(0xFFF9F9F9),       // page
    surface = Color(0xFFFFFFFF),          // cards, tiles, round buttons
    fill = Color(0xFFF3F3F3),             // prompt and search bars
    fillSelected = Color(0xFFECECEC),     // selected tab pill
    border = Color(0xFFEBEBEB),           // 1 dp hairlines around white surfaces
    divider = Color(0xFFF0F0F0),
    textPrimary = Color(0xFF0D0D0D),      // "Good morning", titles, labels
    textSecondary = Color(0xFF5D5D5D),    // "What are we tackling today?"
    textTertiary = Color(0xFF8F8F8F),     // card subtitles
    textPlaceholder = Color(0xFFA3A3A3),  // "Ask anything", "Search"
    textHint = Color(0xFF9B9B9B),         // "Tap and hold an item…"
    icon = Color(0xFF1A1A1A),
    iconMuted = Color(0xFF6B6B6B),        // unselected tab icons
    primary = Color(0xFF0D0D0D),          // "Continue" capsule
    onPrimary = Color(0xFFFFFFFF),
    skyFade = Color(0xFFEAF6FF),
    menu = Color(0xEBF7F7F7),             // frosted long-press menu
    scrim = Color(0x1F000000)             // dims the page behind it
)

/**
 * Dark, for OLED screens: the page is pure black (those pixels are off), and surfaces
 * are only just lifted from it, so the screen stays mostly black.
 */
val DarkPalette = OwlexPalette(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF0F0F0F),
    fill = Color(0xFF171717),
    fillSelected = Color(0xFF222222),
    border = Color(0xFF1F1F1F),
    divider = Color(0xFF161616),
    textPrimary = Color(0xFFF2F2F2),
    textSecondary = Color(0xFFA6A6A6),
    textTertiary = Color(0xFF7A7A7A),
    textPlaceholder = Color(0xFF666666),
    textHint = Color(0xFF6E6E6E),
    icon = Color(0xFFEDEDED),
    iconMuted = Color(0xFF8A8A8A),
    primary = Color(0xFFF2F2F2),          // the capsule turns white on black
    onPrimary = Color(0xFF000000),
    skyFade = Color(0xFF07243D),
    menu = Color(0xEB1C1C1C),
    scrim = Color(0x99000000)
)

val LocalOwlexPalette = staticCompositionLocalOf { LightPalette }

object OwlexColors {
    // Neutrals: follow the current palette (light or dark).
    val Background: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.surface
    val Fill: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.fill
    val FillSelected: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.fillSelected
    val Border: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.border
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.divider

    // Text
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.textSecondary
    val TextTertiary: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.textTertiary
    val TextPlaceholder: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.textPlaceholder
    val TextHint: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.textHint
    val Icon: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.icon
    val IconMuted: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.iconMuted

    // Actions
    val Primary: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.primary
    val OnPrimary: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.onPrimary
    val Menu: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.menu
    val Scrim: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.scrim

    // Hero (onboarding sky). The same in both modes, except where it fades into the page.
    val SkyTop = Color(0xFF0B98F5)
    val SkyGlow = Color(0xFF5CC3FF)
    val SkyFade: Color @Composable @ReadOnlyComposable get() = LocalOwlexPalette.current.skyFade
    val Bubble = Color(0xFF6CCDFB)
    val BubbleText = Color(0xFFE8F8FF)
    val OnSkyButton = Color(0xFF33D1F7)      // the round menu button on blue

    // Feature accents (icon blobs on tiles). The same in both modes.
    val Graphite = Color(0xFF2B2B2B)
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
    // Comic Neue: the free (OFL) remake of Comic Sans MS, which itself may not be shipped
    // in an app. Medium falls back to Regular and SemiBold to Bold.
    private val Family = FontFamily(
        Font(R.font.comic_neue_regular, FontWeight.Normal),
        Font(R.font.comic_neue_bold, FontWeight.Bold)
    )

    val Display = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp)
    val Title = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp)
    val Greeting = TextStyle(fontFamily = Family, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp)
    val GreetingSub = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 18.sp, lineHeight = 24.sp)
    val Tile = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp)
    val Button = TextStyle(fontFamily = Family, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val TopTitle = TextStyle(fontFamily = Family, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp)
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
