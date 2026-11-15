package com.notness.engine.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.notness.data.model.DrawingStroke
import com.notness.data.model.EraserMode
import com.notness.data.model.StrokePoint
import com.notness.data.model.ToolType
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

sealed class CanvasAction {
    data class AddStroke(val pageIndex: Int, val stroke: DrawingStroke) : CanvasAction()
    data class RemoveStrokes(val pageIndex: Int, val removed: List<DrawingStroke>) : CanvasAction()
    data class ReplacePageStrokes(
        val pageIndex: Int,
        val previousStrokes: List<DrawingStroke>,
        val newStrokes: List<DrawingStroke>
    ) : CanvasAction()
    data class ClearAll(val pageIndex: Int, val cleared: List<DrawingStroke>) : CanvasAction()
}

class CanvasState(
    initialStrokes: List<DrawingStroke> = emptyList(),
    initialStylusOnlyMode: Boolean = false,
    initialAutoShapeEnabled: Boolean = false,
    initialContinuousMode: Boolean = true,
    initialEraserMode: EraserMode = EraserMode.PRECISION,
    initialStrokeWidth: Float = 3.5f,
    initialHighlighterWidth: Float = 24f,
    initialEraserWidth: Float = 24f,
    initialActiveColor: Color = Color(0xFF0F172A)
) {
    // Stores strokes per page (0-indexed). Never pre-populate empty Page 0 before disk load!
    val pageStrokesMap = mutableStateMapOf<Int, List<DrawingStroke>>().apply {
        if (initialStrokes.isNotEmpty()) {
            put(0, initialStrokes)
        }
    }

    private val dirtyPages = mutableSetOf<Int>()

    fun markPageDirty(pageIndex: Int) {
        dirtyPages.add(pageIndex)
    }

    fun hasDirtyPages(): Boolean = synchronized(dirtyPages) { dirtyPages.isNotEmpty() }

    fun consumeDirtyPagesSnapshot(): Map<Int, List<DrawingStroke>> = synchronized(dirtyPages) {
        if (dirtyPages.isEmpty()) return emptyMap()
        val snap = dirtyPages.associateWith { pageIdx ->
            (pageStrokesMap[pageIdx] ?: emptyList()).toList()
        }
        dirtyPages.clear()
        snap
    }

    // Active page for single-page mode or currently drawing page
    var activeStrokePageIndex by mutableIntStateOf(0)

    val strokes: List<DrawingStroke>
        get() = pageStrokesMap[activeStrokePageIndex] ?: emptyList()

    var currentStroke by mutableStateOf<DrawingStroke?>(null)

    var activeTool by mutableStateOf(ToolType.PEN)
    var isHandToolActive by mutableStateOf(false) // Pan/scroll with 1 finger
    var isContinuousMode by mutableStateOf(initialContinuousMode) // Continuous scroll mode
    var isAutoShapeEnabled by mutableStateOf(initialAutoShapeEnabled) // Smart shape recognition

    var activeColor by mutableStateOf(initialActiveColor) // Slate 900
    var strokeWidth by mutableStateOf(initialStrokeWidth)
    var highlighterWidth by mutableStateOf(initialHighlighterWidth)
    var eraserWidth by mutableStateOf(initialEraserWidth)
    var eraserMode by mutableStateOf(initialEraserMode)

    var stylusOnlyMode by mutableStateOf(initialStylusOnlyMode)

    var zoom by mutableFloatStateOf(1.0f)
    var panOffset by mutableStateOf(Offset.Zero)

    // Live Eraser Cursor & Trail State (for Paint-like visual eraser icon on canvas)
    var isErasing by mutableStateOf(false)
    var eraserScreenPosition by mutableStateOf<Offset?>(null)
    val eraserTrail = mutableStateListOf<Offset>()

    val eraserRadiusInDoc: Float
        get() = if (eraserMode == EraserMode.STROKE) {
            (eraserWidth * 1.15f).coerceAtLeast(18f)
        } else {
            (eraserWidth * 0.9f).coerceAtLeast(10f)
        }

    val activeToolWidth: Float
        get() = when (activeTool) {
            ToolType.HIGHLIGHTER -> highlighterWidth
            ToolType.ERASER -> eraserWidth
            else -> strokeWidth
        }

    fun updateActiveToolWidth(newWidth: Float) {
        when (activeTool) {
            ToolType.HIGHLIGHTER -> highlighterWidth = newWidth.coerceIn(10f, 60f)
            ToolType.ERASER -> eraserWidth = newWidth.coerceIn(8f, 80f)
            else -> strokeWidth = newWidth.coerceIn(1f, 30f)
        }
    }

    fun updateEraserCursor(screenPos: Offset, isPressed: Boolean) {
        eraserScreenPosition = screenPos
        isErasing = isPressed
        if (isPressed) {
            if (eraserTrail.isEmpty() || hypot(
                    screenPos.x - eraserTrail.last().x,
                    screenPos.y - eraserTrail.last().y
                ) >= 4f
            ) {
                if (eraserTrail.size >= 10) {
                    eraserTrail.removeAt(0)
                }
                eraserTrail.add(screenPos)
            }
        } else {
            eraserTrail.clear()
        }
    }

    fun clearEraserCursor() {
        isErasing = false
        eraserScreenPosition = null
        eraserTrail.clear()
    }

    // Lasso Selection State
    val selectedStrokes = mutableStateListOf<DrawingStroke>()
    var selectionBounds by mutableStateOf<Rect?>(null)
    var selectionPageIndex by mutableIntStateOf(0)
    var isDraggingSelection by mutableStateOf(false)

    private val undoStack = mutableListOf<CanvasAction>()
    private val redoStack = mutableListOf<CanvasAction>()

    private var eraserInitialPageStrokes: List<DrawingStroke> = emptyList()
    private var eraserModifiedCurrentGesture: Boolean = false
    private var activeEraserPageIndex: Int = 0

    var undoVersion by mutableIntStateOf(0)
    var redoVersion by mutableIntStateOf(0)

    val canUndo: Boolean get() {
        return undoVersion >= 0 && (undoStack.isNotEmpty() || (pageStrokesMap[activeStrokePageIndex]?.isNotEmpty() == true))
    }

    val canRedo: Boolean get() {
        return redoVersion >= 0 && redoStack.isNotEmpty()
    }

    private fun notifyHistoryChanged() {
        undoVersion++
        redoVersion++
    }

    fun isShapeTool(tool: ToolType): Boolean {
        return tool == ToolType.SHAPE_LINE ||
               tool == ToolType.SHAPE_ARROW ||
               tool == ToolType.SHAPE_RECTANGLE ||
               tool == ToolType.SHAPE_CIRCLE ||
               tool == ToolType.SHAPE_TRIANGLE
    }

    fun setPageStrokes(pageIndex: Int, newStrokes: List<DrawingStroke>) {
        pageStrokesMap[pageIndex] = newStrokes
    }

    fun getPageStrokes(pageIndex: Int): List<DrawingStroke> {
        return pageStrokesMap[pageIndex] ?: emptyList()
    }

    fun restorePage(newStrokes: List<DrawingStroke>) {
        pageStrokesMap[activeStrokePageIndex] = newStrokes
        undoStack.clear()
        redoStack.clear()
        eraserInitialPageStrokes = emptyList()
        eraserModifiedCurrentGesture = false
        clearEraserCursor()
        currentStroke = null
        clearSelection()
        notifyHistoryChanged()
    }

    fun startStroke(pageIndex: Int, point: StrokePoint) {
        activeStrokePageIndex = pageIndex

        if (activeTool == ToolType.LASSO) {
            currentStroke = DrawingStroke(
                id = UUID.randomUUID().toString(),
                points = listOf(point),
                colorHex = 0xFFE63946,
                strokeWidth = 2.5f,
                tool = ToolType.LASSO,
                alpha = 0.9f
            )
            return
        }

        val width = when (activeTool) {
            ToolType.HIGHLIGHTER -> highlighterWidth
            ToolType.ERASER -> eraserWidth
            ToolType.FOUNTAIN -> strokeWidth * 1.25f
            ToolType.BRUSH -> strokeWidth * 1.5f
            ToolType.PEN -> strokeWidth
            else -> strokeWidth
        }
        val alpha = if (activeTool == ToolType.HIGHLIGHTER) 0.38f else 1.0f
        val color = if (activeTool == ToolType.HIGHLIGHTER) {
            if (activeColor == Color(0xFF0F172A)) Color(0xFFFACC15) else activeColor
        } else {
            activeColor
        }

        val argbLong = color.toArgb().toLong()

        currentStroke = DrawingStroke(
            id = UUID.randomUUID().toString(),
            points = listOf(point),
            colorHex = argbLong,
            strokeWidth = width,
            tool = activeTool,
            alpha = alpha
        )
    }

    fun startStroke(point: StrokePoint) {
        startStroke(activeStrokePageIndex, point)
    }

    fun appendPoint(point: StrokePoint) {
        val stroke = currentStroke ?: return
        if (isShapeTool(stroke.tool)) {
            currentStroke = stroke.copy(points = listOf(stroke.points[0], point))
        } else {
            currentStroke = stroke.copy(points = stroke.points + point)
        }
    }

    fun endStroke(): Int? {
        val stroke = currentStroke ?: return null
        val targetPage = activeStrokePageIndex

        if (stroke.tool == ToolType.LASSO) {
            selectWithLasso(targetPage, stroke.points)
            currentStroke = null
            return targetPage
        }

        if (stroke.points.size > 1 || stroke.points.isNotEmpty()) {
            // Apply Smart Shape recognition if enabled and user was using normal pen/marker
            val finalStroke = if (isAutoShapeEnabled && (stroke.tool == ToolType.PEN || stroke.tool == ToolType.FOUNTAIN || stroke.tool == ToolType.BRUSH)) {
                recognizeShape(stroke)
            } else {
                stroke
            }

            val list = pageStrokesMap[targetPage]?.toMutableList() ?: mutableListOf()
            list.add(finalStroke)
            pageStrokesMap[targetPage] = list
            synchronized(dirtyPages) { dirtyPages.add(targetPage) }

            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.AddStroke(targetPage, finalStroke))
            redoStack.clear()
            notifyHistoryChanged()
        }
        currentStroke = null
        return targetPage
    }

    // --- Smart Shape Recognition ---
    private fun recognizeShape(stroke: DrawingStroke): DrawingStroke {
        val pts = stroke.points
        if (pts.size < 6) return stroke

        val pStart = pts.first()
        val pEnd = pts.last()

        var totalLen = 0f
        for (i in 1 until pts.size) {
            totalLen += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        if (totalLen < 30f) return stroke

        val directDist = hypot(pEnd.x - pStart.x, pEnd.y - pStart.y)

        // 1. Straight Line Check
        if (directDist / totalLen > 0.88f) {
            val dx = pEnd.x - pStart.x
            val dy = pEnd.y - pStart.y
            var maxDev = 0f
            for (p in pts) {
                val dist = kotlin.math.abs(dy * p.x - dx * p.y + pEnd.x * pStart.y - pEnd.y * pStart.x) / directDist
                if (dist > maxDev) maxDev = dist
            }
            if (maxDev < 26f) {
                return stroke.copy(
                    tool = ToolType.SHAPE_LINE,
                    points = listOf(pStart, pEnd)
                )
            }
        }

        // 2. Closed Loop Check (Circle/Ellipse or Rectangle)
        if (directDist < totalLen * 0.28f && pts.size >= 10) {
            var minX = Float.MAX_VALUE
            var maxX = Float.MIN_VALUE
            var minY = Float.MAX_VALUE
            var maxY = Float.MIN_VALUE
            for (p in pts) {
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
            val w = maxX - minX
            val h = maxY - minY
            if (w > 36f && h > 36f) {
                val cx = (minX + maxX) / 2f
                val cy = (minY + maxY) / 2f
                val rx = w / 2f
                val ry = h / 2f

                var radDevSum = 0f
                for (p in pts) {
                    val normDist = hypot((p.x - cx) / rx, (p.y - cy) / ry)
                    radDevSum += kotlin.math.abs(normDist - 1.0f)
                }
                val avgDev = radDevSum / pts.size
                if (avgDev < 0.24f) {
                    return stroke.copy(
                        tool = ToolType.SHAPE_CIRCLE,
                        points = listOf(StrokePoint(minX, minY), StrokePoint(maxX, maxY))
                    )
                }

                // If roughly rectangular
                val ratio = w / h
                if (ratio in 0.3f..3.5f) {
                    return stroke.copy(
                        tool = ToolType.SHAPE_RECTANGLE,
                        points = listOf(StrokePoint(minX, minY), StrokePoint(maxX, maxY))
                    )
                }
            }
        }

        return stroke
    }

    // --- Lasso Selection Methods ---
    fun selectWithLasso(pageIndex: Int, lassoPoints: List<StrokePoint>) {
        if (lassoPoints.size < 3) return
        selectionPageIndex = pageIndex
        selectedStrokes.clear()

        var lMinX = Float.MAX_VALUE; var lMaxX = Float.MIN_VALUE
        var lMinY = Float.MAX_VALUE; var lMaxY = Float.MIN_VALUE
        for (p in lassoPoints) {
            if (p.x < lMinX) lMinX = p.x
            if (p.x > lMaxX) lMaxX = p.x
            if (p.y < lMinY) lMinY = p.y
            if (p.y > lMaxY) lMaxY = p.y
        }

        val pageStrokes = pageStrokesMap[pageIndex] ?: emptyList()
        val matched = mutableListOf<DrawingStroke>()

        for (stroke in pageStrokes) {
            var sMinX = Float.MAX_VALUE; var sMaxX = Float.MIN_VALUE
            var sMinY = Float.MAX_VALUE; var sMaxY = Float.MIN_VALUE
            for (p in stroke.points) {
                if (p.x < sMinX) sMinX = p.x
                if (p.x > sMaxX) sMaxX = p.x
                if (p.y < sMinY) sMinY = p.y
                if (p.y > sMaxY) sMaxY = p.y
            }
            val sCenterX = (sMinX + sMaxX) / 2f
            val sCenterY = (sMinY + sMaxY) / 2f

            if (sCenterX in lMinX..lMaxX && sCenterY in lMinY..lMaxY) {
                matched.add(stroke)
            }
        }

        if (matched.isNotEmpty()) {
            selectedStrokes.addAll(matched)
            computeSelectionBounds()
        } else {
            selectionBounds = null
        }
    }

    private fun computeSelectionBounds() {
        if (selectedStrokes.isEmpty()) {
            selectionBounds = null
            return
        }
        var minX = Float.MAX_VALUE; var maxX = Float.MIN_VALUE
        var minY = Float.MAX_VALUE; var maxY = Float.MIN_VALUE
        for (s in selectedStrokes) {
            for (p in s.points) {
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
        }
        selectionBounds = Rect(
            left = minX - 12f,
            top = minY - 12f,
            right = maxX + 12f,
            bottom = maxY + 12f
        )
    }

    fun moveSelectedStrokes(pageIndex: Int, dx: Float, dy: Float) {
        if (selectedStrokes.isEmpty()) return
        val pageList = pageStrokesMap[pageIndex]?.toMutableList() ?: return

        val updatedSelected = mutableListOf<DrawingStroke>()
        for (s in selectedStrokes) {
            val movedPoints = s.points.map { StrokePoint(it.x + dx, it.y + dy, it.pressure) }
            val movedStroke = s.copy(points = movedPoints)
            val idx = pageList.indexOfFirst { it.id == s.id }
            if (idx != -1) {
                pageList[idx] = movedStroke
            }
            updatedSelected.add(movedStroke)
        }
        pageStrokesMap[pageIndex] = pageList
        synchronized(dirtyPages) { dirtyPages.add(pageIndex) }
        selectedStrokes.clear()
        selectedStrokes.addAll(updatedSelected)
        computeSelectionBounds()
        notifyHistoryChanged()
    }

    fun deleteSelectedStrokes(pageIndex: Int) {
        if (selectedStrokes.isEmpty()) return
        val pageList = pageStrokesMap[pageIndex]?.toMutableList() ?: return
        val toDelete = selectedStrokes.toList()
        pageList.removeAll { s -> toDelete.any { it.id == s.id } }
        pageStrokesMap[pageIndex] = pageList
        synchronized(dirtyPages) { dirtyPages.add(pageIndex) }
        undoStack.add(CanvasAction.RemoveStrokes(pageIndex, toDelete))
        redoStack.clear()
        clearSelection()
        notifyHistoryChanged()
    }

    fun changeSelectedColor(pageIndex: Int, newColor: Color) {
        if (selectedStrokes.isEmpty()) return
        val pageList = pageStrokesMap[pageIndex]?.toMutableList() ?: return
        val argb = newColor.toArgb().toLong()
        val updated = mutableListOf<DrawingStroke>()
        for (s in selectedStrokes) {
            val newS = s.copy(colorHex = argb)
            val idx = pageList.indexOfFirst { it.id == s.id }
            if (idx != -1) {
                pageList[idx] = newS
            }
            updated.add(newS)
        }
        pageStrokesMap[pageIndex] = pageList
        synchronized(dirtyPages) { dirtyPages.add(pageIndex) }
        selectedStrokes.clear()
        selectedStrokes.addAll(updated)
        notifyHistoryChanged()
    }

    fun clearSelection() {
        selectedStrokes.clear()
        selectionBounds = null
        isDraggingSelection = false
    }

    // --- Eraser Gestures ---
    fun startEraserGesture(pageIndex: Int, point: StrokePoint) {
        activeEraserPageIndex = pageIndex
        eraserInitialPageStrokes = (pageStrokesMap[pageIndex] ?: emptyList()).toList()
        eraserModifiedCurrentGesture = false
        eraseAt(pageIndex, point)
    }

    fun startEraserGesture(point: StrokePoint) {
        startEraserGesture(activeStrokePageIndex, point)
    }

    private fun distanceToSegment(
        px: Float,
        py: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 0.0001f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        return hypot(px - projX, py - projY)
    }

    private fun isStrokeHitByEraser(stroke: DrawingStroke, point: StrokePoint, threshold: Float): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        if (isShapeTool(stroke.tool) && pts.size >= 2) {
            val p0 = pts[0]
            val p1 = pts[1]
            if (stroke.tool == ToolType.SHAPE_LINE || stroke.tool == ToolType.SHAPE_ARROW) {
                return distanceToSegment(point.x, point.y, p0.x, p0.y, p1.x, p1.y) <= threshold
            }
            val minX = min(p0.x, p1.x) - threshold
            val maxX = max(p0.x, p1.x) + threshold
            val minY = min(p0.y, p1.y) - threshold
            val maxY = max(p0.y, p1.y) + threshold
            return point.x in minX..maxX && point.y in minY..maxY
        }

        for (i in pts.indices) {
            val p = pts[i]
            if (hypot(p.x - point.x, p.y - point.y) <= threshold) return true
            if (i > 0) {
                val prev = pts[i - 1]
                if (distanceToSegment(point.x, point.y, prev.x, prev.y, p.x, p.y) <= threshold) {
                    return true
                }
            }
        }
        return false
    }

    private fun splitStrokeWithPrecisionEraser(
        stroke: DrawingStroke,
        point: StrokePoint,
        threshold: Float
    ): List<DrawingStroke>? {
        if (isShapeTool(stroke.tool)) {
            return if (isStrokeHitByEraser(stroke, point, threshold)) emptyList() else null
        }
        val pts = stroke.points
        if (pts.isEmpty()) return emptyList()

        // Fast bounding-box check
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val effectiveThreshold = threshold + stroke.strokeWidth * 0.4f
        if (point.x < minX - effectiveThreshold ||
            point.x > maxX + effectiveThreshold ||
            point.y < minY - effectiveThreshold ||
            point.y > maxY + effectiveThreshold
        ) {
            return null
        }

        // Densify segments near the eraser so long segments split cleanly like Paint
        val step = (threshold * 0.45f).coerceAtLeast(4f)
        val densified = ArrayList<StrokePoint>(pts.size + 8)
        densified.add(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val segDistToEraser = distanceToSegment(point.x, point.y, a.x, a.y, b.x, b.y)
            val segLen = hypot(b.x - a.x, b.y - a.y)
            if (segDistToEraser <= effectiveThreshold + step && segLen > step) {
                val subSteps = (segLen / step).toInt().coerceIn(2, 24)
                for (s in 1 until subSteps) {
                    val frac = s.toFloat() / subSteps
                    densified.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * frac,
                            y = a.y + (b.y - a.y) * frac,
                            pressure = a.pressure + (b.pressure - a.pressure) * frac
                        )
                    )
                }
            }
            densified.add(b)
        }

        var anyErased = false
        val runs = mutableListOf<MutableList<StrokePoint>>()
        var currentRun: MutableList<StrokePoint>? = null

        for (p in densified) {
            val erased = hypot(p.x - point.x, p.y - point.y) <= effectiveThreshold
            if (erased) {
                anyErased = true
                currentRun = null
            } else {
                if (currentRun == null) {
                    currentRun = mutableListOf()
                    runs.add(currentRun)
                }
                currentRun.add(p)
            }
        }

        if (!anyErased) return null
        return runs.filter { it.isNotEmpty() }.map { segmentPoints ->
            stroke.copy(
                id = UUID.randomUUID().toString(),
                points = segmentPoints
            )
        }
    }

    fun eraseAt(pageIndex: Int, point: StrokePoint) {
        val list = pageStrokesMap[pageIndex] ?: return
        if (list.isEmpty()) return

        val threshold = eraserRadiusInDoc

        if (eraserMode == EraserMode.STROKE) {
            val toRemove = mutableListOf<DrawingStroke>()
            for (stroke in list) {
                if (isStrokeHitByEraser(stroke, point, threshold)) {
                    toRemove.add(stroke)
                }
            }
            if (toRemove.isNotEmpty()) {
                val updated = list.toMutableList()
                updated.removeAll(toRemove)
                pageStrokesMap[pageIndex] = updated
                eraserModifiedCurrentGesture = true
                notifyHistoryChanged()
            }
        } else {
            // EraserMode.PRECISION: Paint-style partial area erasing
            var changed = false
            val updated = ArrayList<DrawingStroke>(list.size)
            for (stroke in list) {
                val splitResult = splitStrokeWithPrecisionEraser(stroke, point, threshold)
                if (splitResult == null) {
                    updated.add(stroke)
                } else {
                    changed = true
                    updated.addAll(splitResult)
                }
            }
            if (changed) {
                pageStrokesMap[pageIndex] = updated
                eraserModifiedCurrentGesture = true
                notifyHistoryChanged()
            }
        }
    }

    fun eraseAt(point: StrokePoint) {
        eraseAt(activeStrokePageIndex, point)
    }

    fun endEraserGesture(): Int? {
        if (eraserModifiedCurrentGesture) {
            val targetPage = activeEraserPageIndex
            val currentList = (pageStrokesMap[targetPage] ?: emptyList()).toList()
            synchronized(dirtyPages) { dirtyPages.add(targetPage) }
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(
                CanvasAction.ReplacePageStrokes(
                    pageIndex = targetPage,
                    previousStrokes = eraserInitialPageStrokes,
                    newStrokes = currentList
                )
            )
            redoStack.clear()
            eraserInitialPageStrokes = emptyList()
            eraserModifiedCurrentGesture = false
            notifyHistoryChanged()
            return targetPage
        }
        eraserInitialPageStrokes = emptyList()
        return null
    }

    fun undo(): Int? {
        if (undoStack.isNotEmpty()) {
            val action = undoStack.removeAt(undoStack.lastIndex)
            val pageIdx = when (action) {
                is CanvasAction.AddStroke -> {
                    val list = pageStrokesMap[action.pageIndex]?.toMutableList() ?: mutableListOf()
                    list.remove(action.stroke)
                    pageStrokesMap[action.pageIndex] = list
                    redoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.RemoveStrokes -> {
                    val list = pageStrokesMap[action.pageIndex]?.toMutableList() ?: mutableListOf()
                    list.addAll(action.removed)
                    pageStrokesMap[action.pageIndex] = list
                    redoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.ReplacePageStrokes -> {
                    pageStrokesMap[action.pageIndex] = action.previousStrokes
                    redoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.ClearAll -> {
                    val list = pageStrokesMap[action.pageIndex]?.toMutableList() ?: mutableListOf()
                    list.addAll(action.cleared)
                    pageStrokesMap[action.pageIndex] = list
                    redoStack.add(action)
                    action.pageIndex
                }
            }
            synchronized(dirtyPages) { dirtyPages.add(pageIdx) }
            clearSelection()
            notifyHistoryChanged()
            return pageIdx
        }

        val currentList = pageStrokesMap[activeStrokePageIndex]?.toMutableList()
        if (!currentList.isNullOrEmpty()) {
            val lastStroke = currentList.removeAt(currentList.lastIndex)
            pageStrokesMap[activeStrokePageIndex] = currentList
            synchronized(dirtyPages) { dirtyPages.add(activeStrokePageIndex) }
            redoStack.add(CanvasAction.AddStroke(activeStrokePageIndex, lastStroke))
            clearSelection()
            notifyHistoryChanged()
            return activeStrokePageIndex
        }
        return null
    }

    fun redo(): Int? {
        if (redoStack.isNotEmpty()) {
            val action = redoStack.removeAt(redoStack.lastIndex)
            val pageIdx = when (action) {
                is CanvasAction.AddStroke -> {
                    val list = pageStrokesMap[action.pageIndex]?.toMutableList() ?: mutableListOf()
                    list.add(action.stroke)
                    pageStrokesMap[action.pageIndex] = list
                    undoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.RemoveStrokes -> {
                    val list = pageStrokesMap[action.pageIndex]?.toMutableList() ?: mutableListOf()
                    list.removeAll(action.removed)
                    pageStrokesMap[action.pageIndex] = list
                    undoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.ReplacePageStrokes -> {
                    pageStrokesMap[action.pageIndex] = action.newStrokes
                    undoStack.add(action)
                    action.pageIndex
                }
                is CanvasAction.ClearAll -> {
                    pageStrokesMap[action.pageIndex] = emptyList()
                    undoStack.add(action)
                    action.pageIndex
                }
            }
            synchronized(dirtyPages) { dirtyPages.add(pageIdx) }
            clearSelection()
            notifyHistoryChanged()
            return pageIdx
        }
        return null
    }

    fun clearPage(pageIndex: Int = activeStrokePageIndex): Int? {
        val currentList = pageStrokesMap[pageIndex] ?: return null
        if (currentList.isNotEmpty()) {
            val all = currentList.toList()
            pageStrokesMap[pageIndex] = emptyList()
            synchronized(dirtyPages) { dirtyPages.add(pageIndex) }
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.ClearAll(pageIndex, all))
            redoStack.clear()
            clearSelection()
            notifyHistoryChanged()
            return pageIndex
        }
        return null
    }

    fun resetZoom() {
        zoom = 1.0f
        panOffset = Offset.Zero
    }
}
