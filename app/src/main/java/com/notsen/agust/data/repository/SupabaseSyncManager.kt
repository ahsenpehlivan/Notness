package com.notsen.agust.data.repository

import com.notsen.agust.BuildConfig
import com.notsen.agust.data.model.Document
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

sealed class SyncState {
    object Idle : SyncState()
    object Syncing : SyncState()
    data class Success(val message: String) : SyncState()
    data class Error(val error: String) : SyncState()
}

class SupabaseSyncManager {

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

    suspend fun syncAll(folders: List<Folder>, documents: List<Document>) = withContext(Dispatchers.IO) {
        val c = client
        if (c == null) {
            _syncState.value = SyncState.Error("Supabase URL veya Anon Key bulunamadı")
            return@withContext
        }

        _syncState.value = SyncState.Syncing

        try {
            // Sync Folders
            val sbFolders = folders.map {
                SupabaseTabletFolder(
                    id = it.id,
                    name = it.name,
                    color_hex = it.colorHex,
                    icon = it.icon,
                    updated_at = it.updatedAt
                )
            }
            c.postgrest["notsen_tablet_folders"].upsert(sbFolders)

            // Sync Documents metadata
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
            c.postgrest["notsen_tablet_docs"].upsert(sbDocs)

            _syncState.value = SyncState.Success("Bulut senkronizasyonu tamamlandı")
        } catch (e: Exception) {
            // If table doesn't exist yet or offline
            _syncState.value = SyncState.Error("Senkronizasyon hatası: ${e.localizedMessage ?: "Bağlantı kurulamadı"}")
        }
    }
}
