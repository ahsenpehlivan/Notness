package com.notsen.agust.engine.canvas

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import com.notsen.agust.data.model.DrawingStroke
import com.notsen.agust.data.model.PageTemplate
import com.notsen.agust.data.model.StrokePoint
import com.notsen.agust.data.model.ToolType
import kotlin.math.hypot

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TabletDrawingCanvas(
    state: CanvasState,
    backgroundBitmap: Bitmap?,
    template: PageTemplate,
    paperWidth: Float = 1600f,
    paperHeight: Float = 2262f, // A4 ratio default
    modifier: Modifier = Modifier
) {
    // Multi-touch tracking for pinch & pan
    var prevFocusX = remember { 0f }
    var prevFocusY = remember { 0f }
    var prevSpan = remember { 0f }
    var isPinching = remember { false }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFFE2E8F0)) // Background surrounding the paper
            .pointerInteropFilter { motionEvent ->
                val pointerCount = motionEvent.pointerCount

                if (pointerCount >= 2) {
                    // Pinch-to-zoom and Pan
                    val x0 = motionEvent.getX(0)
                    val y0 = motionEvent.getY(0)
                    val x1 = motionEvent.getX(1)
                    val y1 = motionEvent.getY(1)

                    val focusX = (x0 + x1) / 2f
                    val focusY = (y0 + y1) / 2f
                    val span = hypot(x0 - x1, y0 - y1)

                    when (motionEvent.actionMasked) {
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            isPinching = true
                            prevFocusX = focusX
                            prevFocusY = focusY
                            prevSpan = span
                            // If a stroke was started by one finger, cancel it
                            state.currentStroke = null
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (prevSpan > 10f && span > 10f) {
                                val scaleFactor = span / prevSpan
                                val newZoom = (state.zoom * scaleFactor).coerceIn(0.5f, 5.0f)

                                val dx = focusX - prevFocusX
                                val dy = focusY - prevFocusY

                                state.zoom = newZoom
                                state.panOffset += Offset(dx, dy)
                            }
                            prevFocusX = focusX
                            prevFocusY = focusY
                            prevSpan = span
                        }
                        MotionEvent.ACTION_POINTER_UP -> {
                            isPinching = false
                        }
                    }
                    return@pointerInteropFilter true
                }

                // Single pointer handling
                if (isPinching) {
                    if (motionEvent.actionMasked == MotionEvent.ACTION_UP) {
                        isPinching = false
                    }
                    return@pointerInteropFilter true
                }

                val toolType = motionEvent.getToolType(0)
                val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS ||
                               toolType == MotionEvent.TOOL_TYPE_ERASER

                // If stylus-only mode is active and user touches with finger, pan the canvas
                if (state.stylusOnlyMode && !isStylus) {
                    when (motionEvent.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            prevFocusX = motionEvent.x
                            prevFocusY = motionEvent.y
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = motionEvent.x - prevFocusX
                            val dy = motionEvent.y - prevFocusY
                            state.panOffset += Offset(dx, dy)
                            prevFocusX = motionEvent.x
                            prevFocusY = motionEvent.y
                        }
                    }
                    return@pointerInteropFilter true
                }

                // Drawing or Erasing with single touch / stylus
                val screenX = motionEvent.x
                val screenY = motionEvent.y
                val pressure = motionEvent.pressure.coerceIn(0.2f, 1.5f)

                // Convert screen coord to doc coord
                val docX = (screenX - state.panOffset.x) / state.zoom
                val docY = (screenY - state.panOffset.y) / state.zoom
                val point = StrokePoint(docX, docY, pressure)

                when (motionEvent.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (state.activeTool == ToolType.ERASER || toolType == MotionEvent.TOOL_TYPE_ERASER) {
                            state.startEraserGesture(point)
                        } else {
                            state.startStroke(point)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (state.activeTool == ToolType.ERASER || toolType == MotionEvent.TOOL_TYPE_ERASER) {
                            state.eraseAt(point)
                        } else {
                            state.appendPoint(point)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (state.activeTool == ToolType.ERASER || toolType == MotionEvent.TOOL_TYPE_ERASER) {
                            state.endEraserGesture()
                        } else {
                            state.endStroke()
                        }
                    }
                }
                true
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
            // Apply pan and zoom transforms
            translate(left = state.panOffset.x, top = state.panOffset.y) {
                scale(scale = state.zoom, pivot = Offset.Zero) {
                    // Draw Background (PDF / Image / Template)
                    if (backgroundBitmap != null && !backgroundBitmap.isRecycled) {
                        val imageBitmap = backgroundBitmap.asImageBitmap()
                        drawImage(
                            image = imageBitmap,
                            topLeft = Offset.Zero
                        )
                    } else {
                        PaperBackgroundDrawer.drawTemplate(
                            drawScope = this,
                            template = template,
                            width = paperWidth,
                            height = paperHeight
                        )
                    }

                    // Draw completed strokes
                    for (stroke in state.strokes) {
                        drawStroke(this, stroke)
                    }

                    // Draw stroke in progress
                    state.currentStroke?.let { strokeInProgress ->
                        drawStroke(this, strokeInProgress)
                    }
                }
            }
        }
    }
}

