package com.notness

import com.notness.ui.theme.PillShape

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.engine.pdf.PdfRendererHelper
import com.notness.ui.auth.AuthScreen
import com.notness.ui.editor.NoteEditorScreen
import com.notness.ui.home.HomeScreen
import com.notness.ui.profile.ProfileScreen
import com.notness.ui.theme.NotnessTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ExternalPdfRequest(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String? = null
)

class MainActivity : ComponentActivity() {
    private val pendingExternalPdf = MutableStateFlow<ExternalPdfRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotnessApplication.instance.supabaseSyncManager.handleAuthDeeplink(intent)
        captureExternalPdfIntent(intent)
        enableEdgeToEdge()
        setContent {
            val app = NotnessApplication.instance
            val themeId by app.notesRepository.themeId.collectAsState()
            val externalPdfRequest by pendingExternalPdf.collectAsState()
            // Sistem çubuklarını temaya uydur (koyu temada açık renkli ikonlar).
            androidx.compose.runtime.LaunchedEffect(themeId.isDark) {
                val style = if (themeId.isDark) {
                    androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    androidx.activity.SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            NotnessTheme(themeId = themeId) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(
                        externalPdfRequest = externalPdfRequest,
                        onExternalPdfConsumed = { requestId ->
                            if (pendingExternalPdf.value?.id == requestId) {
                                pendingExternalPdf.value = null
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotnessApplication.instance.supabaseSyncManager.handleAuthDeeplink(intent)
        captureExternalPdfIntent(intent)
    }

    private fun captureExternalPdfIntent(intent: Intent?) {
        if (intent == null || intent.getBooleanExtra("notness_pdf_handled", false)) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                val scheme = data?.scheme?.lowercase()
                if (scheme == "content" || scheme == "file") data else null
            }
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                    ?: intent.data?.takeIf {
                        val s = it.scheme?.lowercase()
                        s == "content" || s == "file"
                    }
            }
            else -> null
        }
        if (uri != null) {
            intent.putExtra("notness_pdf_handled", true)
            val resolvedName = resolveExternalFileName(this, uri)
            pendingExternalPdf.value = ExternalPdfRequest(
                uri = uri,
                displayName = resolvedName
            )
        }
    }
}

@Composable
fun AppNavigation(
    externalPdfRequest: ExternalPdfRequest? = null,
    onExternalPdfConsumed: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val app = NotnessApplication.instance
    val syncManager = app.supabaseSyncManager
    val repo = app.notesRepository
    val storageManager = app.storageManager
    val scope = rememberCoroutineScope()

    val isInitialized by syncManager.isInitialized.collectAsState()
    val isHandlingDeeplink by syncManager.isHandlingDeeplink.collectAsState()
    val currentUser by syncManager.currentUser.collectAsState()
    val isGuestMode by syncManager.isGuestMode.collectAsState()
    val pendingPasswordRecovery by syncManager.pendingPasswordRecovery.collectAsState()
    val documents by repo.documents.collectAsState()

    var activeDocumentId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeDocumentFallback by remember { mutableStateOf<Document?>(null) }
    var showProfileScreen by rememberSaveable { mutableStateOf(false) }
    var showAuthScreen by rememberSaveable { mutableStateOf(false) }

    // Ensure clean screen state whenever the active user account changes
    var lastUserId by rememberSaveable { mutableStateOf<String?>(currentUser?.id) }
    LaunchedEffect(currentUser?.id) {
        if (lastUserId != currentUser?.id) {
            lastUserId = currentUser?.id
            activeDocumentId = null
            activeDocumentFallback = null
            showProfileScreen = false
        }
        if (currentUser != null) {
            showAuthScreen = false
        }
    }

    val resolvedActiveDocument = remember(activeDocumentId, documents, activeDocumentFallback) {
        val targetId = activeDocumentId ?: return@remember null
        documents.find { it.id == targetId } ?: activeDocumentFallback?.takeIf { it.id == targetId }
    }

    var isImportingExternalDoc by remember { mutableStateOf(false) }
    val handledExternalRequestIds = remember { mutableSetOf<String>() }

    // Automatically import & open PDFs / PPTX / DOCX opened externally via "Open With" / WhatsApp / Files
    LaunchedEffect(externalPdfRequest?.id) {
        val request = externalPdfRequest ?: return@LaunchedEffect
        if (!handledExternalRequestIds.add(request.id)) return@LaunchedEffect

        isImportingExternalDoc = true
        scope.launch {
            val docId = UUID.randomUUID().toString()
            var destFile: File? = null
            try {
                val (importedFile, pageCount, thumbPath, originalName) = withContext(NonCancellable + Dispatchers.IO) {
                    val name = request.displayName ?: resolveExternalFileName(context, request.uri) ?: "Ders Notu.pdf"
                    val file = storageManager.importPdfFromUri(request.uri, docId, context.contentResolver)
                    val helper = PdfRendererHelper(file)
                    try {
                        val count = helper.pageCount.coerceAtLeast(1)
                        val thumbBmp = helper.renderThumbnail()
                        val savedThumb = if (thumbBmp != null) {
                            storageManager.saveThumbnail(docId, thumbBmp)
                        } else {
                            null
                        }
                        listOf(file, count, savedThumb, name)
                    } finally {
                        helper.close()
                    }
                }
                val resolvedFile = importedFile as File
                val resolvedPageCount = pageCount as Int
                val resolvedThumbPath = thumbPath as String?
                val resolvedOriginalName = originalName as String
                destFile = resolvedFile

                // Wait briefly if Supabase session initialization is still finishing on cold start
                var waitAttempts = 0
                while (!syncManager.isInitialized.value && waitAttempts < 30) {
                    delay(50L)
                    waitAttempts++
                }

                // If no user is signed in and guest mode is not active yet, automatically enable guest mode
                // so the document opened from WhatsApp/Files opens immediately without blocking on AuthScreen
                if (syncManager.currentUser.value == null && !syncManager.isGuestMode.value) {
                    syncManager.setGuestMode(true)
                }

                // Ensure repository has loaded the active user's scope before adding the document
                repo.setActiveUser(syncManager.currentUser.value?.id)

                val newDoc = Document(
                    id = docId,
                    folderId = null,
                    title = storageManager.stripSupportedDocumentExtension(resolvedOriginalName),
                    type = DocumentType.PDF,
                    filePath = resolvedFile.absolutePath,
                    pageCount = resolvedPageCount,
                    thumbnailPath = resolvedThumbPath
                )
                repo.addDocument(newDoc)
                if (syncManager.currentUser.value != null && repo.isAutoSyncEnabled.value) {
                    app.applicationScope.launch {
                        syncManager.syncSingleDocument(newDoc, storageManager, repo.folders.value.map { it.id }.toSet())
                    }
                }
                showAuthScreen = false
                showProfileScreen = false
                activeDocumentFallback = newDoc
                activeDocumentId = newDoc.id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                destFile?.let { f -> if (f.exists()) f.delete() }
                Toast.makeText(context, storageManager.describePdfImportError(e), Toast.LENGTH_LONG).show()
            } finally {
                isImportingExternalDoc = false
                onExternalPdfConsumed(request.id)
            }
        }
    }

    if (!isInitialized || isHandlingDeeplink || isImportingExternalDoc) {
        StartupLoadingScreen()
    } else if ((currentUser == null && !isGuestMode) || (showAuthScreen && currentUser == null)) {
        AuthScreen(
            canGoBack = isGuestMode && currentUser == null,
            onBack = {
                showAuthScreen = false
            },
            onAuthSuccess = {
                showAuthScreen = false
            },
            onContinueAsGuest = {
                syncManager.setGuestMode(true)
                showAuthScreen = false
            }
        )
    } else if (resolvedActiveDocument != null) {
        BackHandler {
            activeDocumentId = null
            activeDocumentFallback = null
        }
        NoteEditorScreen(
            document = resolvedActiveDocument,
            onBack = {
                activeDocumentId = null
                activeDocumentFallback = null
            }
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
                    showAuthScreen = false
                }
            },
            onSwitchAccount = {
                scope.launch {
                    syncManager.signOut()
                    showProfileScreen = false
                    showAuthScreen = true
                }
            },
            onOpenAuth = {
                showProfileScreen = false
                showAuthScreen = true
            }
        )
    } else {
        HomeScreen(
            onOpenDocument = { doc ->
                activeDocumentFallback = doc
                activeDocumentId = doc.id
            },
            onOpenProfile = {
                showProfileScreen = true
            },
            onOpenAuth = {
                showAuthScreen = true
            }
        )
    }

