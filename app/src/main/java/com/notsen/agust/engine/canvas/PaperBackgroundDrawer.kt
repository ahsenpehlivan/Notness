package com.notsen.agust.engine.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.notsen.agust.data.model.PageTemplate

object PaperBackgroundDrawer {

    private val gridLineColor = Color(0xFFE2E8F0) // Subtle Slate-200
    private val marginLineColor = Color(0xFFFFCDD2) // Soft Red Margin
    private val dotColor = Color(0xFFCBD5E1) // Slate-300

    fun drawTemplate(
        drawScope: DrawScope,
        template: PageTemplate,
        width: Float,
        height: Float
    ) {
        // Draw crisp paper background
        drawScope.drawRect(
            color = Color.White,
            topLeft = Offset.Zero,
            size = androidx.compose.ui.geometry.Size(width, height)
        )

        when (template) {
            PageTemplate.BLANK -> {
                // Just clean white paper
            }
            PageTemplate.GRID -> {
                val step = 40f
                var x = step
                while (x < width) {
                    drawScope.drawLine(
                        color = gridLineColor,
                        start = Offset(x, 0f),
                        end = Offset(x, height),
                        strokeWidth = 1f
                    )
                    x += step
                }
                var y = step
                while (y < height) {
                    drawScope.drawLine(
                        color = gridLineColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
            PageTemplate.LINED -> {
                val step = 48f
                // Red margin line on left
                val marginX = 120f
                if (width > marginX) {
                    drawScope.drawLine(
                        color = marginLineColor,
                        start = Offset(marginX, 0f),
                        end = Offset(marginX, height),
                        strokeWidth = 2f
                    )
                }
                var y = 100f
                while (y < height) {
                    drawScope.drawLine(
                        color = gridLineColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.2f
                    )
                    y += step
                }
            }
            PageTemplate.DOTTED -> {
                val step = 40f
                var x = step
                while (x < width) {
                    var y = step
                    while (y < height) {
                        drawScope.drawCircle(
                            color = dotColor,
                            radius = 1.8f,
                            center = Offset(x, y)
                        )
                        y += step
                    }
                    x += step
                }
            }
        }
    }
}
