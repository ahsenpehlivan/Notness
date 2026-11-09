package com.notness.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.notness.NotnessApplication
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.EraserMode
import com.notness.data.model.PageTemplate
import com.notness.data.model.ToolType
import com.notness.engine.canvas.CanvasState
import com.notness.engine.canvas.TabletDrawingCanvas
import com.notness.engine.pdf.PdfExportHelper
import com.notness.engine.pdf.PdfRendererHelper
import com.notness.ui.components.ColorPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val CleanPaletteColors = listOf(
    Color(0xFF0F172A), // Klasik Siyah
    Color(0xFFE63946), // Notness Mercan
    Color(0xFF2563EB), // Mavi
    Color(0xFF16A34A), // Yeşil
    Color(0xFFFACC15)  // Vurgu Sarısı
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    document: Document,
    onBack: () -> Unit
) {
    val app = NotnessApplication.instance
    val storage = app.storageManager
    val repo = app.notesRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(document.pageCount.coerceAtLeast(1)) }

    val canvasState = remember { CanvasState() }
    val pageBitmaps = remember { mutableStateMapOf<Int, Bitmap?>() }
    val pageAspectRatios = remember { mutableStateMapOf<Int, Float>() }

    var pdfHelper by remember { mutableStateOf<PdfRendererHelper?>(null) }
    var singleImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isDownloadingCloudFile by remember(document.id) { mutableStateOf(false) }
    var annotationsLoaded by remember(document.id) { mutableStateOf(false) }
    var strokeSyncTick by remember(document.id) { mutableIntStateOf(0) }
    var hasUnpushedChanges by remember(document.id) { mutableStateOf(false) }

    var showThicknessMenu by remember { mutableStateOf(false) }
    var showShapesMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var currentTemplate by remember { mutableStateOf(document.defaultTemplate) }
    var isExporting by remember { mutableStateOf(false) }

    // Sequential, race-free initialization: resolve or download PDF/Image first, then load all page strokes
    LaunchedEffect(document.id) {
        var resolvedPages = document.pageCount.coerceAtLeast(1)

        when (document.type) {
            DocumentType.PDF -> {
                var file = storage.resolveDocumentFile(document)
                if (file == null && app.supabaseSyncManager.isUserLoggedIn) {
                    isDownloadingCloudFile = true
                    file = app.supabaseSyncManager.ensureDocumentFileDownloaded(document, storage, repo)
                    isDownloadingCloudFile = false
                }
                if (file != null && file.exists()) {
                    try {
                        val (helper, pages, firstPageRatio) = withContext(Dispatchers.IO) {
                            val h = PdfRendererHelper(file)
                            val count = h.pageCount.coerceAtLeast(1)
                            val firstRatio = h.getPageAspectRatio(0)
                            Triple(h, count, firstRatio)
                        }
                        pdfHelper = helper
                        resolvedPages = pages
                        totalPages = pages

                        // Populate initial aspect ratios in bulk so even 1000-page textbooks open immediately
                        val initialMap = HashMap<Int, Float>(pages)
                        for (i in 0 until pages) {
                            initialMap[i] = firstPageRatio
                        }
                        pageAspectRatios.putAll(initialMap)

                        // Refine exact per-page aspect ratios asynchronously in background
                        if (pages > 1) {
                            launch(Dispatchers.IO) {
                                val changedRatios = LinkedHashMap<Int, Float>()
                                for (i in 1 until pages) {
                                    val r = helper.getPageAspectRatio(i)
                                    if (kotlin.math.abs(r - firstPageRatio) > 0.005f) {
                                        changedRatios[i] = r
                                    }
                                }
                                if (changedRatios.isNotEmpty()) {
                                    withContext(Dispatchers.Main) {
                                        pageAspectRatios.putAll(changedRatios)
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(context, storage.describePdfImportError(e), Toast.LENGTH_LONG).show()
                    }
                }
            }
            DocumentType.IMAGE -> {
                var file = storage.resolveDocumentFile(document)
                if (file == null && app.supabaseSyncManager.isUserLoggedIn) {
                    isDownloadingCloudFile = true
                    file = app.supabaseSyncManager.ensureDocumentFileDownloaded(document, storage, repo)
                    isDownloadingCloudFile = false
                }
                if (file != null && file.exists()) {
                    try {
                        val bmp = withContext(Dispatchers.IO) {
                            BitmapFactory.decodeFile(file.absolutePath)
                        }
                        singleImageBitmap = bmp
                        if (bmp != null && bmp.width > 0) {
                            pageAspectRatios[0] = bmp.height.toFloat() / bmp.width.toFloat()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
            DocumentType.NOTEBOOK -> {
                val notebookRatios = HashMap<Int, Float>(resolvedPages)
                for (i in 0 until resolvedPages) {
                    notebookRatios[i] = 2262f / 1600f
                }
                pageAspectRatios.putAll(notebookRatios)
            }
        }

        // Load saved strokes in one fast scan without clobbering any stroke drawn while opening
        val savedStrokesByPage = storage.loadAllDocumentAnnotations(document.id)
        for ((pageIdx, loaded) in savedStrokesByPage) {
            if (loaded.isNotEmpty()) {
                val existingInMemory = canvasState.pageStrokesMap[pageIdx]
                if (existingInMemory.isNullOrEmpty()) {
                    canvasState.setPageStrokes(pageIdx, loaded)
                } else {
                    val existingIds = existingInMemory.map { it.id }.toSet()
                    val merged = loaded + existingInMemory.filter { it.id !in existingIds }
                    canvasState.setPageStrokes(pageIdx, merged)
                }
            }
        }
        annotationsLoaded = true
    }

    // Dynamically load PDF pages near visible page
    LaunchedEffect(currentPageIndex, pdfHelper, totalPages) {
        val helper = pdfHelper ?: return@LaunchedEffect
        val startPage = (currentPageIndex - 2).coerceAtLeast(0)
        val endPage = (currentPageIndex + 2).coerceAtMost(totalPages - 1)

        for (p in startPage..endPage) {
            if (!pageBitmaps.containsKey(p) || pageBitmaps[p] == null) {
                scope.launch {
                    val bmp = helper.renderPage(p, 1600)
                    if (bmp != null) {
                        pageBitmaps[p] = bmp
                        if (bmp.width > 0) {
                            pageAspectRatios[p] = bmp.height.toFloat() / bmp.width.toFloat()
                        }
                    }
                }
            }
        }

        val keysToRemove = pageBitmaps.keys.filter { kotlin.math.abs(it - currentPageIndex) > 4 }
        for (k in keysToRemove) {
            pageBitmaps.remove(k)
        }
    }

    val exitSaveTriggered = remember(document.id) { java.util.concurrent.atomic.AtomicBoolean(false) }

    // Saves a single modified page immediately in applicationScope so UI navigation never cancels the disk write
    fun persistPageImmediately(pageIdx: Int) {
        val strokesSnapshot = canvasState.getPageStrokes(pageIdx).toList()
        hasUnpushedChanges = true
        strokeSyncTick++
        app.applicationScope.launch(Dispatchers.IO) {
            storage.savePageAnnotations(document.id, pageIdx, strokesSnapshot)
        }
    }

    fun saveAllPages(isExiting: Boolean = false) {
        if (isExiting && !exitSaveTriggered.compareAndSet(false, true)) return
        val dirtySnapshot = canvasState.consumeDirtyPagesSnapshot()
        if (!annotationsLoaded && dirtySnapshot.isEmpty()) return

        val shouldSyncCloud = dirtySnapshot.isNotEmpty() || hasUnpushedChanges
        hasUnpushedChanges = false
        val latestPageCount = totalPages.coerceAtLeast(1)
        val latestTemplate = currentTemplate

        app.applicationScope.launch(Dispatchers.IO) {
            for ((pageIdx, strokes) in dirtySnapshot) {
                storage.savePageAnnotations(document.id, pageIdx, strokes)
            }
            if (shouldSyncCloud || isExiting) {
                val baseDoc = repo.documents.value.find { it.id == document.id } ?: document
                val metadataChanged = shouldSyncCloud ||
                    baseDoc.pageCount != latestPageCount ||
                    baseDoc.defaultTemplate != latestTemplate
                val currentDoc = if (metadataChanged) {
                    val updated = baseDoc.copy(
                        pageCount = latestPageCount,
                        defaultTemplate = latestTemplate,
                        updatedAt = System.currentTimeMillis()
                    )
                    repo.updateDocument(updated)
                    updated
                } else {
                    baseDoc
                }
                if (shouldSyncCloud && repo.isAutoSyncEnabled.value && app.supabaseSyncManager.isUserLoggedIn) {
                    val validFolderIds = repo.folders.value.map { it.id }.toSet()
                    app.supabaseSyncManager.syncSingleDocument(currentDoc, storage, validFolderIds)
                }
            }
        }
    }

    // Debounced background cloud sync 4 seconds after the user pauses drawing (protects long study sessions)
    LaunchedEffect(strokeSyncTick) {
        if (strokeSyncTick <= 0) return@LaunchedEffect
        delay(4000L)
        if (hasUnpushedChanges) {
            saveAllPages(isExiting = false)
        }
    }

    // Flush dirty pages & trigger cloud sync immediately if tablet screen locks or app goes to background
    DisposableEffect(lifecycleOwner, document.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                saveAllPages(isExiting = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            saveAllPages(isExiting = true)
            pdfHelper?.close()
        }
    }

    fun scrollToPage(targetIndex: Int) {
        if (targetIndex !in 0 until totalPages) return
        currentPageIndex = targetIndex
        canvasState.activeStrokePageIndex = targetIndex

        if (canvasState.isContinuousMode) {
            var targetY = 24f
            for (i in 0 until targetIndex) {
                val ratio = pageAspectRatios[i] ?: (2262f / 1600f)
                targetY += 1600f * ratio + 48f
            }
            canvasState.panOffset = androidx.compose.ui.geometry.Offset(
                x = canvasState.panOffset.x,
                y = -targetY * canvasState.zoom + 20f
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // --- CLEAN TABLET TOOLBAR ---
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(10f),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Tier 1: Document Title, Page Pill, Undo/Redo & More Menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        saveAllPages(isExiting = true)
                        onBack()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Title & Clickable Page Manager Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = document.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        // Page Manager Trigger Pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .clickable { showPageManager = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Sayfa ${currentPageIndex + 1} / $totalPages",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Undo
                    IconButton(
                        onClick = {
                            val modifiedPage = canvasState.undo()
                            if (modifiedPage != null) {
                                persistPageImmediately(modifiedPage)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Geri Al",
                            tint = if (canvasState.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Redo
                    IconButton(
                        onClick = {
                            val modifiedPage = canvasState.redo()
                            if (modifiedPage != null) {
                                persistPageImmediately(modifiedPage)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "İleri Al",
                            tint = if (canvasState.canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Continuous / Single Page Mode Toggle
                    IconButton(
                        onClick = {
                            canvasState.isContinuousMode = !canvasState.isContinuousMode
                            if (!canvasState.isContinuousMode) {
                                canvasState.activeStrokePageIndex = currentPageIndex
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (canvasState.isContinuousMode) Icons.Default.ViewAgenda else Icons.Default.Description,
                            contentDescription = if (canvasState.isContinuousMode) "Dikey Akış" else "Tek Sayfa",
                            tint = if (canvasState.isContinuousMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // More Menu (Clear page, reset zoom, share PDF)
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Daha Fazla",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sayfayı Temizle") },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMoreMenu = false
                                    val targetPage = if (canvasState.isContinuousMode) currentPageIndex else canvasState.activeStrokePageIndex
                                    canvasState.clearPage(targetPage)
                                    persistPageImmediately(targetPage)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Yakınlaştırmayı Sıfırla") },
                                leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    canvasState.resetZoom()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("PDF Dışa Aktar & Paylaş") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    if (!isExporting) {
                                        isExporting = true
                                        scope.launch {
                                            try {
                                                Toast.makeText(context, "PDF hazırlanıyor...", Toast.LENGTH_SHORT).show()
                                                for ((pageIdx, strokes) in canvasState.consumeDirtyPagesSnapshot()) {
                                                    storage.savePageAnnotations(document.id, pageIdx, strokes)
                                                }
                                                val exportedPdf = PdfExportHelper.exportDocumentWithAnnotations(
                                                    context = context,
                                                    document = document,
                                                    storageManager = storage,
                                                    totalPageCount = totalPages,
                                                    template = currentTemplate
                                                )
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    exportedPdf
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/pdf"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Ders Notunu Paylaş"))
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                                Toast.makeText(context, "Hata: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                            } finally {
                                                isExporting = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Tier 2: Clean Drawing Tools & Quick Palette
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Hand/Pan Tool
                    ToolButton(
                        icon = Icons.Default.PanTool,
                        label = "Kaydır",
                        isSelected = canvasState.isHandToolActive,
                        onClick = { canvasState.isHandToolActive = !canvasState.isHandToolActive }
                    )

                    DividerPill()

                    // Pen Tool
                    ToolButton(
                        icon = Icons.Default.Edit,
                        label = "Kalem",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.PEN,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.PEN
                        }
                    )

                    // Highlighter Tool
                    ToolButton(
                        icon = Icons.Default.Highlight,
                        label = "Vurgulayıcı",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.HIGHLIGHTER,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.HIGHLIGHTER
                        }
                    )

                    // Shape Tool with Auto-Snap & Geometry Menu
                    val isShapeActive = !canvasState.isHandToolActive && (canvasState.isShapeTool(canvasState.activeTool) || canvasState.isAutoShapeEnabled)
                    Box {
                        ToolButton(
                            icon = Icons.Default.AutoFixHigh,
                            label = if (canvasState.isAutoShapeEnabled) "Şekil (Akıllı)" else "Şekil",
                            isSelected = isShapeActive,
                            onClick = {
                                canvasState.isHandToolActive = false
                                showShapesMenu = true
                            }
                        )

                        DropdownMenu(
                            expanded = showShapesMenu,
                            onDismissRequest = { showShapesMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (canvasState.isAutoShapeEnabled) "✓ Otomatik Şekil Tanıma (Aktif)" else "Otomatik Şekil Tanıma",
                                        fontWeight = if (canvasState.isAutoShapeEnabled) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    canvasState.isAutoShapeEnabled = !canvasState.isAutoShapeEnabled
                                    showShapesMenu = false
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Düz Çizgi") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_LINE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Ok İşareti") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_ARROW
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Dikdörtgen / Kutu") },
                                leadingIcon = { Icon(Icons.Default.CropSquare, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_RECTANGLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Daire / Elips") },
                                leadingIcon = { Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_CIRCLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Üçgen") },
                                leadingIcon = { Icon(Icons.Default.ChangeHistory, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_TRIANGLE
                                    showShapesMenu = false
                                }
                            )
                        }
                    }

                    // Lasso Tool (Kement)
                    ToolButton(
                        icon = Icons.Default.Gesture,
                        label = "Kement",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.LASSO,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.LASSO
                        }
                    )

                    // Eraser Tool
                    val isEraserActive = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.ERASER
                    ToolButton(
                        icon = if (canvasState.eraserMode == EraserMode.STROKE) Icons.Default.CleaningServices else Icons.Default.AutoFixHigh,
                        label = if (canvasState.eraserMode == EraserMode.STROKE) "Çizgi Silgi" else "Alan Silgi",
                        isSelected = isEraserActive,
                        onClick = {
                            if (isEraserActive) {
                                canvasState.eraserMode = if (canvasState.eraserMode == EraserMode.STROKE) EraserMode.PRECISION else EraserMode.STROKE
                            } else {
                                canvasState.isHandToolActive = false
                                canvasState.activeTool = ToolType.ERASER
                            }
                        }
                    )

                    DividerPill()

                    // Quick Palette Colors
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CleanPaletteColors.forEach { col ->
                            val isSelected = canvasState.activeColor == col
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .clickable { canvasState.activeColor = col }
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                            )
                        }

                        IconButton(
                            onClick = { showColorPicker = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = "Renk Paleti",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DividerPill()

                    // Stroke Thickness Indicator
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showThicknessMenu = true }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(canvasState.strokeWidth.coerceIn(4f, 14f).dp)
                                    .clip(CircleShape)
                                    .background(canvasState.activeColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${canvasState.strokeWidth.toInt()}px",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        DropdownMenu(
                            expanded = showThicknessMenu,
                            onDismissRequest = { showThicknessMenu = false }
                        ) {
                            Column(modifier = Modifier.padding(14.dp).width(180.dp)) {
                                Text(text = "Kalem Kalınlığı", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(6.dp))
                                Slider(
                                    value = canvasState.strokeWidth,
                                    onValueChange = { canvasState.strokeWidth = it },
                                    valueRange = 1f..25f
                                )
                            }
                        }
                    }

                    // Stylus Only (Palm Rejection) Mode Toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { canvasState.stylusOnlyMode = !canvasState.stylusOnlyMode }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BorderColor,
                            contentDescription = null,
                            tint = if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (canvasState.stylusOnlyMode) "Stylus Modu" else "Parmak Modu",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // --- DRAWING CANVAS AREA ---
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            TabletDrawingCanvas(
                state = canvasState,
                backgroundBitmap = singleImageBitmap,
                pageBitmaps = pageBitmaps,
                template = currentTemplate,
                totalPages = totalPages,
                paperWidth = 1600f,
                paperHeight = 2262f,
                pageAspectRatios = pageAspectRatios,
                onVisiblePageChanged = { newVisiblePage ->
                    currentPageIndex = newVisiblePage
                    canvasState.activeStrokePageIndex = newVisiblePage
                },
                onStrokeFinished = { pageIdx ->
                    persistPageImmediately(pageIdx)
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isDownloadingCloudFile) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Belge buluttan indiriliyor...",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Zoom Percent Indicator
            if (canvasState.zoom != 1.0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "%${(canvasState.zoom * 100).toInt()}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Floating Lasso Selection Toolbar (appears only when strokes are selected)
            if (canvasState.selectionBounds != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 80.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    shadowElevation = 8.dp,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${canvasState.selectedStrokes.size} çizim seçildi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Change Color
                        IconButton(
                            onClick = { showColorPicker = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Palette,
                                contentDescription = "Renk Değiştir",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Delete
                        IconButton(
                            onClick = {
                                val p = canvasState.selectionPageIndex
                                canvasState.deleteSelectedStrokes(p)
                                persistPageImmediately(p)
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Sil",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Deselect
                        IconButton(
                            onClick = { canvasState.clearSelection() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Bırak",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Floating Page Controller
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 4.dp,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scrollToPage(currentPageIndex - 1) },
                        enabled = currentPageIndex > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = "Önceki Sayfa",
                            tint = if (currentPageIndex > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = "${currentPageIndex + 1} / $totalPages",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable { showPageManager = true }
                            .padding(horizontal = 8.dp)
                    )

                    IconButton(
                        onClick = { scrollToPage(currentPageIndex + 1) },
                        enabled = currentPageIndex < totalPages - 1,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Sonraki Sayfa",
                            tint = if (currentPageIndex < totalPages - 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { showPageManager = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.GridOn,
                            contentDescription = "Sayfalar",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    // Page Manager BottomSheet
    if (showPageManager) {
        PageManagerBottomSheet(
            currentPageIndex = currentPageIndex,
            totalPages = totalPages,
            template = currentTemplate,
            onDismiss = { showPageManager = false },
            onSelectPage = { pageIdx -> scrollToPage(pageIdx) },
            onAddPage = { newTemplate ->
                scope.launch {
                    if (document.type == DocumentType.NOTEBOOK && newTemplate != currentTemplate) {
                        currentTemplate = newTemplate
                        repo.updateDocumentTemplate(document.id, newTemplate)
                    }
                    val newCount = repo.incrementPageCount(document.id)
                    totalPages = newCount
                    pageAspectRatios[newCount - 1] = 2262f / 1600f
                    scrollToPage(newCount - 1)
                }
            },
            onDeletePage = { pageToDelete ->
                if (totalPages > 1) {
                    scope.launch {
                        // Shift strokes down cleanly from deleted page onwards and mark shifted pages dirty
                        val currentMap = canvasState.pageStrokesMap.toMap()
                        val newCount = totalPages - 1
                        canvasState.pageStrokesMap.clear()
                        for (i in 0 until newCount) {
                            if (i < pageToDelete) {
                                currentMap[i]?.let { canvasState.setPageStrokes(i, it) }
                            } else {
                                val shifted = currentMap[i + 1] ?: emptyList()
                                canvasState.setPageStrokes(i, shifted)
                                canvasState.markPageDirty(i)
                            }
                        }
                        totalPages = newCount
                        storage.deletePageAnnotation(document.id, newCount)
                        repo.updatePageCount(document.id, newCount)
                        hasUnpushedChanges = true
                        scrollToPage(pageToDelete.coerceAtMost(newCount - 1))
                        saveAllPages(isExiting = false)
                    }
                }
            }
        )
    }

    if (showColorPicker) {
        ColorPickerDialog(
            currentColor = canvasState.activeColor,
            onDismiss = { showColorPicker = false },
            onColorSelected = { newColor ->
                canvasState.activeColor = newColor
                if (canvasState.selectionBounds != null) {
                    val targetPage = canvasState.selectionPageIndex
                    canvasState.changeSelectedColor(targetPage, newColor)
                    persistPageImmediately(targetPage)
                }
            }
        )
    }
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DividerPill() {
    Box(
        modifier = Modifier
            .height(20.dp)
            .width(1.dp)
            .background(MaterialTheme.colorScheme.outline)
    )
}
