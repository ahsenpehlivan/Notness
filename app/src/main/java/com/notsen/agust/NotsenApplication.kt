package com.notsen.agust

import android.app.Application
import com.notsen.agust.data.repository.NotesRepository
import com.notsen.agust.data.repository.StorageManager
import com.notsen.agust.data.repository.SupabaseSyncManager

class NotsenApplication : Application() {

    lateinit var storageManager: StorageManager
        private set

    lateinit var notesRepository: NotesRepository
        private set

    lateinit var supabaseSyncManager: SupabaseSyncManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        storageManager = StorageManager(this)
        notesRepository = NotesRepository(this, storageManager)
        supabaseSyncManager = SupabaseSyncManager(this)
    }

    companion object {
        lateinit var instance: NotsenApplication
            private set
    }
}
