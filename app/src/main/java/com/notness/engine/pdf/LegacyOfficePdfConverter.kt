package com.notness.engine.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Pure-Kotlin offline converter for legacy Microsoft Office 97-2003 (.ppt and .doc)
 * OLE2 Compound Binary files into multi-page PDF documents without java.awt.
 */
object LegacyOfficePdfConverter {

    private val WINDOWS_1254: Charset by lazy {
        try {
            Charset.forName("windows-1254")
        } catch (_: Exception) {
            Charsets.ISO_8859_1
        }
    }

    fun isOle2File(file: File): Boolean {
        if (!file.exists() || file.length() < 512L) return false
        return try {
            val header = ByteArray(8)
            file.inputStream().use { it.read(header) }
            header[0] == 0xD0.toByte() &&
                header[1] == 0xCF.toByte() &&
                header[2] == 0x11.toByte() &&
                header[3] == 0xE0.toByte()
        } catch (_: Exception) {
            false
        }
    }

    fun convertOle2ToPdf(sourceFile: File, outputPdfFile: File) {
        val bytes = sourceFile.readBytes()
        val streams = parseOle2Streams(bytes)

        val pptStream = streams["PowerPoint Document"]
        if (pptStream != null) {
            val picturesStream = streams["Pictures"]
            convertPptStreamsToPdf(pptStream, picturesStream, outputPdfFile)
            return
        }

        val wordStream = streams["WordDocument"]
        if (wordStream != null) {
            val tableStream = streams["1Table"] ?: streams["0Table"]
            val dataStream = streams["Data"]
            convertDocStreamsToPdf(wordStream, tableStream, dataStream, outputPdfFile)
            return
        }

        throw IllegalArgumentException("Bu eski Office dosyası desteklenmeyen bir yapıda. Lütfen PDF olarak kaydedip açın.")
    }

    // =========================================================================
    // LEGACY .PPT (PowerPoint 97-2003) -> 16:9 SLIDE PDF
    // =========================================================================

    private data class LegacySlideData(
        val texts: MutableList<String> = mutableListOf(),
        val pictureIndices: MutableSet<Int> = linkedSetOf()
    )

