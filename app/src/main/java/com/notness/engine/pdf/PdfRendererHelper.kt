package com.notness.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.notness.NotnessApplication
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer as PdfBoxRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

class PdfRendererHelper(private val pdfFile: File) : AutoCloseable {

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private var pdfBoxDoc: PDDocument? = null
    private var pdfBoxRenderer: PdfBoxRenderer? = null
    private val lock = Any()

    init {
        open()
    }

    private fun open() {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return

        // 1. Try fast native Android PdfRenderer first
        try {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val nativeRenderer = PdfRenderer(pfd)
            if (nativeRenderer.pageCount > 0) {
                fileDescriptor = pfd
                renderer = nativeRenderer
                return
            } else {
                try { nativeRenderer.close() } catch (_: Exception) {}
                try { pfd.close() } catch (_: Exception) {}
            }
        } catch (_: Throwable) {
            try { renderer?.close() } catch (_: Exception) {}
            try { fileDescriptor?.close() } catch (_: Exception) {}
            renderer = null
            fileDescriptor = null
        }

        // 2. Fallback to PDFBox-Android (handles Owner-Password protected PDFs, damaged XRef tables, PDF 2.0 streams)
        if (!ensurePdfBoxFallbackLoaded()) {
            throw IllegalArgumentException("PDF açılamadı veya içerik okunamadı.")
        }
    }

