package com.notness.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.DrawingStroke
import com.notness.data.model.PageTemplate
import com.notness.data.model.ToolType
import com.notness.data.repository.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object PdfExportHelper {

    suspend fun exportDocumentWithAnnotations(
        context: Context,
        document: Document,
        storageManager: StorageManager,
        totalPageCount: Int,
        template: PageTemplate
    ): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = document.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val exportFile = File(exportDir, "${safeTitle}_notlarim.pdf")

        val pdfDoc = PdfDocument()

        val resolvedSourceFile = storageManager.resolveDocumentFile(document)

        val pdfHelper = if (document.type == DocumentType.PDF && resolvedSourceFile != null && resolvedSourceFile.exists()) {
            try {
                PdfRendererHelper(resolvedSourceFile)
            } catch (_: Throwable) {
                null
            }
        } else null

        try {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for (p in 0 until totalPageCount) {
                var pageWidth = 1600
                var pageHeight = 2262

                var bgBitmap: Bitmap? = null

                if (pdfHelper != null && p < pdfHelper.pageCount) {
                    val ratio = pdfHelper.getPageAspectRatio(p)
                    pageWidth = 1600
                    pageHeight = (1600f * ratio).toInt().coerceIn(200, 3600)
                    bgBitmap = pdfHelper.renderPage(p, 1600)
                } else if (document.type == DocumentType.IMAGE && p == 0 && resolvedSourceFile != null) {
                    val bmp = android.graphics.BitmapFactory.decodeFile(resolvedSourceFile.absolutePath)
                    if (bmp != null) {
                        pageWidth = 1600
                        pageHeight = (1600f * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))).toInt().coerceIn(200, 3600)
                        bgBitmap = bmp
                    }
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas

                // 1. Draw background
                if (bgBitmap != null && !bgBitmap.isRecycled) {
                    canvas.drawBitmap(
                        bgBitmap,
                        Rect(0, 0, bgBitmap.width, bgBitmap.height),
                        RectF(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat()),
                        bitmapPaint
                    )
                    bgBitmap.recycle()
                } else {
                    drawBackgroundTemplate(canvas, template, pageWidth.toFloat(), pageHeight.toFloat())
                }

                // 2. Load annotations for page p
                val strokes = storageManager.loadPageAnnotations(document.id, p)
                if (strokes.isNotEmpty()) {
                    val (highlighters, normal) = strokes.partition { it.tool == ToolType.HIGHLIGHTER }
                    for (s in highlighters) {
                        drawStrokeOnCanvas(canvas, s)
                    }
                    for (s in normal) {
                        drawStrokeOnCanvas(canvas, s)
                    }
                }

                pdfDoc.finishPage(page)
            }

            FileOutputStream(exportFile).use { out ->
                pdfDoc.writeTo(out)
            }
        } finally {
            pdfDoc.close()
            pdfHelper?.close()
        }

        exportFile
    }

    private fun drawBackgroundTemplate(canvas: Canvas, template: PageTemplate, width: Float, height: Float) {
        val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val gridPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }

        when (template) {
            PageTemplate.BLANK -> {}
            PageTemplate.GRID -> {
                val step = 40f
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, gridPaint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, gridPaint)
                    y += step
                }
            }
            PageTemplate.LINED -> {
                val step = 45f
                val marginX = 140f
                val marginPaint = Paint().apply {
                    color = Color.parseColor("#FFCDD2")
                    strokeWidth = 2f
                }
                canvas.drawLine(marginX, 0f, marginX, height, marginPaint)
                var y = 120f
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, gridPaint)
                    y += step
                }
            }
            PageTemplate.DOTTED -> {
                val step = 40f
                val dotPaint = Paint().apply {
                    color = Color.parseColor("#CBD5E1")
                    style = Paint.Style.FILL
                }
                var y = step
                while (y < height) {
                    var x = step
                    while (x < width) {
                        canvas.drawCircle(x, y, 2f, dotPaint)
                        x += step
                    }
                    y += step
                }
            }
        }
    }

    private fun drawStrokeOnCanvas(canvas: Canvas, stroke: DrawingStroke) {
        if (stroke.points.isEmpty()) return

        val colorInt = stroke.colorHex.toInt()
        val alphaInt = ((stroke.alpha.coerceIn(0.1f, 1.0f)) * 255).toInt()
        val finalColor = (colorInt and 0x00FFFFFF) or (alphaInt shl 24)

        val paint = Paint().apply {
            color = finalColor
            strokeWidth = stroke.strokeWidth
            style = Paint.Style.STROKE
            strokeCap = if (stroke.tool == ToolType.HIGHLIGHTER) Paint.Cap.SQUARE else Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }

        if (stroke.points.size == 1) {
            val p = stroke.points[0]
            val dotPaint = Paint().apply {
                color = finalColor
                style = Paint.Style.FILL
                isAntiAlias = true
            }
            canvas.drawCircle(p.x, p.y, stroke.strokeWidth / 2f, dotPaint)
            return
        }

        val p0 = stroke.points[0]
        val p1 = stroke.points[1]

        when (stroke.tool) {
            ToolType.SHAPE_LINE -> {
                canvas.drawLine(p0.x, p0.y, p1.x, p1.y, paint)
            }
            ToolType.SHAPE_ARROW -> {
                canvas.drawLine(p0.x, p0.y, p1.x, p1.y, paint)
                val angle = kotlin.math.atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                val arrowLen = (stroke.strokeWidth * 4.5f).coerceIn(16f, 36f)
                val arrowAngle = Math.PI / 6.0
                val x1 = p1.x - arrowLen * kotlin.math.cos(angle - arrowAngle).toFloat()
                val y1 = p1.y - arrowLen * kotlin.math.sin(angle - arrowAngle).toFloat()
                val x2 = p1.x - arrowLen * kotlin.math.cos(angle + arrowAngle).toFloat()
                val y2 = p1.y - arrowLen * kotlin.math.sin(angle + arrowAngle).toFloat()
                val path = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(x1, y1)
                    moveTo(p1.x, p1.y)
                    lineTo(x2, y2)
                }
                canvas.drawPath(path, paint)
            }
            ToolType.SHAPE_RECTANGLE -> {
                val left = min(p0.x, p1.x)
                val top = min(p0.y, p1.y)
                val right = max(p0.x, p1.x)
                val bottom = max(p0.y, p1.y)
                canvas.drawRect(left, top, right, bottom, paint)
            }
            ToolType.SHAPE_CIRCLE -> {
                val left = min(p0.x, p1.x)
                val top = min(p0.y, p1.y)
                val right = max(p0.x, p1.x)
                val bottom = max(p0.y, p1.y)
                canvas.drawOval(left, top, right, bottom, paint)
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
                canvas.drawPath(path, paint)
            }
            else -> {
                val path = Path()
                path.moveTo(stroke.points[0].x, stroke.points[0].y)
                for (i in 1 until stroke.points.size) {
                    val pt0 = stroke.points[i - 1]
                    val pt1 = stroke.points[i]
                    val midX = (pt0.x + pt1.x) / 2f
                    val midY = (pt0.y + pt1.y) / 2f
                    path.quadTo(pt0.x, pt0.y, midX, midY)
                }
                val last = stroke.points.last()
                path.lineTo(last.x, last.y)
                canvas.drawPath(path, paint)
            }
        }
    }
}