    private fun convertPptStreamsToPdf(
        pptBytes: ByteArray,
        picturesBytes: ByteArray?,
        outputPdfFile: File
    ) {
        val blips = if (picturesBytes != null) extractBlips(picturesBytes) else emptyList()

        val slideListTexts = extractSlideListTexts(pptBytes)
        val slideContainers = extractSlideContainerData(pptBytes)

        val totalSlides = maxOf(slideListTexts.size, slideContainers.size)
        val mergedSlides = ArrayList<LegacySlideData>(totalSlides.coerceAtLeast(1))

        for (i in 0 until totalSlides) {
            val combined = LegacySlideData()
            val fromList = slideListTexts.getOrNull(i).orEmpty()
            val fromSlide = slideContainers.getOrNull(i)

            val seenNormalized = HashSet<String>()
            for (txt in fromList) {
                val cleaned = cleanLegacyText(txt)
                if (cleaned.isNotBlank() && seenNormalized.add(cleaned.lowercase())) {
                    combined.texts.add(cleaned)
                }
            }
            if (fromSlide != null) {
                for (txt in fromSlide.texts) {
                    val cleaned = cleanLegacyText(txt)
                    if (cleaned.isNotBlank() && seenNormalized.add(cleaned.lowercase())) {
                        combined.texts.add(cleaned)
                    }
                }
                combined.pictureIndices.addAll(fromSlide.pictureIndices)
            }
            if (combined.texts.isNotEmpty() || combined.pictureIndices.isNotEmpty()) {
                mergedSlides.add(combined)
            }
        }

        if (mergedSlides.isEmpty()) {
            // Fallback: scan all text atoms across stream
            val fallbackTexts = ArrayList<String>()
            collectAllTextAtoms(pptBytes, 0, pptBytes.size, fallbackTexts)
            val cleaned = fallbackTexts.map { cleanLegacyText(it) }.filter { it.isNotBlank() }
            if (cleaned.isEmpty() && blips.isEmpty()) {
                throw IllegalArgumentException("Sunum içeriği okunamadı (şifreli olabilir).")
            }
            val chunked = if (cleaned.isNotEmpty()) cleaned.chunked(6) else listOf(emptyList())
            for ((idx, group) in chunked.withIndex()) {
                val sd = LegacySlideData()
                sd.texts.addAll(group)
                if (idx < blips.size) sd.pictureIndices.add(idx + 1)
                mergedSlides.add(sd)
            }
        }

        val slideWidth = 960
        val slideHeight = 540
        val pdfDoc = PdfDocument()

        try {
            val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
            val accentBarPaint = Paint().apply { color = Color.rgb(37, 99, 235); style = Paint.Style.FILL }
            val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(226, 232, 240)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 17f
                typeface = Typeface.DEFAULT
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(148, 163, 184)
                textSize = 11f
            }

            for ((index, slide) in mergedSlides.withIndex()) {
                val pageInfo = PdfDocument.PageInfo.Builder(slideWidth, slideHeight, index + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas

                canvas.drawRect(0f, 0f, slideWidth.toFloat(), slideHeight.toFloat(), bgPaint)
                canvas.drawRect(0f, 0f, slideWidth.toFloat(), 6f, accentBarPaint)

                val slideBitmaps = slide.pictureIndices.mapNotNull { pib ->
                    blips.getOrNull(pib - 1)?.let { decodeSampledBitmap(it, 1200) }
                }

                val marginX = 48f
                var currentY = 38f
                val hasImages = slideBitmaps.isNotEmpty()
                val textColumnWidth = if (hasImages && slide.texts.isNotEmpty()) {
                    (slideWidth * 0.54f) - marginX
                } else {
                    slideWidth - marginX * 2f
                }

                if (slide.texts.isNotEmpty()) {
                    val titleText = slide.texts.first()
                    val titleLayout = StaticLayout.Builder
                        .obtain(titleText, 0, titleText.length, titlePaint, (slideWidth - marginX * 2f).toInt())
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.1f)
                        .build()
                    canvas.save()
                    canvas.translate(marginX, currentY)
                    titleLayout.draw(canvas)
                    canvas.restore()
                    currentY += titleLayout.height + 20f

                    val remainingTexts = slide.texts.drop(1)
                    for (block in remainingTexts) {
                        if (currentY > slideHeight - 48f) break
                        val lines = block.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                        for (line in lines) {
                            if (currentY > slideHeight - 42f) break
                            val formatted = if (lines.size > 1 || remainingTexts.size > 1) "•  $line" else line
                            val layout = StaticLayout.Builder
                                .obtain(formatted, 0, formatted.length, bodyPaint, textColumnWidth.toInt().coerceAtLeast(120))
                                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                .setLineSpacing(2f, 1.18f)
                                .build()
                            canvas.save()
                            canvas.translate(marginX, currentY)
                            layout.draw(canvas)
                            canvas.restore()
                            currentY += layout.height + 10f
                        }
                    }
                }

                if (hasImages) {
                    val imgAreaLeft = if (slide.texts.size > 1) slideWidth * 0.56f else marginX
                    val imgAreaTop = if (slide.texts.isNotEmpty()) 104f else 36f
                    val imgAreaWidth = slideWidth - imgAreaLeft - marginX
                    val imgAreaHeight = (slideHeight - imgAreaTop - 40f).coerceAtLeast(100f)
                    val perImgHeight = (imgAreaHeight / slideBitmaps.size.coerceAtMost(3)) - 8f

                    var imgY = imgAreaTop
                    for (bmp in slideBitmaps.take(3)) {
                        val scale = minOf(
                            imgAreaWidth / bmp.width.toFloat().coerceAtLeast(1f),
                            perImgHeight / bmp.height.toFloat().coerceAtLeast(1f)
                        )
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val drawX = imgAreaLeft + (imgAreaWidth - drawW) / 2f
                        val dst = RectF(drawX, imgY, drawX + drawW, imgY + drawH)
                        canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dst, bitmapPaint)
                        canvas.drawRect(dst, cardBorderPaint)
                        imgY += drawH + 10f
                        bmp.recycle()
                    }
                }

                canvas.drawText(
                    "${index + 1} / ${mergedSlides.size}",
                    slideWidth - 68f,
                    slideHeight - 16f,
                    footerPaint
                )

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

    private fun extractSlideListTexts(pptBytes: ByteArray): List<List<String>> {
        val slides = ArrayList<MutableList<String>>()
        var pos = 0
        val limit = pptBytes.size
        while (pos + 8 <= limit) {
            val verInst = readUInt16LE(pptBytes, pos)
            val recVer = verInst and 0x0F
            val recInst = verInst ushr 4
            val recType = readUInt16LE(pptBytes, pos + 2)
            val recLen = readUInt32LE(pptBytes, pos + 4).toInt()
            if (recLen < 0 || pos + 8 + recLen > limit) break

            if (recType == 1000 && recVer == 0x0F) {
                // Document container: step inside
                pos += 8
                continue
            }
            if (recType == 4080 && recVer == 0x0F && recInst == 0) {
                // SlideListWithText for presentation slides (instance 0)
                var sub = pos + 8
                val subEnd = pos + 8 + recLen
                var currentSlideTexts: MutableList<String>? = null
                while (sub + 8 <= subEnd) {
                    val sType = readUInt16LE(pptBytes, sub + 2)
                    val sLen = readUInt32LE(pptBytes, sub + 4).toInt()
                    if (sLen < 0 || sub + 8 + sLen > subEnd) break
                    when (sType) {
                        1011 -> { // SlidePersistAtom
                            val list = ArrayList<String>()
                            slides.add(list)
                            currentSlideTexts = list
                        }
                        4000 -> { // TextCharsAtom (UTF-16LE)
                            val target = currentSlideTexts ?: ArrayList<String>().also {
                                slides.add(it)
                                currentSlideTexts = it
                            }
                            target.add(String(pptBytes, sub + 8, sLen, Charsets.UTF_16LE))
                        }
                        4008 -> { // TextBytesAtom (Windows-1254 / Latin1)
                            val target = currentSlideTexts ?: ArrayList<String>().also {
                                slides.add(it)
                                currentSlideTexts = it
                            }
                            target.add(String(pptBytes, sub + 8, sLen, WINDOWS_1254))
                        }
                    }
                    sub += 8 + sLen
                }
            }
            pos += 8 + recLen
        }
        return slides
    }

    private fun extractSlideContainerData(pptBytes: ByteArray): List<LegacySlideData> {
        val results = ArrayList<LegacySlideData>()
        var pos = 0
        val limit = pptBytes.size
        while (pos + 8 <= limit) {
            val verInst = readUInt16LE(pptBytes, pos)
            val recVer = verInst and 0x0F
            val recType = readUInt16LE(pptBytes, pos + 2)
            val recLen = readUInt32LE(pptBytes, pos + 4).toInt()
            if (recLen < 0 || pos + 8 + recLen > limit) break

            if (recType == 1006 && recVer == 0x0F) {
                val slideData = LegacySlideData()
                scanSlideContainer(pptBytes, pos + 8, pos + 8 + recLen, slideData)
                results.add(slideData)
            }
            pos += 8 + recLen
        }
        return results
    }

    private fun scanSlideContainer(data: ByteArray, start: Int, end: Int, out: LegacySlideData) {
        var pos = start
        while (pos + 8 <= end) {
            val verInst = readUInt16LE(data, pos)
            val recVer = verInst and 0x0F
            val recInst = verInst ushr 4
            val recType = readUInt16LE(data, pos + 2)
            val recLen = readUInt32LE(data, pos + 4).toInt()
            if (recLen < 0 || pos + 8 + recLen > end) break

            when {
                recType == 4000 -> out.texts.add(String(data, pos + 8, recLen, Charsets.UTF_16LE))
                recType == 4008 -> out.texts.add(String(data, pos + 8, recLen, WINDOWS_1254))
                recType == 0xF00B -> { // OfficeArtFOPT: check property 0x0104 (pib)
                    val propCount = recInst
                    var pOff = pos + 8
                    for (i in 0 until propCount) {
                        if (pOff + 6 > pos + 8 + recLen) break
                        val propIdRaw = readUInt16LE(data, pOff)
                        val propId = propIdRaw and 0x3FFF
                        val propVal = readUInt32LE(data, pOff + 2).toInt()
                        if (propId == 0x0104 && propVal in 1..4096) {
                            out.pictureIndices.add(propVal)
                        }
                        pOff += 6
                    }
                }
                recVer == 0x0F && isKnownContainer(recType) -> {
                    scanSlideContainer(data, pos + 8, pos + 8 + recLen, out)
                }
            }
            pos += 8 + recLen
        }
    }

    private fun collectAllTextAtoms(data: ByteArray, start: Int, end: Int, out: MutableList<String>) {
        var pos = start
        while (pos + 8 <= end) {
            val verInst = readUInt16LE(data, pos)
            val recVer = verInst and 0x0F
            val recType = readUInt16LE(data, pos + 2)
            val recLen = readUInt32LE(data, pos + 4).toInt()
            if (recLen < 0 || pos + 8 + recLen > end) break

            when {
                recType == 4000 -> out.add(String(data, pos + 8, recLen, Charsets.UTF_16LE))
                recType == 4008 -> out.add(String(data, pos + 8, recLen, WINDOWS_1254))
                recVer == 0x0F && isKnownContainer(recType) -> {
                    collectAllTextAtoms(data, pos + 8, pos + 8 + recLen, out)
                }
            }
            pos += 8 + recLen
        }
    }

    private fun isKnownContainer(recType: Int): Boolean {
        return recType == 1000 || recType == 1006 || recType == 1036 || recType == 4080 ||
            recType in 0xF000..0xF005 || recType == 0xF00D
    }

    private fun extractBlips(picturesBytes: ByteArray): List<ByteArray> {
        val result = ArrayList<ByteArray>()
        var pos = 0
        val limit = picturesBytes.size
        while (pos + 8 <= limit) {
            val recType = readUInt16LE(picturesBytes, pos + 2)
            val recLen = readUInt32LE(picturesBytes, pos + 4).toInt()
            if (recLen <= 0 || pos + 8 + recLen > limit) break

            if (recType in 0xF01A..0xF029) {
                val payloadStart = pos + 8
                val payloadEnd = payloadStart + recLen
                val imgOffset = findEmbeddedImageStart(picturesBytes, payloadStart, payloadEnd)
                if (imgOffset >= 0) {
                    result.add(picturesBytes.copyOfRange(imgOffset, payloadEnd))
                } else {
                    result.add(ByteArray(0))
                }
            }
            pos += 8 + recLen
        }
        return result
    }

    private fun findEmbeddedImageStart(bytes: ByteArray, start: Int, end: Int): Int {
        val scanLimit = minOf(end - 4, start + 64)
        for (i in start..scanLimit) {
            // PNG magic: 89 50 4E 47
            if (bytes[i] == 0x89.toByte() && bytes[i + 1] == 0x50.toByte() &&
                bytes[i + 2] == 0x4E.toByte() && bytes[i + 3] == 0x47.toByte()
            ) {
                return i
            }
            // JPEG magic: FF D8 FF
            if (bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD8.toByte() &&
                bytes[i + 2] == 0xFF.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    // =========================================================================
    // LEGACY .DOC (Word 97-2003) -> A4 PDF
    // =========================================================================

    private fun convertDocStreamsToPdf(
        wordBytes: ByteArray,
        tableBytes: ByteArray?,
        dataBytes: ByteArray?,
        outputPdfFile: File
    ) {
        val rawText = extractWord97Text(wordBytes, tableBytes)
        val cleanedParagraphs = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u0007', '\t')
            .split('\n')
            .map { cleanLegacyText(it) }

        if (cleanedParagraphs.all { it.isBlank() }) {
            throw IllegalArgumentException("Eski Word (.doc) dosyasının metni okunamadı. Lütfen .docx veya PDF olarak kaydedin.")
        }

        val embeddedImages = ArrayList<ByteArray>()
        if (dataBytes != null) {
            scanRawImages(dataBytes, embeddedImages)
        }
        scanRawImages(wordBytes, embeddedImages)

        val pageWidth = 595
        val pageHeight = 842
        val margin = 50f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val pdfDoc = PdfDocument()
        try {
            val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 24, 31)
                textSize = 11.5f
                typeface = Typeface.DEFAULT
            }

            var pageNumber = 1
            var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
            var curY = margin

            fun nextPage() {
                pdfDoc.finishPage(page)
                pageNumber++
                page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
                curY = margin
            }

            for (para in cleanedParagraphs) {
                if (para.isBlank()) {
                    curY += 8f
                    if (curY > pageHeight - margin) nextPage()
                    continue
                }
                val layout = StaticLayout.Builder
                    .obtain(para, 0, para.length, textPaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.2f)
                    .build()

                for (lineIdx in 0 until layout.lineCount) {
                    val lineTop = layout.getLineTop(lineIdx)
                    val lineBottom = layout.getLineBottom(lineIdx)
                    val lineH = (lineBottom - lineTop).toFloat()
                    if (curY + lineH > pageHeight - margin) {
                        nextPage()
                    }
                    val startOff = layout.getLineStart(lineIdx)
                    val endOff = layout.getLineEnd(lineIdx)
                    val lineStr = para.substring(startOff, endOff).trimEnd('\n', '\r')
                    canvas.drawText(lineStr, margin, curY - layout.getLineAscent(lineIdx), textPaint)
                    curY += lineH
                }
                curY += 6f
            }

            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for (imgBytes in embeddedImages.take(20)) {
                val bmp = decodeSampledBitmap(imgBytes, 1000) ?: continue
                val scale = minOf(1f, contentWidth.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))
                val drawW = bmp.width * scale
                val drawH = (bmp.height * scale).coerceAtMost(pageHeight - margin * 2)
                if (curY + drawH > pageHeight - margin) {
                    nextPage()
                }
                val dst = RectF(margin, curY, margin + drawW, curY + drawH)
                canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dst, bmpPaint)
                curY += drawH + 14f
                bmp.recycle()
            }

            pdfDoc.finishPage(page)
            FileOutputStream(outputPdfFile).use { out ->
                pdfDoc.writeTo(out)
                out.flush()
                try { out.fd.sync() } catch (_: Exception) {}
            }
        } finally {
            pdfDoc.close()
        }
    }

