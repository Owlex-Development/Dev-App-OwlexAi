package com.owlex.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** Maps the Owlex tokens onto Material so stock widgets (menus, dialogs) match. */
@Composable
fun OwlexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = OwlexColors.Primary,
            onPrimary = OwlexColors.OnPrimary,
            background = OwlexColors.Background,
            onBackground = OwlexColors.TextPrimary,
            surface = OwlexColors.Surface,
            onSurface = OwlexColors.TextPrimary,
            surfaceContainer = OwlexColors.Surface,
            onSurfaceVariant = OwlexColors.TextSecondary,
            outline = OwlexColors.Border,
            error = OwlexColors.Error
        ),
        content = content
    )
}
