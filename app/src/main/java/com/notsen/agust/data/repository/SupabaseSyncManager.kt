package com.notsen.agust.data.repository

import com.notsen.agust.BuildConfig
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.DrawingStroke
import com.notsen.agust.data.model.Folder
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SupabaseTabletFolder(
    val id: String,
    val name: String,
    val color_hex: Long,
    val icon: String,
    val updated_at: Long
)

@Serializable
data class SupabaseTabletDoc(
    val id: String,
    val folder_id: String?,
    val title: String,
    val doc_type: String,
    val page_count: Int,
    val updated_at: Long
)

@Serializable
data class SupabaseTabletAnnotation(
    val id: String, // "${doc_id}_p${page_index}"
    val doc_id: String,
    val page_index: Int,
    val strokes_json: String,
    val updated_at: Long
)

sealed class SyncState {
    object Idle : SyncState()
    object Syncing : SyncState()
    data class Success(val message: String) : SyncState()
    data class Error(val error: String) : SyncState()
}

class SupabaseSyncManager {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val client: SupabaseClient? by lazy {
        try {
            if (BuildConfig.SUPABASE_URL.isNotEmpty() && BuildConfig.SUPABASE_ANON_KEY.isNotEmpty()) {
                createSupabaseClient(
                    supabaseUrl = BuildConfig.SUPABASE_URL,
                    supabaseKey = BuildConfig.SUPABASE_ANON_KEY
                ) {
                    install(Postgrest)
                }
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun syncAll(
        folders: List<Folder>,
        documents: List<Document>,
        storageManager: StorageManager,
        repository: NotesRepository? = null
    ) = withContext(Dispatchers.IO) {
        val c = client
        if (c == null) {
            _syncState.value = SyncState.Error("Supabase URL veya Anon Key yapılandırılmamış")
            return@withContext
        }

        _syncState.value = SyncState.Syncing

        try {
            // 1. Sync Folders (Upload)
            val sbFolders = folders.map {
                SupabaseTabletFolder(
                    id = it.id,
                    name = it.name,
                    color_hex = it.colorHex,
                    icon = it.icon,
                    updated_at = it.updatedAt
                )
            }
            if (sbFolders.isNotEmpty()) {
                c.postgrest["notsen_tablet_folders"].upsert(sbFolders)
            }

            // 2. Sync Documents metadata (Upload)
            val sbDocs = documents.map {
                SupabaseTabletDoc(
                    id = it.id,
                    folder_id = it.folderId,
                    title = it.title,
                    doc_type = it.type.name,
                    page_count = it.pageCount,
                    updated_at = it.updatedAt
                )
            }
            if (sbDocs.isNotEmpty()) {
                c.postgrest["notsen_tablet_docs"].upsert(sbDocs)
            }

            // 3. Sync Drawings / Annotations for each document (Upload)
            val annotationsToUpload = mutableListOf<SupabaseTabletAnnotation>()
            for (doc in documents) {
                for (p in 0 until doc.pageCount) {
                    val strokes = storageManager.loadPageAnnotations(doc.id, p)
                    if (strokes.isNotEmpty()) {
                        val strokesJson = json.encodeToString(strokes)
                        annotationsToUpload.add(
                            SupabaseTabletAnnotation(
                                id = "${doc.id}_p$p",
                                doc_id = doc.id,
                                page_index = p,
                                strokes_json = strokesJson,
                                updated_at = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            if (annotationsToUpload.isNotEmpty()) {
                c.postgrest["notsen_tablet_annotations"].upsert(annotationsToUpload)
            }

            // 4. Download / Pull from Cloud (Restore missing items if remote exists)
            try {
                if (repository != null) {
                    val remoteFolders = c.postgrest["notsen_tablet_folders"].select().decodeList<SupabaseTabletFolder>()
                    if (remoteFolders.isNotEmpty()) {
                        val mappedFolders = remoteFolders.map {
                            Folder(
                                id = it.id,
                                name = it.name,
                                colorHex = it.color_hex,
                                icon = it.icon,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteFolders(mappedFolders)
                    }

                    val remoteDocs = c.postgrest["notsen_tablet_docs"].select().decodeList<SupabaseTabletDoc>()
                    if (remoteDocs.isNotEmpty()) {
                        val mappedDocs = remoteDocs.map {
                            val type = try {
                                DocumentType.valueOf(it.doc_type)
                            } catch (_: Exception) {
                                DocumentType.NOTEBOOK
                            }
                            Document(
                                id = it.id,
                                folderId = it.folder_id,
                                title = it.title,
                                type = type,
                                pageCount = it.page_count,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteDocs(mappedDocs)
                    }

                    // Download missing page annotations
                    val remoteAnnotations = c.postgrest["notsen_tablet_annotations"].select().decodeList<SupabaseTabletAnnotation>()
                    for (ann in remoteAnnotations) {
                        val localStrokes = storageManager.loadPageAnnotations(ann.doc_id, ann.page_index)
                        if (localStrokes.isEmpty() && ann.strokes_json.isNotEmpty() && ann.strokes_json != "[]") {
                            try {
                                val decoded = json.decodeFromString<List<DrawingStroke>>(ann.strokes_json)
                                storageManager.savePageAnnotations(ann.doc_id, ann.page_index, decoded)
                            } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore download errors if tables or RLS are partial
                e.printStackTrace()
            }

            _syncState.value = SyncState.Success("Bulut senkronizasyonu tamamlandı (Çizimler dahil)")
        } catch (e: Exception) {
            _syncState.value = SyncState.Error("Senkronizasyon hatası: ${e.localizedMessage ?: "Bağlantı kurulamadı"}")
        }
    }

    suspend fun syncSingleDocument(
        document: Document,
        storageManager: StorageManager
    ) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        try {
            // 1. Upsert document metadata
            val sbDoc = SupabaseTabletDoc(
                id = document.id,
                folder_id = document.folderId,
                title = document.title,
                doc_type = document.type.name,
                page_count = document.pageCount,
                updated_at = document.updatedAt
            )
            c.postgrest["notsen_tablet_docs"].upsert(listOf(sbDoc))

            // 2. Collect and upsert all page annotations for this document
            val annotations = mutableListOf<SupabaseTabletAnnotation>()
            for (p in 0 until document.pageCount) {
                val strokes = storageManager.loadPageAnnotations(document.id, p)
                if (strokes.isNotEmpty()) {
                    val strokesJson = json.encodeToString(strokes)
                    annotations.add(
                        SupabaseTabletAnnotation(
                            id = "${document.id}_p$p",
                            doc_id = document.id,
                            page_index = p,
                            strokes_json = strokesJson,
                            updated_at = System.currentTimeMillis()
                        )
                    )
                }
            }
            if (annotations.isNotEmpty()) {
                c.postgrest["notsen_tablet_annotations"].upsert(annotations)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun syncFolder(folder: Folder) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        try {
            val sbFolder = SupabaseTabletFolder(
                id = folder.id,
                name = folder.name,
                color_hex = folder.colorHex,
                icon = folder.icon,
                updated_at = folder.updatedAt
            )
            c.postgrest["notsen_tablet_folders"].upsert(listOf(sbFolder))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
