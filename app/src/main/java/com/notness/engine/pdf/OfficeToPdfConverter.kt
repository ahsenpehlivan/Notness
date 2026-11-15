package com.notness.engine.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import org.w3c.dom.Document as XmlDomDocument
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Android offline converter that renders .pptx, .docx, .ppt, and .doc files
 * into multi-page PDF files so users can draw on slides and Word handouts just like PDFs.
 */
object OfficeToPdfConverter {

    enum class DetectedFormat {
        PDF,
        PPTX,
        DOCX,
        LEGACY_OLE2,
        ZIP_ARCHIVE,
        IMAGE,
        UNSUPPORTED_XLSX,
        UNKNOWN
    }

    fun detectFormat(file: File): DetectedFormat {
        if (!file.exists() || file.length() < 8L) return DetectedFormat.UNKNOWN

        val header = ByteArray(1024)
        val readLen = try {
            FileInputStream(file).use { it.read(header) }
        } catch (_: Exception) {
            -1
        }
        if (readLen < 4) return DetectedFormat.UNKNOWN

        // Check %PDF- within first 1024 bytes
        for (i in 0..(readLen - 5)) {
            if (header[i] == 0x25.toByte() &&
                header[i + 1] == 0x50.toByte() &&
                header[i + 2] == 0x44.toByte() &&
                header[i + 3] == 0x46.toByte() &&
                header[i + 4] == 0x2D.toByte()
            ) {
                return DetectedFormat.PDF
            }
        }

        // Check Legacy OLE2 (.ppt / .doc)
        if (header[0] == 0xD0.toByte() &&
            header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() &&
            header[3] == 0xE0.toByte()
        ) {
            return DetectedFormat.LEGACY_OLE2
        }

        // Check OOXML ZIP (.pptx / .docx / .xlsx) or generic ZIP containing lecture files
        if (header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
        ) {
            return try {
                ZipFile(file).use { zip ->
                    when {
                        zip.getEntry("ppt/presentation.xml") != null -> DetectedFormat.PPTX
                        zip.getEntry("word/document.xml") != null -> DetectedFormat.DOCX
                        zip.getEntry("xl/workbook.xml") != null -> DetectedFormat.UNSUPPORTED_XLSX
                        else -> DetectedFormat.ZIP_ARCHIVE
                    }
                }
            } catch (_: Exception) {
                DetectedFormat.UNKNOWN
            }
        }

        // Check if it is an image file (JPEG, PNG, WebP, BMP)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            return DetectedFormat.IMAGE
        }

