package com.notness.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.notness.R

/*
 * Notness tasarım dili — notsen.com tanıtım sitesinden birebir alınmıştır:
 * sıcak kömür zemin, Notness mavisi parıltılar, Plus Jakarta Sans başlıklar,
 * Inter gövde metni, el yazısı (Caveat) mürekkep vurguları, hap biçimli butonlar
 * ve ince "--line" kenarlıklı yüzeyler.
 */

object NotnessFonts {
    val Jakarta = FontFamily(
        Font(R.font.jakarta_medium, FontWeight.Medium),
        Font(R.font.jakarta_semibold, FontWeight.SemiBold),
        Font(R.font.jakarta_bold, FontWeight.Bold),
        Font(R.font.jakarta_extrabold, FontWeight.ExtraBold)
    )
    val Inter = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold)
    )
    val Hand = FontFamily(Font(R.font.caveat_semibold, FontWeight.SemiBold))
}

/** Site'deki --title-grad: beyazdan Notness mürekkebine akan başlık gradyanı. */
val NotnessTitleGradient = Brush.linearGradient(
    colors = listOf(Color(0xFFFFFFFF), Color(0xFFC8D1FF), Color(0xFF7F94FF))
)

/** Pill shape (border-radius: 999px). */
val PillShape = RoundedCornerShape(percent = 50)

/** Site'deki --r-lg (22px) kart köşesi. */
val CardShape = RoundedCornerShape(22.dp)

/** Mevcut temaya göre site token'ları. */
object NotnessTokens {
    val line: Color @Composable get() = MaterialTheme.colorScheme.outline
    val lineStrong: Color @Composable get() =
        if (LocalNotnessTheme.current.isDark) Color(0x2EFFECE6) else Color(0x33000000)
    val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
    val ink: Color @Composable get() = LocalNotnessTheme.current.accentHover
    val textMuted: Color @Composable get() = LocalNotnessTheme.current.textMuted
}

/**
 * Hero parıltısı: üst-solda accent renginde, üst-ortada sıcak beyaz yumuşak ışık
 * (.heroGlow / .productScene::before radial-gradient katmanları).
 */
fun Modifier.ambientGlow(accent: Color, isDark: Boolean = true): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val a = if (isDark) 0.38f else 0.16f
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = a), Color.Transparent),
            center = Offset(w * 0.12f, h * 0.02f),
            radius = w * 0.95f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = a * 0.55f), Color.Transparent),
            center = Offset(w * 1.0f, h * 0.18f),
            radius = w * 0.7f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFECE6).copy(alpha = if (isDark) 0.06f else 0f), Color.Transparent),
            center = Offset(w * 0.5f, 0f),
            radius = w * 0.6f
        )
    )
}

/**
 * Butonun altına düşen renkli parıltı (box-shadow: 0 10px 30px -10px glow).
 * API 28+ cihazlarda gölge accent renginde çizilir.
 */
fun Modifier.glowShadow(color: Color, alpha: Float = 0.55f, shape: Shape = PillShape, elevation: Dp = 16.dp): Modifier =
    this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = color.copy(alpha = alpha),
        spotColor = color.copy(alpha = (alpha + 0.35f).coerceAtMost(1f))
    )

/** Yarı saydam cam yüzey + ince kenarlık (.subbrand / .badge). */
fun Modifier.glass(shape: Shape, fill: Color, border: Color): Modifier =
    this.clip(shape).background(fill).border(1.dp, border, shape)

/** Notness logo işareti: hafif eğik mavi kart üstünde el yazısı N. */
@Composable
fun NotnessLogoMark(size: Dp = 34.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.86f)
                .rotate(-8f)
                .glowShadow(NotnessAccent, 0.6f, RoundedCornerShape(size * 0.26f), size * 0.3f)
                .clip(RoundedCornerShape(size * 0.26f))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF5B74F5), Color(0xFF3651D6)))
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "N",
                color = Color.White,
                fontFamily = NotnessFonts.Hand,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.62f).sp,
                modifier = Modifier.rotate(-4f)
            )
        }
    }
}

/** Site'deki .btnNotness: dolu mavi hap buton + mavi parıltı. */
@Composable
fun NotnessPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val base = if (filled) modifier.glowShadow(accent) else modifier
    Row(
        modifier = base
            .heightIn(min = 44.dp)
            .clip(PillShape)
            .then(
                if (filled) Modifier.background(accent)
                else Modifier.border(1.dp, NotnessTokens.lineStrong, PillShape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

val PillButtonTextStyle = TextStyle(
    fontFamily = NotnessFonts.Jakarta,
    fontWeight = FontWeight.Bold,
    fontSize = 14.sp,
    letterSpacing = (-0.01).em
)
