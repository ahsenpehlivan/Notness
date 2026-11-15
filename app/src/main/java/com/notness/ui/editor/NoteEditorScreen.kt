package com.notness.ui.editor

import com.notness.ui.theme.PillShape
import com.notness.ui.theme.LocalNotnessTheme
import com.notness.ui.theme.ambientGlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.em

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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.toArgb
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
    Color(0xFF4361EE), // Notness Mavisi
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

    val savedStylusOnlyMode by repo.isStylusOnlyMode.collectAsState()
    val savedAutoShapeEnabled by repo.isAutoShapeEnabled.collectAsState()
    val savedContinuousMode by repo.isContinuousMode.collectAsState()

    val canvasState = remember {
        CanvasState(
            initialStylusOnlyMode = repo.isStylusOnlyMode.value,
            initialAutoShapeEnabled = repo.isAutoShapeEnabled.value,
            initialContinuousMode = repo.isContinuousMode.value,
            initialEraserMode = repo.getSavedEraserMode(),
            initialStrokeWidth = repo.getSavedStrokeWidth(),
            initialHighlighterWidth = repo.getSavedHighlighterWidth(),
            initialEraserWidth = repo.getSavedEraserWidth(),
            initialActiveColor = Color(repo.getSavedActiveColorHex().toInt())
        )
    }

    // Keep CanvasState in sync with repository preferences and persist any user changes immediately
    LaunchedEffect(savedStylusOnlyMode) {
        if (canvasState.stylusOnlyMode != savedStylusOnlyMode) {
            canvasState.stylusOnlyMode = savedStylusOnlyMode
        }
    }
    LaunchedEffect(savedAutoShapeEnabled) {
        if (canvasState.isAutoShapeEnabled != savedAutoShapeEnabled) {
            canvasState.isAutoShapeEnabled = savedAutoShapeEnabled
        }
    }
    LaunchedEffect(savedContinuousMode) {
        if (canvasState.isContinuousMode != savedContinuousMode) {
            canvasState.isContinuousMode = savedContinuousMode
        }
    }
    LaunchedEffect(canvasState.stylusOnlyMode) {
        if (repo.isStylusOnlyMode.value != canvasState.stylusOnlyMode) {
            repo.setStylusOnlyMode(canvasState.stylusOnlyMode)
        }
    }
    LaunchedEffect(canvasState.isAutoShapeEnabled) {
        if (repo.isAutoShapeEnabled.value != canvasState.isAutoShapeEnabled) {
            repo.setAutoShapeEnabled(canvasState.isAutoShapeEnabled)
        }
    }
    LaunchedEffect(canvasState.isContinuousMode) {
        if (repo.isContinuousMode.value != canvasState.isContinuousMode) {
            repo.setContinuousMode(canvasState.isContinuousMode)
        }
    }
    LaunchedEffect(canvasState.eraserMode) {
        repo.setSavedEraserMode(canvasState.eraserMode)
    }
    LaunchedEffect(canvasState.strokeWidth) {
        repo.setSavedStrokeWidth(canvasState.strokeWidth)
    }
    LaunchedEffect(canvasState.highlighterWidth) {
        repo.setSavedHighlighterWidth(canvasState.highlighterWidth)
    }
    LaunchedEffect(canvasState.eraserWidth) {
        repo.setSavedEraserWidth(canvasState.eraserWidth)
    }
    LaunchedEffect(canvasState.activeColor) {
        repo.setSavedActiveColorHex(canvasState.activeColor.toArgb().toLong() and 0xFFFFFFFFL)
    }

    val pageBitmaps = remember { mutableStateMapOf<Int, Bitmap?>() }
    val pageAspectRatios = remember { mutableStateMapOf<Int, Float>() }

    var pdfHelper by remember { mutableStateOf<PdfRendererHelper?>(null) }
    var singleImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isDownloadingCloudFile by remember(document.id) { mutableStateOf(false) }
    var annotationsLoaded by remember(document.id) { mutableStateOf(false) }
    var strokeSyncTick by remember(document.id) { mutableIntStateOf(0) }
    var hasUnpushedChanges by remember(document.id) { mutableStateOf(false) }

    var showShapesMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var currentTemplate by remember {
        mutableStateOf(
            if (document.type == DocumentType.NOTEBOOK) document.defaultTemplate else PageTemplate.BLANK
        )
    }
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
                        // Populate initial aspect ratios BEFORE setting pdfHelper so pageBoundsList is accurate on first render
                        val initialMap = HashMap<Int, Float>(pages)
                        for (i in 0 until pages) {
                            initialMap[i] = firstPageRatio
                        }
                        pageAspectRatios.putAll(initialMap)
                        resolvedPages = pages
                        totalPages = pages
                        pdfHelper = helper

                        // Refine exact per-page aspect ratios asynchronously AFTER initial visible pages have rendered
                        if (pages in 2..150) {
                            launch(Dispatchers.IO) {
                                delay(800L)
                                val changedRatios = LinkedHashMap<Int, Float>()
                                for (i in 1 until pages) {
                                    kotlinx.coroutines.yield()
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
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(context, storage.describePdfImportError(e), Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(
                        context,
                        "PDF kaynak dosyası bu cihazda bulunamadı veya buluttan henüz indirilemedi.",
                        Toast.LENGTH_LONG
                    ).show()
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

    // Dynamically load PDF pages in outward priority order starting from the currently visible page
    LaunchedEffect(currentPageIndex, pdfHelper, totalPages) {
        val helper = pdfHelper ?: return@LaunchedEffect

        val keysToRemove = pageBitmaps.keys.filter { kotlin.math.abs(it - currentPageIndex) > 5 }
        for (k in keysToRemove) {
            pageBitmaps.remove(k)
        }

        val priorityOffsets = intArrayOf(0, 1, -1, 2, -2, 3, -3)
        for (offset in priorityOffsets) {
            val p = currentPageIndex + offset
            if (p in 0 until totalPages && (!pageBitmaps.containsKey(p) || pageBitmaps[p] == null)) {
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

    val outlineColor = MaterialTheme.colorScheme.outline
    Column(modifier = Modifier.fillMaxSize()) {
        // --- CLEAN TABLET TOOLBAR ---
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(10f),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .ambientGlow(MaterialTheme.colorScheme.primary, LocalNotnessTheme.current.isDark)
                    .drawBehind {
                        drawLine(
                            color = outlineColor,
                            start = androidx.compose.ui.geometry.Offset(0f, size.height - 0.5f),
                            end = androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5f),
                            strokeWidth = 1f
                        )
                    }
            ) {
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
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.03).em
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        // Page Manager Trigger Pill
                        Row(
                            modifier = Modifier
                                .clip(PillShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, PillShape)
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
                            val newMode = !canvasState.isContinuousMode
                            canvasState.isContinuousMode = newMode
                            repo.setContinuousMode(newMode)
                            if (!newMode) {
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

                    // More Menu (Quick toggles, clear page, reset zoom, share PDF)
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
                                text = {
                                    Text(
                                        text = if (canvasState.stylusOnlyMode) "Stylus Modu: Açık" else "Stylus Modu: Kapalı",
                                        fontWeight = if (canvasState.stylusOnlyMode) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.BorderColor,
                                        contentDescription = null,
                                        tint = if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingIcon = {
                                    if (canvasState.stylusOnlyMode) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                },
                                onClick = {
                                    val newMode = !canvasState.stylusOnlyMode
                                    canvasState.stylusOnlyMode = newMode
                                    repo.setStylusOnlyMode(newMode)
                                    showMoreMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (canvasState.isAutoShapeEnabled) "Akıllı Çizgi & Şekil: Açık" else "Akıllı Çizgi & Şekil: Kapalı",
                                        fontWeight = if (canvasState.isAutoShapeEnabled) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        tint = if (canvasState.isAutoShapeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingIcon = {
                                    if (canvasState.isAutoShapeEnabled) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                },
                                onClick = {
                                    val newAuto = !canvasState.isAutoShapeEnabled
                                    canvasState.isAutoShapeEnabled = newAuto
                                    repo.setAutoShapeEnabled(newAuto)
                                    showMoreMenu = false
                                }
                            )
                            HorizontalDivider()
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

                // Tier 2: Main Drawing Tools + Easy-Access Stylus & Smart Line/Shape Toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Pen Tool
                    ToolButton(
                        icon = Icons.Default.Edit,
                        label = "Kalem",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.PEN,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.PEN
                            canvasState.clearEraserCursor()
                        }
                    )

                    // Highlighter Tool
                    ToolButton(
                        icon = Icons.Default.Highlight,
                        label = "Vurgu",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.HIGHLIGHTER,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.HIGHLIGHTER
                            canvasState.clearEraserCursor()
                        }
                    )

                    // Eraser Tool with Paint-Style Eraser Icon
                    val isEraserActive = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.ERASER
                    EraserToolButton(
                        label = if (canvasState.eraserMode == EraserMode.PRECISION) "Silgi" else "Çizgi Silgi",
                        isSelected = isEraserActive,
                        onClick = {
                            if (isEraserActive) {
                                val nextMode = if (canvasState.eraserMode == EraserMode.PRECISION) {
                                    EraserMode.STROKE
                                } else {
                                    EraserMode.PRECISION
                                }
                                canvasState.eraserMode = nextMode
                                repo.setSavedEraserMode(nextMode)
                            } else {
                                canvasState.isHandToolActive = false
                                canvasState.activeTool = ToolType.ERASER
                            }
                        }
                    )

                    DividerPill()

                    // Direct 1-Tap Stylus Mode Toggle (Right up front in the toolbar!)
                    ModeTogglePill(
                        icon = Icons.Default.BorderColor,
                        label = if (canvasState.stylusOnlyMode) "Stylus: Açık" else "Stylus: Kapalı",
                        isEnabled = canvasState.stylusOnlyMode,
                        onClick = {
                            val newMode = !canvasState.stylusOnlyMode
                            canvasState.stylusOnlyMode = newMode
                            repo.setStylusOnlyMode(newMode)
                        }
                    )

                    // Direct 1-Tap Smart Line & Smart Shape Toggle (No menu required!)
                    ModeTogglePill(
                        icon = Icons.Default.AutoFixHigh,
                        label = if (canvasState.isAutoShapeEnabled) "Akıllı Çizgi: Açık" else "Akıllı Çizgi: Kapalı",
                        isEnabled = canvasState.isAutoShapeEnabled,
                        onClick = {
                            val newAuto = !canvasState.isAutoShapeEnabled
                            canvasState.isAutoShapeEnabled = newAuto
                            repo.setAutoShapeEnabled(newAuto)
                        }
                    )

                    DividerPill()

                    // Hand/Pan Tool
                    ToolButton(
                        icon = Icons.Default.PanTool,
                        label = "Kaydır",
                        isSelected = canvasState.isHandToolActive,
                        onClick = {
                            canvasState.isHandToolActive = !canvasState.isHandToolActive
                            canvasState.clearEraserCursor()
                        }
                    )

                    // Geometric Shapes Picker (Separated from Smart Shape auto-toggle)
                    val isGeometricShapeActive = !canvasState.isHandToolActive && canvasState.isShapeTool(canvasState.activeTool)
                    val activeShapeLabel = when (canvasState.activeTool) {
                        ToolType.SHAPE_LINE -> "Çizgi"
                        ToolType.SHAPE_ARROW -> "Ok"
                        ToolType.SHAPE_RECTANGLE -> "Kutu"
                        ToolType.SHAPE_CIRCLE -> "Daire"
                        ToolType.SHAPE_TRIANGLE -> "Üçgen"
                        else -> "Şekiller"
                    }
                    Box {
                        ToolButton(
                            icon = Icons.Default.Category,
                            label = activeShapeLabel,
                            isSelected = isGeometricShapeActive,
                            onClick = {
                                canvasState.isHandToolActive = false
                                canvasState.clearEraserCursor()
                                showShapesMenu = true
                            }
                        )

                        DropdownMenu(
                            expanded = showShapesMenu,
                            onDismissRequest = { showShapesMenu = false }
                        ) {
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
                            canvasState.clearEraserCursor()
                        }
                    )
                }

                // Tier 3: Prominent, Always-Visible Size (Kalınlık / Boyut) & Color Bar
                if (!canvasState.isHandToolActive && canvasState.activeTool != ToolType.LASSO) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canvasState.activeTool == ToolType.ERASER) {
                            // --- ERASER MODE & SIZE BAR ---
                            Row(
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, PillShape)
                                    .padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val isPrecision = canvasState.eraserMode == EraserMode.PRECISION
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(if (isPrecision) MaterialTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { canvasState.eraserMode = EraserMode.PRECISION }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Alan Silgi (Paint)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPrecision) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(if (!isPrecision) MaterialTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { canvasState.eraserMode = EraserMode.STROKE }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Çizgi Silgi",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!isPrecision) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            DividerPill()

                            Text(
                                text = "Silgi Boyutu:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            val eraserPresets = listOf(
                                12f to "Küçük",
                                24f to "Orta",
                                42f to "Büyük",
                                65f to "Dev"
                            )
                            eraserPresets.forEach { (presetWidth, presetName) ->
                                val isPresetSelected = kotlin.math.abs(canvasState.eraserWidth - presetWidth) < 4f
                                val dotDp = (presetWidth * 0.24f).coerceIn(6f, 16f).dp
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(
                                            if (isPresetSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .border(
                                            width = if (isPresetSelected) 1.5.dp else 1.dp,
                                            color = if (isPresetSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = PillShape
                                        )
                                        .clickable { canvasState.eraserWidth = presetWidth }
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(dotDp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xFFFB7185))
                                            .border(1.dp, Color(0xFF0F172A), RoundedCornerShape(3.dp))
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = presetName,
                                        fontSize = 10.sp,
                                        fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Inline Slider + px badge for Eraser
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, PillShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Slider(
                                    value = canvasState.eraserWidth,
                                    onValueChange = { canvasState.eraserWidth = it },
                                    valueRange = 8f..75f,
                                    modifier = Modifier
                                        .width(110.dp)
                                        .height(26.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${canvasState.eraserWidth.toInt()}px",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            // --- PEN / HIGHLIGHTER / SHAPE THICKNESS & COLOR BAR ---
                            val isHighlighter = canvasState.activeTool == ToolType.HIGHLIGHTER
                            val currentWidth = if (isHighlighter) canvasState.highlighterWidth else canvasState.strokeWidth
                            val presets = if (isHighlighter) {
                                listOf(
                                    14f to "İnce",
                                    24f to "Orta",
                                    34f to "Kalın",
                                    46f to "Çok Kalın"
                                )
                            } else {
                                listOf(
                                    2f to "İnce",
                                    4f to "Orta",
                                    8f to "Kalın",
                                    14f to "Çok Kalın"
                                )
                            }

                            Text(
                                text = if (isHighlighter) "Vurgu Boyutu:" else "Kalem Boyutu:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // 4 One-Tap Visual Thickness Presets
                            presets.forEach { (presetVal, label) ->
                                val tolerance = if (isHighlighter) 3.5f else 1.2f
                                val isPresetSelected = kotlin.math.abs(currentWidth - presetVal) <= tolerance
                                val dotSizeDp = if (isHighlighter) {
                                    (presetVal * 0.34f).coerceIn(6f, 16f).dp
                                } else {
                                    (presetVal + 3f).coerceIn(5f, 16f).dp
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(
                                            if (isPresetSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .border(
                                            width = if (isPresetSelected) 1.5.dp else 1.dp,
                                            color = if (isPresetSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = PillShape
                                        )
                                        .clickable {
                                            if (isHighlighter) {
                                                canvasState.highlighterWidth = presetVal
                                            } else {
                                                canvasState.strokeWidth = presetVal
                                            }
                                        }
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(dotSizeDp)
                                            .clip(CircleShape)
                                            .background(canvasState.activeColor)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Inline Smooth Slider + "-" / "+" Fine Controls & Live px Badge
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(PillShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, PillShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            if (isHighlighter) {
                                                canvasState.highlighterWidth = (canvasState.highlighterWidth - 2f).coerceIn(10f, 55f)
                                            } else {
                                                canvasState.strokeWidth = (canvasState.strokeWidth - 1f).coerceIn(1f, 25f)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("-", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                Slider(
                                    value = currentWidth,
                                    onValueChange = { newVal ->
                                        if (isHighlighter) {
                                            canvasState.highlighterWidth = newVal
                                        } else {
                                            canvasState.strokeWidth = newVal
                                        }
                                    },
                                    valueRange = if (isHighlighter) 10f..55f else 1f..25f,
                                    modifier = Modifier
                                        .width(100.dp)
                                        .height(26.dp)
                                )

                                Spacer(modifier = Modifier.width(4.dp))

                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            if (isHighlighter) {
                                                canvasState.highlighterWidth = (canvasState.highlighterWidth + 2f).coerceIn(10f, 55f)
                                            } else {
                                                canvasState.strokeWidth = (canvasState.strokeWidth + 1f).coerceIn(1f, 25f)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("+", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Text(
                                    text = "${currentWidth.toInt()}px",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            DividerPill()

                            // Quick Palette Colors right next to Thickness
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
                        }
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
                    shape = PillShape,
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
                        .clip(PillShape)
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
                    shape = RoundedCornerShape(22.dp),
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
                shape = PillShape,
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
            .clip(PillShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EraserToolButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Custom Paint-style Two-Tone Eraser Icon
        androidx.compose.foundation.Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            with(drawContext.canvas) {
                save()
                val pivotX = w / 2f
                val pivotY = h / 2f
                translate(pivotX, pivotY)
                rotate(-32f)
                val bodyW = w * 0.86f
                val bodyH = h * 0.48f
                val left = -bodyW / 2f
                val top = -bodyH / 2f
                val corner = androidx.compose.ui.geometry.CornerRadius(2.5f, 2.5f)

                // Pink rubber base
                drawRoundRect(
                    color = Color(0xFFFB7185),
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(bodyW, bodyH),
                    cornerRadius = corner
                )
                // Blue/white sleeve on right half
                drawRoundRect(
                    color = Color(0xFF3B82F6),
                    topLeft = androidx.compose.ui.geometry.Offset(left + bodyW * 0.46f, top),
                    size = androidx.compose.ui.geometry.Size(bodyW * 0.54f, bodyH),
                    cornerRadius = corner
                )
                // Border
                drawRoundRect(
                    color = Color(0xFF0F172A),
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(bodyW, bodyH),
                    cornerRadius = corner,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
                )
                restore()
            }
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ModeTogglePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(PillShape)
            .background(
                if (isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            )
            .border(
                width = if (isEnabled) 1.5.dp else 1.dp,
                color = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = PillShape
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (isEnabled) FontWeight.Bold else FontWeight.Medium,
            color = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(5.dp))
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    if (isEnabled) Color(0xFF10B981)
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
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