    // In-App Password Recovery Dialog (triggered when user clicks password reset email deep link)
    if (pendingPasswordRecovery) {
        PasswordRecoveryDialog(
            onSavePassword = { newPass, onResult ->
                scope.launch {
                    val res = syncManager.updatePassword(newPass)
                    onResult(res)
                }
            },
            onDismiss = {
                syncManager.dismissPasswordRecovery()
            }
        )
    }
}

@Composable
private fun StartupLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Notness",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp
            )
        }
    }
}

@Composable
private fun PasswordRecoveryDialog(
    onSavePassword: (String, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var newPass by remember { mutableStateOf("") }
    var newPassConfirm by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Yeni Şifrenizi Belirleyin",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Şifre sıfırlama bağlantınız doğrulandı. Lütfen Notness hesabınız için en az 6 karakterli yeni şifrenizi girin.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = newPass,
                    onValueChange = {
                        newPass = it
                        errorMsg = null
                    },
                    label = { Text("Yeni Şifre") },
                    singleLine = true,
                    visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passVisible = !passVisible }) {
                            Icon(
                                imageVector = if (passVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = newPassConfirm,
                    onValueChange = {
                        newPassConfirm = it
                        errorMsg = null
                    },
                    label = { Text("Yeni Şifre Tekrar") },
                    singleLine = true,
                    visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = errorMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPass.length < 6) {
                        errorMsg = "Şifreniz en az 6 karakter olmalıdır."
                        return@Button
                    }
                    if (newPass != newPassConfirm) {
                        errorMsg = "Girdiğiniz şifreler eşleşmiyor."
                        return@Button
                    }
                    isSaving = true
                    errorMsg = null
                    onSavePassword(newPass) { result ->
                        isSaving = false
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { ex ->
                                errorMsg = ex.localizedMessage ?: "Şifre güncellenemedi."
                            }
                        )
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = PillShape
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Şifreyi Kaydet", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Daha Sonra", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

private fun resolveExternalFileName(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1) {
                        result = cursor.getString(idx)
                    }
                }
            }
        } catch (_: Exception) {}
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/') ?: -1
        if (cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}
