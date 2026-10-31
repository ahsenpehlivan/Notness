package com.notsen.agust.data.repository

import android.content.Context
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.Folder
import com.notsen.agust.data.model.PageTemplate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class LibraryData(
    val folders: List<Folder> = emptyList(),
    val documents: List<Document> = emptyList()
)

class NotesRepository(
    private val context: Context,
    private val storageManager: StorageManager,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val metadataFile = File(context.filesDir, "library_metadata.json")

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _documents = MutableStateFlow<List<Document>>(emptyList())
    val documents: StateFlow<List<Document>> = _documents.asStateFlow()

    private val prefs = context.getSharedPreferences("notsen_prefs", Context.MODE_PRIVATE)
        private val _themeId = MutableStateFlow(
        try {
            com.notsen.agust.ui.theme.NotsenThemeId.valueOf(prefs.getString("selected_theme", "CHARCOAL") ?: "CHARCOAL")
        } catch (e: Exception) {
            com.notsen.agust.ui.theme.NotsenThemeId.CHARCOAL
        }
    )
    val themeId: StateFlow<com.notsen.agust.ui.theme.NotsenThemeId> = _themeId.asStateFlow()

    fun setThemeId(theme: com.notsen.agust.ui.theme.NotsenThemeId) {
        prefs.edit().putString("selected_theme", theme.name).apply()
        _themeId.value = theme
    }

    private val _isAutoSyncEnabled = MutableStateFlow(prefs.getBoolean("auto_sync_enabled", true))
    val isAutoSyncEnabled: StateFlow<Boolean> = _isAutoSyncEnabled.asStateFlow()

    init {
        loadData()
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_sync_enabled", enabled).apply()
        _isAutoSyncEnabled.value = enabled
    }

    private fun loadData() {
        scope.launch {
            if (metadataFile.exists()) {
                try {
                    val content = metadataFile.readText()
                    val data = json.decodeFromString<LibraryData>(content)
                    _folders.value = data.folders
                    _documents.value = data.documents
                    return@launch
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Default initial seed for tablet student
            val defaultFolders = listOf(
                Folder(id = "folder_dersler", name = "Ders Notları", colorHex = 0xFF2563EB, icon = "school"),
                Folder(id = "folder_matematik", name = "Matematik & Geometri", colorHex = 0xFF059669, icon = "calculate"),
                Folder(id = "folder_fizik", name = "Fizik & Fen", colorHex = 0xFFD97706, icon = "science"),
                Folder(id = "folder_taslak", name = "Karalama & Çizim", colorHex = 0xFF7C3AED, icon = "draw")
            )
            _folders.value = defaultFolders
            _documents.value = emptyList()
            persistData()
        }
    }

    private suspend fun persistData() = withContext(Dispatchers.IO) {
        try {
            val data = LibraryData(folders = _folders.value, documents = _documents.value)
            val jsonStr = json.encodeToString(data)
            val tmp = File(context.filesDir, "library_metadata.tmp")
            tmp.writeText(jsonStr)
            tmp.renameTo(metadataFile)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun createFolder(name: String, colorHex: Long, icon: String = "folder"): Folder {
        val folder = Folder(
            id = UUID.randomUUID().toString(),
            name = name,
            colorHex = colorHex,
            icon = icon
        )
        _folders.value = _folders.value + folder
        persistData()
        return folder
    }

    suspend fun updateFolder(folder: Folder) {
        _folders.value = _folders.value.map { if (it.id == folder.id) folder else it }
        persistData()
    }

    suspend fun deleteFolder(folderId: String) {
        // Move documents inside this folder to root (folderId = null)
        _documents.value = _documents.value.map {
            if (it.folderId == folderId) it.copy(folderId = null) else it
        }
        _folders.value = _folders.value.filter { it.id != folderId }
        persistData()
    }

    suspend fun createNotebook(
        title: String,
        folderId: String?,
        template: PageTemplate = PageTemplate.GRID,
        initialPageCount: Int = 1
    ): Document {
        val doc = Document(
            id = UUID.randomUUID().toString(),
            folderId = folderId,
            title = title,
            type = DocumentType.NOTEBOOK,
            pageCount = initialPageCount,
            defaultTemplate = template
        )
        _documents.value = listOf(doc) + _documents.value
        persistData()
        return doc
    }

    suspend fun addDocument(document: Document) {
        _documents.value = listOf(document) + _documents.value
        persistData()
    }

    suspend fun updateDocument(document: Document) {
        _documents.value = _documents.value.map {
            if (it.id == document.id) document.copy(updatedAt = System.currentTimeMillis()) else it
        }
        persistData()
    }

        suspend fun updateDocumentTemplate(docId: String, template: com.notsen.agust.data.model.PageTemplate) {
        _documents.value = _documents.value.map {
            if (it.id == docId) it.copy(defaultTemplate = template, updatedAt = System.currentTimeMillis()) else it
        }
        persistData()
    }

    suspend fun incrementPageCount(docId: String): Int {
        var newCount = 1
        _documents.value = _documents.value.map {
            if (it.id == docId) {
                newCount = it.pageCount + 1
                it.copy(pageCount = newCount, updatedAt = System.currentTimeMillis())
            } else it
        }
        persistData()
        return newCount
    }

    suspend fun updatePageCount(docId: String, newCount: Int) {
        _documents.value = _documents.value.map {
            if (it.id == docId) {
                it.copy(pageCount = newCount.coerceAtLeast(1), updatedAt = System.currentTimeMillis())
            } else it
        }
        persistData()
    }

    suspend fun deleteDocument(docId: String) {
        val target = _documents.value.find { it.id == docId }
        _documents.value = _documents.value.filter { it.id != docId }
        persistData()
        target?.let {
            storageManager.deleteDocumentFiles(docId, it.filePath)
        }
    }

    suspend fun moveDocument(docId: String, newFolderId: String?) {
        _documents.value = _documents.value.map {
            if (it.id == docId) it.copy(folderId = newFolderId, updatedAt = System.currentTimeMillis()) else it
        }
        persistData()
    }

    suspend fun mergeRemoteFolders(remoteFolders: List<Folder>) = withContext(Dispatchers.IO) {
        val current = _folders.value.toMutableList()
        var changed = false
        for (rf in remoteFolders) {
            val idx = current.indexOfFirst { it.id == rf.id }
            if (idx == -1) {
                current.add(rf)
                changed = true
            } else if (rf.updatedAt > current[idx].updatedAt) {
                current[idx] = rf
                changed = true
            }
        }
        if (changed) {
            _folders.value = current
            persistData()
        }
    }

    suspend fun mergeRemoteDocs(remoteDocs: List<Document>) = withContext(Dispatchers.IO) {
        val current = _documents.value.toMutableList()
        var changed = false
        for (rd in remoteDocs) {
            val idx = current.indexOfFirst { it.id == rd.id }
            if (idx == -1) {
                current.add(rd)
                changed = true
            } else if (rd.updatedAt > current[idx].updatedAt) {
                current[idx] = rd
                changed = true
            }
        }
        if (changed) {
            _documents.value = current
            persistData()
        }
    }
}
