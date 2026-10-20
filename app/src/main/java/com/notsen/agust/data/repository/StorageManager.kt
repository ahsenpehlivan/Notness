package com.notsen.agust.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.notsen.agust.data.model.CanvasPageData
import com.notsen.agust.data.model.DrawingStroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

class StorageManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
    private val annotationsDir = File(context.filesDir, "annotations").apply { mkdirs() }
    private val thumbnailsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }

    suspend fun importPdfFromUri(uri: Uri, docId: String): File = withContext(Dispatchers.IO) {
        val destFile = File(docsDir, "$docId.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalArgumentException("PDF dosyası okunamadı")
        destFile
    }

    suspend fun importImageFromUri(uri: Uri, docId: String): File = withContext(Dispatchers.IO) {
        val destFile = File(docsDir, "$docId.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalArgumentException("Görsel dosyası okunamadı")
        destFile
    }

    suspend fun savePageAnnotations(docId: String, pageIndex: Int, strokes: List<DrawingStroke>) =
        withContext(Dispatchers.IO) {
            val file = File(annotationsDir, "${docId}_p$pageIndex.json")
            val data = CanvasPageData(pageIndex = pageIndex, strokes = strokes)
            val jsonString = json.encodeToString(data)
            val tmpFile = File(annotationsDir, "${docId}_p$pageIndex.tmp")
            tmpFile.writeText(jsonString)
            if (file.exists()) {
                file.delete()
            }
            tmpFile.renameTo(file)
        }

    suspend fun loadPageAnnotations(docId: String, pageIndex: Int): List<DrawingStroke> =
        withContext(Dispatchers.IO) {
            val file = File(annotationsDir, "${docId}_p$pageIndex.json")
            if (!file.exists()) return@withContext emptyList()
            try {
                val jsonString = file.readText()
                val data = json.decodeFromString<CanvasPageData>(jsonString)
                data.strokes
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }
        }

    suspend fun saveThumbnail(docId: String, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val thumbFile = File(thumbnailsDir, "${docId}_thumb.jpg")
        FileOutputStream(thumbFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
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
        filePath?.let {
            val f = File(it)
            if (f.exists()) f.delete()
        }
        val thumb = File(thumbnailsDir, "${docId}_thumb.jpg")
        if (thumb.exists()) thumb.delete()

        // Delete all page annotations for this doc
        annotationsDir.listFiles { _, name -> name.startsWith("${docId}_p") }?.forEach {
            it.delete()
        }
    }
}
