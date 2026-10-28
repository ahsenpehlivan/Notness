package com.notsen.agust.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalNotsenTheme = staticCompositionLocalOf { NotsenThemeId.CHARCOAL }

@Composable
fun NotsenAgustTheme(
    themeId: NotsenThemeId = NotsenThemeId.CHARCOAL,
    content: @Composable () -> Unit
) {
    val colorScheme = if (themeId.isDark) {
        darkColorScheme(
            primary = themeId.accentPrimary,
            onPrimary = Color.White,
            primaryContainer = themeId.accentPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = themeId.accentHover,
            secondary = themeId.textSecondary,
            onSecondary = themeId.textPrimary,
            background = themeId.bgPrimary,
            onBackground = themeId.textPrimary,
            surface = themeId.bgSecondary,
            onSurface = themeId.textPrimary,
            surfaceVariant = themeId.bgTertiary,
            onSurfaceVariant = themeId.textSecondary,
            outline = themeId.glassBorder
        )
    } else {
        lightColorScheme(
            primary = themeId.accentPrimary,
            onPrimary = Color.White,
            primaryContainer = themeId.accentPrimary.copy(alpha = 0.15f),
            onPrimaryContainer = themeId.accentPrimary,
            secondary = themeId.textSecondary,
            onSecondary = Color.White,
            background = themeId.bgPrimary,
            onBackground = themeId.textPrimary,
            surface = themeId.bgSecondary,
            onSurface = themeId.textPrimary,
            surfaceVariant = themeId.bgTertiary,
            onSurfaceVariant = themeId.textSecondary,
            outline = themeId.glassBorder
        )
    }

    CompositionLocalProvider(LocalNotsenTheme provides themeId) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
