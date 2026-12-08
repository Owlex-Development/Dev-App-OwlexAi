package com.owlex.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Light, dark, or whatever the system uses. Saved in [com.owlex.ai.Settings]. */
enum class ThemeMode { System, Light, Dark }

/**
 * Provides the Owlex palette for [dark] and maps it onto Material, so stock widgets
 * (menus, dialogs) match.
 */
@Composable
fun OwlexTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalOwlexPalette provides palette) {
        MaterialTheme(
            colorScheme = base.copy(
                primary = palette.primary,
                onPrimary = palette.onPrimary,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceContainer = palette.surface,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.border,
                error = OwlexColors.Error
            ),
            content = content
        )
    }
}
