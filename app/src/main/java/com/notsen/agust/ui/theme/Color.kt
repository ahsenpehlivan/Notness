package com.notsen.agust.ui.theme

import androidx.compose.ui.graphics.Color

// Notsen Design System: Theme Color Palettes
enum class NotsenThemeId(
    val label: String,
    val isDark: Boolean,
    val bgPrimary: Color,
    val bgSecondary: Color,
    val bgTertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val accentHover: Color,
    val glassBorder: Color
) {
    CHARCOAL(
        label = "Charcoal (Varsayılan)",
        isDark = true,
        bgPrimary = Color(0xFF181414),
        bgSecondary = Color(0xFF221C1C),
        bgTertiary = Color(0xFF2D2424),
        textPrimary = Color(0xFFF5F0F0),
        textSecondary = Color(0xFFB09898),
        textMuted = Color(0xFF7A6868),
        accentPrimary = Color(0xFFE63946),
        accentHover = Color(0xFFFF4D5B),
        glassBorder = Color(0x2BFFFFFF)
    ),
    MIDNIGHT(
        label = "Midnight",
        isDark = true,
        bgPrimary = Color(0xFF0D1117),
        bgSecondary = Color(0xFF161B22),
        bgTertiary = Color(0xFF21262D),
        textPrimary = Color(0xFFE6EDF3),
        textSecondary = Color(0xFF8B949E),
        textMuted = Color(0xFF5A626C),
        accentPrimary = Color(0xFFE63946),
        accentHover = Color(0xFFFF4D5B),
        glassBorder = Color(0x26FFFFFF)
    ),
    CREAM_SLATE(
        label = "Cream & Slate",
        isDark = false,
        bgPrimary = Color(0xFFF8F6F1),
        bgSecondary = Color(0xFFFFFFFF),
        bgTertiary = Color(0xFFEDEAE2),
        textPrimary = Color(0xFF1E293B),
        textSecondary = Color(0xFF475569),
        textMuted = Color(0xFF94A3B8),
        accentPrimary = Color(0xFFE63946),
        accentHover = Color(0xFFC1121F),
        glassBorder = Color(0x1A000000)
    ),
    CYBERPUNK(
        label = "Cyberpunk",
        isDark = true,
        bgPrimary = Color(0xFF09090B),
        bgSecondary = Color(0xFF121217),
        bgTertiary = Color(0xFF181820),
        textPrimary = Color(0xFFFDF8F5),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF71717A),
        accentPrimary = Color(0xFFF000FF),
        accentHover = Color(0xFFFF33FF),
        glassBorder = Color(0x33F000FF)
    ),
    NORDIC(
        label = "Nordic",
        isDark = true,
        bgPrimary = Color(0xFF2E3440),
        bgSecondary = Color(0xFF3B4252),
        bgTertiary = Color(0xFF434C5E),
        textPrimary = Color(0xFFECEFF4),
        textSecondary = Color(0xFFE5E9F0),
        textMuted = Color(0xFFD8DEE9),
        accentPrimary = Color(0xFF88C0D0),
        accentHover = Color(0xFF8FBCBB),
        glassBorder = Color(0x26ECEFF4)
    ),
    DEEP_OCEAN(
        label = "Deep Ocean",
        isDark = true,
        bgPrimary = Color(0xFF0A1128),
        bgSecondary = Color(0xFF0F1A3B),
        bgTertiary = Color(0xFF142451),
        textPrimary = Color(0xFFE0F2FE),
        textSecondary = Color(0xFFBAE6FD),
        textMuted = Color(0xFF7DD3FC),
        accentPrimary = Color(0xFF0EA5E9),
        accentHover = Color(0xFF38BDF8),
        glassBorder = Color(0x26E0F2FE)
    ),
    SUNSET(
        label = "Sunset",
        isDark = true,
        bgPrimary = Color(0xFF1A0B2E),
        bgSecondary = Color(0xFF24113D),
        bgTertiary = Color(0xFF30164D),
        textPrimary = Color(0xFFFFE5E5),
        textSecondary = Color(0xFFFFB3B3),
        textMuted = Color(0xFFE5989B),
        accentPrimary = Color(0xFFFF6B6B),
        accentHover = Color(0xFFFF8E53),
        glassBorder = Color(0x33FF6B6B)
    )
}

// Global Brand Constants matching Notsen Design System
val NotsenAccent = Color(0xFFE63946)
val NotsenAccentHover = Color(0xFFFF4D5B)
val NotsenAccentMuted = Color(0x26E63946)

// Default Charcoal theme values
val NotsenCharcoalBg = Color(0xFF181414)
val NotsenCharcoalCard = Color(0xFF221C1C)
val NotsenCharcoalCardInner = Color(0xFF2D2424)
val NotsenCharcoalBorder = Color(0x26FFFFFF)
val NotsenTextPrimary = Color(0xFFF5F0F0)
val NotsenTextSecondary = Color(0xFFB09898)
val NotsenTextMuted = Color(0xFF7A6868)

// Legacy aliases for backward compatibility across components
val BrandBlue = NotsenAccent
val BrandBlueDark = NotsenAccentHover
val BrandBlueLight = Color(0x2E, 0x1C, 0x1C, 0xFF)

val Slate900 = Color(0xFF181414)
val Slate800 = Color(0xFF221C1C)
val Slate700 = Color(0xFFB09898)
val Slate600 = Color(0xFF8A7A7A)
val Slate400 = Color(0xFF7A6868)
val Slate200 = Color(0xFF3A3030)
val Slate100 = Color(0xFF2A2222)
val Slate50 = Color(0xFF1E1818)

val EmeraldGreen = Color(0xFF059669)
val AmberOrange = Color(0xFFD97706)
val RoseRed = Color(0xFFE63946)
val PurpleViolet = Color(0xFF9333EA)
