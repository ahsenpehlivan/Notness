package com.notness.engine.canvas

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.notness.data.model.DrawingStroke
import com.notness.data.model.EraserMode
import com.notness.data.model.PageTemplate
import com.notness.data.model.StrokePoint
import com.notness.data.model.ToolType
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PageBounds(
    val pageIndex: Int,
    val topY: Float,
    val height: Float
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TabletDrawingCanvas(
    state: CanvasState,
    backgroundBitmap: Bitmap? = null,
    pageBitmaps: Map<Int, Bitmap?> = emptyMap(),
    template: PageTemplate,
    totalPages: Int = 1,
    paperWidth: Float = 1600f,
    paperHeight: Float = 2262f, // A4 ratio default
    pageAspectRatios: Map<Int, Float> = emptyMap(),
    pageSpacing: Float = 48f,
    onVisiblePageChanged: ((Int) -> Unit)? = null,
    onStrokeFinished: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Multi-touch tracking for pinch & pan
    var prevFocusX by remember { mutableFloatStateOf(0f) }
    var prevFocusY by remember { mutableFloatStateOf(0f) }
    var prevSpan by remember { mutableFloatStateOf(0f) }
    var isPinching by remember { mutableStateOf(false) }

    var canvasWidth by remember { mutableFloatStateOf(1080f) }
    var canvasHeight by remember { mutableFloatStateOf(1920f) }

    var lastLassoDragX by remember { mutableFloatStateOf(0f) }
    var lastLassoDragY by remember { mutableFloatStateOf(0f) }

    // Precalculate vertical positions of each page in continuous scroll mode (reacts to SnapshotStateMap updates)
    val pageBoundsList by remember(totalPages, paperWidth, paperHeight, pageSpacing) {
        derivedStateOf {
            val list = ArrayList<PageBounds>(totalPages.coerceAtLeast(1))
            var currentY = 24f // Initial top margin
            for (i in 0 until totalPages.coerceAtLeast(1)) {
                val ratio = pageAspectRatios[i] ?: (paperHeight / paperWidth)
                val h = paperWidth * ratio
                list.add(PageBounds(i, currentY, h))
                currentY += h + pageSpacing
            }
            list
        }
    }

    fun findPageIndex(docY: Float): Int {
        if (pageBoundsList.isEmpty()) return 0
        for (pb in pageBoundsList) {
            if (docY >= pb.topY - pageSpacing / 2f && docY < pb.topY + pb.height + pageSpacing / 2f) {
                return pb.pageIndex
            }
        }
        return if (docY < (pageBoundsList.firstOrNull()?.topY ?: 0f)) {
            0
        } else {
            pageBoundsList.last().pageIndex
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { size ->
                canvasWidth = size.width.toFloat()
                canvasHeight = size.height.toFloat()
            }
            .pointerInteropFilter { motionEvent ->
                val pointerCount = motionEvent.pointerCount

                if (pointerCount >= 2) {
                    // Two fingers: Pinch-to-zoom and Pan across all pages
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
                            state.currentStroke = null
                            state.clearEraserCursor()
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (prevSpan > 10f && span > 10f) {
                                val scaleFactor = span / prevSpan
                                val newZoom = (state.zoom * scaleFactor).coerceIn(0.4f, 5.0f)

                                val dx = focusX - prevFocusX
                                val dy = focusY - prevFocusY

                                state.zoom = newZoom
                                state.panOffset += Offset(dx, dy)

                                if (state.isContinuousMode) {
                                    val centerDocY = (-state.panOffset.y + canvasHeight / 2f) / state.zoom
                                    val visiblePage = findPageIndex(centerDocY)
                                    onVisiblePageChanged?.invoke(visiblePage)
                                }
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
                val isEraserHardware = toolType == MotionEvent.TOOL_TYPE_ERASER

                val shouldPan = state.isHandToolActive || (state.stylusOnlyMode && !isStylus)

                // PALM REJECTION
                if (state.stylusOnlyMode && !isStylus && !state.isHandToolActive && motionEvent.actionMasked == MotionEvent.ACTION_DOWN) {
                    val touchSize = motionEvent.getSize(0)
                    if (touchSize > 0.5f) {
                        return@pointerInteropFilter true
                    }
                }

                if (shouldPan) {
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

                            if (state.isContinuousMode) {
                                val centerDocY = (-state.panOffset.y + canvasHeight / 2f) / state.zoom
                                val visiblePage = findPageIndex(centerDocY)
                                onVisiblePageChanged?.invoke(visiblePage)
                            }
                        }
                    }
                    return@pointerInteropFilter true
                }

                // Drawing, Lasso, or Erasing
                val screenX = motionEvent.x
                val screenY = motionEvent.y
                val pressure = motionEvent.pressure.coerceIn(0.2f, 1.5f)

                val docX = (screenX - state.panOffset.x) / state.zoom
                val docY = (screenY - state.panOffset.y) / state.zoom

                val targetPageIndex = if (state.isContinuousMode) {
                    findPageIndex(docY)
                } else {
                    state.activeStrokePageIndex
                }

                val targetTopY = if (state.isContinuousMode) {
                    pageBoundsList.getOrNull(targetPageIndex)?.topY ?: 0f
                } else {
                    0f
                }

                val localX = docX
                val localY = docY - targetTopY
                val localPoint = StrokePoint(localX, localY, pressure)

                when (motionEvent.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (state.activeTool == ToolType.LASSO) {
                            state.clearEraserCursor()
                            val bounds = state.selectionBounds
                            if (bounds != null && bounds.contains(Offset(localX, localY))) {
                                state.isDraggingSelection = true
                                lastLassoDragX = localX
                                lastLassoDragY = localY
                            } else {
                                state.clearSelection()
                                state.startStroke(targetPageIndex, localPoint)
                            }
                        } else if ((state.activeTool == ToolType.ERASER || isEraserHardware)) {
                            state.updateEraserCursor(Offset(screenX, screenY), isPressed = true)
                            state.startEraserGesture(targetPageIndex, localPoint)
                        } else {
                            state.clearEraserCursor()
                            state.startStroke(targetPageIndex, localPoint)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (state.activeTool == ToolType.LASSO && state.isDraggingSelection) {
                            val dx = localX - lastLassoDragX
                            val dy = localY - lastLassoDragY
                            state.moveSelectedStrokes(state.selectionPageIndex, dx, dy)
                            lastLassoDragX = localX
                            lastLassoDragY = localY
                        } else if ((state.activeTool == ToolType.ERASER || isEraserHardware)) {
                            state.updateEraserCursor(Offset(screenX, screenY), isPressed = true)
                            state.eraseAt(targetPageIndex, localPoint)
                        } else {
                            val activePage = state.activeStrokePageIndex
                            val activeTop = if (state.isContinuousMode) {
                                pageBoundsList.getOrNull(activePage)?.topY ?: 0f
                            } else {
                                0f
                            }
                            state.appendPoint(StrokePoint(docX, docY - activeTop, pressure))
                        }
                    }
                    MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_ENTER -> {
                        if (state.activeTool == ToolType.ERASER || isEraserHardware) {
                            state.updateEraserCursor(Offset(screenX, screenY), isPressed = false)
                        } else if (state.eraserScreenPosition != null) {
                            state.clearEraserCursor()
                        }
                    }
                    MotionEvent.ACTION_HOVER_EXIT -> {
                        state.clearEraserCursor()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (state.activeTool == ToolType.LASSO && state.isDraggingSelection) {
                            state.isDraggingSelection = false
                            onStrokeFinished?.invoke(state.selectionPageIndex)
                        } else if ((state.activeTool == ToolType.ERASER || isEraserHardware)) {
                            state.clearEraserCursor()
                            val modifiedPage = state.endEraserGesture()
                            if (modifiedPage != null) {
                                onStrokeFinished?.invoke(modifiedPage)
                            }
                        } else {
                            val modifiedPage = state.endStroke()
                            if (modifiedPage != null) {
                                onStrokeFinished?.invoke(modifiedPage)
                            }
                        }
                    }
                }
                true
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
            translate(left = state.panOffset.x, top = state.panOffset.y) {
                scale(scale = state.zoom, pivot = Offset.Zero) {
                    if (state.isContinuousMode) {
                        val viewMinY = (-state.panOffset.y) / state.zoom - 300f
                        val viewMaxY = (-state.panOffset.y + size.height) / state.zoom + 300f

                        for (pb in pageBoundsList) {
                            val pageIdx = pb.pageIndex
                            val pageTop = pb.topY
                            val pageH = pb.height

                            val isVisible = (pageTop + pageH >= viewMinY) && (pageTop <= viewMaxY)
                            if (!isVisible) {
                                drawRect(
                                    color = Color.White,
                                    topLeft = Offset(0f, pageTop),
                                    size = Size(paperWidth, pageH)
                                )
                                drawRect(
                                    color = Color(0xFFCBD5E1),
                                    topLeft = Offset(0f, pageTop),
                                    size = Size(paperWidth, pageH),
                                    style = Stroke(2f)
                                )
                                continue
                            }

                            // 1. Draw Paper Shadow & Sheet
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(0f, pageTop),
                                size = Size(paperWidth, pageH)
                            )
                            drawRect(
                                color = Color(0xFF94A3B8),
                                topLeft = Offset(0f, pageTop),
                                size = Size(paperWidth, pageH),
                                style = Stroke(2f)
                            )

                            // 2. Draw PDF bitmap or Notebook template
                            val bmp = pageBitmaps[pageIdx] ?: if (pageIdx == 0) backgroundBitmap else null
                            if (bmp != null && !bmp.isRecycled) {
                                val imageBitmap = bmp.asImageBitmap()
                                drawImage(
                                    image = imageBitmap,
                                    dstOffset = IntOffset(0, pageTop.roundToInt()),
                                    dstSize = IntSize(
                                        paperWidth.roundToInt().coerceAtLeast(1),
                                        pageH.roundToInt().coerceAtLeast(1)
                                    )
                                )
                            } else {
                                translate(left = 0f, top = pageTop) {
                                    PaperBackgroundDrawer.drawTemplate(
                                        drawScope = this,
                                        template = template,
                                        width = paperWidth,
                                        height = pageH
                                    )
                                }
                            }

                            // 3. Draw completed strokes for this page (highlighters first behind normal text)
                            translate(left = 0f, top = pageTop) {
                                val pageStrokes = state.getPageStrokes(pageIdx)
                                val (highlighters, normalStrokes) = pageStrokes.partition { it.tool == ToolType.HIGHLIGHTER }
                                for (stroke in highlighters) {
                                    drawStroke(this, stroke)
                                }
                                for (stroke in normalStrokes) {
                                    drawStroke(this, stroke)
                                }

                                // 4. Draw current in-progress stroke
                                if (state.activeStrokePageIndex == pageIdx && state.currentStroke != null) {
                                    drawStroke(this, state.currentStroke!!)
                                }

                                // 5. Draw Lasso Selection Outline if on this page
                                if (state.selectionBounds != null && state.selectionPageIndex == pageIdx) {
                                    val b = state.selectionBounds!!
                                    drawRect(
                                        color = Color(0xFFE63946),
                                        topLeft = Offset(b.left, b.top),
                                        size = Size(b.width, b.height),
                                        style = Stroke(
                                            width = 2.5f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                        )
                                    )
                                    // 4 Corner dots
                                    val dotRadius = 5f
                                    drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.left, b.top))
                                    drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.right, b.top))
                                    drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.left, b.bottom))
                                    drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.right, b.bottom))
                                }
                            }
                        }
                    } else {
                        // Single-page mode
                        val currentIdx = state.activeStrokePageIndex
                        val singleRatio = pageAspectRatios[currentIdx] ?: (paperHeight / paperWidth)
                        val singlePageH = paperWidth * singleRatio
                        val bmp = backgroundBitmap ?: pageBitmaps[currentIdx]

                        drawRect(
                            color = Color.White,
                            topLeft = Offset.Zero,
                            size = Size(paperWidth, singlePageH)
                        )
                        drawRect(
                            color = Color(0xFFCBD5E1),
                            topLeft = Offset.Zero,
                            size = Size(paperWidth, singlePageH),
                            style = Stroke(2f)
                        )

                        if (bmp != null && !bmp.isRecycled) {
                            val imageBitmap = bmp.asImageBitmap()
                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(
                                    paperWidth.roundToInt().coerceAtLeast(1),
                                    singlePageH.roundToInt().coerceAtLeast(1)
                                )
                            )
                        } else {
                            PaperBackgroundDrawer.drawTemplate(
                                drawScope = this,
                                template = template,
                                width = paperWidth,
                                height = singlePageH
                            )
                        }

                        val pageStrokes = state.getPageStrokes(currentIdx)
                        val (highlighters, normalStrokes) = pageStrokes.partition { it.tool == ToolType.HIGHLIGHTER }
                        for (stroke in highlighters) {
                            drawStroke(this, stroke)
                        }
                        for (stroke in normalStrokes) {
                            drawStroke(this, stroke)
                        }

                        state.currentStroke?.let { strokeInProgress ->
                            drawStroke(this, strokeInProgress)
                        }

                        if (state.selectionBounds != null && state.selectionPageIndex == currentIdx) {
                            val b = state.selectionBounds!!
                            drawRect(
                                color = Color(0xFFE63946),
                                topLeft = Offset(b.left, b.top),
                                size = Size(b.width, b.height),
                                style = Stroke(
                                    width = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                )
                            )
                            val dotRadius = 5f
                            drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.left, b.top))
                            drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.right, b.top))
                            drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.left, b.bottom))
                            drawCircle(Color(0xFFE63946), radius = dotRadius, center = Offset(b.right, b.bottom))
                        }
                    }
                }
            }

            // Live Paint-Style Eraser Cursor & Classic Eraser Icon Overlay (drawn in screen space)
            state.eraserScreenPosition?.let { screenPos ->
                val radiusPx = (state.eraserRadiusInDoc * state.zoom).coerceIn(10f, 120f)
                drawPaintEraserCursor(
                    drawScope = this,
                    screenPos = screenPos,
                    trail = state.eraserTrail,
                    radiusPx = radiusPx,
                    eraserMode = state.eraserMode,
                    isPressed = state.isErasing
                )
            }
        }
    }
}

