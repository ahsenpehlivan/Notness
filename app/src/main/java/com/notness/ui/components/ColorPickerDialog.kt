package com.notness.ui.components

import androidx.compose.ui.unit.em

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AcademicPalette = listOf(
    // Koyu & Klasik
    Color(0xFF0F172A), // Kömür Siyahı
    Color(0xFF475569), // Grafit Grisi
    Color(0xFF1E3A8A), // Koyu Lacivert
    Color(0xFF1D4ED8), // Mavi
    Color(0xFF0284C7), // Gökyüzü Mavisi
    Color(0xFF0D9488), // Turkuaz
    Color(0xFF059669), // Zümrüt Yeşili
    Color(0xFF15803D), // Orman Yeşili
    Color(0xFF881337), // Bordo
    Color(0xFFDC2626), // Kırmızı
    Color(0xFFEA580C), // Turuncu
    Color(0xFFD97706), // Amber
    Color(0xFF7C3AED), // Mor
    Color(0xFFDB2777), // Fuşya Pembe
    Color(0xFF78350F), // Kahverengi

    // Fosforlu & Pastel
    Color(0xFFFACC15), // Fosforlu Sarı
    Color(0xFFFEF08A), // Pastel Sarı
    Color(0xFF4ADE80), // Fosforlu Yeşil
    Color(0xFFA7F3D0), // Pastel Nane
    Color(0xFFF472B6), // Fosforlu Pembe
    Color(0xFFFBCFE8), // Pastel Pembe
    Color(0xFFBAE6FD), // Pastel Açık Mavi
    Color(0xFFDDD6FE), // Pastel Lavanta
    Color(0xFFFED7AA)  // Pastel Şeftali
)

@Composable
fun ColorPickerDialog(
    currentColor: Color,
    onDismiss: () -> Unit,
    onColorSelected: (Color) -> Unit
) {
    var selectedColor by remember { mutableStateOf(currentColor) }

    var r by remember { mutableFloatStateOf(currentColor.red * 255f) }
    var g by remember { mutableFloatStateOf(currentColor.green * 255f) }
    var b by remember { mutableFloatStateOf(currentColor.blue * 255f) }

    fun updateRgb(newR: Float, newG: Float, newB: Float) {
        r = newR
        g = newG
        b = newB
        selectedColor = Color(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                "Renk Paleti ve Seçici",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Live Color Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(selectedColor)
                            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Seçilen Renk",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(
                                "#%02X%02X%02X",
                                (selectedColor.red * 255).toInt(),
                                (selectedColor.green * 255).toInt(),
                                (selectedColor.blue * 255).toInt()
                            ),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "DERS VE ÇİZİM RENKLERİ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Grid of 24 Preset Colors
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chunked = AcademicPalette.chunked(6)
                    chunked.forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowColors.forEach { col ->
                                val isSelected = selectedColor == col
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .clickable {
                                            selectedColor = col
                                            r = col.red * 255f
                                            g = col.green * 255f
                                            b = col.blue * 255f
                                        }
                                        .then(
                                            if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(modifier = Modifier.height(14.dp))

                // Custom RGB Sliders
                Text(
                    text = "ÖZEL RENK AYARI (RGB)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Red Slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("K", fontWeight = FontWeight.Bold, color = Color.Red, fontSize = 13.sp, modifier = Modifier.width(20.dp))
                    Slider(
                        value = r,
                        onValueChange = { updateRgb(it, g, b) },
                        valueRange = 0f..255f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color.Red, activeTrackColor = Color.Red)
                    )
                    Text("${r.toInt()}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(32.dp))
                }

                // Green Slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Y", fontWeight = FontWeight.Bold, color = Color(0xFF16A34A), fontSize = 13.sp, modifier = Modifier.width(20.dp))
                    Slider(
                        value = g,
                        onValueChange = { updateRgb(r, it, b) },
                        valueRange = 0f..255f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF16A34A), activeTrackColor = Color(0xFF16A34A))
                    )
                    Text("${g.toInt()}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(32.dp))
                }

                // Blue Slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("M", fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), fontSize = 13.sp, modifier = Modifier.width(20.dp))
                    Slider(
                        value = b,
                        onValueChange = { updateRgb(r, g, it) },
                        valueRange = 0f..255f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF2563EB))
                    )
                    Text("${b.toInt()}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(32.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onColorSelected(selectedColor)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Rengi Kullan", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
