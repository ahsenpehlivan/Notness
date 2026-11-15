package com.notness.data.repository

import android.content.Context
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.EraserMode
import com.notness.data.model.Folder
import com.notness.data.model.PageTemplate
import com.notness.ui.theme.NotnessThemeId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

@Serializable
data class LibraryData(
    val folders: List<Folder> = emptyList(),
    val documents: List<Document> = emptyList(),
    val deletedFolderIds: Set<String> = emptySet(),
    val deletedDocIds: Set<String> = emptySet(),
    val seededDefaults: Boolean = false
)

class NotesRepository(
    private val context: Context,
    private val storageManager: StorageManager,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    companion object {
        private val LEGACY_STATIC_FOLDER_IDS = setOf(
            "folder_dersler",
            "folder_matematik",
            "folder_fizik",
            "folder_taslak"
        )
    }

    private val mutex = Mutex()

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private var activeScopeKey: String = "guest"
    private var isScopeLoaded: Boolean = false
    private var seededDefaults: Boolean = false
    private var deletedFolderIds: MutableSet<String> = mutableSetOf()
    private var deletedDocIds: MutableSet<String> = mutableSetOf()

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _documents = MutableStateFlow<List<Document>>(emptyList())
    val documents: StateFlow<List<Document>> = _documents.asStateFlow()

    private val prefs = context.getSharedPreferences("notness_prefs", Context.MODE_PRIVATE)

    private val _themeId = MutableStateFlow(
        try {
            NotnessThemeId.valueOf(prefs.getString("selected_theme", "CHARCOAL") ?: "CHARCOAL")
        } catch (_: Exception) {
            NotnessThemeId.CHARCOAL
        }
    )
    val themeId: StateFlow<NotnessThemeId> = _themeId.asStateFlow()

    fun setThemeId(theme: NotnessThemeId) {
        prefs.edit().putString("selected_theme", theme.name).apply()
        _themeId.value = theme
    }

    private val _isAutoSyncEnabled = MutableStateFlow(prefs.getBoolean("auto_sync_enabled", true))
    val isAutoSyncEnabled: StateFlow<Boolean> = _isAutoSyncEnabled.asStateFlow()

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_sync_enabled", enabled).apply()
        _isAutoSyncEnabled.value = enabled
    }

    private val _isStylusOnlyMode = MutableStateFlow(prefs.getBoolean("stylus_only_mode", false))
    val isStylusOnlyMode: StateFlow<Boolean> = _isStylusOnlyMode.asStateFlow()

    fun setStylusOnlyMode(enabled: Boolean) {
        prefs.edit().putBoolean("stylus_only_mode", enabled).apply()
        _isStylusOnlyMode.value = enabled
    }

    private val _isAutoShapeEnabled = MutableStateFlow(prefs.getBoolean("auto_shape_enabled", false))
    val isAutoShapeEnabled: StateFlow<Boolean> = _isAutoShapeEnabled.asStateFlow()

    fun setAutoShapeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_shape_enabled", enabled).apply()
        _isAutoShapeEnabled.value = enabled
    }

    private val _isContinuousMode = MutableStateFlow(prefs.getBoolean("continuous_mode_enabled", true))
    val isContinuousMode: StateFlow<Boolean> = _isContinuousMode.asStateFlow()

    fun setContinuousMode(enabled: Boolean) {
        prefs.edit().putBoolean("continuous_mode_enabled", enabled).apply()
        _isContinuousMode.value = enabled
    }

    fun getSavedStrokeWidth(): Float = prefs.getFloat("last_stroke_width", 3.5f).coerceIn(1f, 30f)

    fun setSavedStrokeWidth(width: Float) {
        prefs.edit().putFloat("last_stroke_width", width.coerceIn(1f, 30f)).apply()
    }

    fun getSavedHighlighterWidth(): Float = prefs.getFloat("last_highlighter_width", 24f).coerceIn(10f, 60f)

    fun setSavedHighlighterWidth(width: Float) {
        prefs.edit().putFloat("last_highlighter_width", width.coerceIn(10f, 60f)).apply()
    }

    fun getSavedEraserWidth(): Float = prefs.getFloat("last_eraser_width", 24f).coerceIn(8f, 80f)

    fun setSavedEraserWidth(width: Float) {
        prefs.edit().putFloat("last_eraser_width", width.coerceIn(8f, 80f)).apply()
    }

    fun getSavedEraserMode(): EraserMode = try {
        EraserMode.valueOf(prefs.getString("last_eraser_mode", EraserMode.PRECISION.name) ?: EraserMode.PRECISION.name)
    } catch (_: Exception) {
        EraserMode.PRECISION
    }

    fun setSavedEraserMode(mode: EraserMode) {
        prefs.edit().putString("last_eraser_mode", mode.name).apply()
    }

    fun getSavedActiveColorHex(): Long = prefs.getLong("last_active_color_hex", 0xFF0F172AL)

    fun setSavedActiveColorHex(colorHex: Long) {
        prefs.edit().putLong("last_active_color_hex", colorHex).apply()
    }

    private fun metadataFileForScope(scopeKey: String): File {
        val safeKey = scopeKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "library_metadata_$safeKey.json")
    }

    private fun buildDefaultFolders(): List<Folder> {
        val now = System.currentTimeMillis()
        return listOf(
            Folder(id = UUID.randomUUID().toString(), name = "Ders Notları", colorHex = 0xFF2563EB, icon = "school", createdAt = now, updatedAt = now),
            Folder(id = UUID.randomUUID().toString(), name = "Matematik & Geometri", colorHex = 0xFF059669, icon = "calculate", createdAt = now, updatedAt = now),
            Folder(id = UUID.randomUUID().toString(), name = "Fizik & Fen", colorHex = 0xFFD97706, icon = "science", createdAt = now, updatedAt = now),
            Folder(id = UUID.randomUUID().toString(), name = "Karalama & Çizim", colorHex = 0xFF7C3AED, icon = "draw", createdAt = now, updatedAt = now)
        )
    }

    /**
     * Remaps any legacy static folder IDs ("folder_dersler", etc.) to deterministic per-scope UUIDs
     * so two different user accounts can never collide on PRIMARY KEY (id) in Supabase.
     */
    private fun sanitizeLegacyFolderIds(scopeKey: String, rawData: LibraryData): Pair<LibraryData, Boolean> {
        val idRemap = mutableMapOf<String, String>()
        val fixedFolders = rawData.folders.map { folder ->
            val cleanColor = normalizeColorHex(folder.colorHex)
            if (folder.id in LEGACY_STATIC_FOLDER_IDS) {
                val mappedId = UUID.nameUUIDFromBytes("$scopeKey:${folder.id}".toByteArray()).toString()
                idRemap[folder.id] = mappedId
                folder.copy(id = mappedId, colorHex = cleanColor)
            } else if (cleanColor != folder.colorHex) {
                folder.copy(colorHex = cleanColor)
            } else {
                folder
            }
        }

        if (idRemap.isEmpty() && fixedFolders == rawData.folders) {
            return rawData to false
        }

        val fixedDocs = rawData.documents.map { doc ->
            val remappedFolder = doc.folderId?.let { idRemap[it] ?: it }
            if (remappedFolder != doc.folderId) doc.copy(folderId = remappedFolder) else doc
        }

        return rawData.copy(folders = fixedFolders, documents = fixedDocs) to true
    }

    private fun normalizeColorHex(rawHex: Long): Long {
        // Fix Compose Color.value 64-bit ULong shifted values (upper 32 bits non-zero, lower 32 bits zero)
        val lower32 = rawHex and 0xFFFFFFFFL
        if (lower32 == 0L && rawHex != 0L) {
            val shifted = (rawHex ushr 32) and 0xFFFFFFFFL
            if (shifted != 0L) return shifted
        }
        return if (lower32 != 0L) lower32 else 0xFF2563EB
    }

    private fun reconcileLocalPaths(docs: List<Document>): List<Document> {
        return docs.map { doc ->
            val resolvedFile = storageManager.resolveDocumentFile(doc)
            val resolvedThumb = doc.thumbnailPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                ?: storageManager.getThumbnailFile(doc.id).takeIf { it.exists() && it.length() > 0L }
            val newFilePath = resolvedFile?.absolutePath ?: doc.filePath
            val newThumbPath = resolvedThumb?.absolutePath ?: doc.thumbnailPath
            if (newFilePath != doc.filePath || newThumbPath != doc.thumbnailPath) {
                doc.copy(filePath = newFilePath, thumbnailPath = newThumbPath)
            } else {
                doc
            }
        }
    }

    private fun readLibraryDataSafely(targetFile: File): LibraryData? {
        val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")
        if (targetFile.exists() && targetFile.length() > 0L) {
            try {
                return json.decodeFromString<LibraryData>(targetFile.readText(Charsets.UTF_8))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        if (bakFile.exists() && bakFile.length() > 0L) {
            try {
                val recovered = json.decodeFromString<LibraryData>(bakFile.readText(Charsets.UTF_8))
                try {
                    Files.copy(bakFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {}
                return recovered
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return null
    }

    /**
     * Switches the active local workspace to the given userId (or "guest" when null).
     * Each user account has completely isolated local metadata (`library_metadata_user_<uuid>.json`).
     * If a brand-new user account signs in right after creating notes in Guest mode, those guest notes
     * are seamlessly adopted into the user's account once without leaking to other accounts.
     */
    suspend fun setActiveUser(userId: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val targetScope = if (userId.isNullOrBlank()) "guest" else "user_$userId"
            if (isScopeLoaded && activeScopeKey == targetScope) {
                return@withLock
            }
            activeScopeKey = targetScope
            isScopeLoaded = true

            // One-time migration from legacy single-file `library_metadata.json` if present
            val legacyFile = File(context.filesDir, "library_metadata.json")
            val targetFile = metadataFileForScope(targetScope)

            if (!targetFile.exists() && legacyFile.exists() && !prefs.getBoolean("legacy_metadata_migrated", false)) {
                try {
                    val legacyData = json.decodeFromString<LibraryData>(legacyFile.readText(Charsets.UTF_8))
                    if (legacyData.documents.isNotEmpty() || legacyData.folders.isNotEmpty()) {
                        val (sanitized, _) = sanitizeLegacyFolderIds(targetScope, legacyData)
                        writeFileAtomically(targetFile, sanitized.copy(seededDefaults = sanitized.folders.isNotEmpty()))
                        prefs.edit().putBoolean("legacy_metadata_migrated", true).apply()
                    }
                    legacyFile.delete()
                } catch (_: Exception) {
                    // Ignore malformed legacy metadata
                }
            }

            val existingData = readLibraryDataSafely(targetFile)
            if (existingData != null) {
                val (cleanData, wasSanitized) = sanitizeLegacyFolderIds(targetScope, existingData)
                val reconciledDocs = reconcileLocalPaths(cleanData.documents)
                _folders.value = cleanData.folders
                _documents.value = reconciledDocs
                deletedFolderIds = cleanData.deletedFolderIds.toMutableSet()
                deletedDocIds = cleanData.deletedDocIds.toMutableSet()
                seededDefaults = cleanData.seededDefaults || cleanData.folders.isNotEmpty()
                if (wasSanitized || reconciledDocs != cleanData.documents) {
                    persistCurrentLocked()
                }
                return@withLock
            }

            // Target file does not exist yet
            if (userId != null) {
                // Check if user created documents in guest mode before signing in
                val guestFile = metadataFileForScope("guest")
                if (guestFile.exists()) {
                    try {
                        val guestData = json.decodeFromString<LibraryData>(guestFile.readText())
                        if (guestData.documents.isNotEmpty()) {
                            // Adopt guest documents & only the folders used by those documents (with fresh UUIDs)
                            val folderIdMap = mutableMapOf<String, String>()
                            val usedFolderIds = guestData.documents.mapNotNull { it.folderId }.toSet()
                            val adoptedFolders = guestData.folders
                                .filter { it.id in usedFolderIds }
                                .map { gf ->
                                    val newId = UUID.randomUUID().toString()
                                    folderIdMap[gf.id] = newId
                                    gf.copy(
                                        id = newId,
                                        colorHex = normalizeColorHex(gf.colorHex),
                                        updatedAt = System.currentTimeMillis()
                                    )
                                }
                            val adoptedDocs = guestData.documents.map { gd ->
                                gd.copy(
                                    folderId = gd.folderId?.let { folderIdMap[it] },
                                    updatedAt = System.currentTimeMillis()
                                )
                            }

                            _folders.value = adoptedFolders
                            _documents.value = adoptedDocs
                            deletedFolderIds = mutableSetOf()
                            deletedDocIds = mutableSetOf()
                            seededDefaults = adoptedFolders.isNotEmpty()
                            persistCurrentLocked()

                            // Reset guest documents so another user signing in later won't inherit them
                            val resetGuest = LibraryData(
                                folders = buildDefaultFolders(),
                                documents = emptyList(),
                                seededDefaults = true
                            )
                            writeFileAtomically(guestFile, resetGuest)
                            return@withLock
                        }
                    } catch (_: Exception) {}
                }

                // Authenticated user on first login: start clean and let cloud sync pull remote folders
                // (or call ensureDefaultFoldersIfEmpty() after cloud pull if account has no folders yet)
                _folders.value = emptyList()
                _documents.value = emptyList()
                deletedFolderIds = mutableSetOf()
                deletedDocIds = mutableSetOf()
                seededDefaults = false
                persistCurrentLocked()
            } else {
                // Guest mode initial setup
                _folders.value = buildDefaultFolders()
                _documents.value = emptyList()
                deletedFolderIds = mutableSetOf()
                deletedDocIds = mutableSetOf()
                seededDefaults = true
                persistCurrentLocked()
            }
        }
    }

    /**
     * Called after pulling cloud folders for an authenticated user (or when offline on first login).
     * Ensures starter folders are only created ONCE if the user truly has zero folders anywhere.
     */
    suspend fun ensureDefaultFoldersIfEmpty(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_folders.value.isEmpty() && !seededDefaults) {
                _folders.value = buildDefaultFolders()
                seededDefaults = true
                persistCurrentLocked()
                return@withLock true
            }
            false
        }
    }

    fun getDeletedFolderIdsSnapshot(): Set<String> = deletedFolderIds.toSet()
    fun getDeletedDocIdsSnapshot(): Set<String> = deletedDocIds.toSet()

    suspend fun clearDeletedTombstones(syncedFolderIds: Set<String>, syncedDocIds: Set<String>) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val fRemoved = deletedFolderIds.removeAll(syncedFolderIds)
                val dRemoved = deletedDocIds.removeAll(syncedDocIds)
                if (fRemoved || dRemoved) {
                    persistCurrentLocked()
                }
            }
        }

    private fun writeFileAtomically(targetFile: File, data: LibraryData) {
        val jsonBytes = json.encodeToString(data).toByteArray(Charsets.UTF_8)
        val tmp = File(targetFile.parentFile, "${targetFile.name}.${UUID.randomUUID()}.tmp")
        val bak = File(targetFile.parentFile, "${targetFile.name}.bak")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(jsonBytes)
                out.flush()
                try { out.fd.sync() } catch (_: Exception) {}
            }
            if (targetFile.exists() && targetFile.length() > 2L) {
                try {
                    Files.copy(targetFile.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {}
            }
            try {
                Files.move(
                    tmp.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Exception) {
                Files.move(tmp.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun persistCurrentLocked() {
        try {
            val targetFile = metadataFileForScope(activeScopeKey)
            val data = LibraryData(
                folders = _folders.value,
                documents = _documents.value,
                deletedFolderIds = deletedFolderIds.toSet(),
                deletedDocIds = deletedDocIds.toSet(),
                seededDefaults = seededDefaults
            )
            writeFileAtomically(targetFile, data)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun createFolder(name: String, colorHex: Long, icon: String = "folder"): Folder =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = System.currentTimeMillis()
                val folder = Folder(
                    id = UUID.randomUUID().toString(),
                    name = name.trim(),
                    colorHex = normalizeColorHex(colorHex),
                    icon = icon,
                    createdAt = now,
                    updatedAt = now
                )
                _folders.value = _folders.value + folder
                seededDefaults = true
                persistCurrentLocked()
                folder
            }
        }

    suspend fun updateFolder(folder: Folder) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = folder.copy(
                colorHex = normalizeColorHex(folder.colorHex),
                updatedAt = System.currentTimeMillis()
            )
            _folders.value = _folders.value.map { if (it.id == folder.id) updated else it }
            persistCurrentLocked()
        }
    }

    suspend fun deleteFolder(folderId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = System.currentTimeMillis()
            _documents.value = _documents.value.map {
                if (it.folderId == folderId) it.copy(folderId = null, updatedAt = now) else it
            }
            _folders.value = _folders.value.filter { it.id != folderId }
            deletedFolderIds.add(folderId)
            persistCurrentLocked()
        }
    }

    suspend fun createNotebook(
        title: String,
        folderId: String?,
        template: PageTemplate = PageTemplate.GRID,
        initialPageCount: Int = 1
    ): Document = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val doc = Document(
                id = UUID.randomUUID().toString(),
                folderId = folderId,
                title = title.trim(),
                type = DocumentType.NOTEBOOK,
                pageCount = initialPageCount,
                defaultTemplate = template,
                createdAt = now,
                updatedAt = now
            )
            _documents.value = listOf(doc) + _documents.value
            persistCurrentLocked()
            doc
        }
    }

    suspend fun addDocument(document: Document) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _documents.value = listOf(document) + _documents.value
            persistCurrentLocked()
        }
    }

    suspend fun updateDocument(document: Document) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _documents.value = _documents.value.map {
                if (it.id == document.id) document.copy(updatedAt = System.currentTimeMillis()) else it
            }
            persistCurrentLocked()
        }
    }

    suspend fun updateDocumentTemplate(docId: String, template: PageTemplate) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _documents.value = _documents.value.map {
                if (it.id == docId) it.copy(defaultTemplate = template, updatedAt = System.currentTimeMillis()) else it
            }
            persistCurrentLocked()
        }
    }

    suspend fun incrementPageCount(docId: String): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            var newCount = 1
            _documents.value = _documents.value.map {
                if (it.id == docId) {
                    newCount = it.pageCount + 1
                    it.copy(pageCount = newCount, updatedAt = System.currentTimeMillis())
                } else it
            }
            persistCurrentLocked()
            newCount
        }
    }

    suspend fun updatePageCount(docId: String, newCount: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _documents.value = _documents.value.map {
                if (it.id == docId) {
                    it.copy(pageCount = newCount.coerceAtLeast(1), updatedAt = System.currentTimeMillis())
                } else it
            }
            persistCurrentLocked()
        }
    }

    suspend fun deleteDocument(docId: String) = withContext(Dispatchers.IO) {
        val target = mutex.withLock {
            val found = _documents.value.find { it.id == docId }
            _documents.value = _documents.value.filter { it.id != docId }
            deletedDocIds.add(docId)
            persistCurrentLocked()
            found
        }
        target?.let {
            storageManager.deleteDocumentFiles(docId, it.filePath)
        }
    }

    /**
     * Permanently deletes all local documents, annotations, thumbnails, and metadata
     * belonging to the specified user account.
     */
    suspend fun purgeUserWorkspace(userId: String) = withContext(Dispatchers.IO) {
        val targetScope = "user_$userId"
        val docsToDelete = mutex.withLock {
            val targetFile = metadataFileForScope(targetScope)
            val bakFile = File(targetFile.parentFile, "${targetFile.name}.bak")
            val diskDocs = readLibraryDataSafely(targetFile)?.documents.orEmpty()
            val memoryDocs = if (activeScopeKey == targetScope) _documents.value else emptyList()
            val combined = (diskDocs + memoryDocs).associateBy { it.id }.values.toList()

            if (targetFile.exists()) targetFile.delete()
            if (bakFile.exists()) bakFile.delete()

            if (activeScopeKey == targetScope) {
                _folders.value = emptyList()
                _documents.value = emptyList()
                deletedFolderIds.clear()
                deletedDocIds.clear()
                seededDefaults = false
                isScopeLoaded = false
            }
            combined
        }

        for (doc in docsToDelete) {
            try {
                storageManager.deleteDocumentFiles(doc.id, doc.filePath)
            } catch (_: Exception) {}
        }
    }

    suspend fun moveDocument(docId: String, newFolderId: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _documents.value = _documents.value.map {
                if (it.id == docId) it.copy(folderId = newFolderId, updatedAt = System.currentTimeMillis()) else it
            }
            persistCurrentLocked()
        }
    }

    suspend fun mergeRemoteFolders(remoteFolders: List<Folder>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _folders.value.toMutableList()
            var changed = false
            for (rf in remoteFolders) {
                if (rf.id in deletedFolderIds) continue
                val cleanFolder = rf.copy(colorHex = normalizeColorHex(rf.colorHex))
                val idx = current.indexOfFirst { it.id == cleanFolder.id }
                if (idx == -1) {
                    current.add(cleanFolder)
                    changed = true
                } else if (cleanFolder.updatedAt > current[idx].updatedAt) {
                    current[idx] = cleanFolder.copy(createdAt = current[idx].createdAt)
                    changed = true
                }
            }
            if (current.isNotEmpty() && !seededDefaults) {
                seededDefaults = true
                changed = true
            }
            if (changed) {
                _folders.value = current
                persistCurrentLocked()
            }
        }
    }

    suspend fun attachLocalDocumentFiles(
        docId: String,
        filePath: String,
        thumbnailPath: String?,
        pageCount: Int? = null
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            var changed = false
            _documents.value = _documents.value.map { doc ->
                if (doc.id == docId) {
                    changed = true
                    doc.copy(
                        filePath = filePath,
                        thumbnailPath = thumbnailPath ?: doc.thumbnailPath,
                        pageCount = pageCount?.coerceAtLeast(1) ?: doc.pageCount
                    )
                } else {
                    doc
                }
            }
            if (changed) {
                persistCurrentLocked()
            }
        }
    }

    suspend fun mergeRemoteDocs(remoteDocs: List<Document>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _documents.value.toMutableList()
            var changed = false
            for (rd in remoteDocs) {
                if (rd.id in deletedDocIds) continue
                val idx = current.indexOfFirst { it.id == rd.id }
                if (idx == -1) {
                    current.add(reconcileLocalPaths(listOf(rd)).first())
                    changed = true
                } else if (rd.updatedAt > current[idx].updatedAt) {
                    val existing = current[idx]
                    // Preserve local binary file references (PDF / Image / Thumbnail) when merging cloud metadata!
                    val merged = rd.copy(
                        filePath = existing.filePath ?: rd.filePath,
                        thumbnailPath = existing.thumbnailPath ?: rd.thumbnailPath,
                        createdAt = existing.createdAt
                    )
                    current[idx] = reconcileLocalPaths(listOf(merged)).first()
                    changed = true
                }
            }
            if (changed) {
                _documents.value = current.sortedByDescending { it.updatedAt }
                persistCurrentLocked()
            }
        }
    }
}