    private fun extractWord97Text(wordBytes: ByteArray, tableBytes: ByteArray?): String {
        // Attempt piece-table extraction via FIB (fcClx at offset 0x01A2, lcbClx at 0x01A6)
        if (tableBytes != null && wordBytes.size > 0x01AA) {
            try {
                val fcClx = readUInt32LE(wordBytes, 0x01A2).toInt()
                val lcbClx = readUInt32LE(wordBytes, 0x01A6).toInt()
                if (fcClx >= 0 && lcbClx > 5 && fcClx + lcbClx <= tableBytes.size) {
                    var pos = fcClx
                    val end = fcClx + lcbClx
                    while (pos < end && tableBytes[pos] == 0x01.toByte()) {
                        val grpprlLen = readUInt16LE(tableBytes, pos + 1)
                        pos += 3 + grpprlLen
                    }
                    if (pos + 5 <= end && tableBytes[pos] == 0x02.toByte()) {
                        val plcLen = readUInt32LE(tableBytes, pos + 1).toInt()
                        val plcStart = pos + 5
                        if (plcLen >= 12 && plcStart + plcLen <= end) {
                            // n pieces: (n + 1) * 4 + n * 8 = plcLen => 12*n + 4 = plcLen
                            val nPieces = (plcLen - 4) / 12
                            if (nPieces > 0) {
                                val sb = StringBuilder()
                                val cpBase = plcStart
                                val pcdBase = plcStart + (nPieces + 1) * 4
                                for (i in 0 until nPieces) {
                                    val cpStart = readUInt32LE(tableBytes, cpBase + i * 4).toInt()
                                    val cpEnd = readUInt32LE(tableBytes, cpBase + (i + 1) * 4).toInt()
                                    val charCount = cpEnd - cpStart
                                    if (charCount <= 0) continue
                                    val fcCompressed = readUInt32LE(tableBytes, pcdBase + i * 8 + 2)
                                    val isCompressed = (fcCompressed and 0x40000000L) != 0L
                                    val rawFc = (fcCompressed and 0x3FFFFFFFL).toInt()
                                    if (isCompressed) {
                                        val byteOffset = rawFc / 2
                                        if (byteOffset >= 0 && byteOffset + charCount <= wordBytes.size) {
                                            sb.append(String(wordBytes, byteOffset, charCount, WINDOWS_1254))
                                        }
                                    } else {
                                        val byteLen = charCount * 2
                                        if (rawFc >= 0 && rawFc + byteLen <= wordBytes.size) {
                                            sb.append(String(wordBytes, rawFc, byteLen, Charsets.UTF_16LE))
                                        }
                                    }
                                }
                                if (sb.isNotBlank()) return sb.toString()
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // Fallback: FIB fcMin (0x0018) .. fcMac (0x001C)
        if (wordBytes.size > 0x200) {
            val fcMin = readUInt32LE(wordBytes, 0x0018).toInt().coerceIn(512, wordBytes.size)
            val fcMac = readUInt32LE(wordBytes, 0x001C).toInt().coerceIn(fcMin, wordBytes.size)
            if (fcMac > fcMin) {
                return String(wordBytes, fcMin, fcMac - fcMin, WINDOWS_1254)
            }
        }
        return ""
    }

    private fun scanRawImages(bytes: ByteArray, out: MutableList<ByteArray>) {
        var i = 0
        val limit = bytes.size - 8
        while (i < limit && out.size < 20) {
            // PNG: 89 50 4E 47 ... 49 45 4E 44 AE 42 60 82
            if (bytes[i] == 0x89.toByte() && bytes[i + 1] == 0x50.toByte() &&
                bytes[i + 2] == 0x4E.toByte() && bytes[i + 3] == 0x47.toByte()
            ) {
                var endIdx = i + 8
                while (endIdx + 8 <= bytes.size) {
                    if (bytes[endIdx] == 0x49.toByte() && bytes[endIdx + 1] == 0x45.toByte() &&
                        bytes[endIdx + 2] == 0x4E.toByte() && bytes[endIdx + 3] == 0x44.toByte()
                    ) {
                        out.add(bytes.copyOfRange(i, (endIdx + 8).coerceAtMost(bytes.size)))
                        i = endIdx + 8
                        break
                    }
                    endIdx++
                }
            }
            i++
        }
    }

    private fun cleanLegacyText(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\r' || ch == '\n' || ch == '\u000B' -> sb.append('\n')
                ch == '\t' -> sb.append("    ")
                ch.code >= 32 && ch != '\uFFFD' && ch.code != 0xFFFF -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Throwable) {
            null
        }
    }

    // =========================================================================
    // MINIMAL OLE2 COMPOUND BINARY FILE ([MS-CFB]) STREAM READER
    // =========================================================================

    private fun parseOle2Streams(bytes: ByteArray): Map<String, ByteArray> {
        if (bytes.size < 512) return emptyMap()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val sectorShift = buf.getShort(30).toInt() and 0xFFFF
        val miniSectorShift = buf.getShort(32).toInt() and 0xFFFF
        if (sectorShift !in 7..16 || miniSectorShift !in 4..12) return emptyMap()

        val sectorSize = 1 shl sectorShift
        val miniSectorSize = 1 shl miniSectorShift
        val firstDirSector = buf.getInt(48)
        val miniStreamCutoff = buf.getInt(56)
        val firstMiniFatSector = buf.getInt(60)
        val firstDifatSector = buf.getInt(68)
        val numDifatSectors = buf.getInt(72)

        val difat = ArrayList<Int>()
        for (i in 0 until 109) {
            val sec = buf.getInt(76 + i * 4)
            if (sec >= 0) difat.add(sec)
        }
        var difatSec = firstDifatSector
        var difatLoops = 0
        while (difatSec >= 0 && difatLoops < numDifatSectors && difatLoops < 1024) {
            val offset = (difatSec + 1L) * sectorSize
            if (offset < 0 || offset + sectorSize > bytes.size) break
            val entriesPerSec = (sectorSize / 4) - 1
            for (i in 0 until entriesPerSec) {
                val sec = buf.getInt((offset + i * 4).toInt())
                if (sec >= 0) difat.add(sec)
            }
            difatSec = buf.getInt((offset + entriesPerSec * 4).toInt())
            difatLoops++
        }

        val intsPerSector = sectorSize / 4
        val fat = IntArray(difat.size * intsPerSector) { -1 }
        for ((idx, fatSec) in difat.withIndex()) {
            val offset = (fatSec + 1L) * sectorSize
            if (offset < 0 || offset + sectorSize > bytes.size) continue
            for (j in 0 until intsPerSector) {
                fat[idx * intsPerSector + j] = buf.getInt((offset + j * 4).toInt())
            }
        }

        fun readChain(startSector: Int, maxBytes: Int = 64 * 1024 * 1024): ByteArray {
            if (startSector < 0) return ByteArray(0)
            val sectors = ArrayList<Int>()
            var cur = startSector
            val visited = HashSet<Int>()
            while (cur >= 0 && cur < fat.size && visited.add(cur)) {
                sectors.add(cur)
                if (sectors.size.toLong() * sectorSize >= maxBytes) break
                cur = fat[cur]
            }
            val out = ByteArray(sectors.size * sectorSize)
            var dstOff = 0
            for (sec in sectors) {
                val srcOff = (sec + 1L) * sectorSize
                if (srcOff >= 0 && srcOff + sectorSize <= bytes.size) {
                    System.arraycopy(bytes, srcOff.toInt(), out, dstOff, sectorSize)
                }
                dstOff += sectorSize
            }
            return out
        }

        val dirBytes = readChain(firstDirSector, 8 * 1024 * 1024)
        if (dirBytes.size < 128) return emptyMap()
        val dirBuf = ByteBuffer.wrap(dirBytes).order(ByteOrder.LITTLE_ENDIAN)

        val miniFatBytes = readChain(firstMiniFatSector, 8 * 1024 * 1024)
        val miniFat = IntArray(miniFatBytes.size / 4)
        if (miniFat.isNotEmpty()) {
            ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(miniFat)
        }

        // Root entry (index 0) holds the mini-stream container
        val rootStartSector = dirBuf.getInt(116)
        val rootStreamBytes = if (rootStartSector >= 0) readChain(rootStartSector) else ByteArray(0)

        fun readMiniChain(startMiniSec: Int, size: Int): ByteArray {
            if (startMiniSec < 0 || size <= 0 || rootStreamBytes.isEmpty()) return ByteArray(0)
            val out = ByteArray(size)
            var cur = startMiniSec
            var written = 0
            val visited = HashSet<Int>()
            while (cur >= 0 && written < size && visited.add(cur)) {
                val srcOff = cur.toLong() * miniSectorSize
                val toCopy = minOf(miniSectorSize, size - written)
                if (srcOff >= 0 && srcOff + toCopy <= rootStreamBytes.size) {
                    System.arraycopy(rootStreamBytes, srcOff.toInt(), out, written, toCopy)
                }
                written += toCopy
                cur = if (cur < miniFat.size) miniFat[cur] else -2
            }
            return out
        }

        val result = LinkedHashMap<String, ByteArray>()
        val entryCount = dirBytes.size / 128
        for (i in 1 until entryCount) {
            val base = i * 128
            val nameLenBytes = (dirBuf.getShort(base + 64).toInt() and 0xFFFF) - 2
            val objType = dirBytes[base + 66].toInt() and 0xFF
            if (objType != 2 || nameLenBytes <= 0 || nameLenBytes > 64) continue

            val name = String(dirBytes, base, nameLenBytes, Charsets.UTF_16LE)
            val startSec = dirBuf.getInt(base + 116)
            val streamSize = if (sectorShift >= 12) {
                dirBuf.getLong(base + 120).coerceAtMost(64L * 1024 * 1024).toInt()
            } else {
                (dirBuf.getInt(base + 120).toLong() and 0xFFFFFFFFL).coerceAtMost(64L * 1024 * 1024).toInt()
            }
            if (streamSize <= 0) continue

            val data = if (streamSize < miniStreamCutoff && rootStreamBytes.isNotEmpty()) {
                readMiniChain(startSec, streamSize)
            } else {
                val raw = readChain(startSec, streamSize + sectorSize)
                if (raw.size > streamSize) raw.copyOf(streamSize) else raw
            }
            result[name] = data
        }
        return result
    }

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }
}
