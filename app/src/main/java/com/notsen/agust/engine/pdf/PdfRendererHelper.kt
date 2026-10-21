package com.notsen.agust.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class PdfRendererHelper(private val pdfFile: File) : AutoCloseable {

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    init {
        open()
    }

    private fun open() {
        if (!pdfFile.exists()) return
        fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        fileDescriptor?.let {
            renderer = PdfRenderer(it)
        }
    }

    val pageCount: Int
        get() = renderer?.pageCount ?: 0

    fun getPageAspectRatio(pageIndex: Int): Float {
        val r = renderer ?: return 1.4142f
        if (pageIndex < 0 || pageIndex >= r.pageCount) return 1.4142f
        return synchronized(r) {
            try {
                val page = r.openPage(pageIndex)
                val ratio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                page.close()
                ratio
            } catch (e: Exception) {
                1.4142f
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        val r = renderer ?: return@withContext null
        if (pageIndex < 0 || pageIndex >= r.pageCount) return@withContext null

        synchronized(r) {
            val page = r.openPage(pageIndex)
            val originalWidth = page.width
            val originalHeight = page.height

            val scale = targetWidth.toFloat() / originalWidth.toFloat()
            val targetHeight = (originalHeight * scale).toInt()

            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            // Fill background with white so transparent PDF elements display on white paper
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            bitmap
        }
    }

    suspend fun renderThumbnail(maxDimension: Int = 400): Bitmap? = withContext(Dispatchers.IO) {
        val r = renderer ?: return@withContext null
        if (r.pageCount == 0) return@withContext null

        synchronized(r) {
            val page = r.openPage(0)
            val w = page.width
            val h = page.height
            val scale = maxDimension.toFloat() / maxOf(w, h).toFloat()
            val tw = (w * scale).toInt().coerceAtLeast(100)
            val th = (h * scale).toInt().coerceAtLeast(100)

            val bitmap = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            bitmap
        }
    }

    override fun close() {
        try {
            renderer?.close()
        } catch (_: Exception) {}
        try {
            fileDescriptor?.close()
        } catch (_: Exception) {}
        renderer = null
        fileDescriptor = null
    }
}
