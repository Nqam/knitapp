package com.nqam.knitapp.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.WarningSeverity
import com.nqam.knitapp.drawing.BlueprintStyle
import com.nqam.knitapp.drawing.PatternDrawingLayout
import com.nqam.knitapp.drawing.PatternDrawingRenderer
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PatternPdfGenerator {

    private const val PAGE_W = 595 // A4 width in pt (72 dpi)
    private const val PAGE_H = 842 // A4 height in pt
    private const val MARGIN = 36f
    internal const val PDF_DRAWING_TEXT_SCALE = 0.68f

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun f2(v: Double): String = String.format(Locale.US, "%.2f", v)

    internal fun shouldIncludeWarningsSection(pattern: CalculatedPattern): Boolean =
        pattern.warnings.isNotEmpty()

    internal fun summaryTableHeaders(mode: KnittingMode): List<String> =
        if (mode == KnittingMode.HAND) {
            listOf("Деталь", "Кол-во", "Набор", "Макс. п.", "Ряды", "Размер (см)")
        } else {
            listOf("Деталь", "Кол-во", "Набор", "Макс. п.", "Ряды", "Иглы (Л—П)", "Размер (см)")
        }

    internal fun rowTableHeaders(mode: KnittingMode): List<String> =
        if (mode == KnittingMode.HAND) {
            listOf("✓", "Ряд", "Выс. см", "Петли", "Действие / контроль")
        } else {
            listOf("✓", "Ряд", "Выс. см", "Петли", "Иглы (Л—П)", "Действие / контроль")
        }

    internal fun abbreviationsLegendText(mode: KnittingMode): String =
        if (mode == KnittingMode.HAND) {
            "Пп — петель в 1 см; Пр — рядов в 1 см; Ог — обхват груди; Пр_об — свобода облегания; " +
                "п. — петли; р. — ряды; ВТО — влажно-тепловая обработка."
        } else {
            "Пп — петель в 1 см; Пр — рядов в 1 см; Ог — обхват груди; Пр_об — свобода облегания; " +
                "п. — петли; р. — ряды; Л—0—П — иглы от центра 0 на машине; ЧВ — частичное вязание; " +
                "ПНП — переднее нерабочее положение игл; ВТО — влажно-тепловая обработка."
        }

    internal fun pieceHeaderSubtitle(piece: PiecePattern, mode: KnittingMode): String =
        if (mode == KnittingMode.HAND) {
            "Набор: ${piece.castOnStitches} п.  |  Всего: ${piece.totalRows} р."
        } else {
            "Набор: ${piece.castOnStitches} п. (${piece.castOnNeedles})  |  Всего: ${piece.totalRows} р."
        }

    fun generateToCacheFile(context: Context, pattern: CalculatedPattern): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val safeName = pattern.project.name
            .replace(Regex("[^a-zA-Z0-9а-яА-Я_-]+"), "_")
            .trim('_')
            .ifEmpty { "sweater_pattern" }
        val file = File(dir, "${safeName}.pdf")
        FileOutputStream(file).use { out ->
            generateToStream(pattern, out)
        }
        return file
    }

    fun generateToStream(pattern: CalculatedPattern, outputStream: OutputStream) {
        val doc = PdfDocument()
        var pageNum = 1

        // 1. Passport & Input Measurements Page
        run {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            drawPassportPage(page.canvas, pattern, pageNum)
            doc.finishPage(page)
            pageNum++
        }

        // 2. Dedicated Warnings & Fit Recommendations Section (ONLY when warnings exist)
        if (shouldIncludeWarningsSection(pattern)) {
            pageNum = drawWarningsPages(doc, pattern, pageNum)
        }

        // 3..N Technical Schematics: one full A4 page per piece with uniform physical scale
        val mainPieces = pattern.pieces.filter { !it.id.startsWith("collar") }
        val rectW = (PAGE_W - 2 * MARGIN)
        val rectH = (PAGE_H - 40f) - (MARGIN + 48f)
        val maxMainW = mainPieces.maxOfOrNull { it.maxWidthCm }?.coerceAtLeast(10.0) ?: 50.0
        val maxMainH = mainPieces.maxOfOrNull { it.maxHeightCm }?.coerceAtLeast(10.0) ?: 60.0
        val uniformPxPerCm = PatternDrawingLayout.computeUniformPxPerCm(
            boundsW = rectW,
            boundsH = rectH,
            maxPieceW = maxMainW,
            maxPieceH = maxMainH,
            textScale = PDF_DRAWING_TEXT_SCALE,
        )

        for (piece in pattern.pieces) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            val forcedScale = if (piece.id.startsWith("collar")) null else uniformPxPerCm
            drawSinglePiecePage(
                canvas = page.canvas,
                piece = piece,
                pattern = pattern,
                forcedPxPerCm = forcedScale,
                pageNum = pageNum,
            )
            doc.finishPage(page)
            pageNum++
        }

        // Formulas Page(s)
        pageNum = drawFormulasPages(doc, pattern, pageNum)

        // Piece-by-piece Instructions & Control Tables
        for (piece in pattern.pieces) {
            pageNum = drawPieceInstructionPages(doc, pattern, piece, pageNum)
        }

        doc.writeTo(outputStream)
        doc.close()
    }

    private fun drawHeader(canvas: Canvas, title: String, subtitle: String) {
        val accentPaint = Paint().apply { color = Color.parseColor("#9B4D3A") }
        canvas.drawRect(MARGIN, MARGIN, PAGE_W - MARGIN, MARGIN + 4f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B625A")
            textSize = 9.5f
        }
        canvas.drawText(title, MARGIN, MARGIN + 20f, titlePaint)
        canvas.drawText(subtitle, MARGIN, MARGIN + 33f, subPaint)
    }

    private fun drawFooter(canvas: Canvas, projectName: String, pageNum: Int) {
        val linePaint = Paint().apply { color = Color.parseColor("#DDD6C8"); strokeWidth = 0.8f }
        canvas.drawLine(MARGIN, PAGE_H - 28f, PAGE_W - MARGIN, PAGE_H - 28f, linePaint)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B625A")
            textSize = 8.5f
        }
        canvas.drawText("KnitPattern Studio • $projectName", MARGIN, PAGE_H - 16f, p)
        p.textAlign = Paint.Align.RIGHT
        canvas.drawText("Стр. $pageNum", PAGE_W - MARGIN, PAGE_H - 16f, p)
    }

    private fun drawPassportPage(canvas: Canvas, pattern: CalculatedPattern, pageNum: Int) {
        val proj = pattern.project
        val m = proj.measurements
        val mode = proj.knittingMode
        val includeMachine = mode != KnittingMode.HAND
        val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())

        val sizeLabel = if (proj.sizePreset != SizePreset.CUSTOM) {
            "${proj.sizePreset.titleRu} (${proj.sizePreset.euSize})"
        } else {
            "Свои мерки"
        }
        drawHeader(
            canvas,
            "Выкройка свитера: ${proj.name}",
            "Дата: $dateStr  |  ${proj.gender.titleRu}, $sizeLabel  |  ${proj.construction.titleRu}  |  ${proj.neckline.titleRu}  |  ${mode.shortRu}",
        )

        var y = MARGIN + 54f
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9B4D3A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 9.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2A38")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boxBg = Paint().apply { color = Color.parseColor("#F7F3EC") }

        // Gauge Box
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 44f), 6f, 6f, boxBg)
        canvas.drawText("Плотность вязания (образец)", MARGIN + 10f, y + 16f, sectionPaint)
        canvas.drawText(
            "Горизонтальная (Пп): ${f2(proj.gauge.stitchesPerCm)} п./см (${f1(proj.gauge.stitchesPerCm * 10)} п. в 10 см)   |   " +
                "Вертикальная (Пр): ${f2(proj.gauge.rowsPerCm)} р./см (${f1(proj.gauge.rowsPerCm * 10)} р. в 10 см)",
            MARGIN + 10f,
            y + 33f,
            labelPaint,
        )
        y += 58f

        // Input Measurements 2-column table
        canvas.drawText("Исходные мерки (см)", MARGIN, y, sectionPaint)
        y += 12f
        val measRows = listOf(
            "Обхват груди (Ог)" to "${f1(m.chestCircumferenceCm)} см",
            "Свобода облегания" to "${f1(m.easeCm)} см",
            "Обхват низа" to "${f1(m.hemCircumferenceCm)} см",
            "Общая длина изделия" to "${f1(m.totalLengthCm)} см",
            "Высота резинки низа" to "${f1(m.hemRibHeightCm)} см",
            "Глубина проймы" to "${f1(m.armholeDepthCm)} см",
            "Ширина плеча / скос" to "${f1(m.shoulderWidthCm)} / ${f1(m.shoulderSlopeCm)} см",
            "Ширина горловины" to "${f1(m.neckWidthCm)} см",
            "Глубина горловины (перед / спинка)" to "${f1(m.frontNeckDepthCm)} / ${f1(m.backNeckDepthCm)} см",
            "Длина рукава (с манжетой)" to "${f1(m.sleeveLengthCm)} (${f1(m.cuffRibHeightCm)}) см",
            "Запястье / Бицепс (+свобода)" to "${f1(m.wristCircumferenceCm)} / ${f1(m.upperArmCircumferenceCm)} (+${f1(m.sleeveEaseCm)}) см",
            "Высота оката рукава" to "${f1(m.sleeveCapHeightCm)} см",
        )

        val colW = (PAGE_W - 2 * MARGIN - 12f) / 2f
        for (i in measRows.indices step 2) {
            val rowBg = if ((i / 2) % 2 == 0) Color.parseColor("#FAF8F4") else Color.WHITE
            canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + 17f, Paint().apply { color = rowBg })
            val (l1, v1) = measRows[i]
            canvas.drawText(l1, MARGIN + 6f, y + 12f, labelPaint)
            canvas.drawText(v1, MARGIN + colW - 6f, y + 12f, valuePaint.apply { textAlign = Paint.Align.RIGHT })
            valuePaint.textAlign = Paint.Align.LEFT

            if (i + 1 < measRows.size) {
                val (l2, v2) = measRows[i + 1]
                val x2 = MARGIN + colW + 12f
                canvas.drawText(l2, x2 + 6f, y + 12f, labelPaint)
                canvas.drawText(v2, PAGE_W - MARGIN - 6f, y + 12f, valuePaint.apply { textAlign = Paint.Align.RIGHT })
                valuePaint.textAlign = Paint.Align.LEFT
            }
            y += 17f
        }

        y += 22f
        canvas.drawText("Сводная таблица деталей", MARGIN, y, sectionPaint)
        y += 12f

        val headers = summaryTableHeaders(mode)
        val colWidths = if (includeMachine) {
            floatArrayOf(100f, 45f, 52f, 52f, 50f, 118f, 106f)
        } else {
            floatArrayOf(116f, 50f, 70f, 72f, 65f, 150f)
        }
        drawTableRow(canvas, MARGIN, y, colWidths, headers, isHeader = true)
        y += 20f

        for (piece in pattern.pieces) {
            val row = if (includeMachine) {
                listOf(
                    piece.title,
                    "${piece.quantity}",
                    "${piece.castOnStitches} п.",
                    "${piece.maxStitches} п.",
                    "${piece.totalRows} р.",
                    piece.castOnNeedles,
                    "${f1(piece.maxWidthCm)} × ${f1(piece.maxHeightCm)}",
                )
            } else {
                listOf(
                    piece.title,
                    "${piece.quantity}",
                    "${piece.castOnStitches} п.",
                    "${piece.maxStitches} п.",
                    "${piece.totalRows} р.",
                    "${f1(piece.maxWidthCm)} × ${f1(piece.maxHeightCm)}",
                )
            }
            drawTableRow(canvas, MARGIN, y, colWidths, row, isHeader = false)
            y += 18f
        }

        // Fit summary & optional warnings pointer
        y += 18f
        if (pattern.armholePerimeterCm != null && pattern.sleeveCapPerimeterCm != null) {
            val ease = pattern.sleeveCapPerimeterCm - pattern.armholePerimeterCm
            val fitText = "Контроль втачивания рукава: длина проймы ${f1(pattern.armholePerimeterCm)} см, " +
                "длина оката ${f1(pattern.sleeveCapPerimeterCm)} см (посадка ${if (ease >= 0) "+" else ""}${f1(ease)} см)."
            val lines = drawWrappedText(canvas, fitText, MARGIN, y, PAGE_W - 2 * MARGIN, valuePaint, 13f)
            y += lines * 13f + 8f
        }

        if (pattern.hasMachineOversizedPiece && pattern.effectiveMachineSplitColumn != null && y < PAGE_H - 110f) {
            val splitMsg = "Вертикальное разделение для машины (> 200 п.): после ${pattern.effectiveMachineSplitColumn}-го вертикального ряда — " +
                "каждая широкая деталь разделена на 2 части и вынесена на отдельные листы чертежей и инструкций."
            val sLines = drawWrappedText(canvas, splitMsg, MARGIN, y, PAGE_W - 2 * MARGIN, valuePaint, 12.5f)
            y += sLines * 12.5f + 6f
        }

        if (proj.notes.isNotBlank()) {
            canvas.drawText("Заметки автора:", MARGIN, y, sectionPaint)
            y += 14f
            val nLines = drawWrappedText(canvas, proj.notes, MARGIN, y, PAGE_W - 2 * MARGIN, labelPaint, 13f)
            y += nLines * 13f + 10f
        }

        if (shouldIncludeWarningsSection(pattern) && y < PAGE_H - 96f) {
            canvas.drawText("Предупреждения и рекомендации по посадке:", MARGIN, y, sectionPaint)
            y += 13f
            val summaryMsg = "Выявлено предупреждений/советов: ${pattern.warnings.size}. " +
                "Полный разбор с последствиями и рекомендациями см. в разделе «Предупреждения и рекомендации по посадке» (стр. 2)."
            drawWrappedText(canvas, summaryMsg, MARGIN, y, PAGE_W - 2 * MARGIN, labelPaint, 11.5f)
        }

        // Abbreviations footnote legend
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5C534B")
            textSize = 8f
        }
        canvas.drawText("Сноска сокращений:", MARGIN, PAGE_H - 68f, sectionPaint.apply { textSize = 9.5f })
        drawWrappedText(
            canvas,
            abbreviationsLegendText(mode),
            MARGIN,
            PAGE_H - 56f,
            PAGE_W - 2 * MARGIN,
            legendPaint,
            10.5f,
        )

        drawFooter(canvas, proj.name, pageNum)
    }

    private fun drawWarningsPages(doc: PdfDocument, pattern: CalculatedPattern, startPage: Int): Int {
        var pageNum = startPage
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas
        drawHeader(
            canvas,
            "Предупреждения и рекомендации по посадке",
            "Анализ пропорций, возможных последствий и советов по корректировке | ${pattern.project.name}",
        )

        var y = MARGIN + 52f
        val maxContentW = PAGE_W - 2 * MARGIN - 16f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 9f
        }
        val consequencePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9B2C2C")
            textSize = 9f
        }
        val recPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F4E79")
            textSize = 9f
        }
        val fieldsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5C534B")
            textSize = 8.5f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#DDD6C8")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        for (w in pattern.warnings) {
            val severityTag = when (w.severity) {
                WarningSeverity.ERROR -> "[Критично]"
                WarningSeverity.WARNING -> "[Предупреждение]"
                WarningSeverity.INFO -> "[Информация]"
            }
            val headerLine = "$severityTag ${w.title}"
            val headerLines = measureWrappedLines(headerLine, maxContentW, titlePaint)
            val msgLines = measureWrappedLines("Проблема: ${w.message}", maxContentW, bodyPaint)
            val consLines = if (w.consequences.isNotBlank()) {
                measureWrappedLines("Последствия: ${w.consequences}", maxContentW, consequencePaint)
            } else 0
            val recLines = if (w.recommendation.isNotBlank()) {
                measureWrappedLines("Рекомендация: ${w.recommendation}", maxContentW, recPaint)
            } else 0
            val fieldsText = if (w.affectedFields.isNotEmpty()) {
                "Поля для корректировки: ${w.affectedFields.joinToString(", ") { it.titleRu }}"
            } else ""
            val fieldsLines = if (fieldsText.isNotEmpty()) measureWrappedLines(fieldsText, maxContentW, fieldsPaint) else 0

            val cardH = 14f + headerLines * 13f + msgLines * 11.5f +
                (if (consLines > 0) consLines * 11.5f + 3f else 0f) +
                (if (recLines > 0) recLines * 11.5f + 3f else 0f) +
                (if (fieldsLines > 0) fieldsLines * 11f + 3f else 0f) + 8f

            if (y + cardH > PAGE_H - 42f) {
                drawFooter(canvas, pattern.project.name, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                drawHeader(
                    canvas,
                    "Предупреждения и рекомендации (продолжение)",
                    pattern.project.name,
                )
                y = MARGIN + 52f
            }

            val bgColor = when (w.severity) {
                WarningSeverity.ERROR, WarningSeverity.WARNING -> Color.parseColor("#FDF3F2")
                WarningSeverity.INFO -> Color.parseColor("#F4F6FA")
            }
            val rect = RectF(MARGIN, y, PAGE_W - MARGIN, y + cardH)
            canvas.drawRoundRect(rect, 6f, 6f, Paint().apply { color = bgColor })
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)

            var cy = y + 16f
            cy += drawWrappedText(canvas, headerLine, MARGIN + 8f, cy, maxContentW, titlePaint, 13f) * 13f
            cy += drawWrappedText(canvas, "Проблема: ${w.message}", MARGIN + 8f, cy, maxContentW, bodyPaint, 11.5f) * 11.5f
            if (w.consequences.isNotBlank()) {
                cy += 3f
                cy += drawWrappedText(canvas, "Последствия: ${w.consequences}", MARGIN + 8f, cy, maxContentW, consequencePaint, 11.5f) * 11.5f
            }
            if (w.recommendation.isNotBlank()) {
                cy += 3f
                cy += drawWrappedText(canvas, "Рекомендация: ${w.recommendation}", MARGIN + 8f, cy, maxContentW, recPaint, 11.5f) * 11.5f
            }
            if (fieldsText.isNotEmpty()) {
                cy += 3f
                drawWrappedText(canvas, fieldsText, MARGIN + 8f, cy, maxContentW, fieldsPaint, 11f)
            }
            y += cardH + 8f
        }

        drawFooter(canvas, pattern.project.name, pageNum)
        doc.finishPage(page)
        return pageNum + 1
    }

    private fun drawSinglePiecePage(
        canvas: Canvas,
        piece: PiecePattern,
        pattern: CalculatedPattern,
        forcedPxPerCm: Float?,
        pageNum: Int,
    ) {
        val qtyStr = if (piece.quantity > 1) " (×${piece.quantity})" else ""
        val scaleNote = if (forcedPxPerCm != null) {
            "Единый масштаб деталей: 1 см = ${f1(forcedPxPerCm.toDouble())} pt"
        } else {
            "Увеличенный масштаб детали"
        }
        drawHeader(
            canvas,
            "Технический чертеж: ${piece.title}$qtyStr",
            "$scaleNote  |  ${pattern.project.name}",
        )
        val rect = RectF(MARGIN, MARGIN + 48f, PAGE_W - MARGIN, PAGE_H - 40f)
        PatternDrawingRenderer.drawSinglePiece(
            canvas = canvas,
            bounds = rect,
            piece = piece,
            style = BlueprintStyle.PAPER,
            unitMode = DrawingUnitMode.BOTH,
            showGrid = true,
            forcedPxPerCm = forcedPxPerCm,
            drawBackground = true,
            textScale = PDF_DRAWING_TEXT_SCALE,
            showMachineNeedles = pattern.project.knittingMode != KnittingMode.HAND,
        )
        drawFooter(canvas, pattern.project.name, pageNum)
    }

    private fun drawFormulasPages(doc: PdfDocument, pattern: CalculatedPattern, startPage: Int): Int {
        var pageNum = startPage
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas
        drawHeader(canvas, "Методика и формулы расчета", "Для самостоятельной проверки и корректировки | ${pattern.project.name}")

        var y = MARGIN + 52f
        val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9B4D3A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 9f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2A38")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var lastCat = ""
        val maxContentW = PAGE_W - 2 * MARGIN - 12f
        for (f in pattern.formulas) {
            val symLines = measureWrappedLines("Формула: ${f.symbolicFormula}", maxContentW, textPaint)
            val calcLines = measureWrappedLines("Расчет: ${f.substitutedFormula}  =  ${f.resultText}", maxContentW, boldPaint)
            val cardH = 16f + (symLines + calcLines) * 12f + 8f
            if (y + cardH > PAGE_H - 46f) {
                drawFooter(canvas, pattern.project.name, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, "Методика и формулы расчета (продолжение)", pattern.project.name)
                y = MARGIN + 52f
            }
            if (f.category != lastCat) {
                y += 6f
                canvas.drawText(f.category, MARGIN, y, catPaint)
                y += 14f
                lastCat = f.category
            }
            canvas.drawRect(MARGIN, y - 9f, PAGE_W - MARGIN, y - 9f + cardH, Paint().apply { color = Color.parseColor("#FAF8F4") })
            canvas.drawText(f.title, MARGIN + 6f, y + 2f, boldPaint)
            var cy = y + 14f
            val usedSym = drawWrappedText(canvas, "Формула: ${f.symbolicFormula}", MARGIN + 6f, cy, maxContentW, textPaint, 12f)
            cy += usedSym * 12f
            drawWrappedText(canvas, "Расчет: ${f.substitutedFormula}  =  ${f.resultText}", MARGIN + 6f, cy, maxContentW, boldPaint, 12f)
            y += cardH + 6f
        }

        drawFooter(canvas, pattern.project.name, pageNum)
        doc.finishPage(page)
        return pageNum + 1
    }

    private fun drawPieceInstructionPages(
        doc: PdfDocument,
        pattern: CalculatedPattern,
        piece: PiecePattern,
        startPage: Int,
    ): Int {
        var pageNum = startPage
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas
        val mode = pattern.project.knittingMode
        val includeMachine = mode != KnittingMode.HAND

        drawHeader(
            canvas,
            "Руководство по вязанию: ${piece.title}" + if (piece.quantity > 1) " (×${piece.quantity})" else "",
            pieceHeaderSubtitle(piece, mode),
        )

        var y = MARGIN + 50f
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9B4D3A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B211E")
            textSize = 9f
        }

        canvas.drawText("Ключевые этапы и убавки / прибавки:", MARGIN, y, sectionPaint)
        y += 14f

        for (step in piece.shapingSteps) {
            val text = when (mode) {
                KnittingMode.HAND -> "• ${step.handText}"
                KnittingMode.MACHINE -> "• ${step.machineText}"
                KnittingMode.BOTH -> "• Спицы: ${step.handText}\n  Машина: ${step.machineText}"
            }
            val linesUsed = drawWrappedText(canvas, text, MARGIN + 4f, y, PAGE_W - 2 * MARGIN - 8f, bodyPaint, 11.5f)
            y += linesUsed * 11.5f + 4f
            if (y > PAGE_H - 120f) {
                drawFooter(canvas, pattern.project.name, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, "${piece.title} — продолжение", pattern.project.name)
                y = MARGIN + 50f
            }
        }

        y += 10f
        canvas.drawText("Контрольная таблица по рядам:", MARGIN, y, sectionPaint)
        y += 12f

        val colWidths = if (includeMachine) {
            floatArrayOf(24f, 40f, 48f, 48f, 88f, 275f)
        } else {
            floatArrayOf(24f, 44f, 52f, 54f, 349f)
        }
        val headers = rowTableHeaders(mode)
        drawTableRow(canvas, MARGIN, y, colWidths, headers, isHeader = true)
        y += 20f

        for (row in piece.rowTable) {
            val action = when (mode) {
                KnittingMode.HAND -> row.handAction
                KnittingMode.MACHINE -> row.machineAction
                KnittingMode.BOTH -> "${row.handAction} / ${row.machineAction}"
            }
            val rowCells = if (includeMachine) {
                listOf(
                    "[ ]",
                    "${row.rowNumber}",
                    f1(row.heightCm),
                    "${row.totalStitches}",
                    row.needleRange,
                    action,
                )
            } else {
                listOf(
                    "[ ]",
                    "${row.rowNumber}",
                    f1(row.heightCm),
                    "${row.totalStitches}",
                    action,
                )
            }
            val actionWidth = colWidths.last()
            val actionLines = measureWrappedLines(action, actionWidth - 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f })
            val rowH = (actionLines * 10.5f + 7f).coerceAtLeast(17f)
            if (y + rowH > PAGE_H - 42f) {
                drawFooter(canvas, pattern.project.name, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, "${piece.title} — таблица рядов (продолжение)", pattern.project.name)
                y = MARGIN + 50f
                drawTableRow(canvas, MARGIN, y, colWidths, headers, isHeader = true)
                y += 20f
            }
            drawTableRow(canvas, MARGIN, y, colWidths, rowCells, isHeader = false, highlight = row.isMilestone, rowHeight = rowH)
            y += rowH
        }

        drawFooter(canvas, pattern.project.name, pageNum)
        doc.finishPage(page)
        return pageNum + 1
    }

    private fun drawTableRow(
        canvas: Canvas,
        startX: Float,
        y: Float,
        colWidths: FloatArray,
        cells: List<String>,
        isHeader: Boolean,
        highlight: Boolean = false,
        rowHeight: Float? = null,
    ) {
        val totalW = colWidths.sum()
        val h = rowHeight ?: if (isHeader) 20f else 17f
        val bg = when {
            isHeader -> Color.parseColor("#2B211E")
            highlight -> Color.parseColor("#F7EDE8")
            else -> Color.WHITE
        }
        canvas.drawRect(startX, y, startX + totalW, y + h, Paint().apply { color = bg })
        val borderPaint = Paint().apply {
            color = Color.parseColor("#DDD6C8")
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        canvas.drawRect(startX, y, startX + totalW, y + h, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isHeader) Color.WHITE else Color.parseColor("#2B211E")
            textSize = if (isHeader) 8.5f else 8f
            typeface = if (isHeader || highlight) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }
        var x = startX
        cells.forEachIndexed { idx, txt ->
            val w = colWidths.getOrElse(idx) { 50f }
            if (!isHeader && idx == cells.lastIndex && w > 120f) {
                drawWrappedText(canvas, txt, x + 4f, y + 11f, w - 8f, textPaint, 10.5f)
            } else {
                canvas.drawText(txt, x + 4f, y + 12f, textPaint)
            }
            x += w
        }
    }

    private fun measureWrappedLines(text: String, maxWidth: Float, paint: Paint): Int {
        var totalLines = 0
        for (paragraph in text.split('\n')) {
            val words = paragraph.split(' ')
            var currentLine = StringBuilder()
            for (word in words) {
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    currentLine = StringBuilder(candidate)
                } else {
                    totalLines++
                    currentLine = StringBuilder(word)
                }
            }
            if (currentLine.isNotEmpty()) totalLines++
        }
        return totalLines.coerceAtLeast(1)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float,
    ): Int {
        var totalLines = 0
        var y = startY
        for (paragraph in text.split('\n')) {
            val words = paragraph.split(' ')
            var currentLine = StringBuilder()
            for (word in words) {
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    currentLine = StringBuilder(candidate)
                } else {
                    canvas.drawText(currentLine.toString(), x, y, paint)
                    y += lineHeight
                    totalLines++
                    currentLine = StringBuilder(word)
                }
            }
            if (currentLine.isNotEmpty()) {
                canvas.drawText(currentLine.toString(), x, y, paint)
                y += lineHeight
                totalLines++
            }
        }
        return totalLines.coerceAtLeast(1)
    }
}
