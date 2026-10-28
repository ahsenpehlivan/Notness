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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.notsen.agust.data.model.Document
import com.notsen.agust.ui.editor.NoteEditorScreen
import com.notsen.agust.ui.home.HomeScreen
import androidx.compose.runtime.collectAsState
import com.notsen.agust.ui.theme.NotsenAgustTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
}

@Composable
fun AppNavigation() {
    var activeDocument by remember { mutableStateOf<Document?>(null) }

    if (activeDocument != null) {
        BackHandler {
            activeDocument = null
        }
        NoteEditorScreen(
            document = activeDocument!!,
            onBack = { activeDocument = null }
        )
    } else {
        HomeScreen(
            onOpenDocument = { doc ->
                activeDocument = doc
            }
        )
    }
}
