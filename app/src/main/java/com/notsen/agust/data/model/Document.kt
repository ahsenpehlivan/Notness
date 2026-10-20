package com.notsen.agust.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class DocumentType {
    PDF,
    IMAGE,
    NOTEBOOK
}

@Serializable
enum class PageTemplate {
    BLANK,
    GRID,       // Kareli (Matematik / Mühendislik)
    LINED,      // Çizgili (Ders Notları)
    DOTTED      // Noktalı
}

@Serializable
data class Document(
    val id: String = UUID.randomUUID().toString(),
    val folderId: String? = null,
    val title: String,
    val type: DocumentType,
    val filePath: String? = null,
    val pageCount: Int = 1,
    val defaultTemplate: PageTemplate = PageTemplate.GRID,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null
)