private fun drawStroke(drawScope: DrawScope, stroke: DrawingStroke) {
    if (stroke.points.isEmpty()) return

    val baseColor = Color(stroke.colorHex.toInt())
    val color = baseColor.copy(alpha = stroke.alpha)
    val cap = if (stroke.tool == ToolType.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round
    val blendMode = if (stroke.tool == ToolType.HIGHLIGHTER) BlendMode.Multiply else BlendMode.SrcOver
    val strokeStyle = Stroke(
        width = stroke.strokeWidth,
        cap = cap,
        join = StrokeJoin.Round
    )

    if (stroke.points.size == 1) {
        val p = stroke.points[0]
        drawScope.drawCircle(
            color = color,
            radius = stroke.strokeWidth / 2f,
            center = Offset(p.x, p.y),
            blendMode = blendMode
        )
        return
    }

    val p0 = stroke.points[0]
    val p1 = stroke.points[1]

    when (stroke.tool) {
        ToolType.SHAPE_LINE -> {
            drawScope.drawLine(
                color = color,
                start = Offset(p0.x, p0.y),
                end = Offset(p1.x, p1.y),
                strokeWidth = stroke.strokeWidth,
                cap = StrokeCap.Round,
                blendMode = blendMode
            )
        }
        ToolType.SHAPE_ARROW -> {
            val start = Offset(p0.x, p0.y)
            val end = Offset(p1.x, p1.y)
            drawScope.drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = stroke.strokeWidth,
                cap = StrokeCap.Round,
                blendMode = blendMode
            )
            val angle = kotlin.math.atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val arrowLength = (stroke.strokeWidth * 4.5f).coerceIn(16f, 36f)
            val arrowAngle = Math.PI / 6.0
            val x1 = end.x - arrowLength * kotlin.math.cos(angle - arrowAngle).toFloat()
            val y1 = end.y - arrowLength * kotlin.math.sin(angle - arrowAngle).toFloat()
            val x2 = end.x - arrowLength * kotlin.math.cos(angle + arrowAngle).toFloat()
            val y2 = end.y - arrowLength * kotlin.math.sin(angle + arrowAngle).toFloat()
            val arrowPath = Path().apply {
                moveTo(end.x, end.y)
                lineTo(x1, y1)
                moveTo(end.x, end.y)
                lineTo(x2, y2)
            }
            drawScope.drawPath(arrowPath, color = color, style = strokeStyle, blendMode = blendMode)
        }
        ToolType.SHAPE_RECTANGLE -> {
            val left = kotlin.math.min(p0.x, p1.x)
            val top = kotlin.math.min(p0.y, p1.y)
            val w = kotlin.math.abs(p1.x - p0.x)
            val h = kotlin.math.abs(p1.y - p0.y)
            drawScope.drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = strokeStyle,
                blendMode = blendMode
            )
        }
        ToolType.SHAPE_CIRCLE -> {
            val left = kotlin.math.min(p0.x, p1.x)
            val top = kotlin.math.min(p0.y, p1.y)
            val w = kotlin.math.abs(p1.x - p0.x)
            val h = kotlin.math.abs(p1.y - p0.y)
            drawScope.drawOval(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = strokeStyle,
                blendMode = blendMode
            )
        }
        ToolType.SHAPE_TRIANGLE -> {
            val minX = kotlin.math.min(p0.x, p1.x)
            val maxX = kotlin.math.max(p0.x, p1.x)
            val minY = kotlin.math.min(p0.y, p1.y)
            val maxY = kotlin.math.max(p0.y, p1.y)
            val path = Path().apply {
                moveTo((minX + maxX) / 2f, minY)
                lineTo(minX, maxY)
                lineTo(maxX, maxY)
                close()
            }
            drawScope.drawPath(path, color = color, style = strokeStyle, blendMode = blendMode)
        }
        else -> {
            // Freehand stroke (PEN, FOUNTAIN, BRUSH, HIGHLIGHTER)
            val path = Path()
            path.moveTo(stroke.points[0].x, stroke.points[0].y)

            for (i in 1 until stroke.points.size) {
                val pt0 = stroke.points[i - 1]
                val pt1 = stroke.points[i]
                val midX = (pt0.x + pt1.x) / 2f
                val midY = (pt0.y + pt1.y) / 2f
                path.quadraticTo(pt0.x, pt0.y, midX, midY)
            }

            val last = stroke.points.last()
            path.lineTo(last.x, last.y)

            drawScope.drawPath(
                path = path,
                color = color,
                style = strokeStyle,
                blendMode = blendMode
            )
        }
    }
}
