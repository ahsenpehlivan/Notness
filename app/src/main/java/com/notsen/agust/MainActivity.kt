package com.notsen.agust

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.notsen.agust.data.model.Document
import com.notsen.agust.ui.auth.AuthScreen
import com.notsen.agust.ui.editor.NoteEditorScreen
import com.notsen.agust.ui.home.HomeScreen
import com.notsen.agust.ui.profile.ProfileScreen
import com.notsen.agust.ui.theme.NotsenAgustTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotsenApplication.instance.supabaseSyncManager.handleAuthDeeplink(intent)
        enableEdgeToEdge()
        setContent {
            val app = NotsenApplication.instance
            val themeId by app.notesRepository.themeId.collectAsState()
            NotsenAgustTheme(themeId = themeId) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotsenApplication.instance.supabaseSyncManager.handleAuthDeeplink(intent)
    }
}

@Composable
fun AppNavigation() {
    val app = NotsenApplication.instance
    val syncManager = app.supabaseSyncManager
    val repo = app.notesRepository
    val storageManager = app.storageManager
    val scope = rememberCoroutineScope()

    val currentUser by syncManager.currentUser.collectAsState()
    val isGuestMode by syncManager.isGuestMode.collectAsState()

    var activeDocument by remember { mutableStateOf<Document?>(null) }
    var showProfileScreen by remember { mutableStateOf(false) }

    // If the user has not logged in and hasn't chosen guest mode, show the AuthScreen directly on startup!
    if (currentUser == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {
                scope.launch {
                    syncManager.syncAll(repo.folders.value, repo.documents.value, storageManager, repo)
                }
            },
            onContinueAsGuest = {
                syncManager.setGuestMode(true)
            }
        )
    } else if (activeDocument != null) {
        BackHandler {
            activeDocument = null
        }
        NoteEditorScreen(
            document = activeDocument!!,
            onBack = { activeDocument = null }
        )
    } else if (showProfileScreen) {
        BackHandler {
            showProfileScreen = false
        }
        ProfileScreen(
            onBack = { showProfileScreen = false },
            onSignOut = {
                scope.launch {
                    syncManager.signOut()
                    showProfileScreen = false
                }
            },
            onOpenAuth = {
                syncManager.setGuestMode(false)
                showProfileScreen = false
            }
        )
    } else {
        HomeScreen(
            onOpenDocument = { doc ->
                activeDocument = doc
            },
            onOpenProfile = {
                showProfileScreen = true
            }
        )
    }
}
