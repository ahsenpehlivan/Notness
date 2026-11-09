package com.notness.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.notness.NotnessApplication
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.Folder
import com.notness.data.model.PageTemplate
import com.notness.data.repository.AccountUser
import com.notness.data.repository.SyncState
import com.notness.engine.pdf.PdfRendererHelper
import com.notness.ui.components.CreateFolderDialog
import com.notness.ui.components.CreateNotebookDialog
import com.notness.ui.components.MoveToFolderDialog
import com.notness.ui.settings.SettingsDialog
import androidx.compose.material.icons.filled.AccountCircle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// Use "*/*" so Android's DocumentsUI never grays out "Dosya" files with non-standard LMS MIME types
// (e.g. application/force-download, application/x-download, unknown, or missing .pdf extension).
private val PDF_PICKER_MIME_TYPES = arrayOf("*/*")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDocument: (Document) -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenAuth: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = NotnessApplication.instance
    val repo = app.notesRepository
    val storageManager = app.storageManager
    val syncManager = app.supabaseSyncManager
    val scope = rememberCoroutineScope()

    val folders by repo.folders.collectAsState()
    val documents by repo.documents.collectAsState()
    val syncState by syncManager.syncState.collectAsState()
    val currentUser by syncManager.currentUser.collectAsState()

    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<DocumentType?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateNotebookDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showActionMenuSheet by remember { mutableStateOf(false) }
    var movingDoc by remember { mutableStateOf<Document?>(null) }
    var deletingDoc by remember { mutableStateOf<Document?>(null) }
    var deletingFolder by remember { mutableStateOf<Folder?>(null) }
    var isImportingDocument by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val isAutoSyncEnabled by repo.isAutoSyncEnabled.collectAsState()

    // Reset selectedFolderId safely if folder was deleted or workspace switched
    LaunchedEffect(folders, selectedFolderId) {
        if (selectedFolderId != null && folders.none { it.id == selectedFolderId }) {
            selectedFolderId = null
        }
    }

    // Trigger sync only when auto-sync is enabled AND an authenticated user is active
    LaunchedEffect(isAutoSyncEnabled) {
        if (isAutoSyncEnabled && currentUser != null) {
            syncManager.syncAll(repo.folders.value, repo.documents.value, storageManager, repo)
        }
    }

    // Launchers for picking PDF / PPTX / DOCX and Image
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val docId = UUID.randomUUID().toString()
                var destFile: File? = null
                isImportingDocument = true
                try {
                    val originalFileName = getFileName(context, it) ?: "Ders Notu.pdf"
                    destFile = storageManager.importPdfFromUri(it, docId)
                    val (pageCount, thumbPath) = withContext(Dispatchers.IO) {
                        val helper = PdfRendererHelper(destFile)
                        try {
                            val count = helper.pageCount.coerceAtLeast(1)
                            val thumbBitmap = helper.renderThumbnail()
                            val savedThumb = if (thumbBitmap != null) {
                                storageManager.saveThumbnail(docId, thumbBitmap)
                            } else {
                                null
                            }
                            count to savedThumb
                        } finally {
                            helper.close()
                        }
                    }

                    val newDoc = Document(
                        id = docId,
                        folderId = selectedFolderId,
                        title = storageManager.stripSupportedDocumentExtension(originalFileName),
                        type = DocumentType.PDF,
                        filePath = destFile.absolutePath,
                        pageCount = pageCount,
                        thumbnailPath = thumbPath
                    )
                    repo.addDocument(newDoc)
                    if (currentUser != null && isAutoSyncEnabled) {
                        app.applicationScope.launch {
                            syncManager.syncSingleDocument(newDoc, storageManager, repo.folders.value.map { f -> f.id }.toSet())
                        }
                    }
                    isImportingDocument = false
                    onOpenDocument(newDoc)
                } catch (e: Exception) {
                    isImportingDocument = false
                    e.printStackTrace()
                    destFile?.let { f -> if (f.exists()) f.delete() }
                    Toast.makeText(
                        context,
                        storageManager.describePdfImportError(e),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val docId = UUID.randomUUID().toString()
                var destFile: File? = null
                try {
                    val originalFileName = getFileName(context, it) ?: "Fotoğraf Notu"
                    destFile = storageManager.importImageFromUri(it, docId)

                    val newDoc = Document(
                        id = docId,
                        folderId = selectedFolderId,
                        title = originalFileName.substringBeforeLast("."),
                        type = DocumentType.IMAGE,
                        filePath = destFile.absolutePath,
                        pageCount = 1,
                        thumbnailPath = destFile.absolutePath
                    )
                    repo.addDocument(newDoc)
                    if (currentUser != null && isAutoSyncEnabled) {
                        app.applicationScope.launch {
                            syncManager.syncSingleDocument(newDoc, storageManager, repo.folders.value.map { f -> f.id }.toSet())
                        }
                    }
                    onOpenDocument(newDoc)
                } catch (e: Exception) {
                    e.printStackTrace()
                    destFile?.let { f -> if (f.exists()) f.delete() }
                    Toast.makeText(
                        context,
                        "Görsel dosyası içe aktarılamadı.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val filteredDocuments = remember(documents, selectedFolderId, searchQuery, typeFilter) {
        documents.filter { doc ->
            val matchesFolder = if (selectedFolderId == null) true else doc.folderId == selectedFolderId
            val matchesSearch = if (searchQuery.isBlank()) true else doc.title.contains(searchQuery, ignoreCase = true)
            val matchesType = if (typeFilter == null) true else doc.type == typeFilter
            matchesFolder && matchesSearch && matchesType
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        if (isWideScreen) {
            // --- TABLET WIDE LAYOUT (Split Screen: Sidebar 260dp + Main Content) ---
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .width(260.dp)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    SidebarContent(
                        folders = folders,
                        documents = documents,
                        selectedFolderId = selectedFolderId,
                        syncState = syncState,
                        currentUser = currentUser,
                        onSelectFolder = { selectedFolderId = it },
                        onCreateFolder = { showCreateFolderDialog = true },
                        onOpenSettings = { showSettingsDialog = true },
                        onOpenAuth = onOpenAuth,
                        onOpenProfile = onOpenProfile,
                        onSync = {
                            if (currentUser == null) {
                                onOpenAuth()
                            } else {
                                scope.launch { syncManager.syncAll(folders, documents, storageManager, repo) }
                            }
                        },
                        onDeleteFolder = { fId -> deletingFolder = folders.find { it.id == fId } }
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline)
                )

                // Main Content Area
                MainContentArea(
                    isWideScreen = true,
                    folders = folders,
                    selectedFolderId = selectedFolderId,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    typeFilter = typeFilter,
                    onTypeFilterChange = { typeFilter = it },
                    documents = filteredDocuments,
                    onOpenDocument = onOpenDocument,
                    onMoveDocument = { movingDoc = it },
                    onDeleteDocument = { dId -> deletingDoc = documents.find { it.id == dId } },
                    onOpenPdf = { pdfPickerLauncher.launch(PDF_PICKER_MIME_TYPES) },
                    onOpenImage = { imagePickerLauncher.launch("image/*") },
                    onCreateNotebook = { showCreateNotebookDialog = true },
                    onOpenActionSheet = { showActionMenuSheet = true },
                    onOpenDrawer = {},
                    onOpenProfile = onOpenProfile
                )
            }
        } else {
            // --- PHONE & COMPACT LAYOUT (Drawer + Full Width Main) ---
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(300.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SidebarContent(
                            folders = folders,
                            documents = documents,
                            selectedFolderId = selectedFolderId,
                            syncState = syncState,
                            currentUser = currentUser,
                            onSelectFolder = {
                                selectedFolderId = it
                                scope.launch { drawerState.close() }
                            },
                            onCreateFolder = {
                                showCreateFolderDialog = true
                                scope.launch { drawerState.close() }
                            },
                            onOpenSettings = {
                                showSettingsDialog = true
                                scope.launch { drawerState.close() }
                            },
                            onOpenAuth = {
                                scope.launch { drawerState.close() }
                                onOpenAuth()
                            },
                            onOpenProfile = {
                                scope.launch { drawerState.close() }
                                onOpenProfile()
                            },
                            onSync = {
                                if (currentUser == null) {
                                    scope.launch { drawerState.close() }
                                    onOpenAuth()
                                } else {
                                    scope.launch { syncManager.syncAll(folders, documents, storageManager, repo) }
                                }
                            },
                            onDeleteFolder = { fId -> deletingFolder = folders.find { it.id == fId } }
                        )
                    }
                }
            ) {
                MainContentArea(
                    isWideScreen = false,
                    folders = folders,
                    selectedFolderId = selectedFolderId,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    typeFilter = typeFilter,
                    onTypeFilterChange = { typeFilter = it },
                    documents = filteredDocuments,
                    onOpenDocument = onOpenDocument,
                    onMoveDocument = { movingDoc = it },
                    onDeleteDocument = { dId -> deletingDoc = documents.find { it.id == dId } },
                    onOpenPdf = { pdfPickerLauncher.launch(PDF_PICKER_MIME_TYPES) },
                    onOpenImage = { imagePickerLauncher.launch("image/*") },
                    onCreateNotebook = { showCreateNotebookDialog = true },
                    onOpenActionSheet = { showActionMenuSheet = true },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenProfile = onOpenProfile
                )
            }
        }
    }

    // Dialogs & BottomSheets
    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name, colorHex ->
                scope.launch {
                    val created = repo.createFolder(name, colorHex)
                    selectedFolderId = created.id
                    if (currentUser != null && isAutoSyncEnabled) {
                        app.applicationScope.launch {
                            syncManager.syncFolder(created)
                        }
                    }
                }
            }
        )
    }

    if (showCreateNotebookDialog) {
        CreateNotebookDialog(
            onDismiss = { showCreateNotebookDialog = false },
            onCreate = { title, template ->
                scope.launch {
                    val newDoc = repo.createNotebook(
                        title = title,
                        folderId = selectedFolderId,
                        template = template
                    )
                    if (currentUser != null && isAutoSyncEnabled) {
                        app.applicationScope.launch {
                            syncManager.syncSingleDocument(newDoc, storageManager, repo.folders.value.map { it.id }.toSet())
                        }
                    }
                    onOpenDocument(newDoc)
                }
            }
        )
    }

    if (showActionMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionMenuSheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = "Yeni Not veya Belge",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))

                ActionSheetItem(
                    icon = Icons.Default.PictureAsPdf,
                    iconBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "PDF / Sunum / Word Aç",
                    subtitle = "PDF, PowerPoint (.pptx, .ppt) ve Word (.docx, .doc) dosyalarını açın",
                    onClick = {
                        showActionMenuSheet = false
                        pdfPickerLauncher.launch(PDF_PICKER_MIME_TYPES)
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ActionSheetItem(
                    icon = Icons.Default.Image,
                    iconBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Fotoğraf Ekle",
                    subtitle = "Tahta fotoğrafı, soru görseli veya ders dökümanı",
                    onClick = {
                        showActionMenuSheet = false
                        imagePickerLauncher.launch("image/*")
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ActionSheetItem(
                    icon = Icons.AutoMirrored.Filled.Note,
                    iconBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Yeni Defter",
                    subtitle = "Kareli, çizgili veya düz kağıtla ders not defteri açın",
                    onClick = {
                        showActionMenuSheet = false
                        showCreateNotebookDialog = true
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            onDismiss = { showSettingsDialog = false },
            onOpenProfile = onOpenProfile,
            onOpenAuth = onOpenAuth
        )
    }

    if (isImportingDocument) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Belge Hazırlanıyor",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Dosya çizim tuvali için sayfalandırılıyor...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {}
        )
    }

    movingDoc?.let { doc ->
        MoveToFolderDialog(
            folders = folders,
            currentFolderId = doc.folderId,
            onDismiss = { movingDoc = null },
            onSelectFolder = { newFolderId ->
                scope.launch {
                    repo.moveDocument(doc.id, newFolderId)
                    if (currentUser != null && isAutoSyncEnabled) {
                        val updated = repo.documents.value.find { it.id == doc.id }
                        if (updated != null) {
                            app.applicationScope.launch {
                                syncManager.syncSingleDocument(updated, storageManager, repo.folders.value.map { it.id }.toSet())
                            }
                        }
                    }
                }
                movingDoc = null
            }
        )
    }

    deletingDoc?.let { doc ->
        AlertDialog(
            onDismissRequest = { deletingDoc = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Belgeyi Sil",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "'${doc.title}' belgesini ve içindeki çizimleri silmek istediğinize emin misiniz?",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = doc.id
                        deletingDoc = null
                        scope.launch {
                            repo.deleteDocument(targetId)
                            if (currentUser != null) {
                                app.applicationScope.launch {
                                    syncManager.deleteRemoteDocument(targetId)
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Sil", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDoc = null }) {
                    Text("Vazgeç", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Klasörü Sil",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "'${folder.name}' klasörü silinecek. Klasör içindeki notlarınız silinmez, 'Tüm Notlar' altında kalmaya devam eder.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = folder.id
                        deletingFolder = null
                        if (selectedFolderId == targetId) {
                            selectedFolderId = null
                        }
                        scope.launch {
                            repo.deleteFolder(targetId)
                            if (currentUser != null) {
                                app.applicationScope.launch {
                                    syncManager.deleteRemoteFolder(targetId)
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Klasörü Sil", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) {
                    Text("Vazgeç", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun ActionSheetItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SidebarContent(
    folders: List<Folder>,
    documents: List<Document>,
    selectedFolderId: String?,
    syncState: SyncState,
    currentUser: AccountUser?,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenProfile: () -> Unit,
    onSync: () -> Unit,
    onDeleteFolder: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // App Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Logo",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Notness",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                Text(
                    text = "Not ve Defter",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Ayarlar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // All Notes Item
        SidebarFolderItem(
            title = "Tüm Notlar",
            color = MaterialTheme.colorScheme.primary,
            count = documents.size,
            isSelected = selectedFolderId == null,
            onClick = { onSelectFolder(null) }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Folders Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "KLASÖRLER",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
            )
            IconButton(
                onClick = onCreateFolder,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CreateNewFolder,
                    contentDescription = "Yeni Klasör",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Folders List
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(folders) { folder ->
                val count = documents.count { it.folderId == folder.id }
                SidebarFolderItem(
                    title = folder.name,
                    color = Color(folder.colorHex),
                    count = count,
                    isSelected = selectedFolderId == folder.id,
                    onClick = { onSelectFolder(folder.id) },
                    onDelete = { onDeleteFolder(folder.id) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(12.dp))

        // Account Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { if (currentUser != null) onOpenProfile() else onOpenAuth() }
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (currentUser != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = if (currentUser != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentUser?.displayName ?: "Giriş Yap / Kayıt Ol",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (currentUser != null) {
                        currentUser.email.ifBlank { "Hesabınız Aktif" }
                    } else {
                        "Misafir Modu"
                    },
                    fontSize = 10.sp,
                    color = if (currentUser != null) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Cloud Sync Status Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onSync() }
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CloudSync,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (currentUser == null) {
                    "Buluta Bağlan"
                } else {
                    when (syncState) {
                        is SyncState.Syncing -> "Eşitleniyor..."
                        is SyncState.Success -> "Bulut Güncel"
                        is SyncState.Error -> "Tekrar Eşitle"
                        SyncState.Idle -> "Bulut Eşitle"
                    }
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MainContentArea(
    isWideScreen: Boolean,
    folders: List<Folder>,
    selectedFolderId: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    typeFilter: DocumentType?,
    onTypeFilterChange: (DocumentType?) -> Unit,
    documents: List<Document>,
    onOpenDocument: (Document) -> Unit,
    onMoveDocument: (Document) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onOpenPdf: () -> Unit,
    onOpenImage: () -> Unit,
    onCreateNotebook: () -> Unit,
    onOpenActionSheet: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val activeFolder = folders.find { it.id == selectedFolderId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isWideScreen) {
                        IconButton(onClick = onOpenDrawer, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Default.Menu,
                                contentDescription = "Menü",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeFolder?.name ?: "Tüm Notlar",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        Text(
                            text = "${documents.size} belge",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    // Quick Actions
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isWideScreen) {
                            Button(
                                onClick = onOpenPdf,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("PDF / Slayt Aç", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = onOpenImage,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Fotoğraf", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = onCreateNotebook,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Defter", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = "Profil",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Search & Filter Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        placeholder = {
                            Text("Ara...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }

                // Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = typeFilter == null,
                        onClick = { onTypeFilterChange(null) },
                        label = { Text("Tümü (${documents.size})", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = typeFilter == DocumentType.PDF,
                        onClick = { onTypeFilterChange(if (typeFilter == DocumentType.PDF) null else DocumentType.PDF) },
                        label = { Text("PDF", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = typeFilter == DocumentType.IMAGE,
                        onClick = { onTypeFilterChange(if (typeFilter == DocumentType.IMAGE) null else DocumentType.IMAGE) },
                        label = { Text("Fotoğraf", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = typeFilter == DocumentType.NOTEBOOK,
                        onClick = { onTypeFilterChange(if (typeFilter == DocumentType.NOTEBOOK) null else DocumentType.NOTEBOOK) },
                        label = { Text("Defter", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White
                        )
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        floatingActionButton = {
            if (!isWideScreen) {
                FloatingActionButton(
                    onClick = onOpenActionSheet,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Yeni Ekle")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            if (documents.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Note,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Henüz bir not veya PDF eklenmemiş",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Yukarıdaki butonlardan 'PDF / Slayt Aç' veya 'Defter' ile başlayabilirsiniz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (isWideScreen) 210.dp else 160.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(documents) { doc ->
                        val folder = folders.find { it.id == doc.folderId }
                        DocumentCard(
                            document = doc,
                            folder = folder,
                            onClick = { onOpenDocument(doc) },
                            onMove = { onMoveDocument(doc) },
                            onDelete = { onDeleteDocument(doc.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarFolderItem(
    title: String,
    color: Color,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            )
        )

        if (onDelete != null) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Klasör Menüsü",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }

                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Klasörü Sil", color = MaterialTheme.colorScheme.primary) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentCard(
    document: Document,
    folder: Folder?,
    onClick: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("tr-TR")) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Preview thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (document.thumbnailPath != null) {
                    AsyncImage(
                        model = File(document.thumbnailPath),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (document.type == DocumentType.IMAGE && document.filePath != null) {
                    AsyncImage(
                        model = File(document.filePath),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = when (document.type) {
                                DocumentType.PDF -> Icons.Default.PictureAsPdf
                                DocumentType.IMAGE -> Icons.Default.Image
                                DocumentType.NOTEBOOK -> Icons.AutoMirrored.Filled.Note
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when (document.type) {
                                DocumentType.PDF -> "PDF Belgesi"
                                DocumentType.IMAGE -> "Fotoğraf Notu"
                                DocumentType.NOTEBOOK -> when (document.defaultTemplate) {
                                    PageTemplate.GRID -> "Kareli Defter"
                                    PageTemplate.LINED -> "Çizgili Defter"
                                    PageTemplate.DOTTED -> "Noktalı Defter"
                                    PageTemplate.BLANK -> "Düz Kağıt"
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }

                // Page count badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${document.pageCount} sf",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Info section
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "İşlemler",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Klasöre Taşı") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onMove()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sil", color = MaterialTheme.colorScheme.primary) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showMenu = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (folder != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(folder.colorHex))
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "Genel",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    Text(
                        text = dateFormat.format(Date(document.updatedAt)),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    }
}

private fun getFileName(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        }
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