private fun drawPaintEraserCursor(
    drawScope: DrawScope,
    screenPos: Offset,
    trail: List<Offset>,
    radiusPx: Float,
    eraserMode: EraserMode,
    isPressed: Boolean
) {
    // 1. Subtle Paint-style motion trail when actively dragging the eraser
    if (isPressed && trail.size > 1) {
        val count = trail.size
        for (i in 0 until count - 1) {
            val pt = trail[i]
            val progress = (i + 1).toFloat() / count.toFloat()
            val trailAlpha = progress * 0.28f
            val trailRadius = radiusPx * (0.45f + 0.45f * progress)
            if (eraserMode == EraserMode.PRECISION) {
                val side = trailRadius * 1.75f
                drawScope.drawRoundRect(
                    color = Color.White.copy(alpha = trailAlpha * 1.4f),
                    topLeft = Offset(pt.x - side / 2f, pt.y - side / 2f),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawScope.drawRoundRect(
                    color = Color(0xFFFB7185).copy(alpha = trailAlpha),
                    topLeft = Offset(pt.x - side / 2f, pt.y - side / 2f),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(4f, 4f),
                    style = Stroke(width = 1.2f)
                )
            } else {
                drawScope.drawCircle(
                    color = Color(0xFFFB7185).copy(alpha = trailAlpha),
                    radius = trailRadius,
                    center = pt
                )
            }
        }
    }

    // 2. Active Eraser Hit-Zone (Paint-style white square/circle with high-contrast border)
    if (eraserMode == EraserMode.PRECISION) {
        // Paint-style square/rounded-box eraser zone + exact radius circle
        val boxSide = (radiusPx * 1.85f).coerceAtLeast(18f)
        val halfSide = boxSide / 2f
        val topLeft = Offset(screenPos.x - halfSide, screenPos.y - halfSide)
        val boxSize = Size(boxSide, boxSide)

        // Translucent white Paint-style eraser square fill
        drawScope.drawRoundRect(
            color = Color.White.copy(alpha = if (isPressed) 0.85f else 0.65f),
            topLeft = topLeft,
            size = boxSize,
            cornerRadius = CornerRadius(5f, 5f)
        )
        // Outer dark border (like MS Paint eraser box)
        drawScope.drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = topLeft,
            size = boxSize,
            cornerRadius = CornerRadius(5f, 5f),
            style = Stroke(width = 2.2f)
        )
        // Inner pink/coral accent border
        if (boxSide > 12f) {
            drawScope.drawRoundRect(
                color = Color(0xFFFB7185),
                topLeft = Offset(topLeft.x + 2f, topLeft.y + 2f),
                size = Size(boxSide - 4f, boxSide - 4f),
                cornerRadius = CornerRadius(3.5f, 3.5f),
                style = Stroke(width = 1.4f)
            )
        }
    } else {
        // Stroke Eraser Mode: Circle hit-zone with dashed outer ring
        drawScope.drawCircle(
            color = Color.White.copy(alpha = if (isPressed) 0.78f else 0.55f),
            radius = radiusPx,
            center = screenPos
        )
        drawScope.drawCircle(
            color = Color(0xFF0F172A),
            radius = radiusPx,
            center = screenPos,
            style = Stroke(width = 2f)
        )
        drawScope.drawCircle(
            color = Color(0xFFE63946),
            radius = (radiusPx - 2.5f).coerceAtLeast(4f),
            center = screenPos,
            style = Stroke(
                width = 1.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )
        )
    }

    // 3. Classic Angled Two-Tone Rubber Eraser Icon (Silgi İkonu) right at the cursor tip
    // Tilted at -38 degrees so its pink rubber tip touches the active erase area while the body stays clear of the finger
    val iconScale = (radiusPx / 26f).coerceIn(0.85f, 1.45f)
    val bodyLength = 42f * iconScale
    val bodyHeight = 22f * iconScale
    val tipLength = bodyLength * 0.44f
    val corner = 5f * iconScale
    val tipOffsetX = 4f * iconScale

    drawScope.withTransform({
        translate(left = screenPos.x, top = screenPos.y)
        rotate(degrees = -38f, pivot = Offset.Zero)
    }) {
        val topY = -bodyHeight / 2f

        // Soft Drop Shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.24f),
            topLeft = Offset(tipOffsetX + 2f, topY + 3.5f),
            size = Size(bodyLength, bodyHeight),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Full Eraser Base (Pink/Coral Rubber)
        drawRoundRect(
            color = Color(0xFFFB7185),
            topLeft = Offset(tipOffsetX, topY),
            size = Size(bodyLength, bodyHeight),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Top Highlight on Pink Rubber Tip
        drawRoundRect(
            color = Color(0xFFFDA4AF),
            topLeft = Offset(tipOffsetX + 2f, topY + 2.5f),
            size = Size(tipLength - 3f, bodyHeight * 0.28f),
            cornerRadius = CornerRadius(corner * 0.5f, corner * 0.5f)
        )

        // White & Blue Cardboard Sleeve (Upper-Right Half of Eraser)
        val sleeveStartX = tipOffsetX + tipLength
        val sleeveWidth = bodyLength - tipLength
        drawRoundRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(sleeveStartX, topY),
            size = Size(sleeveWidth, bodyHeight),
            cornerRadius = CornerRadius(corner * 0.8f, corner * 0.8f)
        )

        // Classic Blue Accent Band on the Sleeve
        val bandWidth = sleeveWidth * 0.48f
        drawRect(
            color = Color(0xFF3B82F6),
            topLeft = Offset(sleeveStartX + (sleeveWidth - bandWidth) * 0.45f, topY + 1.5f),
            size = Size(bandWidth, bodyHeight - 3f)
        )

        // Dividing Seam Line between Pink Rubber Tip and Sleeve
        drawLine(
            color = Color(0xFF1E293B),
            start = Offset(sleeveStartX, topY),
            end = Offset(sleeveStartX, topY + bodyHeight),
            strokeWidth = 2f
        )

        // Crisp Dark Outer Border around the whole Eraser Icon
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(tipOffsetX, topY),
            size = Size(bodyLength, bodyHeight),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = 2.2f)
        )
    }
}

private fun drawStroke(drawScope: DrawScope, stroke: DrawingStroke) {
    if (stroke.points.isEmpty()) return

    if (stroke.tool == ToolType.LASSO) {
        val lassoPath = Path()
        lassoPath.moveTo(stroke.points[0].x, stroke.points[0].y)
        for (i in 1 until stroke.points.size) {
            lassoPath.lineTo(stroke.points[i].x, stroke.points[i].y)
        }
        drawScope.drawPath(
            path = lassoPath,
            color = Color(0xFFE63946),
            style = Stroke(
                width = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        )
        return
    }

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
            val left = min(p0.x, p1.x)
            val top = min(p0.y, p1.y)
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
            val left = min(p0.x, p1.x)
            val top = min(p0.y, p1.y)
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
            val minX = min(p0.x, p1.x)
            val maxX = max(p0.x, p1.x)
            val minY = min(p0.y, p1.y)
            val maxY = max(p0.y, p1.y)
            val path = Path().apply {
                moveTo((minX + maxX) / 2f, minY)
                lineTo(minX, maxY)
                lineTo(maxX, maxY)
                close()
            }
            drawScope.drawPath(path, color = color, style = strokeStyle, blendMode = blendMode)
        }
        else -> {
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
