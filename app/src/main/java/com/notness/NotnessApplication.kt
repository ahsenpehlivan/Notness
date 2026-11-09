package com.notness

import android.app.Application
import com.notness.data.repository.NotesRepository
import com.notness.data.repository.StorageManager
import com.notness.data.repository.SupabaseSyncManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NotnessApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var storageManager: StorageManager
        private set

    lateinit var notesRepository: NotesRepository
        private set

    lateinit var supabaseSyncManager: SupabaseSyncManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        try {
            PDFBoxResourceLoader.init(applicationContext)
        } catch (_: Exception) {}
        storageManager = StorageManager(this)
        notesRepository = NotesRepository(this, storageManager, applicationScope)
        supabaseSyncManager = SupabaseSyncManager(this)

        // Automatically bind active user account to isolated local workspace and trigger cloud sync
        applicationScope.launch {
            supabaseSyncManager.currentUser
                .map { it?.id }
                .distinctUntilChanged()
                .collect { activeUserId ->
                    notesRepository.setActiveUser(activeUserId)
                    if (activeUserId != null) {
                        supabaseSyncManager.syncAll(
                            folders = notesRepository.folders.value,
                            documents = notesRepository.documents.value,
                            storageManager = storageManager,
                            repository = notesRepository
                        )
                    }
                }
        }
    }

    companion object {
        lateinit var instance: NotnessApplication
            private set
    }
}
