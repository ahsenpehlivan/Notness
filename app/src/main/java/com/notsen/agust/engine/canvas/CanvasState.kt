package com.notsen.agust.engine.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.notsen.agust.data.model.DrawingStroke
import com.notsen.agust.data.model.StrokePoint
import com.notsen.agust.data.model.ToolType
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

sealed class CanvasAction {
    data class AddStroke(val stroke: DrawingStroke) : CanvasAction()
    data class RemoveStrokes(val removed: List<DrawingStroke>) : CanvasAction()
    data class ClearAll(val cleared: List<DrawingStroke>) : CanvasAction()
}

class CanvasState(
    initialStrokes: List<DrawingStroke> = emptyList()
) {
    val strokes = mutableStateListOf<DrawingStroke>().apply { addAll(initialStrokes) }
    var currentStroke by mutableStateOf<DrawingStroke?>(null)

    var activeTool by mutableStateOf(ToolType.PEN)
    var activeColor by mutableStateOf(Color(0xFF0F172A)) // Slate 900
    var strokeWidth by mutableStateOf(3.5f)
    var highlighterWidth by mutableStateOf(24f)
    var eraserWidth by mutableStateOf(20f)

    var stylusOnlyMode by mutableStateOf(false)

    var zoom by mutableFloatStateOf(1.0f)
    var panOffset by mutableStateOf(Offset.Zero)

    private val undoStack = mutableListOf<CanvasAction>()
    private val redoStack = mutableListOf<CanvasAction>()

    private val erasedInCurrentGesture = mutableListOf<DrawingStroke>()

    var undoVersion by mutableIntStateOf(0)
    var redoVersion by mutableIntStateOf(0)

    val canUndo: Boolean get() {
        // Trigger recomposition on version or stroke count change
        return undoVersion >= 0 && (undoStack.isNotEmpty() || strokes.isNotEmpty())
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

    fun restorePage(newStrokes: List<DrawingStroke>) {
        strokes.clear()
        strokes.addAll(newStrokes)
        undoStack.clear()
        redoStack.clear()
        erasedInCurrentGesture.clear()
        currentStroke = null
        notifyHistoryChanged()
    }

    fun startStroke(point: StrokePoint) {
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

    fun appendPoint(point: StrokePoint) {
        val stroke = currentStroke ?: return
        if (isShapeTool(stroke.tool)) {
            currentStroke = stroke.copy(points = listOf(stroke.points[0], point))
        } else {
            currentStroke = stroke.copy(points = stroke.points + point)
        }
    }

    fun endStroke() {
        val stroke = currentStroke ?: return
        if (stroke.points.size > 1 || stroke.points.isNotEmpty()) {
            strokes.add(stroke)
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.AddStroke(stroke))
            redoStack.clear()
            notifyHistoryChanged()
        }
        currentStroke = null
    }

    fun startEraserGesture(point: StrokePoint) {
        erasedInCurrentGesture.clear()
        eraseAt(point)
    }

    fun eraseAt(point: StrokePoint) {
        val threshold = (eraserWidth * 1.5f).coerceAtLeast(24f)
        val toRemove = mutableListOf<DrawingStroke>()

        for (stroke in strokes) {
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
            strokes.removeAll(toRemove)
            erasedInCurrentGesture.addAll(toRemove)
            notifyHistoryChanged()
        }
    }

    fun endEraserGesture() {
        if (erasedInCurrentGesture.isNotEmpty()) {
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.RemoveStrokes(erasedInCurrentGesture.toList()))
            redoStack.clear()
            erasedInCurrentGesture.clear()
            notifyHistoryChanged()
        }
    }

    fun undo() {
        if (undoStack.isNotEmpty()) {
            val action = undoStack.removeAt(undoStack.lastIndex)
            when (action) {
                is CanvasAction.AddStroke -> {
                    strokes.remove(action.stroke)
                    redoStack.add(action)
                }
                is CanvasAction.RemoveStrokes -> {
                    strokes.addAll(action.removed)
                    redoStack.add(action)
                }
                is CanvasAction.ClearAll -> {
                    strokes.addAll(action.cleared)
                    redoStack.add(action)
                }
            }
            notifyHistoryChanged()
            return
        }

        // Direct fallback: if undoStack was empty but there are strokes
        if (strokes.isNotEmpty()) {
            val lastStroke = strokes.removeAt(strokes.lastIndex)
            redoStack.add(CanvasAction.AddStroke(lastStroke))
            notifyHistoryChanged()
        }
    }

    fun redo() {
        if (redoStack.isNotEmpty()) {
            val action = redoStack.removeAt(redoStack.lastIndex)
            when (action) {
                is CanvasAction.AddStroke -> {
                    strokes.add(action.stroke)
                    undoStack.add(action)
                }
                is CanvasAction.RemoveStrokes -> {
                    strokes.removeAll(action.removed)
                    undoStack.add(action)
                }
                is CanvasAction.ClearAll -> {
                    strokes.clear()
                    undoStack.add(action)
                }
            }
            notifyHistoryChanged()
        }
    }

    fun clearPage() {
        if (strokes.isNotEmpty()) {
            val all = strokes.toList()
            strokes.clear()
            if (undoStack.size >= 100) {
                undoStack.removeAt(0)
            }
            undoStack.add(CanvasAction.ClearAll(all))
            redoStack.clear()
            notifyHistoryChanged()
        }
    }

    fun resetZoom() {
        zoom = 1.0f
        panOffset = Offset.Zero
    }
}
