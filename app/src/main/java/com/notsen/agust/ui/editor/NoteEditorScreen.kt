package com.notsen.agust.ui.editor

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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.notsen.agust.NotsenApplication
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.EraserMode
import com.notsen.agust.data.model.PageTemplate
import com.notsen.agust.data.model.ToolType
import com.notsen.agust.engine.canvas.CanvasState
import com.notsen.agust.engine.canvas.TabletDrawingCanvas
import com.notsen.agust.engine.pdf.PdfExportHelper
import com.notsen.agust.engine.pdf.PdfRendererHelper
import com.notsen.agust.ui.components.ColorPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

val QuickPaletteColors = listOf(
    Color(0xFF0F172A), // Klasik Siyah
    Color(0xFFE63946), // Notsen Mercan Kırmızısı
    Color(0xFF2563EB), // Mavi
    Color(0xFF16A34A), // Yeşil
    Color(0xFF9333EA), // Mor
    Color(0xFFEA580C), // Turuncu
    Color(0xFFFACC15), // Fosforlu Sarı
    Color(0xFF4ADE80), // Fosforlu Yeşil
    Color(0xFFF472B6)  // Fosforlu Pembe
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    document: Document,
    onBack: () -> Unit
) {
    val app = NotsenApplication.instance
    val storage = app.storageManager
    val repo = app.notesRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(document.pageCount.coerceAtLeast(1)) }

    val canvasState = remember { CanvasState() }
    val pageBitmaps = remember { mutableStateMapOf<Int, Bitmap?>() }
    val pageAspectRatios = remember { mutableStateMapOf<Int, Float>() }

    var pdfHelper by remember { mutableStateOf<PdfRendererHelper?>(null) }
    var singleImageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showThicknessMenu by remember { mutableStateOf(false) }
    var showShapesMenu by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showTemplateMenu by remember { mutableStateOf(false) }
    var currentTemplate by remember { mutableStateOf(document.defaultTemplate) }
    var isExporting by remember { mutableStateOf(false) }

    // Load initial annotations for pages
    LaunchedEffect(document.id) {
        for (i in 0 until totalPages) {
            val loaded = storage.loadPageAnnotations(document.id, i)
            if (loaded.isNotEmpty()) {
                canvasState.setPageStrokes(i, loaded)
            }
        }
    }

    // Initialize PDF helper or single image
    LaunchedEffect(document.id) {
        when (document.type) {
            DocumentType.PDF -> {
                if (document.filePath != null) {
                    val file = File(document.filePath)
                    if (file.exists()) {
                        val helper = PdfRendererHelper(file)
                        pdfHelper = helper
                        val pages = helper.pageCount.coerceAtLeast(1)
                        totalPages = pages
                        for (i in 0 until pages) {
                            pageAspectRatios[i] = helper.getPageAspectRatio(i)
                        }
                    }
                }
            }
            DocumentType.IMAGE -> {
                document.filePath?.let { path ->
                    val file = File(path)
                    if (file.exists()) {
                        val bmp = BitmapFactory.decodeFile(file.absolutePath)
                        singleImageBitmap = bmp
                        if (bmp != null && bmp.width > 0) {
                            pageAspectRatios[0] = bmp.height.toFloat() / bmp.width.toFloat()
                        }
                    }
                }
            }
            DocumentType.NOTEBOOK -> {
                for (i in 0 until totalPages) {
                    pageAspectRatios[i] = 2262f / 1600f
                }
            }
        }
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
                    }
                }
            }
        }

        val keysToRemove = pageBitmaps.keys.filter { kotlin.math.abs(it - currentPageIndex) > 4 }
        for (k in keysToRemove) {
            pageBitmaps.remove(k)
        }
    }

    // Save all pages on screen exit, and auto-sync if enabled
    DisposableEffect(Unit) {
        onDispose {
            scope.launch(Dispatchers.IO) {
                for ((pageIdx, strokes) in canvasState.pageStrokesMap) {
                    storage.savePageAnnotations(document.id, pageIdx, strokes)
                }
                if (repo.isAutoSyncEnabled.value) {
                    app.supabaseSyncManager.syncSingleDocument(document, storage)
                }
            }
            pdfHelper?.close()
        }
    }

    fun saveAllPages() {
        scope.launch(Dispatchers.IO) {
            for ((pageIdx, strokes) in canvasState.pageStrokesMap) {
                storage.savePageAnnotations(document.id, pageIdx, strokes)
            }
            if (repo.isAutoSyncEnabled.value) {
                app.supabaseSyncManager.syncSingleDocument(document, storage)
            }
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
        // --- TOP TOOLBAR ---
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(10f),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Tier 1: Title, Page indicator, View Mode Toggle, Undo/Redo & Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        saveAllPages()
                        onBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = document.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Sayfa ${currentPageIndex + 1} / $totalPages",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        )
                    }

                    // View Mode Toggle Button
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

                    // Undo
                    IconButton(
                        onClick = {
                            val modifiedPage = canvasState.undo()
                            if (modifiedPage != null) {
                                scope.launch {
                                    storage.savePageAnnotations(document.id, modifiedPage, canvasState.getPageStrokes(modifiedPage))
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Geri Al",
                            tint = if (canvasState.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Redo
                    IconButton(
                        onClick = {
                            val modifiedPage = canvasState.redo()
                            if (modifiedPage != null) {
                                scope.launch {
                                    storage.savePageAnnotations(document.id, modifiedPage, canvasState.getPageStrokes(modifiedPage))
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "İleri Al",
                            tint = if (canvasState.canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Reset Zoom
                    IconButton(
                        onClick = { canvasState.resetZoom() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.RestartAlt,
                            contentDescription = "Yakınlaştırmayı Sıfırla",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Template Selector Menu
                    Box {
                        IconButton(
                            onClick = { showTemplateMenu = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = "Sayfa Şablonu",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showTemplateMenu,
                            onDismissRequest = { showTemplateMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (currentTemplate == PageTemplate.GRID) "✓ Kareli Kağıt" else "Kareli Kağıt") },
                                onClick = {
                                    currentTemplate = PageTemplate.GRID
                                    showTemplateMenu = false
                                    scope.launch { repo.updateDocumentTemplate(document.id, PageTemplate.GRID) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (currentTemplate == PageTemplate.LINED) "✓ Çizgili Kağıt" else "Çizgili Kağıt") },
                                onClick = {
                                    currentTemplate = PageTemplate.LINED
                                    showTemplateMenu = false
                                    scope.launch { repo.updateDocumentTemplate(document.id, PageTemplate.LINED) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (currentTemplate == PageTemplate.BLANK) "✓ Düz Beyaz" else "Düz Beyaz") },
                                onClick = {
                                    currentTemplate = PageTemplate.BLANK
                                    showTemplateMenu = false
                                    scope.launch { repo.updateDocumentTemplate(document.id, PageTemplate.BLANK) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (currentTemplate == PageTemplate.DOTTED) "✓ Noktalı Kağıt" else "Noktalı Kağıt") },
                                onClick = {
                                    currentTemplate = PageTemplate.DOTTED
                                    showTemplateMenu = false
                                    scope.launch { repo.updateDocumentTemplate(document.id, PageTemplate.DOTTED) }
                                }
                            )
                        }
                    }

                    // Export / Share PDF
                    IconButton(
                        onClick = {
                            if (!isExporting) {
                                isExporting = true
                                scope.launch {
                                    try {
                                        Toast.makeText(context, "PDF hazırlanıyor...", Toast.LENGTH_SHORT).show()
                                        for ((pageIdx, strokes) in canvasState.pageStrokesMap) {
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
                                        context.startActivity(Intent.createChooser(shareIntent, "Notu PDF Olarak Paylaş"))
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                        Toast.makeText(context, "Dışa aktarma hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "PDF Paylaş",
                            tint = if (isExporting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Clear Page
                    IconButton(
                        onClick = {
                            val targetPage = if (canvasState.isContinuousMode) currentPageIndex else canvasState.activeStrokePageIndex
                            canvasState.clearPage(targetPage)
                            scope.launch {
                                storage.savePageAnnotations(document.id, targetPage, emptyList())
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Sayfayı Temizle",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Tier 2: Scrollable Tools (Hand/Pan, Pens, Shapes, Eraser, Colors, Thickness, Stylus Mode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Hand / Pan Tool
                    ToolButton(
                        icon = Icons.Default.PanTool,
                        label = "Kaydır",
                        isSelected = canvasState.isHandToolActive,
                        onClick = {
                            canvasState.isHandToolActive = !canvasState.isHandToolActive
                        }
                    )

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )

                    // Pen Tools
                    ToolButton(
                        icon = Icons.Default.Edit,
                        label = "Tükenmez",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.PEN,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.PEN
                        }
                    )
                    ToolButton(
                        icon = Icons.Default.BorderColor,
                        label = "Dolma",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.FOUNTAIN,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.FOUNTAIN
                        }
                    )
                    ToolButton(
                        icon = Icons.Default.Brush,
                        label = "Fırça",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.BRUSH,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.BRUSH
                        }
                    )
                    ToolButton(
                        icon = Icons.Default.Highlight,
                        label = "Fosforlu",
                        isSelected = !canvasState.isHandToolActive && canvasState.activeTool == ToolType.HIGHLIGHTER,
                        onClick = {
                            canvasState.isHandToolActive = false
                            canvasState.activeTool = ToolType.HIGHLIGHTER
                        }
                    )

                    // Shapes Dropdown
                    val isShapeActive = !canvasState.isHandToolActive && canvasState.isShapeTool(canvasState.activeTool)
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isShapeActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    canvasState.isHandToolActive = false
                                    showShapesMenu = true
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (canvasState.activeTool) {
                                    ToolType.SHAPE_LINE -> Icons.AutoMirrored.Filled.ShowChart
                                    ToolType.SHAPE_ARROW -> Icons.AutoMirrored.Filled.ArrowForward
                                    ToolType.SHAPE_RECTANGLE -> Icons.Default.CropSquare
                                    ToolType.SHAPE_CIRCLE -> Icons.Default.RadioButtonUnchecked
                                    ToolType.SHAPE_TRIANGLE -> Icons.Default.ChangeHistory
                                    else -> Icons.Default.Category
                                },
                                contentDescription = "Şekiller",
                                tint = if (isShapeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when (canvasState.activeTool) {
                                    ToolType.SHAPE_LINE -> "Çizgi"
                                    ToolType.SHAPE_ARROW -> "Ok"
                                    ToolType.SHAPE_RECTANGLE -> "Kutu"
                                    ToolType.SHAPE_CIRCLE -> "Daire"
                                    ToolType.SHAPE_TRIANGLE -> "Üçgen"
                                    else -> "Şekil"
                                },
                                fontSize = 12.sp,
                                fontWeight = if (isShapeActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isShapeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DropdownMenu(
                            expanded = showShapesMenu,
                            onDismissRequest = { showShapesMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Düz Çizgi") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null) },
                                onClick = {
                                    canvasState.isHandToolActive = false
                                    canvasState.activeTool = ToolType.SHAPE_LINE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Ok") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                                onClick = {
                                    canvasState.isHandToolActive = false
                                    canvasState.activeTool = ToolType.SHAPE_ARROW
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Dikdörtgen") },
                                leadingIcon = { Icon(Icons.Default.CropSquare, contentDescription = null) },
                                onClick = {
                                    canvasState.isHandToolActive = false
                                    canvasState.activeTool = ToolType.SHAPE_RECTANGLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Daire") },
                                leadingIcon = { Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null) },
                                onClick = {
                                    canvasState.isHandToolActive = false
                                    canvasState.activeTool = ToolType.SHAPE_CIRCLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Üçgen") },
                                leadingIcon = { Icon(Icons.Default.ChangeHistory, contentDescription = null) },
                                onClick = {
                                    canvasState.isHandToolActive = false
                                    canvasState.activeTool = ToolType.SHAPE_TRIANGLE
                                    showShapesMenu = false
                                }
                            )
                        }
                    }

                    // Eraser Tool with Stroke/Precision Toggle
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

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )

                    // Quick Palette Chips & Palette Trigger
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickPaletteColors.forEach { col ->
                            val isSelected = canvasState.activeColor == col
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .clickable { canvasState.activeColor = col }
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                            )
                        }

                        // Full Palette Picker Button
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showColorPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Tüm Renkler",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )

                    // Stroke Thickness Button
                    Box {
                        Button(
                            onClick = { showThicknessMenu = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "${canvasState.strokeWidth.toInt()}px Kalınlık",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        DropdownMenu(
                            expanded = showThicknessMenu,
                            onDismissRequest = { showThicknessMenu = false }
                        ) {
                            Column(modifier = Modifier.padding(16.dp).width(180.dp)) {
                                Text("Çizgi: ${canvasState.strokeWidth.toInt()}px", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = canvasState.strokeWidth,
                                    onValueChange = { canvasState.strokeWidth = it },
                                    valueRange = 1f..30f
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )

                    // Stylus / Palm Rejection Toggle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { canvasState.stylusOnlyMode = !canvasState.stylusOnlyMode }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (canvasState.stylusOnlyMode) Icons.Default.PanTool else Icons.Default.Gesture,
                            contentDescription = null,
                            tint = if (canvasState.stylusOnlyMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (canvasState.stylusOnlyMode) "Stylus Modu (Aktif)" else "Parmakla Çiz",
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
                    scope.launch {
                        storage.savePageAnnotations(
                            document.id,
                            pageIdx,
                            canvasState.getPageStrokes(pageIdx)
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Zoom Indicator
            if (canvasState.zoom != 1.0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "%${(canvasState.zoom * 100).toInt()}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Bottom Floating Page Controller
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 4.dp,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scrollToPage(currentPageIndex - 1) },
                        enabled = currentPageIndex > 0
                    ) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = "Önceki Sayfa",
                            tint = if (currentPageIndex > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                    }

                    Text(
                        text = "${currentPageIndex + 1} / $totalPages",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )

                    IconButton(
                        onClick = { scrollToPage(currentPageIndex + 1) },
                        enabled = currentPageIndex < totalPages - 1
                    ) {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Sonraki Sayfa",
                            tint = if (currentPageIndex < totalPages - 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                    }

                    // Notebooks: Add Page Button
                    if (document.type == DocumentType.NOTEBOOK) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val newCount = repo.incrementPageCount(document.id)
                                    totalPages = newCount
                                    pageAspectRatios[newCount - 1] = 2262f / 1600f
                                    scrollToPage(newCount - 1)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Yeni Sayfa", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(
            currentColor = canvasState.activeColor,
            onDismiss = { showColorPicker = false },
            onColorSelected = { newColor ->
                canvasState.activeColor = newColor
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
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
