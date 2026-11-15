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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import com.notness.ui.theme.CardShape
import com.notness.ui.theme.LocalNotnessTheme
import com.notness.ui.theme.NotnessFonts
import com.notness.ui.theme.NotnessLogoMark
import com.notness.ui.theme.NotnessPillButton
import com.notness.ui.theme.NotnessTitleGradient
import com.notness.ui.theme.NotnessTokens
import com.notness.ui.theme.PillButtonTextStyle
import com.notness.ui.theme.PillShape
import com.notness.ui.theme.ambientGlow
import com.notness.ui.theme.glass
import com.notness.ui.theme.glowShadow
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
                } catch (e: kotlinx.coroutines.CancellationException) {
                    isImportingDocument = false
                    throw e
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
                    color = MaterialTheme.colorScheme.surface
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
                        modifier = Modifier.width(304.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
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
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 12.dp)
            ) {
                Text(
                    text = "Yeni Not veya Belge",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        brush = if (LocalNotnessTheme.current.isDark) NotnessTitleGradient else null
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Ne üzerine yazmak istersin?",
                    fontFamily = NotnessFonts.Hand,
                    fontSize = 21.sp,
                    color = NotnessTokens.ink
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
                    shape = PillShape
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
                    shape = PillShape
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
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        listOf(iconTint.copy(alpha = 0.95f), iconTint.copy(alpha = 0.7f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Yuvarlak cam ikon butonu (site başlığındaki .lang / .signIn hap butonlarının ikon karşılığı). */
@Composable
private fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: androidx.compose.ui.unit.Dp = 42.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .glass(
                CircleShape,
                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                NotnessTokens.lineStrong
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

/** Site'deki .scribble: başlığın altına elle çizilmiş mavi çizgi, açılışta çizilerek belirir. */
@Composable
private fun ScribbleUnderline(modifier: Modifier = Modifier, color: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            animationSpec = tween(
                durationMillis = 1100,
                delayMillis = 250,
                easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
            )
        )
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.01f, h * 0.70f)
            cubicTo(w * 0.25f, h * 0.30f, w * 0.55f, h * 0.55f, w * 0.72f, h * 0.40f)
            cubicTo(w * 0.85f, h * 0.30f, w * 0.93f, h * 0.45f, w * 0.99f, h * 0.35f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * progress.value, partial, true)
        drawPath(
            path = partial,
            color = color,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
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
    val theme = LocalNotnessTheme.current
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .ambientGlow(accent, theme.isDark)
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        // Marka başlığı
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            NotnessLogoMark(size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Notness",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 21.sp,
                        letterSpacing = (-0.03).em
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Not ve Defter",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = NotnessTokens.textMuted
                )
            }
            GlassIconButton(
                icon = Icons.Default.Settings,
                contentDescription = "Ayarlar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 38.dp,
                onClick = onOpenSettings
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        SidebarFolderItem(
            title = "Tüm Notlar",
            color = accent,
            count = documents.size,
            isSelected = selectedFolderId == null,
            onClick = { onSelectFolder(null) }
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "KLASÖRLER",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.08.em,
                    fontSize = 11.sp
                ),
                color = NotnessTokens.textMuted,
                modifier = Modifier.padding(start = 6.dp)
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .clickable(onClick = onCreateFolder),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Yeni Klasör",
                    tint = NotnessTokens.ink,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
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
            if (folders.isEmpty()) {
                item {
                    Text(
                        text = "Derslerini klasörlere ayır",
                        fontFamily = NotnessFonts.Hand,
                        fontSize = 22.sp,
                        color = NotnessTokens.ink.copy(alpha = 0.8f),
                        modifier = Modifier
                            .padding(start = 8.dp, top = 6.dp)
                            .rotate(-2f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Hesap kartı
        val cardShape = RoundedCornerShape(20.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glass(cardShape, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f), NotnessTokens.line)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (currentUser != null) onOpenProfile() else onOpenAuth() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (currentUser != null) {
                                Brush.linearGradient(listOf(Color(0xFF5B74F5), Color(0xFF3651D6)))
                            } else {
                                Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val initial = currentUser?.displayName?.trim()?.firstOrNull()?.uppercaseChar()
                    if (initial != null) {
                        Text(
                            text = initial.toString(),
                            color = Color.White,
                            fontFamily = NotnessFonts.Jakarta,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentUser?.displayName ?: "Giriş Yap / Kayıt Ol",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (currentUser != null) Color(0xFF10B981) else NotnessTokens.textMuted)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (currentUser != null) {
                                currentUser.email.ifBlank { "Hesabınız Aktif" }
                            } else {
                                "Misafir Modu"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = NotnessTokens.line)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSync() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = NotnessTokens.ink,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(9.dp))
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
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .clip(PillShape)
            .then(
                if (selected) {
                    Modifier.background(accent)
                } else {
                    Modifier
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                        .border(1.dp, NotnessTokens.lineStrong, PillShape)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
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
    val theme = LocalNotnessTheme.current
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .ambientGlow(accent, theme.isDark)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp)
                ) {
                    // Üst bar: menü · marka · profil
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isWideScreen) {
                            GlassIconButton(
                                icon = Icons.Default.Menu,
                                contentDescription = "Menü",
                                onClick = onOpenDrawer
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            NotnessLogoMark(size = 30.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Notness",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    letterSpacing = (-0.03).em
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (isWideScreen) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NotnessPillButton(onClick = onOpenPdf) {
                                    Icon(Icons.Default.PictureAsPdf, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    Text("PDF / Slayt Aç", style = PillButtonTextStyle, color = Color.White)
                                }
                                NotnessPillButton(onClick = onOpenImage, filled = false) {
                                    Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                                    Text("Fotoğraf", style = PillButtonTextStyle, color = MaterialTheme.colorScheme.onSurface)
                                }
                                NotnessPillButton(onClick = onCreateNotebook, filled = false) {
                                    Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                                    Text("Defter", style = PillButtonTextStyle, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        GlassIconButton(
                            icon = Icons.Default.AccountCircle,
                            contentDescription = "Profil",
                            tint = NotnessTokens.ink,
                            onClick = onOpenProfile
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Büyük gradyan başlık + el çizimi alt çizgi
                    val title = activeFolder?.name ?: "Tüm Notlar"
                    Box {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 38.sp,
                                lineHeight = 40.sp,
                                letterSpacing = (-0.045).em,
                                brush = if (theme.isDark) NotnessTitleGradient else null
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        ScribbleUnderline(
                            color = accent,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .width((title.length.coerceAtMost(14) * 17).dp)
                                .height(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (documents.size == 1) "1 belge" else "${documents.size} belge",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Cam arama alanı
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .glass(
                                PillShape,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                NotnessTokens.lineStrong
                            )
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = NotnessTokens.textMuted,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    "Notlarında ara",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                    color = NotnessTokens.textMuted
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Filtre hapları
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPill("Tümü · ${documents.size}", typeFilter == null) { onTypeFilterChange(null) }
                        FilterPill("PDF", typeFilter == DocumentType.PDF) {
                            onTypeFilterChange(if (typeFilter == DocumentType.PDF) null else DocumentType.PDF)
                        }
                        FilterPill("Fotoğraf", typeFilter == DocumentType.IMAGE) {
                            onTypeFilterChange(if (typeFilter == DocumentType.IMAGE) null else DocumentType.IMAGE)
                        }
                        FilterPill("Defter", typeFilter == DocumentType.NOTEBOOK) {
                            onTypeFilterChange(if (typeFilter == DocumentType.NOTEBOOK) null else DocumentType.NOTEBOOK)
                        }
                    }
                }
            },
            floatingActionButton = {
                if (!isWideScreen) {
                    NotnessPillButton(
                        onClick = onOpenActionSheet,
                        modifier = Modifier.height(56.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Text("Yeni", style = PillButtonTextStyle.copy(fontSize = 16.sp), color = Color.White)
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp)
            ) {
                if (documents.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 60.dp)
                        ) {
                            Text(
                                text = "İlk notunu buraya yaz",
                                fontFamily = NotnessFonts.Hand,
                                fontSize = 34.sp,
                                color = NotnessTokens.ink,
                                modifier = Modifier.rotate(-3f)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Henüz bir not veya PDF yok",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Bir PDF, sunum ya da fotoğraf aç veya boş bir defter başlat.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            NotnessPillButton(onClick = if (isWideScreen) onCreateNotebook else onOpenActionSheet) {
                                Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text("Başla", style = PillButtonTextStyle, color = Color.White)
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (isWideScreen) 210.dp else 150.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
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
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.32f), shape)
                } else {
                    Modifier
                }
            )
            .clickable { onClick() }
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp
            ),
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .clip(PillShape)
                .background(
                    if (isSelected) accent.copy(alpha = 0.28f)
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                color = if (isSelected) NotnessTokens.ink else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (onDelete != null) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Klasör Menüsü",
                        tint = NotnessTokens.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    DropdownMenuItem(
                        text = { Text("Klasörü Sil", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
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

/** Site'deki defter kâğıdı (--paper, --paper-line) üzerinde şablona göre desen. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPaper(template: PageTemplate?) {
    drawRect(Color(0xFFEEF1F6))
    val line = Color(0xFFCDD6EA)
    val step = 14.dp.toPx()
    when (template) {
        PageTemplate.GRID, null -> {
            var x = step
            while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = step
            while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
        PageTemplate.LINED -> {
            var y = step * 1.6f
            while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1.2f); y += step }
        }
        PageTemplate.DOTTED -> {
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) { drawCircle(Color(0xFFA7B3CF), 1.3f, Offset(x, y)); x += step }
                y += step
            }
        }
        PageTemplate.BLANK -> Unit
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
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, NotnessTokens.line, CardShape)
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        // Önizleme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .clip(RoundedCornerShape(15.dp))
                .drawBehind { drawPaper(if (document.type == DocumentType.NOTEBOOK) document.defaultTemplate else null) },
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
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF5B74F5), Color(0xFF3651D6)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (document.type) {
                                DocumentType.PDF -> Icons.Default.PictureAsPdf
                                DocumentType.IMAGE -> Icons.Default.Image
                                DocumentType.NOTEBOOK -> Icons.AutoMirrored.Filled.Note
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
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
                        fontFamily = NotnessFonts.Hand,
                        fontSize = 19.sp,
                        color = Color(0xFF2D47C9)
                    )
                }
            }

            // Sayfa sayısı rozeti
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(PillShape)
                    .background(Color(0xFF181414).copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${document.pageCount} sf",
                    color = Color.White,
                    fontFamily = NotnessFonts.Inter,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Bilgi
        Column(modifier = Modifier.padding(start = 6.dp, end = 2.dp, top = 10.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "İşlemler",
                            tint = NotnessTokens.textMuted,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        DropdownMenuItem(
                            text = { Text("Klasöre Taşı") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMove()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sil", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (folder != null) Color(folder.colorHex) else accent)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = folder?.name ?: "Genel",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = dateFormat.format(Date(document.updatedAt)),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = NotnessTokens.textMuted
                )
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