    private fun ensurePdfBoxFallbackLoaded(): Boolean {
        if (pdfBoxDoc != null && pdfBoxRenderer != null) return true
        if (!pdfFile.exists() || pdfFile.length() == 0L) return false
        return try {
            ensurePdfBoxInitialized()
            val doc = PDDocument.load(pdfFile, "", MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            if (doc.isEncrypted) {
                doc.isAllSecurityToBeRemoved = true
            }
            if (doc.numberOfPages > 0) {
                pdfBoxDoc = doc
                pdfBoxRenderer = PdfBoxRenderer(doc)
                true
            } else {
                doc.close()
                false
            }
        } catch (_: Throwable) {
            try { pdfBoxDoc?.close() } catch (_: Exception) {}
            pdfBoxDoc = null
            pdfBoxRenderer = null
            false
        }
    }

    val pageCount: Int
        get() = renderer?.pageCount ?: pdfBoxDoc?.numberOfPages ?: 0

    fun getPageAspectRatio(pageIndex: Int): Float {
        synchronized(lock) {
            val r = renderer
            if (r != null) {
                if (pageIndex < 0 || pageIndex >= r.pageCount) return 1.4142f
                return try {
                    val page = r.openPage(pageIndex)
                    val ratio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    page.close()
                    ratio
                } catch (_: Exception) {
                    1.4142f
                }
            }

            val boxDoc = pdfBoxDoc
            if (boxDoc != null) {
                if (pageIndex < 0 || pageIndex >= boxDoc.numberOfPages) return 1.4142f
                return try {
                    val pdPage = boxDoc.getPage(pageIndex)
                    val cropBox = pdPage.cropBox ?: pdPage.mediaBox
                    val rotation = pdPage.rotation
                    val w = if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width
                    val h = if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height
                    (h / w.coerceAtLeast(1f)).coerceIn(0.2f, 6.0f)
                } catch (_: Exception) {
                    1.4142f
                }
            }
            return 1.4142f
        }
    }

    private fun renderWithPdfBoxLocked(pageIndex: Int, targetWidth: Int): Bitmap? {
        if (!ensurePdfBoxFallbackLoaded()) return null
        val boxDoc = pdfBoxDoc ?: return null
        val boxRenderer = pdfBoxRenderer ?: return null
        if (pageIndex !in 0 until boxDoc.numberOfPages) return null
        return try {
            val pdPage = boxDoc.getPage(pageIndex)
            val cropBox = pdPage.cropBox ?: pdPage.mediaBox
            val rotation = pdPage.rotation
            val effectiveWidthPt = if (rotation == 90 || rotation == 270) {
                cropBox.height
            } else {
                cropBox.width
            }.coerceAtLeast(72f)
            val scale = (targetWidth.toFloat() / effectiveWidthPt).coerceIn(0.8f, 3.2f)
            boxRenderer.renderImage(pageIndex, scale)
        } catch (_: OutOfMemoryError) {
            System.gc()
            try {
                boxRenderer.renderImage(pageIndex, 1.0f)
            } catch (_: Throwable) {
                null
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            var nativeWhiteBitmap: Bitmap? = null
            val r = renderer
            if (r != null && pageIndex in 0 until r.pageCount) {
                var page: PdfRenderer.Page? = null
                try {
                    page = r.openPage(pageIndex)
                    val originalWidth = page.width.coerceAtLeast(1)
                    val originalHeight = page.height.coerceAtLeast(1)

                    val maxSafeDimension = 3600
                    var scale = targetWidth.toFloat() / originalWidth.toFloat()
                    if (originalHeight * scale > maxSafeDimension) {
                        scale = maxSafeDimension.toFloat() / originalHeight.toFloat()
                    }
                    if (originalWidth * scale > maxSafeDimension) {
                        scale = maxSafeDimension.toFloat() / originalWidth.toFloat()
                    }

                    val finalWidth = (originalWidth * scale).toInt().coerceIn(64, maxSafeDimension)
                    val finalHeight = (originalHeight * scale).toInt().coerceIn(64, maxSafeDimension)

                    val bitmap = try {
                        Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
                    } catch (_: OutOfMemoryError) {
                        System.gc()
                        Bitmap.createBitmap(
                            (finalWidth / 2).coerceAtLeast(64),
                            (finalHeight / 2).coerceAtLeast(64),
                            Bitmap.Config.ARGB_8888
                        )
                    }

                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    if (isBitmapCompletelyWhite(bitmap)) {
                        // Retry with RENDER_MODE_FOR_PRINT & explicit scale matrix (renders print-only stamps/annotations)
                        bitmap.eraseColor(Color.WHITE)
                        val matrix = android.graphics.Matrix().apply {
                            postScale(
                                bitmap.width.toFloat() / originalWidth.toFloat(),
                                bitmap.height.toFloat() / originalHeight.toFloat()
                            )
                        }
                        page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    }

                    if (!isBitmapCompletelyWhite(bitmap)) {
                        return@withContext bitmap
                    }
                    nativeWhiteBitmap = bitmap
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { page?.close() } catch (_: Exception) {}
                }
            }

            // Fallback to PDFBox-Android if native renderer failed or produced an all-white page
            val fallbackBmp = renderWithPdfBoxLocked(pageIndex, targetWidth)
            if (fallbackBmp != null) {
                if (nativeWhiteBitmap != null && !isBitmapCompletelyWhite(fallbackBmp)) {
                    nativeWhiteBitmap.recycle()
                    return@withContext fallbackBmp
                } else if (nativeWhiteBitmap == null) {
                    return@withContext fallbackBmp
                } else {
                    fallbackBmp.recycle()
                }
            }
            nativeWhiteBitmap
        }
    }

    suspend fun renderThumbnail(maxDimension: Int = 400): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            var nativeWhiteThumb: Bitmap? = null
            val r = renderer
            if (r != null && r.pageCount > 0) {
                var page: PdfRenderer.Page? = null
                try {
                    page = r.openPage(0)
                    val w = page.width.coerceAtLeast(1)
                    val h = page.height.coerceAtLeast(1)
                    val scale = maxDimension.toFloat() / maxOf(w, h).toFloat()
                    val tw = (w * scale).toInt().coerceAtLeast(100)
                    val th = (h * scale).toInt().coerceAtLeast(100)

                    val bitmap = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (isBitmapCompletelyWhite(bitmap)) {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    }
                    if (!isBitmapCompletelyWhite(bitmap)) {
                        return@withContext bitmap
                    }
                    nativeWhiteThumb = bitmap
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { page?.close() } catch (_: Exception) {}
                }
            }

            val fallbackThumb = renderWithPdfBoxLocked(0, maxDimension)
            if (fallbackThumb != null) {
                if (nativeWhiteThumb != null && !isBitmapCompletelyWhite(fallbackThumb)) {
                    nativeWhiteThumb.recycle()
                    return@withContext fallbackThumb
                } else if (nativeWhiteThumb == null) {
                    return@withContext fallbackThumb
                } else {
                    fallbackThumb.recycle()
                }
            }
            nativeWhiteThumb
        }
    }

    override fun close() {
        synchronized(lock) {
            try { renderer?.close() } catch (_: Exception) {}
            try { fileDescriptor?.close() } catch (_: Exception) {}
            try { pdfBoxDoc?.close() } catch (_: Exception) {}
            renderer = null
            fileDescriptor = null
            pdfBoxDoc = null
            pdfBoxRenderer = null
        }
    }

