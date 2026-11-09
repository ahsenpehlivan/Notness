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
    data class ClearAll(val pageIndex: Int, val cleared: List<DrawingStroke>) : CanvasAction()
}

class CanvasState(
    initialStrokes: List<DrawingStroke> = emptyList()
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
    var isContinuousMode by mutableStateOf(true) // Continuous scroll mode
    var isAutoShapeEnabled by mutableStateOf(true) // Smart shape recognition

    var activeColor by mutableStateOf(Color(0xFF0F172A)) // Slate 900
    var strokeWidth by mutableStateOf(3.5f)
    var highlighterWidth by mutableStateOf(24f)
    var eraserWidth by mutableStateOf(20f)
    var eraserMode by mutableStateOf(EraserMode.STROKE)

    var stylusOnlyMode by mutableStateOf(true)

    var zoom by mutableFloatStateOf(1.0f)
    var panOffset by mutableStateOf(Offset.Zero)

    // Lasso Selection State
    val selectedStrokes = mutableStateListOf<DrawingStroke>()
    var selectionBounds by mutableStateOf<Rect?>(null)
    var selectionPageIndex by mutableIntStateOf(0)
    var isDraggingSelection by mutableStateOf(false)

    private val undoStack = mutableListOf<CanvasAction>()
    private val redoStack = mutableListOf<CanvasAction>()

    private val erasedInCurrentGesture = mutableListOf<DrawingStroke>()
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
        erasedInCurrentGesture.clear()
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
        erasedInCurrentGesture.clear()
        eraseAt(pageIndex, point)
    }

    fun startEraserGesture(point: StrokePoint) {
        startEraserGesture(activeStrokePageIndex, point)
    }

    fun eraseAt(pageIndex: Int, point: StrokePoint) {
        val list = pageStrokesMap[pageIndex] ?: return
        if (list.isEmpty()) return

        val threshold = if (eraserMode == EraserMode.STROKE) {
            (eraserWidth * 1.5f).coerceAtLeast(24f)
        } else {
            (eraserWidth * 0.8f).coerceAtLeast(14f)
        }
        val toRemove = mutableListOf<DrawingStroke>()

        for (stroke in list) {
            if (isShapeTool(stroke.tool) && stroke.points.size >= 2) {
                val p0 = stroke.points[0]
                val p1 = stroke.points[1]
                val minX = min(p0.x, p1.x) - threshold
                val maxX = max(p0.x, p1.x) + threshold
                val minY = min(p0.y, p1.y) - threshold
                val maxY = max(p0.y, p1.y) + threshold
                if (point.x in minX..maxX && point.y in minY..maxY) {
                    toRemove.add(stroke)
                    continue
                }
            }
            for (p in stroke.points) {
                val dist = hypot(p.x - point.x, p.y - point.y)
                if (dist <= threshold) {
                    toRemove.add(stroke)
                    break
                }
            }
        }

        if (toRemove.isNotEmpty()) {
            val updated = list.toMutableList()
            updated.removeAll(toRemove)
            pageStrokesMap[pageIndex] = updated
            erasedInCurrentGesture.addAll(toRemove)
            notifyHistoryChanged()
        }
    }

    fun eraseAt(point: StrokePoint) {
        eraseAt(activeStrokePageIndex, point)
    }

    fun endEraserGesture(): Int? {
        if (erasedInCurrentGesture.isNotEmpty()) {
            val targetPage = activeEraserPageIndex
            synchronized(dirtyPages) { dirtyPages.add(targetPage) }
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.RemoveStrokes(targetPage, erasedInCurrentGesture.toList()))
            redoStack.clear()
            erasedInCurrentGesture.clear()
            notifyHistoryChanged()
            return targetPage
        }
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
