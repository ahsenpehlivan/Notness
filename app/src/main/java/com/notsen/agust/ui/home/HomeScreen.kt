package com.notsen.agust.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.notsen.agust.NotsenApplication
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.Folder
import com.notsen.agust.data.model.PageTemplate
import com.notsen.agust.data.repository.SyncState
import com.notsen.agust.engine.pdf.PdfRendererHelper
import com.notsen.agust.ui.components.CreateFolderDialog
import com.notsen.agust.ui.components.CreateNotebookDialog
import com.notsen.agust.ui.components.MoveToFolderDialog
import com.notsen.agust.ui.settings.SettingsDialog
import com.notsen.agust.ui.theme.BrandBlue
import com.notsen.agust.ui.theme.BrandBlueLight
import com.notsen.agust.ui.theme.EmeraldGreen
import com.notsen.agust.ui.theme.Slate100
import com.notsen.agust.ui.theme.Slate200
import com.notsen.agust.ui.theme.Slate400
import com.notsen.agust.ui.theme.Slate50
import com.notsen.agust.ui.theme.Slate700
import com.notsen.agust.ui.theme.Slate900
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenDocument: (Document) -> Unit
) {
    val context = LocalContext.current
    val app = NotsenApplication.instance
    val repo = app.notesRepository
    val storageManager = app.storageManager
    val syncManager = app.supabaseSyncManager
    val scope = rememberCoroutineScope()

    val folders by repo.folders.collectAsState()
    val documents by repo.documents.collectAsState()
    val syncState by syncManager.syncState.collectAsState()

    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<DocumentType?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateNotebookDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showActionMenuSheet by remember { mutableStateOf(false) }
    var movingDoc by remember { mutableStateOf<Document?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val isAutoSyncEnabled by repo.isAutoSyncEnabled.collectAsState()

    // Background auto-sync on app open
    androidx.compose.runtime.LaunchedEffect(isAutoSyncEnabled) {
        if (isAutoSyncEnabled) {
            syncManager.syncAll(repo.folders.value, repo.documents.value, storageManager, repo)
        }
    }

    // Launchers for picking PDF and Image
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val docId = UUID.randomUUID().toString()
                val fileName = getFileName(context, uri) ?: "Ders Notu.pdf"
                val copiedFile = storageManager.importPdfFromUri(uri, docId)

                // Render page count & first page thumbnail
                val pdfHelper = PdfRendererHelper(copiedFile)
                val count = pdfHelper.pageCount.coerceAtLeast(1)
                val thumbBitmap = pdfHelper.renderThumbnail(400)
                var thumbPath: String? = null
                thumbBitmap?.let { bmp ->
                    thumbPath = storageManager.saveThumbnail(docId, bmp)
                }
                pdfHelper.close()

                val newDoc = Document(
                    id = docId,
                    folderId = selectedFolderId,
                    title = fileName.removeSuffix(".pdf"),
                    type = DocumentType.PDF,
                    filePath = copiedFile.absolutePath,
                    pageCount = count,
                    thumbnailPath = thumbPath
                )
                repo.addDocument(newDoc)
                onOpenDocument(newDoc)
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val docId = UUID.randomUUID().toString()
                val fileName = getFileName(context, uri) ?: "Ders Fotoğrafı"
                val copiedFile = storageManager.importImageFromUri(uri, docId)

                val newDoc = Document(
                    id = docId,
                    folderId = selectedFolderId,
                    title = fileName.substringBeforeLast("."),
                    type = DocumentType.IMAGE,
                    filePath = copiedFile.absolutePath,
                    pageCount = 1
                )
                repo.addDocument(newDoc)
                onOpenDocument(newDoc)
            }
        }
    }

    // Filter documents
    val filteredDocuments = documents.filter { doc ->
        val matchesFolder = if (selectedFolderId == null) true else doc.folderId == selectedFolderId
        val matchesType = if (typeFilter == null) true else doc.type == typeFilter
        val matchesSearch = if (searchQuery.isBlank()) true else doc.title.contains(searchQuery, ignoreCase = true)
        matchesFolder && matchesType && matchesSearch
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        if (isWideScreen) {
            // --- TABLET WIDE LAYOUT (Split Screen) ---
            Row(modifier = Modifier.fillMaxSize()) {
                // Sidebar
                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight(),
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    SidebarContent(
                        folders = folders,
                        documents = documents,
                        selectedFolderId = selectedFolderId,
                        syncState = syncState,
                        onSelectFolder = { selectedFolderId = it },
                        onCreateFolder = { showCreateFolderDialog = true },
                        onOpenSettings = { showSettingsDialog = true },
                        onSync = { scope.launch { syncManager.syncAll(folders, documents, storageManager, repo) } },
                        onDeleteFolder = { fId -> scope.launch { repo.deleteFolder(fId) } }
                    )
                }

                // Main Content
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
                    onDeleteDocument = { dId -> scope.launch { repo.deleteDocument(dId) } },
                    onOpenPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                    onOpenImage = { imagePickerLauncher.launch("image/*") },
                    onCreateNotebook = { showCreateNotebookDialog = true },
                    onOpenActionSheet = { showActionMenuSheet = true },
                    onOpenDrawer = {}
                )
            }
        } else {
            // --- PHONE & COMPACT LAYOUT (Drawer + Full Width Main) ---
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(300.dp)
                    ) {
                        SidebarContent(
                            folders = folders,
                            documents = documents,
                            selectedFolderId = selectedFolderId,
                            syncState = syncState,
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
                            onSync = { scope.launch { syncManager.syncAll(folders, documents, storageManager, repo) } },
                            onDeleteFolder = { fId -> scope.launch { repo.deleteFolder(fId) } }
                        )
                    }
                }
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = "Notsen Not",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = folders.find { it.id == selectedFolderId }?.name ?: "Tüm Belgeler",
                                        style = MaterialTheme.typography.bodySmall.copy(color = Slate400, fontSize = 11.sp)
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menü")
                                }
                            },
                            actions = {
                                IconButton(onClick = { showSettingsDialog = true }) {
                                    Icon(Icons.Default.Settings, contentDescription = "Ayarlar")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                        )
                    },
                    floatingActionButton = {
                        FloatingActionButton(
                            onClick = { showActionMenuSheet = true },
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Yeni Dosya Aç / Defter")
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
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
                            onDeleteDocument = { dId -> scope.launch { repo.deleteDocument(dId) } },
                            onOpenPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            onOpenImage = { imagePickerLauncher.launch("image/*") },
                            onCreateNotebook = { showCreateNotebookDialog = true },
                            onOpenActionSheet = { showActionMenuSheet = true },
                            onOpenDrawer = { scope.launch { drawerState.open() } }
                        )
                    }
                }
            }
        }
    }

    // Bottom Sheet for Opening Files & Creating Notebooks
    if (showActionMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionMenuSheet = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = "Ne yapmak istiyorsunuz?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Slate900)
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Option 1: PDF Aç
                ActionSheetItem(
                    icon = Icons.Default.PictureAsPdf,
                    iconBg = Color(0xFFFEE2E2),
                    iconTint = Color(0xFFDC2626),
                    title = "Cihazdan PDF Aç",
                    subtitle = "Ders notu, slayt veya kitap PDF'lerini açıp üzerine yazın",
                    onClick = {
                        showActionMenuSheet = false
                        pdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Option 2: Fotoğraf Aç
                ActionSheetItem(
                    icon = Icons.Default.Image,
                    iconBg = Color(0xFFE0F2FE),
                    iconTint = Color(0xFF0284C7),
                    title = "Cihazdan Fotoğraf Aç",
                    subtitle = "Tahta fotoğrafı, soru görseli veya ekran görüntüsü ekleyin",
                    onClick = {
                        showActionMenuSheet = false
                        imagePickerLauncher.launch("image/*")
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Option 3: Yeni Defter Aç
                ActionSheetItem(
                    icon = Icons.AutoMirrored.Filled.Note,
                    iconBg = BrandBlueLight,
                    iconTint = BrandBlue,
                    title = "Yeni Boş Defter Oluştur",
                    subtitle = "Kareli, çizgili, noktalı veya düz kağıtla ders defteri açın",
                    onClick = {
                        showActionMenuSheet = false
                        showCreateNotebookDialog = true
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Dialogs
    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name, color ->
                scope.launch { repo.createFolder(name, color) }
                showCreateFolderDialog = false
            }
        )
    }

    if (showCreateNotebookDialog) {
        CreateNotebookDialog(
            onDismiss = { showCreateNotebookDialog = false },
            onConfirm = { title, template ->
                scope.launch {
                    val notebook = repo.createNotebook(title, selectedFolderId, template)
                    showCreateNotebookDialog = false
                    onOpenDocument(notebook)
                }
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            onDismiss = { showSettingsDialog = false }
        )
    }

    movingDoc?.let { doc ->
        MoveToFolderDialog(
            folders = folders,
            currentFolderId = doc.folderId,
            onDismiss = { movingDoc = null },
            onSelectFolder = { newFolderId ->
                scope.launch { repo.moveDocument(doc.id, newFolderId) }
                movingDoc = null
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
            .background(Slate50)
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
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Slate900)
            Text(text = subtitle, fontSize = 12.sp, color = Slate400)
        }
    }
}

@Composable
private fun SidebarContent(
    folders: List<Folder>,
    documents: List<Document>,
    selectedFolderId: String?,
    syncState: SyncState,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onOpenSettings: () -> Unit,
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
                    .background(BrandBlue),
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
                    text = "Notsen Not",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Slate900
                    )
                )
                Text(
                    text = "Not & Çizim Defteri",
                    style = MaterialTheme.typography.bodySmall.copy(color = Slate400, fontSize = 11.sp)
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "Ayarlar", tint = Slate700, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // All Notes Item
        SidebarFolderItem(
            title = "Tüm Belgeler & Notlar",
            color = BrandBlue,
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
                    color = Slate400,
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
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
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

        HorizontalDivider(color = Slate200)
        Spacer(modifier = Modifier.height(10.dp))

        // Supabase Backup Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Slate100)
                .clickable { onSync() }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (syncState is SyncState.Syncing) Icons.Default.CloudSync else Icons.Default.CloudUpload,
                contentDescription = "Sync",
                tint = BrandBlue,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Supabase Bulut",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = when (syncState) {
                        is SyncState.Syncing -> "Yedekleniyor..."
                        is SyncState.Success -> "Senkronize"
                        is SyncState.Error -> "Çevrimdışı / Hazır"
                        SyncState.Idle -> "Yedekle"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, color = Slate700)
                )
            }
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
    onOpenDrawer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate50)
            .padding(if (isWideScreen) 20.dp else 12.dp)
    ) {
        // Prominent Action Row (PDF Aç, Fotoğraf Ekle, Yeni Defter)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenPdf,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("PDF Aç / Yükle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Button(
                onClick = onOpenImage,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Fotoğraf Ekle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Button(
                onClick = onCreateNotebook,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Yeni Defter", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Notlarda veya derslerde ara...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Slate400, modifier = Modifier.size(20.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips (Scrollable row)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = typeFilter == null,
                onClick = { onTypeFilterChange(null) },
                label = { Text("Tümü (${documents.size})", fontSize = 12.sp) }
            )
            FilterChip(
                selected = typeFilter == DocumentType.PDF,
                onClick = { onTypeFilterChange(if (typeFilter == DocumentType.PDF) null else DocumentType.PDF) },
                label = { Text("📄 PDF'ler", fontSize = 12.sp) }
            )
            FilterChip(
                selected = typeFilter == DocumentType.IMAGE,
                onClick = { onTypeFilterChange(if (typeFilter == DocumentType.IMAGE) null else DocumentType.IMAGE) },
                label = { Text("🖼️ Fotoğraflar", fontSize = 12.sp) }
            )
            FilterChip(
                selected = typeFilter == DocumentType.NOTEBOOK,
                onClick = { onTypeFilterChange(if (typeFilter == DocumentType.NOTEBOOK) null else DocumentType.NOTEBOOK) },
                label = { Text("📓 Defterler", fontSize = 12.sp) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Documents Grid
        if (documents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Note,
                        contentDescription = null,
                        tint = Slate400,
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Henüz bir not veya PDF eklenmemiş",
                        style = MaterialTheme.typography.titleMedium,
                        color = Slate700,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Yukarıdaki butonlardan 'PDF Aç' veya 'Fotoğraf Ekle' ile cihazınızdaki dosyaları içeri aktarabilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate400,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onOpenActionSheet,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Dosya Aç veya Defter Başlat")
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isWideScreen) 210.dp else 160.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(documents, key = { it.id }) { doc ->
                    DocumentCard(
                        document = doc,
                        folder = folders.find { it.id == doc.folderId },
                        onClick = { onOpenDocument(doc) },
                        onDelete = { onDeleteDocument(doc.id) },
                        onMove = { onMoveDocument(doc) }
                    )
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
            .background(if (isSelected) BrandBlueLight else Color.Transparent)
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
                color = if (isSelected) BrandBlue else Slate700,
                fontSize = 13.sp
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (isSelected) BrandBlue else Slate400,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            )
        )

        if (onDelete != null) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = Slate400,
                        modifier = Modifier.size(16.dp)
                    )
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Klasörü Sil", color = Color.Red) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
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
    onDelete: () -> Unit,
    onMove: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Preview Thumbnail Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.3f)
                    .background(Slate100),
                contentAlignment = Alignment.Center
            ) {
                if (document.thumbnailPath != null && File(document.thumbnailPath).exists()) {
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
                    // Placeholder icon depending on doc type
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = when (document.type) {
                                DocumentType.PDF -> Icons.Default.PictureAsPdf
                                DocumentType.IMAGE -> Icons.Default.Image
                                DocumentType.NOTEBOOK -> Icons.AutoMirrored.Filled.Note
                            },
                            contentDescription = null,
                            tint = when (document.type) {
                                DocumentType.PDF -> Color(0xFFDC2626)
                                DocumentType.IMAGE -> Color(0xFF0284C7)
                                DocumentType.NOTEBOOK -> BrandBlue
                            },
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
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
                            color = Slate400,
                            fontSize = 10.sp
                        )
                    }
                }

                // Page count badge (top right)
                if (document.pageCount > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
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
            }

            // Document Info
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = null, tint = Slate400, modifier = Modifier.size(16.dp))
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
                                text = { Text("Sil", color = Color.Red) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) },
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
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, color = Slate700),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "Genel",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, color = Slate400)
                        )
                    }

                    Text(
                        text = dateFormat.format(Date(document.updatedAt)),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, color = Slate400)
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
