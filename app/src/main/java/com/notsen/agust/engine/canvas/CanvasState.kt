package com.notsen.agust.engine.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.notsen.agust.data.model.DrawingStroke
import com.notsen.agust.data.model.StrokePoint
import com.notsen.agust.data.model.EraserMode
import com.notsen.agust.data.model.ToolType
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
    // Stores strokes per page (0-indexed)
    val pageStrokesMap = mutableStateMapOf<Int, List<DrawingStroke>>().apply {
        put(0, initialStrokes)
    }

    // Active page for single-page mode or currently drawing page
    var activeStrokePageIndex by mutableIntStateOf(0)

    // Backward-compatibility: returns strokes of current active page
    val strokes: List<DrawingStroke>
        get() = pageStrokesMap[activeStrokePageIndex] ?: emptyList()

    var currentStroke by mutableStateOf<DrawingStroke?>(null)

    var activeTool by mutableStateOf(ToolType.PEN)
    var isHandToolActive by mutableStateOf(false) // Pan/scroll with 1 finger
    var isContinuousMode by mutableStateOf(true) // Alt alta dikey sürekli kaydırma (default)

    var activeColor by mutableStateOf(Color(0xFF0F172A)) // Slate 900
    var strokeWidth by mutableStateOf(3.5f)
    var highlighterWidth by mutableStateOf(24f)
        var eraserWidth by mutableStateOf(20f)
    var eraserMode by mutableStateOf(EraserMode.STROKE)

    var stylusOnlyMode by mutableStateOf(true)

    var zoom by mutableFloatStateOf(1.0f)
    var panOffset by mutableStateOf(Offset.Zero)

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
        notifyHistoryChanged()
    }

    fun startStroke(pageIndex: Int, point: StrokePoint) {
        activeStrokePageIndex = pageIndex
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
        if (stroke.points.size > 1 || stroke.points.isNotEmpty()) {
            val list = pageStrokesMap[targetPage]?.toMutableList() ?: mutableListOf()
            list.add(stroke)
            pageStrokesMap[targetPage] = list

            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.AddStroke(targetPage, stroke))
            redoStack.clear()
            notifyHistoryChanged()
        }
        currentStroke = null
        return targetPage
    }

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
            notifyHistoryChanged()
            return pageIdx
        }

        // Direct fallback: if undoStack was empty but current page has strokes
        val currentList = pageStrokesMap[activeStrokePageIndex]?.toMutableList()
        if (!currentList.isNullOrEmpty()) {
            val lastStroke = currentList.removeAt(currentList.lastIndex)
            pageStrokesMap[activeStrokePageIndex] = currentList
            redoStack.add(CanvasAction.AddStroke(activeStrokePageIndex, lastStroke))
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
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.ClearAll(pageIndex, all))
            redoStack.clear()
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
