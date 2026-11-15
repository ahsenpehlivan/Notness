package com.notness.data.repository

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.notness.data.model.CanvasPageData
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.DrawingStroke
import com.notness.engine.pdf.OfficeToPdfConverter
import com.notness.engine.pdf.PdfRendererHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

class StorageManager(private val context: Context) {

    private val annotationMutex = Mutex()

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
    private val annotationsDir = File(context.filesDir, "annotations").apply { mkdirs() }
    private val thumbnailsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }

    private fun atomicMoveFile(source: File, target: File) {
        target.parentFile?.mkdirs()
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    fun getExpectedDocumentFile(docId: String, type: DocumentType): File? {
        return when (type) {
            DocumentType.PDF -> File(docsDir, "$docId.pdf")
            DocumentType.IMAGE -> File(docsDir, "$docId.jpg")
            DocumentType.NOTEBOOK -> null
        }
    }

    fun resolveDocumentFile(document: Document): File? {
        val explicit = document.filePath?.let { File(it) }
        if (explicit != null && explicit.exists() && explicit.length() > 0L) {
            return explicit
        }
        val expected = getExpectedDocumentFile(document.id, document.type)
        if (expected != null && expected.exists() && expected.length() > 0L) {
            return expected
        }
        return null
    }

    private fun findPdfHeaderOffset(file: File): Int {
        val maxScan = minOf(file.length(), 262144L).toInt()
        if (maxScan < 5) return -1
        val buffer = ByteArray(maxScan)
        var totalRead = 0
        FileInputStream(file).use { input ->
            while (totalRead < maxScan) {
                val r = input.read(buffer, totalRead, maxScan - totalRead)
                if (r <= 0) break
                totalRead += r
            }
        }
        if (totalRead < 5) return -1
        val limit = totalRead - 5
        for (i in 0..limit) {
            if (buffer[i] == 0x25.toByte() &&      // '%'
                buffer[i + 1] == 0x50.toByte() &&  // 'P'
                buffer[i + 2] == 0x44.toByte() &&  // 'D'
                buffer[i + 3] == 0x46.toByte() &&  // 'F'
                buffer[i + 4] == 0x2D.toByte()     // '-'
            ) {
                return i
            }
        }
        return -1
    }

    private fun copyUriToTempFile(
        uri: Uri,
        tmpFile: File,
        preferredResolver: ContentResolver? = null
    ) {
        var copied = false
        val resolvers = buildList {
            if (preferredResolver != null) add(preferredResolver)
            if (preferredResolver !== context.contentResolver) add(context.contentResolver)
        }

        // Strategy 1: Standard ContentResolver.openInputStream
        for (resolver in resolvers) {
            if (copied) break
            try {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                        try { output.fd.sync() } catch (_: Exception) {}
                    }
                    copied = tmpFile.exists() && tmpFile.length() > 0L
                }
            } catch (_: Exception) {}
        }

        // Strategy 2: ParcelFileDescriptor fallback (handles raw/virtual DownloadsProvider & WhatsApp URIs)
        for (resolver in resolvers) {
            if (copied) break
            try {
                resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                            try { output.fd.sync() } catch (_: Exception) {}
                        }
                    }
                    copied = tmpFile.exists() && tmpFile.length() > 0L
                }
            } catch (_: Exception) {}
        }

        // Strategy 3: openTypedAssetFileDescriptor fallback
        for (resolver in resolvers) {
            if (copied) break
            try {
                resolver.openTypedAssetFileDescriptor(uri, "*/*", null)?.use { afd ->
                    afd.createInputStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                            try { output.fd.sync() } catch (_: Exception) {}
                        }
                    }
                    copied = tmpFile.exists() && tmpFile.length() > 0L
                }
            } catch (_: Exception) {}
        }

        // Strategy 4: Direct file:// URI path fallback
        if (!copied && uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { rawPath ->
                val src = File(rawPath)
                if (src.exists() && src.length() > 0L) {
                    src.copyTo(tmpFile, overwrite = true)
                    copied = tmpFile.exists() && tmpFile.length() > 0L
                }
            }
        }

        if (!copied) {
            throw IllegalArgumentException("Dosya okunamadı (buluttan henüz cihaza inmemiş veya silinmiş olabilir).")
        }
    }

    private fun detectNonPdfReason(file: File): String {
        return try {
            val buffer = ByteArray(256)
            val readCount = FileInputStream(file).use { it.read(buffer) }
            if (readCount >= 4) {
                val b0 = buffer[0].toInt() and 0xFF
                val b1 = buffer[1].toInt() and 0xFF
                val b2 = buffer[2].toInt() and 0xFF
                val b3 = buffer[3].toInt() and 0xFF
                if (b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04) {
                    return "Bu ZIP arşivi PDF, PowerPoint veya Word belgesi içermiyor."
                }
                val asciiPreview = String(buffer, 0, readCount, Charsets.ISO_8859_1).lowercase()
                if (asciiPreview.contains("<!doctype") || asciiPreview.contains("<html")) {
                    return "Bu dosya geçerli bir belge değil (web sayfası olarak hatalı inmiş olabilir, lütfen tekrar indirin)."
                }
            }
            "Seçilen dosya desteklenen bir PDF, PowerPoint veya Word belgesi değil."
        } catch (_: Exception) {
            "Seçilen dosya desteklenen bir PDF, PowerPoint veya Word belgesi değil."
        }
    }

    fun stripSupportedDocumentExtension(fileName: String): String {
        val suffixes = listOf(".pdf", ".pptx", ".ppt", ".ppsx", ".docx", ".doc", ".zip")
        var cleaned = fileName.trim()
        for (ext in suffixes) {
            if (cleaned.endsWith(ext, ignoreCase = true) && cleaned.length > ext.length) {
                cleaned = cleaned.substring(0, cleaned.length - ext.length)
                break
            }
        }
        return cleaned.trim().ifBlank { "Ders Notu" }
    }

    fun describePdfImportError(error: Throwable): String {
        val chainMessages = buildString {
            var cur: Throwable? = error
            while (cur != null) {
                append(cur.javaClass.simpleName).append(": ").append(cur.message.orEmpty()).append(" | ")
                cur = cur.cause
            }
        }
        return when {
            error is SecurityException || chainMessages.contains("SecurityException", ignoreCase = true) ||
                chainMessages.contains("InvalidPasswordException", ignoreCase = true) ||
                chainMessages.contains("password", ignoreCase = true) ->
                "Bu belge açılış şifresi ile korunuyor. Lütfen önce şifresini kaldırıp açın."
            chainMessages.contains("ENOSPC", ignoreCase = true) ||
                chainMessages.contains("No space left", ignoreCase = true) ->
                "Tablette yeterli boş depolama alanı kalmadı."
            error is IllegalArgumentException && !error.message.isNullOrBlank() ->
                error.message!!
            error is IOException && chainMessages.contains("corrupt", ignoreCase = true) ->
                "Dosya bozuk veya eksik inmiş görünüyor."
            else ->
                "Belge açılamadı (dosya bozuk veya şifreli olabilir)."
        }
    }

    suspend fun importPdfFromUri(
        uri: Uri,
        docId: String,
        preferredResolver: ContentResolver? = null
    ): File = withContext(Dispatchers.IO) {
        docsDir.mkdirs()
        val destFile = File(docsDir, "$docId.pdf")
        val tmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.tmp")
        val trimmedTmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.clean.tmp")
        val repairedTmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.repaired.tmp")
        val convertedTmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.office.tmp")
        try {
            copyUriToTempFile(uri, tmpFile, preferredResolver)

            val headerOffset = findPdfHeaderOffset(tmpFile)
            if (headerOffset >= 0) {
                val candidatePdf = if (headerOffset == 0) {
                    tmpFile
                } else {
                    // Strip leading BOM/whitespace/wrapper bytes added by university LMS download scripts
                    FileInputStream(tmpFile).use { input ->
                        var remainingSkip = headerOffset.toLong()
                        while (remainingSkip > 0L) {
                            val skipped = input.skip(remainingSkip)
                            if (skipped <= 0L) {
                                if (input.read() == -1) break
                                remainingSkip -= 1L
                            } else {
                                remainingSkip -= skipped
                            }
                        }
                        FileOutputStream(trimmedTmpFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                            try { output.fd.sync() } catch (_: Exception) {}
                        }
                    }
                    trimmedTmpFile
                }

                // Automatically unlock Owner-Password restrictions & repair damaged XRef/EOF if needed
                if (PdfRendererHelper.repairOrUnlockPdf(candidatePdf, repairedTmpFile)) {
                    atomicMoveFile(repairedTmpFile, destFile)
                } else {
                    atomicMoveFile(candidatePdf, destFile)
                }
            } else {
                // Check if it is a PowerPoint (.pptx / .ppt), Word (.docx / .doc), ZIP, or Image and convert to PDF
                val detected = OfficeToPdfConverter.detectFormat(tmpFile)
                when (detected) {
                    OfficeToPdfConverter.DetectedFormat.PPTX,
                    OfficeToPdfConverter.DetectedFormat.DOCX,
                    OfficeToPdfConverter.DetectedFormat.LEGACY_OLE2,
                    OfficeToPdfConverter.DetectedFormat.ZIP_ARCHIVE,
                    OfficeToPdfConverter.DetectedFormat.IMAGE,
                    OfficeToPdfConverter.DetectedFormat.UNSUPPORTED_XLSX -> {
                        OfficeToPdfConverter.convertOfficeFileToPdf(tmpFile, convertedTmpFile, detected)
                        if (!convertedTmpFile.exists() || convertedTmpFile.length() == 0L) {
                            throw IllegalArgumentException("Belge PDF formatına dönüştürülemedi.")
                        }
                        atomicMoveFile(convertedTmpFile, destFile)
                    }
                    else -> {
                        throw IllegalArgumentException(detectNonPdfReason(tmpFile))
                    }
                }
            }
            destFile
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
            if (trimmedTmpFile.exists()) trimmedTmpFile.delete()
            if (repairedTmpFile.exists()) repairedTmpFile.delete()
            if (convertedTmpFile.exists()) convertedTmpFile.delete()
        }
    }

    suspend fun importImageFromUri(uri: Uri, docId: String): File = withContext(Dispatchers.IO) {
        docsDir.mkdirs()
        val destFile = File(docsDir, "$docId.jpg")
        val tmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.tmp")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                    try { output.fd.sync() } catch (_: Exception) {}
                }
            } ?: throw IllegalArgumentException("Görsel dosyası okunamadı.")

            if (!tmpFile.exists() || tmpFile.length() == 0L) {
                throw IllegalArgumentException("Seçilen görsel dosyası boş veya bozuk.")
            }
            atomicMoveFile(tmpFile, destFile)
            destFile
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    suspend fun saveDownloadedDocumentBytes(
        docId: String,
        type: DocumentType,
        bytes: ByteArray
    ): File = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("İndirilen dosya boş.")
        }
        docsDir.mkdirs()
        val destFile = getExpectedDocumentFile(docId, type)
            ?: throw IllegalArgumentException("Defter türü için ikili dosya gerekmez.")
        val tmpFile = File(docsDir, "$docId.${UUID.randomUUID()}.dl.tmp")
        try {
            FileOutputStream(tmpFile).use { output ->
                output.write(bytes)
                output.flush()
                try { output.fd.sync() } catch (_: Exception) {}
            }
            atomicMoveFile(tmpFile, destFile)
            destFile
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    fun getAnnotationFile(docId: String, pageIndex: Int): File {
        return File(annotationsDir, "${docId}_p$pageIndex.json")
    }

    private fun getAnnotationBackupFile(docId: String, pageIndex: Int): File {
        return File(annotationsDir, "${docId}_p$pageIndex.bak")
    }

    fun hasPageAnnotationFile(docId: String, pageIndex: Int): Boolean {
        return getAnnotationFile(docId, pageIndex).exists() ||
            getAnnotationBackupFile(docId, pageIndex).exists()
    }

    suspend fun savePageAnnotations(
        docId: String,
        pageIndex: Int,
        strokes: List<DrawingStroke>,
        preserveTimestampMs: Long? = null
    ) = withContext(Dispatchers.IO) {
        annotationMutex.withLock {
            annotationsDir.mkdirs()
            val file = getAnnotationFile(docId, pageIndex)
            val bakFile = getAnnotationBackupFile(docId, pageIndex)
            val tmpFile = File(annotationsDir, "${docId}_p$pageIndex.${UUID.randomUUID()}.tmp")

            val data = CanvasPageData(pageIndex = pageIndex, strokes = strokes)
            val jsonBytes = json.encodeToString(data).toByteArray(Charsets.UTF_8)

            try {
                FileOutputStream(tmpFile).use { out ->
                    out.write(jsonBytes)
                    out.flush()
                    try { out.fd.sync() } catch (_: Exception) {}
                }

                // Keep a rolling .bak copy of the previous valid JSON before replacing
                if (file.exists() && file.length() > 2L) {
                    try {
                        Files.copy(
                            file.toPath(),
                            bakFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                        )
                    } catch (_: Exception) {}
                }

                atomicMoveFile(tmpFile, file)

                if (preserveTimestampMs != null && preserveTimestampMs > 0L) {
                    file.setLastModified(preserveTimestampMs)
                }
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }
    }

    suspend fun loadPageAnnotations(docId: String, pageIndex: Int): List<DrawingStroke> =
        withContext(Dispatchers.IO) {
            annotationMutex.withLock {
                val file = getAnnotationFile(docId, pageIndex)
                val bakFile = getAnnotationBackupFile(docId, pageIndex)

                if (file.exists() && file.length() > 0L) {
                    try {
                        val jsonString = file.readText(Charsets.UTF_8)
                        val data = json.decodeFromString<CanvasPageData>(jsonString)
                        return@withLock data.strokes
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                // Automatic crash/power-loss recovery from .bak if primary file was damaged
                if (bakFile.exists() && bakFile.length() > 0L) {
                    try {
                        val bakJson = bakFile.readText(Charsets.UTF_8)
                        val data = json.decodeFromString<CanvasPageData>(bakJson)
                        try {
                            Files.copy(
                                bakFile.toPath(),
                                file.toPath(),
                                StandardCopyOption.REPLACE_EXISTING
                            )
                        } catch (_: Exception) {}
                        return@withLock data.strokes
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                emptyList()
            }
        }

    suspend fun loadAllDocumentAnnotations(docId: String): Map<Int, List<DrawingStroke>> =
        withContext(Dispatchers.IO) {
            val prefix = "${docId}_p"
            val pageIndices = annotationMutex.withLock {
                annotationsDir.listFiles()?.mapNotNull { file ->
                    val name = file.name
                    if (!name.startsWith(prefix)) return@mapNotNull null
                    val rawIndex = when {
                        name.endsWith(".json") -> name.removePrefix(prefix).removeSuffix(".json")
                        name.endsWith(".bak") -> name.removePrefix(prefix).removeSuffix(".bak")
                        else -> null
                    }
                    rawIndex?.toIntOrNull()
                }?.toSortedSet() ?: sortedSetOf()
            }

            if (pageIndices.isEmpty()) return@withContext emptyMap()

            val result = LinkedHashMap<Int, List<DrawingStroke>>(pageIndices.size)
            for (pageIndex in pageIndices) {
                val strokes = loadPageAnnotations(docId, pageIndex)
                if (strokes.isNotEmpty()) {
                    result[pageIndex] = strokes
                }
            }
            result
        }

    suspend fun deletePageAnnotation(docId: String, pageIndex: Int) = withContext(Dispatchers.IO) {
        annotationMutex.withLock {
            val file = getAnnotationFile(docId, pageIndex)
            val bakFile = getAnnotationBackupFile(docId, pageIndex)
            if (file.exists()) file.delete()
            if (bakFile.exists()) bakFile.delete()
        }
    }

    suspend fun saveThumbnail(docId: String, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        thumbnailsDir.mkdirs()
        val thumbFile = File(thumbnailsDir, "${docId}_thumb.jpg")
        val tmpFile = File(thumbnailsDir, "${docId}_thumb.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.flush()
                try { out.fd.sync() } catch (_: Exception) {}
            }
            atomicMoveFile(tmpFile, thumbFile)
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
        thumbFile.absolutePath
    }

    fun getThumbnailFile(docId: String): File {
        return File(thumbnailsDir, "${docId}_thumb.jpg")
    }

    fun getDocumentFile(filePath: String): File {
        return File(filePath)
    }

    suspend fun deleteDocumentFiles(docId: String, filePath: String?) = withContext(Dispatchers.IO) {
        annotationMutex.withLock {
            filePath?.let {
                val f = File(it)
                if (f.exists()) f.delete()
            }
            val expectedPdf = File(docsDir, "$docId.pdf")
            if (expectedPdf.exists()) expectedPdf.delete()
            val expectedImg = File(docsDir, "$docId.jpg")
            if (expectedImg.exists()) expectedImg.delete()

            val thumb = File(thumbnailsDir, "${docId}_thumb.jpg")
            if (thumb.exists()) thumb.delete()

            // Delete all page annotations & backups for this doc
            annotationsDir.listFiles { _, name -> name.startsWith("${docId}_p") }?.forEach {
                it.delete()
            }
        }
    }
}
