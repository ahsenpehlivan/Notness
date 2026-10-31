package com.notsen.agust.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ToolType {
    PEN,              // Tükenmez Kalem (Normal pürüzsüz çizgi)
    FOUNTAIN,         // Dolma Kalem (Basınca duyarlı kaligrafi)
    BRUSH,            // Fırça / Marker Kalem
    HIGHLIGHTER,      // Vurgulayıcı / Fosforlu Kalem (Yarı saydam)
    SHAPE_LINE,       // Düz Çizgi
    SHAPE_ARROW,      // Ok İşareti (Vektör / Diyagram)
    SHAPE_RECTANGLE,  // Dikdörtgen / Kutu
    SHAPE_CIRCLE,     // Daire / Elips
    SHAPE_TRIANGLE,   // Üçgen
    ERASER,           // Silgi
    LASSO             // Kement Aracı (Seçme ve Taşıma)
}

@Serializable
enum class EraserMode {
    STROKE,           // Çizgi Silgisi (Vurulan çizgiyi bir kerede tamamen siler)
    PRECISION         // Hassas / Alan Silgisi (Dokunulan yarıçapı temizler)
}

@Serializable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1.0f
)

@Serializable
data class DrawingStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<StrokePoint>,
    val colorHex: Long,
    val strokeWidth: Float,
    val tool: ToolType,
    val alpha: Float = 1.0f
)

@Serializable
data class CanvasPageData(
    val pageIndex: Int,
    val strokes: List<DrawingStroke> = emptyList()
)
