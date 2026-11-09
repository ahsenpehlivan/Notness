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
        try {
            ensurePdfBoxInitialized()
            val doc = PDDocument.load(pdfFile, "", MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            if (doc.isEncrypted) {
                doc.isAllSecurityToBeRemoved = true
            }
            if (doc.numberOfPages > 0) {
                pdfBoxDoc = doc
                pdfBoxRenderer = PdfBoxRenderer(doc)
            } else {
                doc.close()
            }
        } catch (e: Throwable) {
            try { pdfBoxDoc?.close() } catch (_: Exception) {}
            pdfBoxDoc = null
            pdfBoxRenderer = null
            throw e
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

    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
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

                    val canvas = android.graphics.Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return@withContext bitmap
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { page?.close() } catch (_: Exception) {}
                }
            }

            val boxDoc = pdfBoxDoc
            val boxRenderer = pdfBoxRenderer
            if (boxDoc != null && boxRenderer != null && pageIndex in 0 until boxDoc.numberOfPages) {
                return@withContext try {
                    val pdPage = boxDoc.getPage(pageIndex)
                    val cropBox = pdPage.cropBox ?: pdPage.mediaBox
                    val pageWidthPt = cropBox.width.coerceAtLeast(72f)
                    val scale = (targetWidth.toFloat() / pageWidthPt).coerceIn(0.8f, 3.0f)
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
            null
        }
    }

    suspend fun renderThumbnail(maxDimension: Int = 400): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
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
                    val canvas = android.graphics.Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return@withContext bitmap
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { page?.close() } catch (_: Exception) {}
                }
            }

            val boxDoc = pdfBoxDoc
            val boxRenderer = pdfBoxRenderer
            if (boxDoc != null && boxRenderer != null && boxDoc.numberOfPages > 0) {
                return@withContext try {
                    val pdPage = boxDoc.getPage(0)
                    val cropBox = pdPage.cropBox ?: pdPage.mediaBox
                    val maxPt = maxOf(cropBox.width, cropBox.height).coerceAtLeast(72f)
                    val scale = (maxDimension.toFloat() / maxPt).coerceIn(0.25f, 1.2f)
                    boxRenderer.renderImage(0, scale)
                } catch (_: Throwable) {
                    null
                }
            }
            null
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

        fun canOpenWithNativePdfRenderer(file: File): Boolean {
            if (!file.exists() || file.length() < 8L) return false
            var pfd: ParcelFileDescriptor? = null
            var r: PdfRenderer? = null
            return try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                r = PdfRenderer(pfd)
                r.pageCount > 0
            } catch (_: Throwable) {
                false
            } finally {
                try { r?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }

        /**
         * If Android's strict native PdfRenderer cannot open [sourcePdf] directly
         * (e.g., due to Owner-Password protection, missing %%EOF trailer, or broken XRef table),
         * unlocks and repairs it into [repairedOutFile] using PDFBox-Android.
         */
        fun repairOrUnlockPdf(sourcePdf: File, repairedOutFile: File): Boolean {
            ensurePdfBoxInitialized()

            // First ensure %%EOF trailer exists at the end if file was slightly truncated during download
            ensureEofTrailerIfMissing(sourcePdf)
            if (canOpenWithNativePdfRenderer(sourcePdf)) {
                return false // Already valid for native PdfRenderer after trailer check
            }

            var doc: PDDocument? = null
            return try {
                doc = PDDocument.load(sourcePdf, "", MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
                if (doc.numberOfPages <= 0) return false
                if (doc.isEncrypted) {
                    doc.isAllSecurityToBeRemoved = true
                }
                doc.save(repairedOutFile)
                repairedOutFile.exists() && repairedOutFile.length() > 0L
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
