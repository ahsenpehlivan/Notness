package com.notness.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Typography
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em

val LocalNotnessTheme = staticCompositionLocalOf { NotnessThemeId.CHARCOAL }

@Composable
fun NotnessTheme(
    themeId: NotnessThemeId = NotnessThemeId.CHARCOAL,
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
            outline = themeId.glassBorder,
            outlineVariant = themeId.glassBorder,
            error = Color(0xFFFF6B74),
            surfaceContainer = themeId.bgSecondary,
            surfaceContainerHigh = themeId.bgSecondary,
            surfaceContainerHighest = themeId.bgTertiary,
            surfaceContainerLow = themeId.bgSecondary,
            surfaceContainerLowest = themeId.bgPrimary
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
            outline = themeId.glassBorder,
            outlineVariant = themeId.glassBorder,
            error = Color(0xFFD62839),
            surfaceContainer = themeId.bgSecondary,
            surfaceContainerHigh = themeId.bgSecondary,
            surfaceContainerHighest = themeId.bgTertiary,
            surfaceContainerLow = themeId.bgSecondary,
            surfaceContainerLowest = themeId.bgPrimary
        )
    }

    CompositionLocalProvider(LocalNotnessTheme provides themeId) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NotnessTypography,
            shapes = NotnessShapes,
            content = content
        )
    }
}

// notsen.com tipografisi: başlıklarda Plus Jakarta Sans (800/700, sıkı harf aralığı), gövdede Inter.
private val NotnessTypography: Typography = Typography().let { t ->
    fun TextStyle.display(weight: FontWeight, tracking: Float) =
        copy(fontFamily = NotnessFonts.Jakarta, fontWeight = weight, letterSpacing = tracking.em)
    fun TextStyle.body() = copy(fontFamily = NotnessFonts.Inter)
    Typography(
        displayLarge = t.displayLarge.display(FontWeight.ExtraBold, -0.04f),
        displayMedium = t.displayMedium.display(FontWeight.ExtraBold, -0.04f),
        displaySmall = t.displaySmall.display(FontWeight.ExtraBold, -0.035f),
        headlineLarge = t.headlineLarge.display(FontWeight.ExtraBold, -0.03f),
        headlineMedium = t.headlineMedium.display(FontWeight.ExtraBold, -0.03f),
        headlineSmall = t.headlineSmall.display(FontWeight.Bold, -0.025f),
        titleLarge = t.titleLarge.display(FontWeight.Bold, -0.02f),
        titleMedium = t.titleMedium.display(FontWeight.Bold, -0.015f),
        titleSmall = t.titleSmall.display(FontWeight.Bold, -0.01f),
        bodyLarge = t.bodyLarge.body(),
        bodyMedium = t.bodyMedium.body(),
        bodySmall = t.bodySmall.body(),
        labelLarge = t.labelLarge.copy(fontFamily = NotnessFonts.Jakarta, fontWeight = FontWeight.Bold),
        labelMedium = t.labelMedium.body(),
        labelSmall = t.labelSmall.body()
    )
}

// Site köşe ölçeği: --r-sm 8, --r-md 14, --r-lg 22, büyük paneller 30.
private val NotnessShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)
