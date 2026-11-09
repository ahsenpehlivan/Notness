package com.notness.ui.theme

import androidx.compose.ui.graphics.Color

// Notness Design System: Theme Color Palettes
// Carefully calibrated contrast for 100% production-ready readability
enum class NotnessThemeId(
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
        label = "Charcoal",
        isDark = true,
        bgPrimary = Color(0xFF141111),      // Derin sıcak kömür
        bgSecondary = Color(0xFF1E1818),    // Kart ve sidebar arka planı
        bgTertiary = Color(0xFF282020),     // Kart içi öğeler, inputlar
        textPrimary = Color(0xFFF9F6F6),    // Yüksek kontrastlı parlak beyaz
        textSecondary = Color(0xFFD6C7C7),  // Kolay okunan yumuşak gri-bej
        textMuted = Color(0xFF9E8A8A),      // İkincil etiketler
        accentPrimary = Color(0xFFE63946),  // Notness Mercan Kırmızısı
        accentHover = Color(0xFFFF5260),
        glassBorder = Color(0x2EFFFFFF)
    ),
    MIDNIGHT(
        label = "Midnight",
        isDark = true,
        bgPrimary = Color(0xFF0D1117),
        bgSecondary = Color(0xFF161B22),
        bgTertiary = Color(0xFF21262D),
        textPrimary = Color(0xFFF0F6FC),
        textSecondary = Color(0xFFC9D1D9),
        textMuted = Color(0xFF8B949E),
        accentPrimary = Color(0xFFE63946),
        accentHover = Color(0xFFFF5260),
        glassBorder = Color(0x26FFFFFF)
    ),
    CREAM_SLATE(
        label = "Cream",
        isDark = false,
        bgPrimary = Color(0xFFF6F4EE),
        bgSecondary = Color(0xFFFFFFFF),
        bgTertiary = Color(0xFFEAE6DC),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF334155),
        textMuted = Color(0xFF64748B),
        accentPrimary = Color(0xFFE63946),
        accentHover = Color(0xFFC1121F),
        glassBorder = Color(0x1F000000)
    ),
    NORDIC(
        label = "Nordic",
        isDark = true,
        bgPrimary = Color(0xFF242933),
        bgSecondary = Color(0xFF2E3440),
        bgTertiary = Color(0xFF3B4252),
        textPrimary = Color(0xFFECEFF4),
        textSecondary = Color(0xFFD8DEE9),
        textMuted = Color(0xFF9AA5B8),
        accentPrimary = Color(0xFF88C0D0),
        accentHover = Color(0xFF8FBCBB),
        glassBorder = Color(0x26ECEFF4)
    )
}

// Global Brand Constants matching Notness Design System
val NotnessAccent = Color(0xFFE63946)
val NotnessAccentHover = Color(0xFFFF5260)
val NotnessAccentMuted = Color(0x33E63946)

// Default Charcoal theme values
val NotnessCharcoalBg = Color(0xFF141111)
val NotnessCharcoalCard = Color(0xFF1E1818)
val NotnessCharcoalCardInner = Color(0xFF282020)
val NotnessCharcoalBorder = Color(0x2EFFFFFF)
val NotnessTextPrimary = Color(0xFFF9F6F6)
val NotnessTextSecondary = Color(0xFFD6C7C7)
val NotnessTextMuted = Color(0xFF9E8A8A)

// Theme aliasing with high-contrast readable fallback defaults
val BrandBlue = NotnessAccent
val BrandBlueDark = NotnessAccentHover
val BrandBlueLight = Color(0x38E63946)

val Slate900 = Color(0xFFF9F6F6) // Text Primary
val Slate800 = Color(0xFFE8DDDD) // Text Secondary Bold
val Slate700 = Color(0xFFD6C7C7) // Text Secondary
val Slate600 = Color(0xFFB8A4A4)
val Slate400 = Color(0xFF9E8A8A) // Text Muted
val Slate200 = Color(0x2EFFFFFF) // Subtle Border
val Slate100 = Color(0xFF282020) // Card Inner / Chip Bg
val Slate50 = Color(0xFF1E1818)  // Surface Card Bg

val EmeraldGreen = Color(0xFF10B981)
val AmberOrange = Color(0xFFF59E0B)
val RoseRed = Color(0xFFE63946)
val PurpleViolet = Color(0xFFA855F7)
