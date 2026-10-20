package com.notsen.agust.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ShowChart
import com.notsen.agust.ui.components.ColorPickerDialog
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RestartAlt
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notsen.agust.NotsenApplication
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.ToolType
import com.notsen.agust.engine.canvas.CanvasState
import com.notsen.agust.engine.canvas.TabletDrawingCanvas
import com.notsen.agust.engine.pdf.PdfRendererHelper
import com.notsen.agust.ui.theme.BrandBlue
import com.notsen.agust.ui.theme.BrandBlueLight
import com.notsen.agust.ui.theme.Slate100
import com.notsen.agust.ui.theme.Slate200
import com.notsen.agust.ui.theme.Slate400
import com.notsen.agust.ui.theme.Slate700
import com.notsen.agust.ui.theme.Slate900
import kotlinx.coroutines.launch
import java.io.File

val QuickPaletteColors = listOf(
    Color(0xFF0F172A), // Black / Slate 900
    Color(0xFF1E40AF), // Deep Blue
    Color(0xFFDC2626), // Crimson Red
    Color(0xFF16A34A), // Green
    Color(0xFF9333EA), // Purple
    Color(0xFFEA580C), // Orange
    Color(0xFFFACC15), // Highlighter Yellow
    Color(0xFF4ADE80), // Highlighter Light Green
    Color(0xFFF472B6)  // Highlighter Pink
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

    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(document.pageCount.coerceAtLeast(1)) }

    val pageStrokesMap = remember { mutableMapOf<Int, List<com.notsen.agust.data.model.DrawingStroke>>() }
    val pageUndoMap = remember { mutableMapOf<Int, List<List<com.notsen.agust.data.model.DrawingStroke>>>() }

    val canvasState = remember { CanvasState() }
    var currentBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pdfHelper by remember { mutableStateOf<PdfRendererHelper?>(null) }

    var showThicknessMenu by remember { mutableStateOf(false) }
    var showShapesMenu by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }

    // Initialize PDF renderer or Image Bitmap
    LaunchedEffect(document.id) {
        if (document.type == DocumentType.PDF && document.filePath != null) {
            val file = File(document.filePath)
            if (file.exists()) {
                val helper = PdfRendererHelper(file)
                pdfHelper = helper
                totalPages = helper.pageCount.coerceAtLeast(1)
            }
        }
    }

    // Load background & annotations when currentPageIndex changes
    LaunchedEffect(currentPageIndex, pdfHelper) {
        val strokes = if (pageStrokesMap.containsKey(currentPageIndex)) {
            pageStrokesMap[currentPageIndex] ?: emptyList()
        } else {
            val loaded = storage.loadPageAnnotations(document.id, currentPageIndex)
            pageStrokesMap[currentPageIndex] = loaded
            loaded
        }
        canvasState.restorePage(strokes)

        // Load background
        when (document.type) {
            DocumentType.PDF -> {
                pdfHelper?.let { helper ->
                    currentBgBitmap = helper.renderPage(currentPageIndex, 1600)
                }
            }
            DocumentType.IMAGE -> {
                document.filePath?.let { path ->
                    val file = File(path)
                    if (file.exists()) {
                        currentBgBitmap = BitmapFactory.decodeFile(file.absolutePath)
                    }
                }
            }
            DocumentType.NOTEBOOK -> {
                currentBgBitmap = null // Renders paper template
            }
        }
    }

    fun saveCurrentPage() {
        val pageIdx = currentPageIndex
        val strokesToSave = canvasState.strokes.toList()
        pageStrokesMap[pageIdx] = strokesToSave
        scope.launch {
            storage.savePageAnnotations(document.id, pageIdx, strokesToSave)
        }
    }

    // Cleanup and save on screen exit
    DisposableEffect(Unit) {
        onDispose {
            val lastPage = currentPageIndex
            val lastStrokes = canvasState.strokes.toList()
            pageStrokesMap[lastPage] = lastStrokes
            scope.launch {
                storage.savePageAnnotations(document.id, lastPage, lastStrokes)
            }
            pdfHelper?.close()
        }
    }

    fun goToPage(targetIndex: Int) {
        if (targetIndex == currentPageIndex || targetIndex !in 0 until totalPages) return
        // 1. Immediately save current page in memory and storage
        saveCurrentPage()
        // 2. Switch page
        currentPageIndex = targetIndex
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // --- TOP TOOLBAR (Adaptive for Phone & Tablet) ---
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(10f),
            color = Color.White,
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Tier 1: Title, Navigation, Undo/Redo & Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        saveCurrentPage()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri", tint = Slate900)
                    }

                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = document.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = Slate900),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Sayfa ${currentPageIndex + 1} / $totalPages",
                            style = MaterialTheme.typography.bodySmall.copy(color = Slate400, fontSize = 11.sp)
                        )
                    }

                    // Undo & Redo
                    IconButton(
                        onClick = { if (canvasState.canUndo) canvasState.undo() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Geri Al",
                            tint = if (canvasState.canUndo) Slate900 else Slate400.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (canvasState.canRedo) canvasState.redo() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "İleri Al",
                            tint = if (canvasState.canRedo) Slate900 else Slate400.copy(alpha = 0.4f),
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
                            tint = Slate700,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Clear Page
                    IconButton(
                        onClick = { canvasState.clearPage() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Sayfayı Temizle",
                            tint = Color.Red.copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = Slate100)

                // Tier 2: Tools, Shapes, Colors, Thickness, Stylus Toggle (Scrollable for any screen size)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Pen Tools
                    ToolButton(
                        icon = Icons.Default.Edit,
                        label = "Tükenmez",
                        isSelected = canvasState.activeTool == ToolType.PEN,
                        onClick = { canvasState.activeTool = ToolType.PEN }
                    )
                    ToolButton(
                        icon = Icons.Default.BorderColor,
                        label = "Dolma",
                        isSelected = canvasState.activeTool == ToolType.FOUNTAIN,
                        onClick = { canvasState.activeTool = ToolType.FOUNTAIN }
                    )
                    ToolButton(
                        icon = Icons.Default.Brush,
                        label = "Fırça",
                        isSelected = canvasState.activeTool == ToolType.BRUSH,
                        onClick = { canvasState.activeTool = ToolType.BRUSH }
                    )
                    ToolButton(
                        icon = Icons.Default.Highlight,
                        label = "Fosforlu",
                        isSelected = canvasState.activeTool == ToolType.HIGHLIGHTER,
                        onClick = { canvasState.activeTool = ToolType.HIGHLIGHTER }
                    )

                    // Shapes Tool Dropdown
                    val isShapeActive = canvasState.isShapeTool(canvasState.activeTool)
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isShapeActive) BrandBlueLight else Color.Transparent)
                                .clickable { showShapesMenu = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (canvasState.activeTool) {
                                    ToolType.SHAPE_LINE -> Icons.Default.ShowChart
                                    ToolType.SHAPE_ARROW -> Icons.Default.ArrowForward
                                    ToolType.SHAPE_RECTANGLE -> Icons.Default.CropSquare
                                    ToolType.SHAPE_CIRCLE -> Icons.Default.RadioButtonUnchecked
                                    ToolType.SHAPE_TRIANGLE -> Icons.Default.ChangeHistory
                                    else -> Icons.Default.Category
                                },
                                contentDescription = "Şekiller",
                                tint = if (isShapeActive) BrandBlue else Slate700,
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
                                color = if (isShapeActive) BrandBlue else Slate700
                            )
                        }

                        DropdownMenu(
                            expanded = showShapesMenu,
                            onDismissRequest = { showShapesMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("📏 Düz Çizgi") },
                                leadingIcon = { Icon(Icons.Default.ShowChart, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_LINE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("↗️ Ok / Vektör") },
                                leadingIcon = { Icon(Icons.Default.ArrowForward, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_ARROW
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("⬛ Dikdörtgen / Kutu") },
                                leadingIcon = { Icon(Icons.Default.CropSquare, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_RECTANGLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("⭕ Daire / Elips") },
                                leadingIcon = { Icon(Icons.Default.RadioButtonUnchecked, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_CIRCLE
                                    showShapesMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("🔺 Üçgen") },
                                leadingIcon = { Icon(Icons.Default.ChangeHistory, contentDescription = null) },
                                onClick = {
                                    canvasState.activeTool = ToolType.SHAPE_TRIANGLE
                                    showShapesMenu = false
                                }
                            )
                        }
                    }

                    ToolButton(
                        icon = Icons.Default.AutoFixHigh,
                        label = "Silgi",
                        isSelected = canvasState.activeTool == ToolType.ERASER,
                        onClick = { canvasState.activeTool = ToolType.ERASER }
                    )

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(Slate200)
                    )

                    // Color Chips & Palette Picker Trigger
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
                                        if (isSelected) Modifier.border(2.5.dp, BrandBlue, CircleShape)
                                        else Modifier.border(1.dp, Slate200, CircleShape)
                                    )
                            )
                        }

                        // Open Full Palette Picker Button
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Slate100)
                                .clickable { showColorPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Tüm Renkler",
                                tint = Slate900,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(Slate200)
                    )

                    // Thickness button
                    Box {
                        Button(
                            onClick = { showThicknessMenu = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Slate100),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "${canvasState.strokeWidth.toInt()}px Kalınlık",
                                color = Slate900,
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
                            .background(Slate200)
                    )

                    // Palm Rejection / Stylus Only Switch
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canvasState.stylusOnlyMode) BrandBlueLight else Slate100)
                            .clickable { canvasState.stylusOnlyMode = !canvasState.stylusOnlyMode }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (canvasState.stylusOnlyMode) Icons.Default.PanTool else Icons.Default.Gesture,
                            contentDescription = null,
                            tint = if (canvasState.stylusOnlyMode) BrandBlue else Slate700,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (canvasState.stylusOnlyMode) "Stylus Modu (Aktif)" else "Parmakla Çiz",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canvasState.stylusOnlyMode) BrandBlue else Slate700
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
                backgroundBitmap = currentBgBitmap,
                template = document.defaultTemplate,
                paperWidth = currentBgBitmap?.width?.toFloat() ?: 1600f,
                paperHeight = currentBgBitmap?.height?.toFloat() ?: 2262f,
                modifier = Modifier.fillMaxSize()
            )

            // Zoom Floating Indicator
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

            // Bottom Floating Page Navigation Controller
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp),
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 6.dp,
                tonalElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { goToPage(currentPageIndex - 1) },
                        enabled = currentPageIndex > 0
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Önceki Sayfa")
                    }

                    Text(
                        text = "${currentPageIndex + 1} / $totalPages",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )

                    IconButton(
                        onClick = { goToPage(currentPageIndex + 1) },
                        enabled = currentPageIndex < totalPages - 1
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Sonraki Sayfa")
                    }

                    // For notebooks or extra pages, allow adding new page
                    if (document.type == DocumentType.NOTEBOOK) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val newCount = repo.incrementPageCount(document.id)
                                    totalPages = newCount
                                    goToPage(newCount - 1)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlueLight),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Yeni Sayfa", color = BrandBlue, fontSize = 12.sp)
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
            .background(if (isSelected) BrandBlueLight else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isSelected) BrandBlue else Slate700,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) BrandBlue else Slate700
        )
    }
}