    companion object {
        fun ensurePdfBoxInitialized() {
            try {
                if (!PDFBoxResourceLoader.isReady()) {
                    PDFBoxResourceLoader.init(NotnessApplication.instance.applicationContext)
                }
            } catch (_: Throwable) {}
        }

        fun isBitmapCompletelyWhite(bitmap: Bitmap): Boolean {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return true
            val stepX = (w / 48).coerceAtLeast(1)
            val stepY = (h / 64).coerceAtLeast(1)
            var y = stepY / 2
            while (y < h) {
                var x = stepX / 2
                while (x < w) {
                    val pixel = bitmap.getPixel(x, y)
                    val a = (pixel ushr 24) and 0xFF
                    if (a > 16) {
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        if (r < 250 || g < 250 || b < 250) {
                            return false
                        }
                    }
                    x += stepX
                }
                y += stepY
            }
            return true
        }

        fun canOpenWithNativePdfRenderer(file: File): Boolean {
            if (!file.exists() || file.length() < 8L) return false
            var pfd: ParcelFileDescriptor? = null
            var r: PdfRenderer? = null
            return try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                r = PdfRenderer(pfd)
                val count = r.pageCount
                if (count <= 0) return false

                // Verify that native PdfRenderer can actually open and render non-blank content on page 0 (or page 1)
                val pagesToProbe = minOf(count, 2)
                var anyNonBlank = false
                for (i in 0 until pagesToProbe) {
                    val page = r.openPage(i)
                    try {
                        val w = page.width.coerceAtLeast(1)
                        val h = page.height.coerceAtLeast(1)
                        val scale = 240f / maxOf(w, h).toFloat()
                        val bmpW = (w * scale).toInt().coerceIn(64, 360)
                        val bmpH = (h * scale).toInt().coerceIn(64, 360)
                        val testBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                        try {
                            testBmp.eraseColor(Color.WHITE)
                            page.render(testBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            if (isBitmapCompletelyWhite(testBmp)) {
                                testBmp.eraseColor(Color.WHITE)
                                page.render(testBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            }
                            if (!isBitmapCompletelyWhite(testBmp)) {
                                anyNonBlank = true
                                break
                            }
                        } finally {
                            testBmp.recycle()
                        }
                    } finally {
                        try { page.close() } catch (_: Exception) {}
                    }
                }
                anyNonBlank
            } catch (_: Throwable) {
                false
            } finally {
                try { r?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }

        /**
         * If Android's strict native PdfRenderer cannot open or render [sourcePdf] directly
         * (e.g., due to Owner-Password protection, missing %%EOF trailer, or broken XRef table),
         * unlocks and repairs it into [repairedOutFile] using PDFBox-Android.
         */
        fun repairOrUnlockPdf(sourcePdf: File, repairedOutFile: File): Boolean {
            if (canOpenWithNativePdfRenderer(sourcePdf)) {
                return false // Already valid and renders non-blank pages with native PdfRenderer
            }

            // Ensure %%EOF trailer exists at the end if file was slightly truncated during download
            ensureEofTrailerIfMissing(sourcePdf)
            if (canOpenWithNativePdfRenderer(sourcePdf)) {
                return false // Valid after %%EOF trailer fix
            }

            ensurePdfBoxInitialized()

            var doc: PDDocument? = null
            return try {
                doc = PDDocument.load(sourcePdf, "", MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
                if (doc.numberOfPages <= 0) return false
                val wasEncrypted = doc.isEncrypted
                if (wasEncrypted) {
                    doc.isAllSecurityToBeRemoved = true
                }
                doc.save(repairedOutFile)
                repairedOutFile.exists() && repairedOutFile.length() > 0L &&
                    (wasEncrypted || canOpenWithNativePdfRenderer(repairedOutFile))
            } catch (_: Throwable) {
                false
            } finally {
                try { doc?.close() } catch (_: Exception) {}
            }
        }

        private fun ensureEofTrailerIfMissing(pdfFile: File) {
            try {
                val len = pdfFile.length()
                if (len < 16L) return
                RandomAccessFile(pdfFile, "rw").use { raf ->
                    val tailSize = minOf(len, 1024L).toInt()
                    raf.seek(len - tailSize)
                    val tail = ByteArray(tailSize)
                    raf.readFully(tail)
                    val tailStr = String(tail, Charsets.ISO_8859_1)
                    if (!tailStr.contains("%%EOF")) {
                        raf.seek(len)
                        raf.write("\n%%EOF\n".toByteArray(Charsets.ISO_8859_1))
                    }
                }
            } catch (_: Throwable) {}
        }
    }
}