        return DetectedFormat.UNKNOWN
    }

    fun convertOfficeFileToPdf(sourceFile: File, outputPdfFile: File, format: DetectedFormat) {
        when (format) {
            DetectedFormat.PPTX -> convertPptxToPdf(sourceFile, outputPdfFile)
            DetectedFormat.DOCX -> convertDocxToPdf(sourceFile, outputPdfFile)
            DetectedFormat.LEGACY_OLE2 -> LegacyOfficePdfConverter.convertOle2ToPdf(sourceFile, outputPdfFile)
            DetectedFormat.ZIP_ARCHIVE -> convertZipArchiveToPdf(sourceFile, outputPdfFile)
            DetectedFormat.IMAGE -> convertSingleImageFileToPdf(sourceFile, outputPdfFile)
            DetectedFormat.UNSUPPORTED_XLSX ->
                throw IllegalArgumentException("Excel (.xlsx) tabloları henüz desteklenmiyor. PDF olarak kaydedip açabilirsiniz.")
            else ->
                throw IllegalArgumentException("Seçilen dosya desteklenen bir PDF, PowerPoint veya Word belgesi değil.")
        }
    }

    private fun convertZipArchiveToPdf(zipFile: File, outputPdfFile: File) {
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()

            // 1. Check if the ZIP contains a PDF, PPTX, DOCX, PPT, or DOC file inside
            val docEntry = entries.firstOrNull {
                val n = it.name.lowercase()
                !n.contains("__macosx") && (
                    n.endsWith(".pdf") || n.endsWith(".pptx") || n.endsWith(".docx") ||
                        n.endsWith(".ppt") || n.endsWith(".doc")
                    )
            }
            if (docEntry != null) {
                val extractedTmp = File(outputPdfFile.parentFile, "zip_ext_${System.nanoTime()}.tmp")
                try {
                    zip.getInputStream(docEntry).use { input ->
                        FileOutputStream(extractedTmp).use { out -> input.copyTo(out) }
                    }
                    val subFormat = detectFormat(extractedTmp)
                    if (subFormat == DetectedFormat.PDF) {
                        if (!PdfRendererHelper.repairOrUnlockPdf(extractedTmp, outputPdfFile)) {
                            extractedTmp.copyTo(outputPdfFile, overwrite = true)
                        }
                        return
                    } else if (subFormat != DetectedFormat.UNKNOWN && subFormat != DetectedFormat.ZIP_ARCHIVE) {
                        convertOfficeFileToPdf(extractedTmp, outputPdfFile, subFormat)
                        return
                    }
                } finally {
                    if (extractedTmp.exists()) extractedTmp.delete()
                }
            }

            // 2. Check if the ZIP contains images (.jpg, .jpeg, .png, .webp)
            val imageEntries = entries.filter {
                val n = it.name.lowercase()
                !n.contains("__macosx") && (
                    n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")
                    )
            }.sortedBy { it.name }

            if (imageEntries.isNotEmpty()) {
                val pdfDoc = PdfDocument()
                try {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    var pageNo = 1
                    for (imgEntry in imageEntries.take(200)) {
                        val bmp = decodeZipBitmap(zip, imgEntry.name, 1600) ?: continue
                        try {
                            val pw = 960
                            val ph = ((bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)) * pw)
                                .roundToInt().coerceIn(360, 1600)
                            val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo++).create())
                            page.canvas.drawColor(Color.WHITE)
                            page.canvas.drawBitmap(
                                bmp,
                                Rect(0, 0, bmp.width, bmp.height),
                                RectF(0f, 0f, pw.toFloat(), ph.toFloat()),
                                paint
                            )
                            pdfDoc.finishPage(page)
                        } finally {
                            bmp.recycle()
                        }
                    }
                    if (pageNo > 1) {
                        FileOutputStream(outputPdfFile).use { out ->
                            pdfDoc.writeTo(out)
                            out.flush()
                            try { out.fd.sync() } catch (_: Exception) {}
                        }
                        return
                    }
                } finally {
                    pdfDoc.close()
                }
            }
        }
        throw IllegalArgumentException("Bu ZIP arşivinin içinde PDF, Sunum veya Word belgesi bulunamadı.")
    }

    private fun convertSingleImageFileToPdf(imageFile: File, outputPdfFile: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Görsel dosyası okunamadı.")
        }
        var sample = 1
        while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(imageFile.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalArgumentException("Görsel dosyası çözümlenemedi.")
        val pdfDoc = PdfDocument()
        try {
            val pw = 960
            val ph = ((bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)) * pw)
                .roundToInt().coerceIn(360, 1600)
            val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawBitmap(
                bmp,
                Rect(0, 0, bmp.width, bmp.height),
                RectF(0f, 0f, pw.toFloat(), ph.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            pdfDoc.finishPage(page)
            FileOutputStream(outputPdfFile).use { out ->
                pdfDoc.writeTo(out)
                out.flush()
                try { out.fd.sync() } catch (_: Exception) {}
            }
        } finally {
            bmp.recycle()
            pdfDoc.close()
        }
    }

    // =========================================================================
    // 1. POWERPOINT (.PPTX) -> MULTI-SLIDE PDF RENDERER
    // =========================================================================

    private data class BoxF(val x: Float, val y: Float, val w: Float, val h: Float)

    private data class PlaceholderSpec(
        val box: BoxF?,
        val defaultFontPt: Float?
    )

    private class PptxTheme(
        val schemeColors: MutableMap<String, Int> = LinkedHashMap()
    ) {
        init {
            // Standard Office default theme colors
            schemeColors["dk1"] = Color.rgb(0, 0, 0)
            schemeColors["lt1"] = Color.rgb(255, 255, 255)
            schemeColors["dk2"] = Color.rgb(31, 73, 125)
            schemeColors["lt2"] = Color.rgb(238, 236, 225)
            schemeColors["accent1"] = Color.rgb(68, 114, 196)
            schemeColors["accent2"] = Color.rgb(237, 125, 49)
            schemeColors["accent3"] = Color.rgb(165, 165, 165)
            schemeColors["accent4"] = Color.rgb(255, 192, 0)
            schemeColors["accent5"] = Color.rgb(91, 155, 213)
            schemeColors["accent6"] = Color.rgb(112, 173, 71)
            schemeColors["hlink"] = Color.rgb(5, 99, 193)
            schemeColors["folHlink"] = Color.rgb(149, 79, 114)
        }

        fun resolveSchemeColor(name: String, clrMap: Map<String, String>): Int? {
            val mapped = clrMap[name] ?: when (name) {
                "tx1" -> "dk1"
                "bg1" -> "lt1"
                "tx2" -> "dk2"
                "bg2" -> "lt2"
                else -> name
            }
            return schemeColors[mapped] ?: schemeColors[name]
        }
    }

    private fun convertPptxToPdf(pptxFile: File, outputPdfFile: File) {
        ZipFile(pptxFile).use { zip ->
            val presDoc = parseXmlEntry(zip, "ppt/presentation.xml")
                ?: throw IllegalArgumentException("PowerPoint sunumu okunamadı.")
            val presRels = parseRelationships(zip, "ppt/_rels/presentation.xml.rels", "ppt")

            // Slide size in EMUs (default 16:9 = 12192000 x 6858000)
            var slideCxEmu = 12192000L
            var slideCyEmu = 6858000L
            findFirstDescendant(presDoc.documentElement, "sldSz")?.let { sldSz ->
                sldSz.attr("cx")?.toLongOrNull()?.takeIf { it > 0 }?.let { slideCxEmu = it }
                sldSz.attr("cy")?.toLongOrNull()?.takeIf { it > 0 }?.let { slideCyEmu = it }
            }

            // Target PDF page width = 960 pt (crisp, fast, exact slide aspect ratio)
            val pageW = 960
            val pageH = ((slideCyEmu.toDouble() / slideCxEmu.toDouble()) * pageW)
                .roundToInt()
                .coerceIn(360, 1600)
            val emuToPtX = pageW.toFloat() / slideCxEmu.toFloat()
            val emuToPtY = pageH.toFloat() / slideCyEmu.toFloat()
            // 1 PowerPoint point = 12700 EMUs; font sizes scale proportionally to slide width
            val ptScale = emuToPtX * 12700f

            // Load theme1.xml if present
            val themePath = presRels.values.firstOrNull { it.contains("theme/") && it.endsWith(".xml") }
                ?: "ppt/theme/theme1.xml"
            val theme = parsePptxTheme(zip, themePath)

            // Resolve ordered slide XML paths
            val slidePaths = ArrayList<String>()
            val sldIdLst = findFirstDescendant(presDoc.documentElement, "sldIdLst")
            if (sldIdLst != null) {
                for (child in sldIdLst.childElements()) {
                    if (child.localTag() == "sldId") {
                        val rId = child.attrNs("id") ?: child.attr("r:id")
                        val target = rId?.let { presRels[it] }
                        if (target != null && zip.getEntry(target) != null) {
                            slidePaths.add(target)
                        }
                    }
                }
            }
            if (slidePaths.isEmpty()) {
                val entries = zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
                    .sortedBy {
                        it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: Int.MAX_VALUE
                    }
                    .toList()
                slidePaths.addAll(entries)
            }
            if (slidePaths.isEmpty()) {
                throw IllegalArgumentException("Sunum içinde slayt bulunamadı.")
            }

            val pdfDoc = PdfDocument()
            try {
                for ((slideIdx, slidePath) in slidePaths.withIndex()) {
                    val slideXml = parseXmlEntry(zip, slidePath) ?: continue
                    val slideBaseDir = slidePath.substringBeforeLast('/', "ppt/slides")
                    val slideRelsPath = "$slideBaseDir/_rels/${slidePath.substringAfterLast('/')}.rels"
                    val slideRels = parseRelationships(zip, slideRelsPath, slideBaseDir)

                    // Resolve slideLayout and slideMaster
                    val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayouts/") && it.endsWith(".xml") }
                    val layoutXml = layoutPath?.let { parseXmlEntry(zip, it) }
                    val layoutBaseDir = layoutPath?.substringBeforeLast('/', "ppt/slideLayouts") ?: "ppt/slideLayouts"
                    val layoutRels = if (layoutPath != null) {
                        parseRelationships(zip, "$layoutBaseDir/_rels/${layoutPath.substringAfterLast('/')}.rels", layoutBaseDir)
                    } else emptyMap()

                    val masterPath = layoutRels.values.firstOrNull { it.contains("slideMasters/") && it.endsWith(".xml") }
                        ?: "ppt/slideMasters/slideMaster1.xml"
                    val masterXml = parseXmlEntry(zip, masterPath)
                    val masterBaseDir = masterPath.substringBeforeLast('/', "ppt/slideMasters")
                    val masterRels = parseRelationships(
                        zip,
                        "$masterBaseDir/_rels/${masterPath.substringAfterLast('/')}.rels",
                        masterBaseDir
                    )

                    val clrMap = parseColorMap(masterXml?.documentElement, slideXml.documentElement)

                    // Collect placeholder bounding boxes from master -> layout
                    val placeholders = LinkedHashMap<String, PlaceholderSpec>()
                    if (masterXml != null) {
                        collectPlaceholders(masterXml.documentElement, emuToPtX, emuToPtY, ptScale, placeholders)
                    }
                    if (layoutXml != null) {
                        collectPlaceholders(layoutXml.documentElement, emuToPtX, emuToPtY, ptScale, placeholders)
                    }

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, slideIdx + 1).create()
                    val page = pdfDoc.startPage(pageInfo)
                    val canvas = page.canvas

                    // 1. Render background (slide -> layout -> master -> white)
                    val bgLuminance = renderSlideBackground(
                        canvas = canvas,
                        zip = zip,
                        pageW = pageW.toFloat(),
                        pageH = pageH.toFloat(),
                        slideRoot = slideXml.documentElement,
                        slideRels = slideRels,
                        layoutRoot = layoutXml?.documentElement,
                        layoutRels = layoutRels,
                        masterRoot = masterXml?.documentElement,
                        masterRels = masterRels,
                        theme = theme,
                        clrMap = clrMap
                    )
                    val defaultTextColor = if (bgLuminance < 0.42f) {
                        Color.WHITE
                    } else {
                        theme.resolveSchemeColor("tx1", clrMap) ?: Color.rgb(15, 23, 42)
                    }

                    // 2. Render decorative (non-placeholder) shapes from master & layout if allowed
                    val showMasterShapes = slideXml.documentElement.attr("showMasterSp") != "0"
                    if (showMasterShapes) {
                        if (masterXml != null && layoutXml?.documentElement?.attr("showMasterSp") != "0") {
                            findFirstDescendant(masterXml.documentElement, "spTree")?.let { spTree ->
                                renderSpTree(
                                    canvas = canvas,
                                    zip = zip,
                                    spTree = spTree,
                                    rels = masterRels,
                                    theme = theme,
                                    clrMap = clrMap,
                                    placeholders = placeholders,
                                    emuToPtX = emuToPtX,
                                    emuToPtY = emuToPtY,
                                    ptScale = ptScale,
                                    pageW = pageW.toFloat(),
                                    pageH = pageH.toFloat(),
                                    defaultTextColor = defaultTextColor,
                                    skipPlaceholders = true,
                                    parentTransform = null
                                )
                            }
                        }
                        if (layoutXml != null) {
                            findFirstDescendant(layoutXml.documentElement, "spTree")?.let { spTree ->
                                renderSpTree(
                                    canvas = canvas,
                                    zip = zip,
                                    spTree = spTree,
                                    rels = layoutRels,
                                    theme = theme,
                                    clrMap = clrMap,
                                    placeholders = placeholders,
                                    emuToPtX = emuToPtX,
                                    emuToPtY = emuToPtY,
                                    ptScale = ptScale,
                                    pageW = pageW.toFloat(),
                                    pageH = pageH.toFloat(),
                                    defaultTextColor = defaultTextColor,
                                    skipPlaceholders = true,
                                    parentTransform = null
                                )
                            }
                        }
                    }

                    // 3. Render actual slide elements in Z-order
                    findFirstDescendant(slideXml.documentElement, "spTree")?.let { spTree ->
                        renderSpTree(
                            canvas = canvas,
                            zip = zip,
                            spTree = spTree,
                            rels = slideRels,
                            theme = theme,
                            clrMap = clrMap,
                            placeholders = placeholders,
                            emuToPtX = emuToPtX,
                            emuToPtY = emuToPtY,
                            ptScale = ptScale,
                            pageW = pageW.toFloat(),
                            pageH = pageH.toFloat(),
                            defaultTextColor = defaultTextColor,
                            skipPlaceholders = false,
                            parentTransform = null
                        )
                    }

                    pdfDoc.finishPage(page)
                }

                FileOutputStream(outputPdfFile).use { out ->
                    pdfDoc.writeTo(out)
                    out.flush()
                    try { out.fd.sync() } catch (_: Exception) {}
                }
            } finally {
                pdfDoc.close()
            }
        }
    }

    private data class GroupTransform(
        val chOffX: Float,
        val chOffY: Float,
        val chExtW: Float,
        val chExtH: Float,
        val dstBox: BoxF
    ) {
        fun mapBox(raw: BoxF): BoxF {
            if (chExtW <= 0f || chExtH <= 0f) return raw
            val scaleX = dstBox.w / chExtW
            val scaleY = dstBox.h / chExtH
            return BoxF(
                x = dstBox.x + (raw.x - chOffX) * scaleX,
                y = dstBox.y + (raw.y - chOffY) * scaleY,
                w = raw.w * scaleX,
                h = raw.h * scaleY
            )
        }
    }

    private fun renderSpTree(
        canvas: Canvas,
        zip: ZipFile,
        spTree: Element,
        rels: Map<String, String>,
        theme: PptxTheme,
        clrMap: Map<String, String>,
        placeholders: Map<String, PlaceholderSpec>,
        emuToPtX: Float,
        emuToPtY: Float,
        ptScale: Float,
        pageW: Float,
        pageH: Float,
        defaultTextColor: Int,
        skipPlaceholders: Boolean,
        parentTransform: GroupTransform?
    ) {
        for (el in spTree.childElements()) {
            when (el.localTag()) {
                "AlternateContent" -> {
                    val branch = el.firstChildByTag("Fallback") ?: el.firstChildByTag("Choice")
                    if (branch != null) {
                        renderSpTree(
                            canvas, zip, branch, rels, theme, clrMap, placeholders,
                            emuToPtX, emuToPtY, ptScale, pageW, pageH,
                            defaultTextColor, skipPlaceholders, parentTransform
                        )
                    }
                }

                "grpSp" -> {
                    val grpPr = el.firstChildByTag("grpSpPr")
                    val xfrm = grpPr?.firstChildByTag("xfrm")
                    val off = xfrm?.firstChildByTag("off")
                    val ext = xfrm?.firstChildByTag("ext")
                    val chOff = xfrm?.firstChildByTag("chOff")
                    val chExt = xfrm?.firstChildByTag("chExt")

                    val nextTransform = if (off != null && ext != null && chOff != null && chExt != null) {
                        val rawDst = BoxF(
                            x = (off.attr("x")?.toLongOrNull() ?: 0L) * emuToPtX,
                            y = (off.attr("y")?.toLongOrNull() ?: 0L) * emuToPtY,
                            w = (ext.attr("cx")?.toLongOrNull() ?: 0L) * emuToPtX,
                            h = (ext.attr("cy")?.toLongOrNull() ?: 0L) * emuToPtY
                        )
                        val mappedDst = parentTransform?.mapBox(rawDst) ?: rawDst
                        GroupTransform(
                            chOffX = (chOff.attr("x")?.toLongOrNull() ?: 0L) * emuToPtX,
                            chOffY = (chOff.attr("y")?.toLongOrNull() ?: 0L) * emuToPtY,
                            chExtW = ((chExt.attr("cx")?.toLongOrNull() ?: 1L) * emuToPtX).coerceAtLeast(1f),
                            chExtH = ((chExt.attr("cy")?.toLongOrNull() ?: 1L) * emuToPtY).coerceAtLeast(1f),
                            dstBox = mappedDst
                        )
                    } else parentTransform

                    renderSpTree(
                        canvas, zip, el, rels, theme, clrMap, placeholders,
                        emuToPtX, emuToPtY, ptScale, pageW, pageH,
                        defaultTextColor, skipPlaceholders, nextTransform
                    )
                }

                "pic" -> {
                    val nvPicPr = el.firstChildByTag("nvPicPr")
                    val ph = nvPicPr?.firstChildByTag("nvPr")?.firstChildByTag("ph")
                    if (skipPlaceholders && ph != null) continue

                    val spPr = el.firstChildByTag("spPr")
                    val rawBox = extractShapeBox(spPr, ph, placeholders, emuToPtX, emuToPtY, pageW, pageH)
                        ?: continue
                    val box = parentTransform?.mapBox(rawBox) ?: rawBox
                    if (box.w <= 1f || box.h <= 1f) continue

                    val blipFill = el.firstChildByTag("blipFill") ?: spPr?.firstChildByTag("blipFill")
                    val blip = blipFill?.firstChildByTag("blip")
                    val rEmbed = blip?.attrNs("embed") ?: blip?.attr("r:embed")
                    val mediaPath = rEmbed?.let { rels[it] }
                    if (mediaPath != null) {
                        drawZipPicture(canvas, zip, mediaPath, box, blipFill)
                    }
                }

                "graphicFrame" -> {
                    if (skipPlaceholders) continue
                    val xfrm = el.firstChildByTag("xfrm")
                    val rawBox = parseXfrmBox(xfrm, emuToPtX, emuToPtY) ?: continue
                    val box = parentTransform?.mapBox(rawBox) ?: rawBox
                    val tbl = findFirstDescendant(el, "tbl")
                    if (tbl != null && box.w > 4f && box.h > 4f) {
                        renderPptxTable(
                            canvas, tbl, box, theme, clrMap,
                            emuToPtX, emuToPtY, ptScale, defaultTextColor
                        )
                    }
                }

                "sp", "cxnSp" -> {
                    val nvSpPr = el.firstChildByTag("nvSpPr") ?: el.firstChildByTag("nvCxnSpPr")
                    val ph = nvSpPr?.firstChildByTag("nvPr")?.firstChildByTag("ph")
                    if (skipPlaceholders && ph != null) continue

                    val spPr = el.firstChildByTag("spPr")
                    val rawBox = extractShapeBox(spPr, ph, placeholders, emuToPtX, emuToPtY, pageW, pageH)
                        ?: continue
                    val box = parentTransform?.mapBox(rawBox) ?: rawBox
                    if (box.w <= 0.5f && box.h <= 0.5f) continue

                    renderPptxShapeAndText(
                        canvas = canvas,
                        zip = zip,
                        shapeEl = el,
                        spPr = spPr,
                        ph = ph,
                        box = box,
                        rels = rels,
                        theme = theme,
                        clrMap = clrMap,
                        placeholders = placeholders,
                        ptScale = ptScale,
                        defaultTextColor = defaultTextColor
                    )
                }
            }
        }
    }

    private fun renderPptxShapeAndText(
        canvas: Canvas,
        zip: ZipFile,
        shapeEl: Element,
        spPr: Element?,
        ph: Element?,
        box: BoxF,
        rels: Map<String, String>,
        theme: PptxTheme,
        clrMap: Map<String, String>,
        placeholders: Map<String, PlaceholderSpec>,
        ptScale: Float,
        defaultTextColor: Int
    ) {
        val rect = RectF(box.x, box.y, box.x + box.w, box.y + box.h)
        val prstGeom = spPr?.firstChildByTag("prstGeom")?.attr("prst") ?: "rect"

        // 1. Shape Fill
        var shapeFillColor: Int? = null
        if (spPr != null && spPr.firstChildByTag("noFill") == null) {
            val solidFill = spPr.firstChildByTag("solidFill")
            val gradFill = spPr.firstChildByTag("gradFill")
            val blipFill = spPr.firstChildByTag("blipFill")

            if (solidFill != null) {
                shapeFillColor = resolveDrawingColor(solidFill, theme, clrMap)
                if (shapeFillColor != null) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = shapeFillColor
                        style = Paint.Style.FILL
                    }
                    drawGeometry(canvas, rect, prstGeom, fillPaint)
                }
            } else if (gradFill != null) {
                val stops = parseGradientColors(gradFill, theme, clrMap)
                if (stops.size >= 2) {
                    shapeFillColor = stops.first()
                    val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        shader = LinearGradient(
                            rect.left, rect.top, rect.left, rect.bottom,
                            stops.first(), stops.last(), Shader.TileMode.CLAMP
                        )
                    }
                    drawGeometry(canvas, rect, prstGeom, gradPaint)
                }
            } else if (blipFill != null) {
                val blip = blipFill.firstChildByTag("blip")
                val rId = blip?.attrNs("embed") ?: blip?.attr("r:embed")
                val mediaPath = rId?.let { rels[it] }
                if (mediaPath != null) {
                    drawZipPicture(canvas, zip, mediaPath, box, blipFill)
                }
            } else {
                // Check shape style reference <p:style><a:fillRef>
                val fillRef = shapeEl.firstChildByTag("style")?.firstChildByTag("fillRef")
                val idx = fillRef?.attr("idx")?.toIntOrNull() ?: 0
                if (fillRef != null && idx > 0) {
                    val styleColor = resolveDrawingColor(fillRef, theme, clrMap)
                    if (styleColor != null && Color.alpha(styleColor) > 0) {
                        shapeFillColor = styleColor
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = styleColor
                            style = Paint.Style.FILL
                        }
                        drawGeometry(canvas, rect, prstGeom, fillPaint)
                    }
                }
            }
        }

        // 2. Shape Outline / Line
        val ln = spPr?.firstChildByTag("ln")
        if (ln != null && ln.firstChildByTag("noFill") == null) {
            val lnColor = ln.firstChildByTag("solidFill")?.let { resolveDrawingColor(it, theme, clrMap) }
                ?: shapeEl.firstChildByTag("style")?.firstChildByTag("lnRef")?.let { resolveDrawingColor(it, theme, clrMap) }
            if (lnColor != null) {
                val widthEmu = ln.attr("w")?.toLongOrNull() ?: 12700L
                val strokePt = ((widthEmu / 12700f) * ptScale).coerceIn(0.8f, 8f)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = lnColor
                    style = Paint.Style.STROKE
                    strokeWidth = strokePt
                }
                if (prstGeom == "line" || shapeEl.localTag() == "cxnSp") {
                    canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, strokePaint)
                } else {
                    drawGeometry(canvas, rect, prstGeom, strokePaint)
                }
            }
        }

        // 3. Shape Text (<p:txBody>)
        val txBody = shapeEl.firstChildByTag("txBody") ?: return
        val effectiveDefaultTextColor = if (shapeFillColor != null && Color.alpha(shapeFillColor) > 180) {
            if (computeLuminance(shapeFillColor) < 0.45f) Color.WHITE else Color.rgb(15, 23, 42)
        } else {
            // Also inspect <p:style><a:fontRef>
            shapeEl.firstChildByTag("style")?.firstChildByTag("fontRef")
                ?.let { resolveDrawingColor(it, theme, clrMap) }
                ?: defaultTextColor
        }

        val phType = ph?.attr("type")
        val phKey = resolvePlaceholderKey(ph)
        val inheritedFontPt = phKey?.let { placeholders[it]?.defaultFontPt }
            ?: when (phType) {
                "title", "ctrTitle" -> 28f * ptScale
                "subTitle" -> 18f * ptScale
                else -> 16f * ptScale
            }

        renderTxBodyInBox(
            canvas = canvas,
            txBody = txBody,
            box = box,
            theme = theme,
            clrMap = clrMap,
            ptScale = ptScale,
            fallbackFontPt = inheritedFontPt.coerceIn(9f, 44f),
            fallbackColor = effectiveDefaultTextColor,
            defaultBold = (phType == "title" || phType == "ctrTitle")
        )
    }

    private fun renderTxBodyInBox(
        canvas: Canvas,
        txBody: Element,
        box: BoxF,
        theme: PptxTheme,
        clrMap: Map<String, String>,
        ptScale: Float,
        fallbackFontPt: Float,
        fallbackColor: Int,
        defaultBold: Boolean = false
    ) {
        val bodyPr = txBody.firstChildByTag("bodyPr")
        val padL = ((bodyPr?.attr("lIns")?.toLongOrNull() ?: 91440L) / 12700f) * ptScale
        val padR = ((bodyPr?.attr("rIns")?.toLongOrNull() ?: 91440L) / 12700f) * ptScale
        val padT = ((bodyPr?.attr("tIns")?.toLongOrNull() ?: 45720L) / 12700f) * ptScale
        val padB = ((bodyPr?.attr("bIns")?.toLongOrNull() ?: 45720L) / 12700f) * ptScale
        val anchor = bodyPr?.attr("anchor") ?: "t"

        val normAutofit = bodyPr?.firstChildByTag("normAutofit")
        val explicitFontScale = (normAutofit?.attr("fontScale")?.toIntOrNull() ?: 100000) / 100000f

        val availW = (box.w - padL - padR).coerceAtLeast(24f)
        val availH = (box.h - padT - padB).coerceAtLeast(14f)

        val paragraphs = txBody.childElements().filter { it.localTag() == "p" }
        if (paragraphs.isEmpty()) return

        // Check if there is any visible text at all
        val hasAnyText = paragraphs.any { p -> collectParagraphPlainCheck(p) }
        if (!hasAnyText) return

        // Try rendering at explicitFontScale; if overflowing box height, progressively shrink down to 0.58x
        var scaleFactor = explicitFontScale.coerceIn(0.5f, 1.0f)
        var builtParas = buildPptxParagraphLayouts(
            paragraphs, availW.toInt(), theme, clrMap, ptScale * scaleFactor, fallbackFontPt * scaleFactor, fallbackColor, defaultBold
        )
        var totalTextH = builtParas.sumOf { it.totalHeight.toDouble() }.toFloat()
        var shrinkAttempts = 0
        while (totalTextH > availH * 1.06f && scaleFactor > 0.60f && shrinkAttempts < 4) {
            val ratio = (availH / totalTextH).coerceIn(0.72f, 0.88f)
            scaleFactor = (scaleFactor * ratio).coerceAtLeast(0.58f)
            builtParas = buildPptxParagraphLayouts(
                paragraphs, availW.toInt(), theme, clrMap, ptScale * scaleFactor, fallbackFontPt * scaleFactor, fallbackColor, defaultBold
            )
            totalTextH = builtParas.sumOf { it.totalHeight.toDouble() }.toFloat()
            shrinkAttempts++
        }

        var startY = when (anchor) {
            "ctr" -> box.y + padT + ((availH - totalTextH) / 2f).coerceAtLeast(0f)
            "b" -> box.y + padT + (availH - totalTextH).coerceAtLeast(0f)
            else -> box.y + padT
        }

        canvas.save()
        canvas.clipRect(box.x, box.y, box.x + box.w, box.y + box.h + 4f)
        for (pl in builtParas) {
            startY += pl.spaceBefore
            if (pl.layout != null) {
                canvas.save()
                canvas.translate(box.x + padL + pl.indentLeft, startY)
                pl.layout.draw(canvas)
                canvas.restore()
                startY += pl.layout.height
            } else {
                startY += pl.emptyLineHeight
            }
            startY += pl.spaceAfter
        }
        canvas.restore()
    }

    private data class BuiltParaLayout(
        val layout: StaticLayout?,
        val indentLeft: Float,
        val spaceBefore: Float,
        val spaceAfter: Float,
        val emptyLineHeight: Float
    ) {
        val totalHeight: Float
            get() = spaceBefore + (layout?.height?.toFloat() ?: emptyLineHeight) + spaceAfter
    }

    private fun buildPptxParagraphLayouts(
        paragraphs: List<Element>,
        availWidthPx: Int,
        theme: PptxTheme,
        clrMap: Map<String, String>,
        effectivePtScale: Float,
        fallbackFontPt: Float,
        fallbackColor: Int,
        defaultBold: Boolean
    ): List<BuiltParaLayout> {
        val out = ArrayList<BuiltParaLayout>(paragraphs.size)
        var autoNumCounter = 1

        val basePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fallbackColor
            textSize = fallbackFontPt.coerceAtLeast(8f)
            typeface = Typeface.DEFAULT
        }

        for (p in paragraphs) {
            val pPr = p.firstChildByTag("pPr")
            val defRPr = pPr?.firstChildByTag("defRPr")
            val lvl = pPr?.attr("lvl")?.toIntOrNull()?.coerceIn(0, 5) ?: 0
            val indentLeft = (lvl * 18f * effectivePtScale).coerceAtMost(availWidthPx * 0.4f)

            val algn = when (pPr?.attr("algn")) {
                "ctr" -> Layout.Alignment.ALIGN_CENTER
                "r" -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }

            val defSizeHundredths = defRPr?.attr("sz")?.toFloatOrNull()
            val paraFontPt = if (defSizeHundredths != null) {
                (defSizeHundredths / 100f) * effectivePtScale
            } else {
                fallbackFontPt
            }
            val paraColor = defRPr?.firstChildByTag("solidFill")?.let { resolveDrawingColor(it, theme, clrMap) }
                ?: fallbackColor
            val paraBold = (defRPr?.attr("b") == "1" || defRPr?.attr("b") == "true") || defaultBold

            val ssb = SpannableStringBuilder()

            // Append runs & fields & line breaks
            for (child in p.childElements()) {
                when (child.localTag()) {
                    "r", "fld" -> {
                        val rPr = child.firstChildByTag("rPr")
                        val text = child.firstChildByTag("t")?.textContent.orEmpty()
                        if (text.isNotEmpty()) {
                            val start = ssb.length
                            ssb.append(text)
                            val end = ssb.length

                            val runSz = rPr?.attr("sz")?.toFloatOrNull()
                            val fontPt = if (runSz != null) {
                                ((runSz / 100f) * effectivePtScale).coerceIn(7f, 64f)
                            } else {
                                paraFontPt.coerceIn(7f, 64f)
                            }
                            val runColor = rPr?.firstChildByTag("solidFill")
                                ?.let { resolveDrawingColor(it, theme, clrMap) }
                                ?: paraColor
                            val isBold = (rPr?.attr("b") == "1" || rPr?.attr("b") == "true") ||
                                (rPr?.attr("b") == null && paraBold)
                            val isItalic = rPr?.attr("i") == "1" || rPr?.attr("i") == "true"
                            val isUnderline = rPr?.attr("u") != null && rPr.attr("u") != "none"

                            ssb.setSpan(ExactFloatSizeSpan(fontPt), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            ssb.setSpan(ForegroundColorSpan(runColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            val tfStyle = when {
                                isBold && isItalic -> Typeface.BOLD_ITALIC
                                isBold -> Typeface.BOLD
                                isItalic -> Typeface.ITALIC
                                else -> Typeface.NORMAL
                            }
                            if (tfStyle != Typeface.NORMAL) {
                                ssb.setSpan(StyleSpan(tfStyle), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            if (isUnderline) {
                                ssb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }
                    }
                    "br" -> ssb.append("\n")
                    "AlternateContent", "m" -> {
                        val txt = child.textContent?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            val start = ssb.length
                            ssb.append(txt)
                            val end = ssb.length
                            ssb.setSpan(ExactFloatSizeSpan(paraFontPt.coerceIn(7f, 64f)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            ssb.setSpan(ForegroundColorSpan(paraColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                }
            }

            if (ssb.isEmpty()) {
                autoNumCounter = 1
                out.add(
                    BuiltParaLayout(
                        layout = null,
                        indentLeft = indentLeft,
                        spaceBefore = 0f,
                        spaceAfter = 0f,
                        emptyLineHeight = paraFontPt * 0.55f
                    )
                )
                continue
            }

            // Prepend bullet / numbering if specified on <a:pPr>
            val hasBuNone = pPr?.firstChildByTag("buNone") != null
            val buChar = pPr?.firstChildByTag("buChar")?.attr("char")
            val buAutoNum = pPr?.firstChildByTag("buAutoNum")
            val bulletPrefix = when {
                hasBuNone -> null
                buAutoNum != null -> "${autoNumCounter++}. "
                buChar != null -> "$buChar  "
                lvl > 0 -> "•  "
                else -> null
            }
            if (bulletPrefix != null && ssb.isNotBlank()) {
                ssb.insert(0, bulletPrefix)
                ssb.setSpan(ExactFloatSizeSpan(paraFontPt.coerceIn(7f, 64f)), 0, bulletPrefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.setSpan(ForegroundColorSpan(paraColor), 0, bulletPrefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                autoNumCounter = 1
            }

            val paraWidth = (availWidthPx - indentLeft.toInt()).coerceAtLeast(20)
            val layout = StaticLayout.Builder
                .obtain(ssb, 0, ssb.length, basePaint, paraWidth)
                .setAlignment(algn)
                .setLineSpacing(1f, 1.12f)
                .setIncludePad(false)
                .build()

            out.add(
                BuiltParaLayout(
                    layout = layout,
                    indentLeft = indentLeft,
                    spaceBefore = 2f * effectivePtScale,
                    spaceAfter = 3f * effectivePtScale,
                    emptyLineHeight = 0f
                )
            )
        }
        return out
    }

    private fun renderPptxTable(
        canvas: Canvas,
        tbl: Element,
        box: BoxF,
        theme: PptxTheme,
        clrMap: Map<String, String>,
        emuToPtX: Float,
        emuToPtY: Float,
        ptScale: Float,
        defaultTextColor: Int
    ) {
        val tblGrid = tbl.firstChildByTag("tblGrid")
        val rawColWidths = tblGrid?.childElements()
            ?.filter { it.localTag() == "gridCol" }
            ?.map { ((it.attr("w")?.toLongOrNull() ?: 1000000L) * emuToPtX).coerceAtLeast(16f) }
            .orEmpty()
        val rows = tbl.childElements().filter { it.localTag() == "tr" }
        if (rows.isEmpty()) return

        val colCount = maxOf(
            rawColWidths.size,
            rows.maxOfOrNull { r -> r.childElements().count { it.localTag() == "tc" } } ?: 1
        ).coerceAtLeast(1)

        val totalGridW = rawColWidths.sum().takeIf { it > 1f } ?: box.w
        val colWidths = if (rawColWidths.size == colCount) {
            rawColWidths.map { (it / totalGridW) * box.w }
        } else {
            List(colCount) { box.w / colCount }
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 190, 205)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        var curY = box.y
        val defaultRowH = (box.h / rows.size.coerceAtLeast(1)).coerceAtLeast(18f)

        for ((rowIdx, tr) in rows.withIndex()) {
            val rowH = tr.attr("h")?.toLongOrNull()?.let { (it * emuToPtY).coerceAtLeast(16f) } ?: defaultRowH
            val cells = tr.childElements().filter { it.localTag() == "tc" }
            var curX = box.x
            var colIdx = 0

            for (tc in cells) {
                if (colIdx >= colCount) break
                val gridSpan = tc.attr("gridSpan")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val hMerge = tc.attr("hMerge") == "1" || tc.attr("hMerge") == "true"
                val vMerge = tc.attr("vMerge") == "1" || tc.attr("vMerge") == "true"

                var cellW = 0f
                for (k in colIdx until (colIdx + gridSpan).coerceAtMost(colCount)) {
                    cellW += colWidths[k]
                }

                if (!hMerge && !vMerge && cellW > 2f) {
                    val cellRect = RectF(curX, curY, curX + cellW, curY + rowH)
                    val tcPr = tc.firstChildByTag("tcPr")
                    val cellColor = tcPr?.firstChildByTag("solidFill")
                        ?.let { resolveDrawingColor(it, theme, clrMap) }
                        ?: if (rowIdx == 0) {
                            theme.resolveSchemeColor("accent1", clrMap)
                        } else if (rowIdx % 2 == 1) {
                            Color.rgb(241, 245, 249)
                        } else {
                            Color.WHITE
                        }

                    if (cellColor != null) {
                        fillPaint.color = cellColor
                        canvas.drawRect(cellRect, fillPaint)
                    }
                    canvas.drawRect(cellRect, borderPaint)

                    val cellTextColor = if (cellColor != null && computeLuminance(cellColor) < 0.45f) {
                        Color.WHITE
                    } else {
                        defaultTextColor
                    }
                    tc.firstChildByTag("txBody")?.let { txBody ->
                        renderTxBodyInBox(
                            canvas = canvas,
                            txBody = txBody,
                            box = BoxF(curX + 3f, curY + 2f, (cellW - 6f).coerceAtLeast(12f), (rowH - 4f).coerceAtLeast(12f)),
                            theme = theme,
                            clrMap = clrMap,
                            ptScale = ptScale,
                            fallbackFontPt = (12f * ptScale).coerceIn(8f, 18f),
                            fallbackColor = cellTextColor,
                            defaultBold = (rowIdx == 0)
                        )
                    }
                }

                curX += colWidths[colIdx]
                colIdx++
            }
            curY += rowH
        }
    }

    private fun renderSlideBackground(
        canvas: Canvas,
        zip: ZipFile,
        pageW: Float,
        pageH: Float,
        slideRoot: Element?,
        slideRels: Map<String, String>,
        layoutRoot: Element?,
        layoutRels: Map<String, String>,
        masterRoot: Element?,
        masterRels: Map<String, String>,
        theme: PptxTheme,
        clrMap: Map<String, String>
    ): Float {
        val fullRect = RectF(0f, 0f, pageW, pageH)
        val candidates = listOf(
            slideRoot to slideRels,
            layoutRoot to layoutRels,
            masterRoot to masterRels
        )

        for ((root, rels) in candidates) {
            val bg = root?.let { findFirstDescendant(it, "bg") } ?: continue
            val bgPr = bg.firstChildByTag("bgPr")
            val bgRef = bg.firstChildByTag("bgRef")

            if (bgPr != null) {
                val solid = bgPr.firstChildByTag("solidFill")
                if (solid != null) {
                    val col = resolveDrawingColor(solid, theme, clrMap)
                    if (col != null) {
                        canvas.drawColor(col)
                        return computeLuminance(col)
                    }
                }
                val grad = bgPr.firstChildByTag("gradFill")
                if (grad != null) {
                    val stops = parseGradientColors(grad, theme, clrMap)
                    if (stops.size >= 2) {
                        val p = Paint().apply {
                            shader = LinearGradient(0f, 0f, 0f, pageH, stops.first(), stops.last(), Shader.TileMode.CLAMP)
                        }
                        canvas.drawRect(fullRect, p)
                        return computeLuminance(stops.first())
                    }
                }
                val blipFill = bgPr.firstChildByTag("blipFill")
                if (blipFill != null) {
                    val blip = blipFill.firstChildByTag("blip")
                    val rId = blip?.attrNs("embed") ?: blip?.attr("r:embed")
                    val mediaPath = rId?.let { rels[it] }
                    if (mediaPath != null) {
                        canvas.drawColor(Color.WHITE)
                        drawZipPicture(canvas, zip, mediaPath, BoxF(0f, 0f, pageW, pageH), blipFill)
                        return 0.7f
                    }
                }
            }
            if (bgRef != null) {
                val col = resolveDrawingColor(bgRef, theme, clrMap)
                if (col != null) {
                    canvas.drawColor(col)
                    return computeLuminance(col)
                }
            }
        }

        canvas.drawColor(Color.WHITE)
        return 1.0f
    }

    private fun drawZipPicture(
        canvas: Canvas,
        zip: ZipFile,
        entryPath: String,
        box: BoxF,
        blipFill: Element?
    ) {
        val bmp = decodeZipBitmap(zip, entryPath, 1600) ?: return
        try {
            val srcRectEl = blipFill?.firstChildByTag("srcRect")
            val lCrop = (srcRectEl?.attr("l")?.toIntOrNull() ?: 0).coerceIn(0, 90000) / 100000f
            val tCrop = (srcRectEl?.attr("t")?.toIntOrNull() ?: 0).coerceIn(0, 90000) / 100000f
            val rCrop = (srcRectEl?.attr("r")?.toIntOrNull() ?: 0).coerceIn(0, 90000) / 100000f
            val bCrop = (srcRectEl?.attr("b")?.toIntOrNull() ?: 0).coerceIn(0, 90000) / 100000f

            val srcLeft = (bmp.width * lCrop).toInt().coerceIn(0, bmp.width - 1)
            val srcTop = (bmp.height * tCrop).toInt().coerceIn(0, bmp.height - 1)
            val srcRight = (bmp.width * (1f - rCrop)).toInt().coerceIn(srcLeft + 1, bmp.width)
            val srcBottom = (bmp.height * (1f - bCrop)).toInt().coerceIn(srcTop + 1, bmp.height)

            val dst = RectF(box.x, box.y, box.x + box.w, box.y + box.h)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, Rect(srcLeft, srcTop, srcRight, srcBottom), dst, paint)
        } finally {
            bmp.recycle()
        }
    }

    private fun drawGeometry(canvas: Canvas, rect: RectF, prst: String, paint: Paint) {
        when (prst) {
            "ellipse" -> canvas.drawOval(rect, paint)
            "roundRect" -> {
                val r = minOf(rect.width(), rect.height()) * 0.12f
                canvas.drawRoundRect(rect, r, r, paint)
            }
            else -> canvas.drawRect(rect, paint)
        }
    }

    private fun collectPlaceholders(
        root: Element,
        emuToPtX: Float,
        emuToPtY: Float,
        ptScale: Float,
        out: MutableMap<String, PlaceholderSpec>
    ) {
        val spTree = findFirstDescendant(root, "spTree") ?: return
        for (el in spTree.childElements()) {
            if (el.localTag() != "sp" && el.localTag() != "pic") continue
            val nvPr = el.firstChildByTag("nvSpPr")?.firstChildByTag("nvPr")
                ?: el.firstChildByTag("nvPicPr")?.firstChildByTag("nvPr")
            val ph = nvPr?.firstChildByTag("ph") ?: continue
            val spPr = el.firstChildByTag("spPr")
            val box = parseXfrmBox(spPr?.firstChildByTag("xfrm"), emuToPtX, emuToPtY)

            val lstStyle = el.firstChildByTag("txBody")?.firstChildByTag("lstStyle")
            val lvl1pPr = lstStyle?.firstChildByTag("lvl1pPr")
            val defSz = lvl1pPr?.firstChildByTag("defRPr")?.attr("sz")?.toFloatOrNull()
                ?.let { (it / 100f) * ptScale }

            val keyByIdx = ph.attr("idx")?.let { "idx:$it" }
            val keyByType = ph.attr("type")?.let { "type:$it" }
            val prevByType = keyByType?.let { out[it] } ?: out["type:body"]
            if (keyByIdx != null) {
                val prev = out[keyByIdx]
                out[keyByIdx] = PlaceholderSpec(
                    box = box ?: prev?.box ?: prevByType?.box,
                    defaultFontPt = defSz ?: prev?.defaultFontPt ?: prevByType?.defaultFontPt
                )
            }
            if (keyByType != null) {
                val prev = out[keyByType]
                out[keyByType] = PlaceholderSpec(
                    box = box ?: prev?.box ?: prevByType?.box,
                    defaultFontPt = defSz ?: prev?.defaultFontPt ?: prevByType?.defaultFontPt
                )
            }
        }
    }

    private fun resolvePlaceholderKey(ph: Element?): String? {
        if (ph == null) return null
        val idx = ph.attr("idx")
        val type = ph.attr("type")
        return when {
            idx != null -> "idx:$idx"
            type != null -> "type:$type"
            else -> "type:body"
        }
    }

    private fun extractShapeBox(
        spPr: Element?,
        ph: Element?,
        placeholders: Map<String, PlaceholderSpec>,
        emuToPtX: Float,
        emuToPtY: Float,
        pageW: Float,
        pageH: Float
    ): BoxF? {
        val explicit = parseXfrmBox(spPr?.firstChildByTag("xfrm"), emuToPtX, emuToPtY)
        if (explicit != null) return explicit

        if (ph != null) {
            val byIdx = ph.attr("idx")?.let { placeholders["idx:$it"]?.box }
            if (byIdx != null) return byIdx
            val phType = ph.attr("type") ?: "body"
            val byType = placeholders["type:$phType"]?.box
            if (byType != null) return byType

            return when (phType) {
                "title", "ctrTitle" -> BoxF(pageW * 0.06f, pageH * 0.06f, pageW * 0.88f, pageH * 0.18f)
                "subTitle" -> BoxF(pageW * 0.10f, pageH * 0.28f, pageW * 0.80f, pageH * 0.20f)
                "ftr", "sldNum", "dt" -> BoxF(pageW * 0.72f, pageH * 0.91f, pageW * 0.22f, pageH * 0.06f)
                else -> BoxF(pageW * 0.06f, pageH * 0.24f, pageW * 0.88f, pageH * 0.68f)
            }
        }
        return null
    }

    private fun parseXfrmBox(xfrm: Element?, emuToPtX: Float, emuToPtY: Float): BoxF? {
        if (xfrm == null) return null
        val off = xfrm.firstChildByTag("off") ?: return null
        val ext = xfrm.firstChildByTag("ext") ?: return null
        val x = (off.attr("x")?.toLongOrNull() ?: return null) * emuToPtX
        val y = (off.attr("y")?.toLongOrNull() ?: return null) * emuToPtY
        val w = (ext.attr("cx")?.toLongOrNull() ?: return null) * emuToPtX
        val h = (ext.attr("cy")?.toLongOrNull() ?: return null) * emuToPtY
        return BoxF(x, y, w, h)
    }

    private fun parsePptxTheme(zip: ZipFile, themePath: String): PptxTheme {
        val theme = PptxTheme()
        val doc = parseXmlEntry(zip, themePath) ?: return theme
        val clrScheme = findFirstDescendant(doc.documentElement, "clrScheme") ?: return theme
        for (child in clrScheme.childElements()) {
            val name = child.localTag()
            val srgb = child.firstChildByTag("srgbClr")?.attr("val")
                ?: child.firstChildByTag("sysClr")?.attr("lastClr")
            if (srgb != null) {
                parseHexRgb(srgb)?.let { theme.schemeColors[name] = it }
            }
        }
        return theme
    }

    private fun parseColorMap(masterRoot: Element?, slideRoot: Element?): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val masterMap = masterRoot?.firstChildByTag("clrMap")
        if (masterMap != null) {
            val attrs = masterMap.attributes
            for (i in 0 until attrs.length) {
                val a = attrs.item(i)
                map[a.nodeName.substringAfter(':')] = a.nodeValue
            }
        }
        val overrideMap = slideRoot?.firstChildByTag("clrMapOvr")?.firstChildByTag("overrideClrMapping")
        if (overrideMap != null) {
            val attrs = overrideMap.attributes
            for (i in 0 until attrs.length) {
                val a = attrs.item(i)
                map[a.nodeName.substringAfter(':')] = a.nodeValue
            }
        }
        return map
    }

    private fun resolveDrawingColor(container: Element, theme: PptxTheme, clrMap: Map<String, String>): Int? {
        val srgbEl = container.firstChildByTag("srgbClr")
        if (srgbEl != null) {
            val base = parseHexRgb(srgbEl.attr("val")) ?: return null
            return applyColorTransforms(base, srgbEl)
        }
        val schemeEl = container.firstChildByTag("schemeClr")
        if (schemeEl != null) {
            val key = schemeEl.attr("val") ?: return null
            val base = theme.resolveSchemeColor(key, clrMap) ?: return null
            return applyColorTransforms(base, schemeEl)
        }
        val prstEl = container.firstChildByTag("prstClr")
        if (prstEl != null) {
            val base = when (prstEl.attr("val")?.lowercase()) {
                "white" -> Color.WHITE
                "black" -> Color.BLACK
                "red" -> Color.RED
                "blue" -> Color.BLUE
                "green" -> Color.rgb(22, 163, 74)
                "yellow" -> Color.rgb(250, 204, 21)
                "gray", "grey" -> Color.GRAY
                else -> null
            } ?: return null
            return applyColorTransforms(base, prstEl)
        }
        return null
    }

    private fun parseGradientColors(gradFill: Element, theme: PptxTheme, clrMap: Map<String, String>): List<Int> {
        val gsLst = gradFill.firstChildByTag("gsLst") ?: return emptyList()
        return gsLst.childElements()
            .filter { it.localTag() == "gs" }
            .mapNotNull { resolveDrawingColor(it, theme, clrMap) }
    }

    private fun applyColorTransforms(baseColor: Int, colorNode: Element): Int {
        var r = Color.red(baseColor).toFloat()
        var g = Color.green(baseColor).toFloat()
        var b = Color.blue(baseColor).toFloat()
        var a = 255f

        val lumMod = colorNode.firstChildByTag("lumMod")?.attr("val")?.toFloatOrNull()?.div(100000f)
        val lumOff = colorNode.firstChildByTag("lumOff")?.attr("val")?.toFloatOrNull()?.div(100000f)
        val tint = colorNode.firstChildByTag("tint")?.attr("val")?.toFloatOrNull()?.div(100000f)
        val shade = colorNode.firstChildByTag("shade")?.attr("val")?.toFloatOrNull()?.div(100000f)
        val alpha = colorNode.firstChildByTag("alpha")?.attr("val")?.toFloatOrNull()?.div(100000f)

        if (lumMod != null || lumOff != null) {
            val hsv = FloatArray(3)
            Color.RGBToHSV(r.toInt(), g.toInt(), b.toInt(), hsv)
            // Approximate HSL lightness adjustment used by DrawingML
            val m = lumMod ?: 1f
            val o = lumOff ?: 0f
            if (o > 0f) {
                r = r * m + 255f * o
                g = g * m + 255f * o
                b = b * m + 255f * o
            } else {
                hsv[2] = (hsv[2] * m + o).coerceIn(0f, 1f)
                val adjusted = Color.HSVToColor(hsv)
                r = Color.red(adjusted).toFloat()
                g = Color.green(adjusted).toFloat()
                b = Color.blue(adjusted).toFloat()
            }
        }
        if (tint != null) {
            r += (255f - r) * (1f - tint)
            g += (255f - g) * (1f - tint)
            b += (255f - b) * (1f - tint)
        }
        if (shade != null) {
            r *= shade
            g *= shade
            b *= shade
        }
        if (alpha != null) {
            a = (255f * alpha).coerceIn(0f, 255f)
        }
        return Color.argb(
            a.roundToInt().coerceIn(0, 255),
            r.roundToInt().coerceIn(0, 255),
            g.roundToInt().coerceIn(0, 255),
            b.roundToInt().coerceIn(0, 255)
        )
    }

    private fun collectParagraphPlainCheck(p: Element): Boolean {
        for (c in p.childElements()) {
            val tag = c.localTag()
            if (tag == "r" || tag == "fld") {
                if (!c.firstChildByTag("t")?.textContent.isNullOrEmpty()) return true
            } else if (tag == "AlternateContent" || tag == "m") {
                if (!c.textContent.isNullOrBlank()) return true
            }
        }
        return false
    }

    // =========================================================================
    // 2. WORD (.DOCX) -> MULTI-PAGE A4 PDF RENDERER
    // =========================================================================

    private data class WordStyleInfo(
        val id: String,
        val basedOn: String?,
        val fontSizePt: Float?,
        val bold: Boolean?,
        val italic: Boolean?,
        val color: Int?,
        val spaceBeforePt: Float?,
        val spaceAfterPt: Float?,
        val align: Layout.Alignment?
    )

    private data class ResolvedWordStyle(
        val fontSizePt: Float = 11.5f,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val color: Int = Color.rgb(20, 24, 31),
        val spaceBeforePt: Float = 2f,
        val spaceAfterPt: Float = 5f,
        val align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    )

    private data class EmbeddedWordImage(
        val entryPath: String,
        val widthPt: Float,
        val heightPt: Float
    )

    private fun convertDocxToPdf(docxFile: File, outputPdfFile: File) {
        ZipFile(docxFile).use { zip ->
            val docXml = parseXmlEntry(zip, "word/document.xml")
                ?: throw IllegalArgumentException("Word belgesi okunamadı.")
            val docRels = parseRelationships(zip, "word/_rels/document.xml.rels", "word")
            val stylesMap = parseWordStyles(zip)

            val body = findFirstDescendant(docXml.documentElement, "body")
                ?: throw IllegalArgumentException("Word belgesi içeriği boş.")

            // Determine page size & margins from <w:sectPr> (twips: 1 pt = 20 twips)
            var pageWidthPt = 595
            var pageHeightPt = 842
            var marginTop = 52f
            var marginBottom = 52f
            var marginLeft = 52f
            var marginRight = 52f

            findFirstDescendant(body, "sectPr")?.let { sectPr ->
                sectPr.firstChildByTag("pgSz")?.let { pgSz ->
                    pgSz.attrNs("w")?.toIntOrNull()?.let { pageWidthPt = (it / 20).coerceIn(320, 1400) }
                    pgSz.attrNs("h")?.toIntOrNull()?.let { pageHeightPt = (it / 20).coerceIn(400, 1800) }
                }
                sectPr.firstChildByTag("pgMar")?.let { pgMar ->
                    pgMar.attrNs("top")?.toIntOrNull()?.let { marginTop = (abs(it) / 20f).coerceIn(24f, 120f) }
                    pgMar.attrNs("bottom")?.toIntOrNull()?.let { marginBottom = (abs(it) / 20f).coerceIn(24f, 120f) }
                    pgMar.attrNs("left")?.toIntOrNull()?.let { marginLeft = (abs(it) / 20f).coerceIn(24f, 120f) }
                    pgMar.attrNs("right")?.toIntOrNull()?.let { marginRight = (abs(it) / 20f).coerceIn(24f, 120f) }
                }
            }

            val contentWidth = (pageWidthPt - marginLeft - marginRight).coerceAtLeast(160f)
            val maxPageY = pageHeightPt - marginBottom

            val pdfDoc = PdfDocument()
            try {
                val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(190, 198, 210)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.9f
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val baseTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(20, 24, 31)
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT
                }

                var pageNum = 1
                var currentPage = pdfDoc.startPage(
                    PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create()
                )
                var canvas = currentPage.canvas
                canvas.drawRect(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat(), bgPaint)
                var curY = marginTop

                fun startNewPage() {
                    pdfDoc.finishPage(currentPage)
                    pageNum++
                    currentPage = pdfDoc.startPage(
                        PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create()
                    )
                    canvas = currentPage.canvas
                    canvas.drawRect(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat(), bgPaint)
                    curY = marginTop
                }

                fun renderWordParagraph(pEl: Element, xLeft: Float, availW: Float, allowPageBreak: Boolean) {
                    val pPr = pEl.firstChildByTag("pPr")
                    val styleId = pPr?.firstChildByTag("pStyle")?.attrNs("val")
                    val style = resolveWordStyle(styleId, stylesMap)

                    if (allowPageBreak && pPr?.firstChildByTag("pageBreakBefore") != null && curY > marginTop + 8f) {
                        startNewPage()
                    }

                    val align = parseWordJc(pPr?.firstChildByTag("jc")?.attrNs("val")) ?: style.align
                    val indLeft = (pPr?.firstChildByTag("ind")?.attrNs("left")?.toIntOrNull() ?: 0) / 20f
                    val numPr = pPr?.firstChildByTag("numPr")
                    val listIlvl = numPr?.firstChildByTag("ilvl")?.attrNs("val")?.toIntOrNull() ?: 0
                    val totalIndent = (indLeft + if (numPr != null) (listIlvl + 1) * 14f else 0f)
                        .coerceIn(0f, availW * 0.45f)

                    val spacingEl = pPr?.firstChildByTag("spacing")
                    val beforePt = spacingEl?.attrNs("before")?.toIntOrNull()?.div(20f) ?: style.spaceBeforePt
                    val afterPt = spacingEl?.attrNs("after")?.toIntOrNull()?.div(20f) ?: style.spaceAfterPt

                    val shdFill = pPr?.firstChildByTag("shd")?.attrNs("fill")?.let { parseHexRgb(it) }
                    val hasBottomBorder = pPr?.firstChildByTag("pBdr")?.firstChildByTag("bottom") != null

                    val ssb = SpannableStringBuilder()
                    val inlineImages = ArrayList<EmbeddedWordImage>()
                    var explicitPageBreakAfter = false

                    fun collectRunsFrom(container: Element) {
                        for (child in container.childElements()) {
                            when (child.localTag()) {
                                "r" -> {
                                    val rPr = child.firstChildByTag("rPr")
                                    val rStyleId = rPr?.firstChildByTag("rStyle")?.attrNs("val")
                                    val rStyle = if (rStyleId != null) resolveWordStyle(rStyleId, stylesMap) else null

                                    val szHalfPt = rPr?.firstChildByTag("sz")?.attrNs("val")?.toFloatOrNull()
                                    val fontPt = (szHalfPt?.div(2f) ?: rStyle?.fontSizePt ?: style.fontSizePt)
                                        .coerceIn(7.5f, 48f)

                                    val isBold = parseOnOff(rPr?.firstChildByTag("b"))
                                        ?: rStyle?.bold ?: style.bold
                                    val isItalic = parseOnOff(rPr?.firstChildByTag("i"))
                                        ?: rStyle?.italic ?: style.italic
                                    val uVal = rPr?.firstChildByTag("u")?.attrNs("val")
                                    val isUnderline = uVal != null && uVal != "none"
                                    val isStrike = parseOnOff(rPr?.firstChildByTag("strike")) == true

                                    val runColor = rPr?.firstChildByTag("color")?.attrNs("val")
                                        ?.takeIf { it != "auto" }
                                        ?.let { parseHexRgb(it) }
                                        ?: rStyle?.color ?: style.color
                                    val highlightColor = parseWordHighlight(
                                        rPr?.firstChildByTag("highlight")?.attrNs("val")
                                    )

                                    for (rc in child.childElements()) {
                                        when (rc.localTag()) {
                                            "t" -> {
                                                val txt = rc.textContent.orEmpty()
                                                if (txt.isNotEmpty()) {
                                                    val s = ssb.length
                                                    ssb.append(txt)
                                                    val e = ssb.length
                                                    ssb.setSpan(ExactFloatSizeSpan(fontPt), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    ssb.setSpan(ForegroundColorSpan(runColor), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    val tf = when {
                                                        isBold && isItalic -> Typeface.BOLD_ITALIC
                                                        isBold -> Typeface.BOLD
                                                        isItalic -> Typeface.ITALIC
                                                        else -> Typeface.NORMAL
                                                    }
                                                    if (tf != Typeface.NORMAL) {
                                                        ssb.setSpan(StyleSpan(tf), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    }
                                                    if (isUnderline) {
                                                        ssb.setSpan(UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    }
                                                    if (isStrike) {
                                                        ssb.setSpan(StrikethroughSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    }
                                                    if (highlightColor != null) {
                                                        ssb.setSpan(BackgroundColorSpan(highlightColor), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                                    }
                                                }
                                            }
                                            "tab" -> ssb.append("    ")
                                            "br", "cr" -> {
                                                if (rc.attrNs("type") == "page") {
                                                    explicitPageBreakAfter = true
                                                } else {
                                                    ssb.append("\n")
                                                }
                                            }
                                            "drawing", "pict", "AlternateContent" -> {
                                                extractWordDrawingImages(rc, docRels, inlineImages)
                                                val txbx = findFirstDescendant(rc, "txbxContent")
                                                if (txbx != null) {
                                                    for (tp in txbx.childElements()) {
                                                        if (tp.localTag() == "p") {
                                                            if (ssb.isNotEmpty() && !ssb.endsWith("\n")) {
                                                                ssb.append("\n")
                                                            }
                                                            collectRunsFrom(tp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                "hyperlink", "smartTag", "ins", "sdtContent", "oMath", "oMathPara" -> collectRunsFrom(child)
                                "AlternateContent" -> {
                                    val branch = child.firstChildByTag("Fallback") ?: child.firstChildByTag("Choice")
                                    if (branch != null) collectRunsFrom(branch)
                                }
                            }
                        }
                    }

                    collectRunsFrom(pEl)

                    if (numPr != null && ssb.isNotBlank()) {
                        val bullet = if (listIlvl % 2 == 0) "•  " else "◦  "
                        ssb.insert(0, bullet)
                        ssb.setSpan(ExactFloatSizeSpan(style.fontSizePt), 0, bullet.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        ssb.setSpan(ForegroundColorSpan(style.color), 0, bullet.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }

                    if (ssb.isEmpty() && inlineImages.isEmpty()) {
                        curY += (style.fontSizePt * 0.65f)
                        if (allowPageBreak && (curY > maxPageY || explicitPageBreakAfter)) {
                            startNewPage()
                        }
                        return
                    }

                    curY += beforePt

                    if (ssb.isNotEmpty()) {
                        val paraWidthPx = (availW - totalIndent).toInt().coerceAtLeast(40)
                        val layout = StaticLayout.Builder
                            .obtain(ssb, 0, ssb.length, baseTextPaint, paraWidthPx)
                            .setAlignment(align)
                            .setLineSpacing(1.5f, 1.18f)
                            .setIncludePad(false)
                            .build()

                        if (!allowPageBreak) {
                            if (shdFill != null) {
                                fillPaint.color = shdFill
                                canvas.drawRect(
                                    xLeft, curY - 2f,
                                    xLeft + availW, curY + layout.height + 2f,
                                    fillPaint
                                )
                            }
                            canvas.save()
                            canvas.translate(xLeft + totalIndent, curY)
                            layout.draw(canvas)
                            canvas.restore()
                            curY += layout.height
                        } else {
                            // Paginate line-by-line while preserving all Spannable spans!
                            var lineIdx = 0
                            val totalLines = layout.lineCount
                            while (lineIdx < totalLines) {
                                val firstLineH = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat()
                                if (curY + firstLineH > maxPageY && curY > marginTop + 4f) {
                                    startNewPage()
                                }
                                val startLine = lineIdx
                                val sliceTop = layout.getLineTop(startLine).toFloat()
                                var endLine = startLine
                                while (endLine + 1 < totalLines) {
                                    val nextBottom = layout.getLineBottom(endLine + 1).toFloat()
                                    if (curY + (nextBottom - sliceTop) <= maxPageY) {
                                        endLine++
                                    } else {
                                        break
                                    }
                                }
                                val sliceBottom = layout.getLineBottom(endLine).toFloat()
                                val sliceH = sliceBottom - sliceTop

                                if (shdFill != null) {
                                    fillPaint.color = shdFill
                                    canvas.drawRect(xLeft, curY - 1f, xLeft + availW, curY + sliceH + 1f, fillPaint)
                                }

                                canvas.save()
                                canvas.translate(xLeft + totalIndent, curY - sliceTop)
                                canvas.clipRect(0f, sliceTop, paraWidthPx.toFloat(), sliceBottom)
                                layout.draw(canvas)
                                canvas.restore()

                                curY += sliceH
                                lineIdx = endLine + 1
                            }
                        }

                        if (hasBottomBorder) {
                            curY += 3f
                            canvas.drawLine(xLeft, curY, xLeft + availW, curY, borderPaint)
                            curY += 3f
                        }
                    }

                    // Render embedded images belonging to this paragraph
                    for (img in inlineImages) {
                        val bmp = decodeZipBitmap(zip, img.entryPath, 1400) ?: continue
                        try {
                            val rawW = if (img.widthPt > 8f) img.widthPt else bmp.width.toFloat() * 0.75f
                            val rawH = if (img.heightPt > 8f) img.heightPt else bmp.height.toFloat() * 0.75f
                            val maxImgH = (pageHeightPt - marginTop - marginBottom - 20f).coerceAtLeast(100f)
                            val scale = minOf(1f, availW / rawW.coerceAtLeast(1f), maxImgH / rawH.coerceAtLeast(1f))
                            val drawW = rawW * scale
                            val drawH = rawH * scale

                            if (allowPageBreak && curY + drawH > maxPageY && curY > marginTop + 8f) {
                                startNewPage()
                            }
                            val imgX = when (align) {
                                Layout.Alignment.ALIGN_CENTER -> xLeft + (availW - drawW) / 2f
                                Layout.Alignment.ALIGN_OPPOSITE -> xLeft + (availW - drawW)
                                else -> xLeft + totalIndent.coerceAtMost(availW - drawW)
                            }
                            val dst = RectF(imgX, curY + 4f, imgX + drawW, curY + 4f + drawH)
                            canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dst, bmpPaint)
                            curY += drawH + 10f
                        } finally {
                            bmp.recycle()
                        }
                    }

                    curY += afterPt
                    if (allowPageBreak && explicitPageBreakAfter) {
                        startNewPage()
                    }
                }

                fun renderWordTable(tblEl: Element) {
                    val rows = tblEl.childElements().filter { it.localTag() == "tr" }
                    if (rows.isEmpty()) return

                    val gridCols = tblEl.firstChildByTag("tblGrid")
                        ?.childElements()
                        ?.filter { it.localTag() == "gridCol" }
                        ?.map { ((it.attrNs("w")?.toIntOrNull() ?: 2000) / 20f).coerceAtLeast(24f) }
                        .orEmpty()

                    val colCount = maxOf(
                        gridCols.size,
                        rows.maxOfOrNull { tr -> tr.childElements().count { it.localTag() == "tc" } } ?: 1
                    ).coerceAtLeast(1)

                    val totalGridW = gridCols.sum().takeIf { it > 1f } ?: contentWidth
                    val colWidths = if (gridCols.size == colCount) {
                        gridCols.map { (it / totalGridW) * contentWidth }
                    } else {
                        List(colCount) { contentWidth / colCount }
                    }

                    curY += 6f
                    for ((rowIndex, tr) in rows.withIndex()) {
                        val cells = tr.childElements().filter { it.localTag() == "tc" }
                        if (cells.isEmpty()) continue

                        // Measure cell layouts first to know exact row height
                        data class MeasuredCell(
                            val tc: Element,
                            val xOffset: Float,
                            val width: Float,
                            val fill: Int?,
                            val layouts: List<StaticLayout>,
                            val totalH: Float
                        )

                        val measuredCells = ArrayList<MeasuredCell>()
                        var colCursor = 0
                        var xOffset = 0f

                        for (tc in cells) {
                            if (colCursor >= colCount) break
                            val tcPr = tc.firstChildByTag("tcPr")
                            val span = tcPr?.firstChildByTag("gridSpan")?.attrNs("val")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            var cw = 0f
                            for (k in colCursor until (colCursor + span).coerceAtMost(colCount)) {
                                cw += colWidths[k]
                            }
                            val cellFill = tcPr?.firstChildByTag("shd")?.attrNs("fill")
                                ?.takeIf { it != "auto" }
                                ?.let { parseHexRgb(it) }
                                ?: if (rowIndex == 0) Color.rgb(241, 245, 249) else null

                            val cellPad = 5f
                            val innerW = (cw - cellPad * 2f).toInt().coerceAtLeast(24)
                            val cellLayouts = ArrayList<StaticLayout>()
                            var hSum = cellPad * 2f

                            for (cp in tc.childElements().filter { it.localTag() == "p" }) {
                                val text = cp.textContent.orEmpty().trim()
                                if (text.isEmpty()) continue
                                val ssb = SpannableStringBuilder(text)
                                ssb.setSpan(ExactFloatSizeSpan(10f), 0, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                if (rowIndex == 0) {
                                    ssb.setSpan(StyleSpan(Typeface.BOLD), 0, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                }
                                val sl = StaticLayout.Builder
                                    .obtain(ssb, 0, ssb.length, baseTextPaint, innerW)
                                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                    .setLineSpacing(1f, 1.12f)
                                    .setIncludePad(false)
                                    .build()
                                cellLayouts.add(sl)
                                hSum += sl.height + 3f
                            }

                            measuredCells.add(
                                MeasuredCell(
                                    tc = tc,
                                    xOffset = xOffset,
                                    width = cw,
                                    fill = cellFill,
                                    layouts = cellLayouts,
                                    totalH = hSum.coerceAtLeast(22f)
                                )
                            )
                            xOffset += cw
                            colCursor = (colCursor + span).coerceAtMost(colCount)
                        }

                        val rowHeight = measuredCells.maxOfOrNull { it.totalH } ?: 22f
                        if (curY + rowHeight > maxPageY && curY > marginTop + 8f) {
                            startNewPage()
                        }

                        for (mc in measuredCells) {
                            val cellRect = RectF(
                                marginLeft + mc.xOffset,
                                curY,
                                marginLeft + mc.xOffset + mc.width,
                                curY + rowHeight
                            )
                            if (mc.fill != null) {
                                fillPaint.color = mc.fill
                                canvas.drawRect(cellRect, fillPaint)
                            }
                            canvas.drawRect(cellRect, borderPaint)

                            var textY = curY + 5f
                            for (sl in mc.layouts) {
                                if (textY + 6f > curY + rowHeight) break
                                canvas.save()
                                canvas.translate(cellRect.left + 5f, textY)
                                canvas.clipRect(0f, 0f, mc.width - 10f, (curY + rowHeight - textY).coerceAtLeast(1f))
                                sl.draw(canvas)
                                canvas.restore()
                                textY += sl.height + 3f
                            }
                        }
                        curY += rowHeight
                    }
                    curY += 8f
                }

                for (child in body.childElements()) {
                    when (child.localTag()) {
                        "p" -> renderWordParagraph(child, marginLeft, contentWidth, allowPageBreak = true)
                        "tbl" -> renderWordTable(child)
                        "sdt" -> {
                            child.firstChildByTag("sdtContent")?.let { sdtContent ->
                                for (sc in sdtContent.childElements()) {
                                    if (sc.localTag() == "p") {
                                        renderWordParagraph(sc, marginLeft, contentWidth, allowPageBreak = true)
                                    } else if (sc.localTag() == "tbl") {
                                        renderWordTable(sc)
                                    }
                                }
                            }
                        }
                    }
                }

                pdfDoc.finishPage(currentPage)
                FileOutputStream(outputPdfFile).use { out ->
                    pdfDoc.writeTo(out)
                    out.flush()
                    try { out.fd.sync() } catch (_: Exception) {}
                }
            } finally {
                pdfDoc.close()
            }
        }
    }

    private fun parseWordStyles(zip: ZipFile): Map<String, WordStyleInfo> {
        val map = LinkedHashMap<String, WordStyleInfo>()
        // Built-in heading defaults in case styles.xml omits or localizes them
        map["Heading1"] = WordStyleInfo("Heading1", null, 18f, true, false, Color.rgb(15, 23, 42), 10f, 6f, null)
        map["Heading2"] = WordStyleInfo("Heading2", null, 14.5f, true, false, Color.rgb(30, 58, 138), 8f, 4f, null)
        map["Heading3"] = WordStyleInfo("Heading3", null, 12.5f, true, false, Color.rgb(30, 41, 59), 6f, 3f, null)
        map["Title"] = WordStyleInfo("Title", null, 22f, true, false, Color.rgb(15, 23, 42), 4f, 10f, null)
        map["Subtitle"] = WordStyleInfo("Subtitle", null, 14f, false, true, Color.rgb(71, 85, 105), 2f, 8f, null)

        val stylesXml = parseXmlEntry(zip, "word/styles.xml") ?: return map
        for (st in stylesXml.documentElement.childElements()) {
            if (st.localTag() != "style") continue
            val styleId = st.attrNs("styleId") ?: continue
            val basedOn = st.firstChildByTag("basedOn")?.attrNs("val")
            val nameVal = st.firstChildByTag("name")?.attrNs("val")?.lowercase().orEmpty()
            val pPr = st.firstChildByTag("pPr")
            val rPr = st.firstChildByTag("rPr")

            var sz = rPr?.firstChildByTag("sz")?.attrNs("val")?.toFloatOrNull()?.div(2f)
            var bold = parseOnOff(rPr?.firstChildByTag("b"))
            if (sz == null) {
                when {
                    nameVal == "heading 1" -> { sz = 18f; if (bold == null) bold = true }
                    nameVal == "heading 2" -> { sz = 14.5f; if (bold == null) bold = true }
                    nameVal == "heading 3" -> { sz = 12.5f; if (bold == null) bold = true }
                    nameVal == "title" -> { sz = 22f; if (bold == null) bold = true }
                }
            }
            val italic = parseOnOff(rPr?.firstChildByTag("i"))
            val color = rPr?.firstChildByTag("color")?.attrNs("val")
                ?.takeIf { it != "auto" }
                ?.let { parseHexRgb(it) }
            val spacing = pPr?.firstChildByTag("spacing")
            val before = spacing?.attrNs("before")?.toIntOrNull()?.div(20f)
            val after = spacing?.attrNs("after")?.toIntOrNull()?.div(20f)
            val align = parseWordJc(pPr?.firstChildByTag("jc")?.attrNs("val"))

            map[styleId] = WordStyleInfo(styleId, basedOn, sz, bold, italic, color, before, after, align)
        }
        return map
    }

    private fun resolveWordStyle(styleId: String?, stylesMap: Map<String, WordStyleInfo>): ResolvedWordStyle {
        if (styleId == null) return ResolvedWordStyle()
        val chain = ArrayList<WordStyleInfo>()
        var curId: String? = styleId
        val visited = HashSet<String>()
        while (curId != null && visited.add(curId)) {
            val info = stylesMap[curId] ?: break
            chain.add(info)
            curId = info.basedOn
        }
        var res = ResolvedWordStyle()
        for (info in chain.asReversed()) {
            res = res.copy(
                fontSizePt = info.fontSizePt ?: res.fontSizePt,
                bold = info.bold ?: res.bold,
                italic = info.italic ?: res.italic,
                color = info.color ?: res.color,
                spaceBeforePt = info.spaceBeforePt ?: res.spaceBeforePt,
                spaceAfterPt = info.spaceAfterPt ?: res.spaceAfterPt,
                align = info.align ?: res.align
            )
        }
        return res
    }

    private fun extractWordDrawingImages(
        drawingOrPict: Element,
        rels: Map<String, String>,
        out: MutableList<EmbeddedWordImage>
    ) {
        val extent = findFirstDescendant(drawingOrPict, "extent")
        val widthPt = ((extent?.attr("cx")?.toLongOrNull() ?: 0L) / 12700f)
        val heightPt = ((extent?.attr("cy")?.toLongOrNull() ?: 0L) / 12700f)

        val blip = findFirstDescendant(drawingOrPict, "blip")
        val blipRid = blip?.attrNs("embed") ?: blip?.attr("r:embed")
        if (blipRid != null) {
            rels[blipRid]?.let { path ->
                out.add(EmbeddedWordImage(path, widthPt, heightPt))
                return
            }
        }
        val imageData = findFirstDescendant(drawingOrPict, "imagedata")
        val vRid = imageData?.attrNs("id") ?: imageData?.attr("r:id")
        if (vRid != null) {
            rels[vRid]?.let { path ->
                out.add(EmbeddedWordImage(path, widthPt, heightPt))
            }
        }
    }

    private fun parseWordJc(jcVal: String?): Layout.Alignment? {
        return when (jcVal) {
            "center" -> Layout.Alignment.ALIGN_CENTER
            "right", "end" -> Layout.Alignment.ALIGN_OPPOSITE
            "left", "start", "both", "distribute" -> Layout.Alignment.ALIGN_NORMAL
            else -> null
        }
    }

    private fun parseOnOff(el: Element?): Boolean? {
        if (el == null) return null
        val v = el.attrNs("val") ?: return true
        return v != "0" && !v.equals("false", ignoreCase = true) && !v.equals("off", ignoreCase = true)
    }

    private fun parseWordHighlight(name: String?): Int? {
        return when (name?.lowercase()) {
            "yellow" -> Color.argb(140, 254, 240, 138)
            "green" -> Color.argb(140, 187, 247, 208)
            "cyan" -> Color.argb(140, 165, 243, 252)
            "magenta" -> Color.argb(140, 245, 208, 254)
            "red" -> Color.argb(130, 254, 202, 202)
            "lightgray", "lightgrey" -> Color.argb(140, 226, 232, 240)
            else -> null
        }
    }

    // =========================================================================
    // SHARED XML, RELATIONSHIP, COLOR & BITMAP HELPERS
    // =========================================================================

    private class ExactFloatSizeSpan(private val sizePx: Float) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) {
            tp.textSize = sizePx
        }

        override fun updateMeasureState(tp: TextPaint) {
            tp.textSize = sizePx
        }
    }

    private fun parseXmlEntry(zip: ZipFile, entryPath: String): XmlDomDocument? {
        val entry = zip.getEntry(entryPath) ?: return null
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                try { setFeature("http://xml.org/sax/features/external-general-entities", false) } catch (_: Exception) {}
                try { setFeature("http://xml.org/sax/features/external-parameter-entities", false) } catch (_: Exception) {}
            }
            zip.getInputStream(entry).use { input ->
                factory.newDocumentBuilder().parse(input)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRelationships(zip: ZipFile, relsEntryPath: String, baseDir: String): Map<String, String> {
        val doc = parseXmlEntry(zip, relsEntryPath) ?: return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (el in doc.documentElement.childElements()) {
            if (el.localTag() == "Relationship") {
                val id = el.attr("Id") ?: continue
                val target = el.attr("Target") ?: continue
                if (el.attr("TargetMode") == "External") continue
                map[id] = normalizeZipPath(baseDir, target)
            }
        }
        return map
    }

    private fun normalizeZipPath(baseDir: String, target: String): String {
        val combined = if (target.startsWith("/")) {
            target.removePrefix("/")
        } else if (baseDir.isEmpty()) {
            target
        } else {
            "$baseDir/$target"
        }
        val parts = ArrayList<String>()
        for (seg in combined.split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    private fun decodeZipBitmap(zip: ZipFile, entryPath: String, maxDim: Int): Bitmap? {
        val entry = zip.getEntry(entryPath) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            zip.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            zip.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseHexRgb(hex: String?): Int? {
        if (hex == null) return null
        val cleaned = hex.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        return try {
            val rgb = cleaned.toInt(16)
            Color.rgb((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
        } catch (_: Exception) {
            null
        }
    }

    private fun computeLuminance(color: Int): Float {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun Element.localTag(): String {
        val name = this.tagName
        val idx = name.indexOf(':')
        return if (idx >= 0) name.substring(idx + 1) else name
    }

    private fun Element.attr(name: String): String? {
        if (this.hasAttribute(name)) return this.getAttribute(name)
        return null
    }

    private fun Element.attrNs(localName: String): String? {
        if (this.hasAttribute(localName)) return this.getAttribute(localName)
        val attrs = this.attributes ?: return null
        for (i in 0 until attrs.length) {
            val item = attrs.item(i)
            val nodeName = item.nodeName
            if (nodeName == localName || nodeName.endsWith(":$localName")) {
                return item.nodeValue
            }
        }
        return null
    }

    private fun Element.childElements(): List<Element> {
        val children = this.childNodes ?: return emptyList()
        val list = ArrayList<Element>(children.length)
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                list.add(node as Element)
            }
        }
        return list
    }

    private fun Element.firstChildByTag(localName: String): Element? {
        val children = this.childNodes ?: return null
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val el = node as Element
                if (el.localTag() == localName) return el
            }
        }
        return null
    }

    private fun findFirstDescendant(root: Element, localName: String): Element? {
        if (root.localTag() == localName) return root
        val children = root.childNodes ?: return null
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                val found = findFirstDescendant(node as Element, localName)
                if (found != null) return found
            }
        }
        return null
    }
}
