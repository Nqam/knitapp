package com.nqam.knitapp.drawing

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.nqam.knitapp.domain.engine.PieceSplitter
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DimensionAnnotation
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.HighlightOverlay
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.PiecePattern
import kotlin.math.max
import kotlin.math.min

enum class BlueprintStyle(val titleRu: String) {
    PAPER("Светлая бумага"),
    BLUEPRINT("Инженерный чертеж"),
    HIGH_CONTRAST("Высокий контраст"),
}

data class DrawingThemeColors(
    val background: Int,
    val gridMinor: Int,
    val gridMajor: Int,
    val fill: Int,
    val stroke: Int,
    val guide: Int,
    val centerAxis: Int,
    val dimensionLine: Int,
    val labelBg: Int,
    val labelText: Int,
    val titleText: Int,
    val subtitleText: Int,
)

object PatternDrawingRenderer {

    fun themeColorsFor(style: BlueprintStyle): DrawingThemeColors = when (style) {
        BlueprintStyle.PAPER -> DrawingThemeColors(
            background = Color.parseColor("#FCFBF8"),
            gridMinor = Color.parseColor("#ECE8DF"),
            gridMajor = Color.parseColor("#DDD6C8"),
            fill = Color.parseColor("#189B4D3A"),
            stroke = Color.parseColor("#2B211E"),
            guide = Color.parseColor("#9B4D3A"),
            centerAxis = Color.parseColor("#7D746B"),
            dimensionLine = Color.parseColor("#3D5A80"),
            labelBg = Color.parseColor("#F5F1E9"),
            labelText = Color.parseColor("#1F2A38"),
            titleText = Color.parseColor("#2B211E"),
            subtitleText = Color.parseColor("#6B625A"),
        )
        BlueprintStyle.BLUEPRINT -> DrawingThemeColors(
            background = Color.parseColor("#102A43"),
            gridMinor = Color.parseColor("#1B3B5A"),
            gridMajor = Color.parseColor("#244D73"),
            fill = Color.parseColor("#2248CAE4"),
            stroke = Color.parseColor("#FFFFFF"),
            guide = Color.parseColor("#90E0EF"),
            centerAxis = Color.parseColor("#64B5F6"),
            dimensionLine = Color.parseColor("#FFD166"),
            labelBg = Color.parseColor("#163859"),
            labelText = Color.parseColor("#FFF8E7"),
            titleText = Color.WHITE,
            subtitleText = Color.parseColor("#BCCCDC"),
        )
        BlueprintStyle.HIGH_CONTRAST -> DrawingThemeColors(
            background = Color.WHITE,
            gridMinor = Color.parseColor("#EEEEEE"),
            gridMajor = Color.parseColor("#CCCCCC"),
            fill = Color.parseColor("#12000000"),
            stroke = Color.BLACK,
            guide = Color.parseColor("#B00020"),
            centerAxis = Color.parseColor("#555555"),
            dimensionLine = Color.parseColor("#0D47A1"),
            labelBg = Color.WHITE,
            labelText = Color.BLACK,
            titleText = Color.BLACK,
            subtitleText = Color.parseColor("#333333"),
        )
    }

    fun drawAllPiecesGrid(
        canvas: Canvas,
        bounds: RectF,
        pattern: CalculatedPattern,
        style: BlueprintStyle,
        unitMode: DrawingUnitMode,
        showGrid: Boolean,
        textScale: Float = 1f,
        highlightedField: MeasurementField? = null,
        useBasePieces: Boolean = false,
        pieceSplitLines: Map<String, List<Int>> = emptyMap(),
        activeDragCut: Pair<String, Int>? = null,
    ) {
        val colors = themeColorsFor(style)
        val bgPaint = Paint().apply { color = colors.background }
        canvas.drawRect(bounds, bgPaint)

        val pieces = if (useBasePieces) pattern.basePieces else pattern.pieces
        if (pieces.isEmpty()) return

        val aspect = bounds.width() / bounds.height().coerceAtLeast(1f)
        val cols = when {
            pieces.size == 1 -> 1
            aspect >= 1.45f && pieces.size >= 3 -> 3
            aspect <= 0.72f && bounds.width() < 700f -> 1
            else -> 2
        }
        val rows = (pieces.size + cols - 1) / cols
        val cellW = bounds.width() / cols
        val cellH = bounds.height() / rows

        val maxPieceW = pieces.maxOf { it.maxWidthCm }.coerceAtLeast(10.0)
        val maxPieceH = pieces.maxOf { it.maxHeightCm }.coerceAtLeast(10.0)
        val uniformPxPerCm = PatternDrawingLayout.computeUniformPxPerCm(
            boundsW = cellW,
            boundsH = cellH,
            maxPieceW = maxPieceW,
            maxPieceH = maxPieceH,
            textScale = textScale,
        )
        val showMachineNeedles = pattern.project.knittingMode != KnittingMode.HAND

        pieces.forEachIndexed { index, piece ->
            val col = index % cols
            val row = index / cols
            val cellRect = RectF(
                bounds.left + col * cellW,
                bounds.top + row * cellH,
                bounds.left + (col + 1) * cellW,
                bounds.top + (row + 1) * cellH,
            )
            drawSinglePiece(
                canvas = canvas,
                bounds = cellRect,
                piece = piece,
                style = style,
                unitMode = unitMode,
                showGrid = showGrid,
                forcedPxPerCm = uniformPxPerCm,
                drawBackground = false,
                textScale = textScale,
                highlightedField = highlightedField,
                showMachineNeedles = showMachineNeedles,
                cutLines = if (useBasePieces) pieceSplitLines[piece.id].orEmpty() else emptyList(),
                activeDragCutIndex = if (activeDragCut?.first == piece.id) activeDragCut.second else null,
            )
        }
    }

    fun drawSinglePiece(
        canvas: Canvas,
        bounds: RectF,
        piece: PiecePattern,
        style: BlueprintStyle,
        unitMode: DrawingUnitMode,
        showGrid: Boolean,
        forcedPxPerCm: Float? = null,
        drawBackground: Boolean = true,
        textScale: Float = 1f,
        highlightedField: MeasurementField? = null,
        showMachineNeedles: Boolean = true,
        cutLines: List<Int> = emptyList(),
        activeDragCutIndex: Int? = null,
    ) {
        val colors = themeColorsFor(style)
        if (drawBackground) {
            canvas.drawRect(bounds, Paint().apply { color = colors.background })
        }

        val metrics = PatternDrawingLayout.computeMetrics(bounds.width(), bounds.height(), textScale)
        val effectiveScale = metrics.effectiveScale

        val pxPerCm = forcedPxPerCm ?: min(
            metrics.availW / piece.maxWidthCm.toFloat().coerceAtLeast(1f),
            metrics.availH / piece.maxHeightCm.toFloat().coerceAtLeast(1f),
        )

        val drawW = piece.maxWidthCm.toFloat() * pxPerCm
        val drawH = piece.maxHeightCm.toFloat() * pxPerCm
        val originX = bounds.left + (bounds.width() - drawW) / 2f
        val originBottomY = bounds.top + metrics.padTop + (metrics.availH - drawH) / 2f + drawH
        val pieceLeftX = originX
        val pieceRightX = originX + drawW
        val pieceTopY = originBottomY - drawH

        fun toScreenX(xCm: Double): Float = originX + (xCm.toFloat() * pxPerCm)
        fun toScreenY(yCm: Double): Float = originBottomY - (yCm.toFloat() * pxPerCm)

        // Optional 2cm / 5cm grid strictly clamped to piece bounding box
        if (showGrid || highlightedField == MeasurementField.GAUGE) {
            val isGaugeHighlight = highlightedField == MeasurementField.GAUGE
            val minorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isGaugeHighlight) Color.parseColor("#66FF6D00") else colors.gridMinor
                strokeWidth = if (isGaugeHighlight) 1.4f else 0.9f
            }
            val majorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isGaugeHighlight) Color.parseColor("#CCFF6D00") else colors.gridMajor
                strokeWidth = if (isGaugeHighlight) 2.0f else 1.3f
            }
            val stepCm = if (pxPerCm >= 8f) 2 else 5
            var x = 0
            while (x <= piece.maxWidthCm.toInt()) {
                val sx = toScreenX(x.toDouble())
                val p = if (x % 10 == 0) majorPaint else minorPaint
                canvas.drawLine(sx, originBottomY - drawH, sx, originBottomY, p)
                x += stepCm
            }
            var y = 0
            while (y <= piece.maxHeightCm.toInt()) {
                val sy = toScreenY(y.toDouble())
                val p = if (y % 10 == 0) majorPaint else minorPaint
                canvas.drawLine(originX, sy, originX + drawW, sy, p)
                y += stepCm
            }
        }

        // Piece title & quick spec
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.titleText
            textSize = metrics.titleTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.subtitleText
            textSize = metrics.subtitleTextSize
            textAlign = Paint.Align.CENTER
        }
        val qtyStr = if (piece.quantity > 1) " (×${piece.quantity})" else ""
        canvas.drawText(
            "${piece.title}$qtyStr",
            bounds.centerX(),
            bounds.top + 15f * effectiveScale.coerceAtLeast(0.85f),
            titlePaint,
        )
        val subtitleText = if (showMachineNeedles) {
            "Набор: ${piece.castOnStitches} п. | Всего: ${piece.totalRows} р. | ${piece.castOnNeedles}"
        } else {
            "Набор: ${piece.castOnStitches} п. | Всего: ${piece.totalRows} р."
        }
        canvas.drawText(
            subtitleText,
            bounds.centerX(),
            bounds.top + 27f * effectiveScale.coerceAtLeast(0.85f),
            subtitlePaint,
        )

        // Contour fill & stroke
        if (piece.contourPoints.size >= 3) {
            val path = Path()
            piece.contourPoints.forEachIndexed { i, pt ->
                val sx = toScreenX(pt.xCm)
                val sy = toScreenY(pt.yCm)
                if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            path.close()

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.fill
                this.style = Paint.Style.FILL
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.stroke
                this.style = Paint.Style.STROKE
                strokeWidth = 2.0f * textScale.coerceAtLeast(0.8f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }

        // Center symmetry axis (only for unsplit symmetric pieces)
        if (!piece.isSplitPart) {
            val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.centerAxis
                this.style = Paint.Style.STROKE
                strokeWidth = 1.0f * textScale.coerceAtLeast(0.8f)
                pathEffect = DashPathEffect(floatArrayOf(7f * textScale, 5f * textScale), 0f)
            }
            val centerX = toScreenX(piece.maxWidthCm / 2.0)
            canvas.drawLine(centerX, originBottomY + 4f, centerX, originBottomY - drawH - 4f, axisPaint)
        }

        // Internal construction guides
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.guide
            this.style = Paint.Style.STROKE
            strokeWidth = 1.2f * textScale.coerceAtLeast(0.8f)
            pathEffect = DashPathEffect(floatArrayOf(5f * textScale, 4f * textScale), 0f)
        }
        for ((p1, p2) in piece.internalGuides) {
            canvas.drawLine(
                toScreenX(p1.xCm),
                toScreenY(p1.yCm),
                toScreenX(p2.xCm),
                toScreenY(p2.yCm),
                guidePaint,
            )
        }

        // Dimension annotations (ГОСТ/ЕСКД arrows + collision-free clipped pills)
        val dimLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.dimensionLine
            strokeWidth = 1.1f * effectiveScale.coerceAtLeast(0.8f)
        }
        val activeDimLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF5722")
            strokeWidth = 1.8f * effectiveScale.coerceAtLeast(0.8f)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.labelText
            textSize = metrics.labelTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val activeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = metrics.labelTextSize + 0.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.labelBg
            this.style = Paint.Style.FILL
        }
        val activeLabelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF5722")
            this.style = Paint.Style.FILL
        }

        val clipBounds = Box2D(
            left = bounds.left + 3f,
            top = bounds.top + 3f,
            right = bounds.right - 3f,
            bottom = bounds.bottom - 3f,
        )
        val placedBoxes = mutableListOf(
            Box2D(
                left = bounds.left,
                top = bounds.top,
                right = bounds.right,
                bottom = bounds.top + 33f * effectiveScale.coerceAtLeast(0.85f),
            ),
        )

        val effectiveUnitMode = if (!showMachineNeedles && unitMode == DrawingUnitMode.MACHINE_NEEDLES) {
            DrawingUnitMode.STITCHES_ROWS
        } else {
            unitMode
        }

        val padH = 3.5f * effectiveScale.coerceIn(0.75f, 1.15f)
        val padV = 1.8f * effectiveScale.coerceIn(0.75f, 1.15f)
        val maxLeftOff = piece.annotations
            .filter { it.orientation == AnnotationOrientation.VERTICAL_LEFT }
            .maxOfOrNull { it.offsetMm } ?: 14f
        val maxRightOff = piece.annotations
            .filter { it.orientation == AnnotationOrientation.VERTICAL_RIGHT }
            .maxOfOrNull { it.offsetMm } ?: 14f

        for (ann in piece.annotations) {
            val isHighlighted = highlightedField != null && ann.field == highlightedField
            val lineP = if (isHighlighted) activeDimLinePaint else dimLinePaint
            val txtP = if (isHighlighted) activeLabelPaint else labelPaint
            val bgP = if (isHighlighted) activeLabelBgPaint else labelBgPaint
            val label = formatAnnotationLabel(ann, effectiveUnitMode)

            val textW = txtP.measureText(label)
            val fm = txtP.fontMetrics
            val textH = fm.descent - fm.ascent
            val pillW = textW + 2f * padH
            val pillH = textH + 2f * padV

            val x1 = toScreenX(ann.start.xCm)
            val y1 = toScreenY(ann.start.yCm)
            val x2 = toScreenX(ann.end.xCm)
            val y2 = toScreenY(ann.end.yCm)
            val off = ann.offsetMm * effectiveScale
            val arrowSize = 3.8f * effectiveScale.coerceAtLeast(0.75f)

            when (ann.orientation) {
                AnnotationOrientation.HORIZONTAL_BOTTOM -> {
                    val ly = (max(y1, y2) + off).coerceAtMost(clipBounds.bottom - pillH / 2f - 2f)
                    canvas.drawLine(x1, y1, x1, ly + 3f, lineP)
                    canvas.drawLine(x2, y2, x2, ly + 3f, lineP)
                    canvas.drawLine(x1, ly, x2, ly, lineP)
                    drawArrowHeads(canvas, x1, ly, x2, ly, lineP, arrowSize)
                    val placed = PatternDrawingLayout.placeLabel(
                        anchorX = (x1 + x2) / 2f,
                        anchorY = ly,
                        boxW = pillW,
                        boxH = pillH,
                        preferredDx = 0f,
                        preferredDy = (pillH + 3f),
                        clipBounds = clipBounds,
                        placed = placedBoxes,
                    )
                    drawPlacedHorizontalPill(canvas, placed, (x1 + x2) / 2f, ly, label, txtP, bgP, lineP, padH, padV)
                }
                AnnotationOrientation.HORIZONTAL_TOP -> {
                    val ly = (min(pieceTopY, min(y1, y2)) - off).coerceAtLeast(bounds.top + 36f * effectiveScale.coerceAtLeast(0.85f) + pillH / 2f)
                    canvas.drawLine(x1, y1, x1, ly - 3f, lineP)
                    canvas.drawLine(x2, y2, x2, ly - 3f, lineP)
                    canvas.drawLine(x1, ly, x2, ly, lineP)
                    drawArrowHeads(canvas, x1, ly, x2, ly, lineP, arrowSize)
                    val placed = PatternDrawingLayout.placeLabel(
                        anchorX = (x1 + x2) / 2f,
                        anchorY = ly,
                        boxW = pillW,
                        boxH = pillH,
                        preferredDx = 0f,
                        preferredDy = -(pillH + 3f),
                        clipBounds = clipBounds,
                        placed = placedBoxes,
                    )
                    drawPlacedHorizontalPill(canvas, placed, (x1 + x2) / 2f, ly, label, txtP, bgP, lineP, padH, padV)
                }
                AnnotationOrientation.VERTICAL_LEFT -> {
                    val refLeftX = min(pieceLeftX, min(x1, x2))
                    val lx = (refLeftX - off).coerceAtLeast(clipBounds.left + pillH / 2f + 2f)
                    val segLen = kotlin.math.abs(y2 - y1)
                    canvas.drawLine(x1, y1, lx - 3f, y1, lineP)
                    canvas.drawLine(x2, y2, lx - 3f, y2, lineP)
                    canvas.drawLine(lx, y1, lx, y2, lineP)
                    drawArrowHeads(canvas, lx, y1, lx, y2, lineP, arrowSize)
                    val midY = (y1 + y2) / 2f
                    if (segLen < pillW + 4f) {
                        val outerX = (refLeftX - maxLeftOff * effectiveScale - 7f * effectiveScale)
                            .coerceAtLeast(clipBounds.left + pillW + 4f)
                        val anchorX = outerX - pillW / 2f
                        val placed = PatternDrawingLayout.placeLabel(
                            anchorX = anchorX,
                            anchorY = midY,
                            boxW = pillW,
                            boxH = pillH,
                            preferredDx = 0f,
                            preferredDy = (pillH + 3f),
                            clipBounds = clipBounds,
                            placed = placedBoxes,
                        )
                        val leaderEndX = when {
                            placed.box.right <= lx -> placed.box.right
                            placed.box.left >= lx -> placed.box.left
                            else -> placed.cx
                        }
                        if (placed.box.right <= lx || placed.box.left >= lx || placed.movedFromAnchor) {
                            canvas.drawLine(lx, midY, leaderEndX, placed.cy, lineP)
                        }
                        drawPlacedHorizontalPill(canvas, placed, lx, midY, label, txtP, bgP, lineP, padH, padV, drawLeader = false)
                    } else {
                        val placed = PatternDrawingLayout.placeLabel(
                            anchorX = lx,
                            anchorY = midY,
                            boxW = pillH,
                            boxH = pillW,
                            preferredDx = -(pillH + 4f),
                            preferredDy = 0f,
                            clipBounds = clipBounds,
                            placed = placedBoxes,
                        )
                        drawPlacedRotatedPill(canvas, placed, label, txtP, bgP, lineP, padH, padV)
                    }
                }
                AnnotationOrientation.VERTICAL_RIGHT -> {
                    val refRightX = max(pieceRightX, max(x1, x2))
                    val lx = (refRightX + off).coerceAtMost(clipBounds.right - pillH / 2f - 2f)
                    val segLen = kotlin.math.abs(y2 - y1)
                    canvas.drawLine(x1, y1, lx + 3f, y1, lineP)
                    canvas.drawLine(x2, y2, lx + 3f, y2, lineP)
                    canvas.drawLine(lx, y1, lx, y2, lineP)
                    drawArrowHeads(canvas, lx, y1, lx, y2, lineP, arrowSize)
                    val midY = (y1 + y2) / 2f
                    if (segLen < pillW + 4f) {
                        val outerX = (refRightX + maxRightOff * effectiveScale + 7f * effectiveScale)
                            .coerceAtMost(clipBounds.right - pillW - 4f)
                        val anchorX = outerX + pillW / 2f
                        val placed = PatternDrawingLayout.placeLabel(
                            anchorX = anchorX,
                            anchorY = midY,
                            boxW = pillW,
                            boxH = pillH,
                            preferredDx = 0f,
                            preferredDy = -(pillH + 3f),
                            clipBounds = clipBounds,
                            placed = placedBoxes,
                        )
                        val leaderEndX = when {
                            placed.box.left >= lx -> placed.box.left
                            placed.box.right <= lx -> placed.box.right
                            else -> placed.cx
                        }
                        if (placed.box.left >= lx || placed.box.right <= lx || placed.movedFromAnchor) {
                            canvas.drawLine(lx, midY, leaderEndX, placed.cy, lineP)
                        }
                        drawPlacedHorizontalPill(canvas, placed, lx, midY, label, txtP, bgP, lineP, padH, padV, drawLeader = false)
                    } else {
                        val placed = PatternDrawingLayout.placeLabel(
                            anchorX = lx,
                            anchorY = midY,
                            boxW = pillH,
                            boxH = pillW,
                            preferredDx = (pillH + 4f),
                            preferredDy = 0f,
                            clipBounds = clipBounds,
                            placed = placedBoxes,
                        )
                        drawPlacedRotatedPill(canvas, placed, label, txtP, bgP, lineP, padH, padV)
                    }
                }
                AnnotationOrientation.INTERNAL_HORIZONTAL -> {
                    canvas.drawLine(x1, y1, x2, y2, lineP)
                    drawArrowHeads(canvas, x1, y1, x2, y2, lineP, arrowSize)
                    val placed = PatternDrawingLayout.placeLabel(
                        anchorX = (x1 + x2) / 2f,
                        anchorY = (y1 + y2) / 2f,
                        boxW = pillW,
                        boxH = pillH,
                        preferredDx = 0f,
                        preferredDy = (pillH + 3f),
                        clipBounds = clipBounds,
                        placed = placedBoxes,
                    )
                    drawPlacedHorizontalPill(canvas, placed, (x1 + x2) / 2f, (y1 + y2) / 2f, label, txtP, bgP, lineP, padH, padV)
                }
                AnnotationOrientation.INTERNAL_VERTICAL -> {
                    canvas.drawLine(x1, y1, x2, y2, lineP)
                    drawArrowHeads(canvas, x1, y1, x2, y2, lineP, arrowSize)
                    val segLen = kotlin.math.abs(y2 - y1)
                    val anchorY = if (segLen < pillH + 10f) {
                        max(y1, y2) + pillH + 6f
                    } else {
                        (y1 + y2) / 2f
                    }
                    val placed = PatternDrawingLayout.placeLabel(
                        anchorX = (x1 + x2) / 2f,
                        anchorY = anchorY,
                        boxW = pillW,
                        boxH = pillH,
                        preferredDx = 0f,
                        preferredDy = (pillH + 3f),
                        clipBounds = clipBounds,
                        placed = placedBoxes,
                    )
                    drawPlacedHorizontalPill(
                        canvas,
                        placed,
                        (x1 + x2) / 2f,
                        (y1 + y2) / 2f,
                        label,
                        txtP,
                        bgP,
                        lineP,
                        padH,
                        padV,
                    )
                }
            }
        }

        // Interactive vertical cut lines, draggable handle buttons & numbered zones
        val sanitizedCuts = PieceSplitter.sanitizeCuts(cutLines, piece.maxStitches)
        if (sanitizedCuts.isNotEmpty()) {
            val cutColor = Color.parseColor("#D84315")
            val activeCutColor = Color.parseColor("#FF5722")
            val cutLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cutColor
                this.style = Paint.Style.STROKE
                strokeWidth = 2.0f * effectiveScale.coerceAtLeast(0.85f)
                pathEffect = DashPathEffect(floatArrayOf(6f * effectiveScale, 4f * effectiveScale), 0f)
            }
            val activeCutLinePaint = Paint(cutLinePaint).apply {
                color = activeCutColor
                strokeWidth = 2.8f * effectiveScale.coerceAtLeast(0.85f)
            }
            val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cutColor
                this.style = Paint.Style.FILL
            }
            val activeHandleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = activeCutColor
                this.style = Paint.Style.FILL
            }
            val handleBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                this.style = Paint.Style.STROKE
                strokeWidth = 1.6f * effectiveScale.coerceAtLeast(0.85f)
            }
            val handleIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.5f * effectiveScale.coerceAtLeast(0.85f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val zoneTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cutColor
                textSize = 8.4f * effectiveScale.coerceAtLeast(0.85f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            // Numbered zones with +1 seam stitch indication
            val partsPreview = PieceSplitter.previewPartWidths(piece.maxStitches, sanitizedCuts)
            val zoneY = originBottomY - drawH * 0.25f
            for (part in partsPreview) {
                val x1 = originX + (part.startBaseStitch.toFloat() / piece.maxStitches.coerceAtLeast(1)) * drawW
                val x2 = originX + (part.endBaseStitch.toFloat() / piece.maxStitches.coerceAtLeast(1)) * drawW
                val zx = (x1 + x2) / 2f
                val zoneLabel = "№${part.partNumber} (${part.totalStitches} п.)"
                val fm = zoneTextPaint.fontMetrics
                val zw = zoneTextPaint.measureText(zoneLabel) + 8f
                val zh = (fm.descent - fm.ascent) + 4f
                val zr = RectF(zx - zw / 2f, zoneY - zh / 2f, zx + zw / 2f, zoneY + zh / 2f)
                canvas.drawRoundRect(zr, 4f, 4f, Paint().apply { color = Color.parseColor("#E6FFF3EE") })
                canvas.drawRoundRect(zr, 4f, 4f, Paint().apply { color = cutColor; this.style = Paint.Style.STROKE; strokeWidth = 0.8f })
                canvas.drawText(zoneLabel, zx, zoneY - (fm.ascent + fm.descent) / 2f, zoneTextPaint)
            }

            // Cut lines + draggable buttons + stitch number pill above button
            val handleY = originBottomY - drawH * 0.72f
            val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.8f * effectiveScale.coerceAtLeast(0.85f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            for ((idx, cutSts) in sanitizedCuts.withIndex()) {
                val isActive = activeDragCutIndex == idx
                val cutX = originX + (cutSts.toFloat() / piece.maxStitches.coerceAtLeast(1)) * drawW
                canvas.drawLine(
                    cutX,
                    originBottomY + 4f,
                    cutX,
                    originBottomY - drawH - 10f,
                    if (isActive) activeCutLinePaint else cutLinePaint,
                )

                val btnW = 24f * effectiveScale.coerceIn(0.85f, 1.3f)
                val btnH = 16f * effectiveScale.coerceIn(0.85f, 1.3f)
                val btnRect = RectF(cutX - btnW / 2f, handleY - btnH / 2f, cutX + btnW / 2f, handleY + btnH / 2f)
                canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, if (isActive) activeHandleFill else handleFill)
                canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, handleBorder)
                val hFm = handleIconPaint.fontMetrics
                canvas.drawText("◀ ▶", cutX, handleY - (hFm.ascent + hFm.descent) / 2f, handleIconPaint)

                // Stitch number pill directly above handle button
                val pillText = "$cutSts п."
                val pFm = pillTextPaint.fontMetrics
                val pw = pillTextPaint.measureText(pillText) + 10f
                val ph = (pFm.descent - pFm.ascent) + 5f
                val pillCy = handleY - btnH / 2f - ph / 2f - 4f
                val pillRect = RectF(cutX - pw / 2f, pillCy - ph / 2f, cutX + pw / 2f, pillCy + ph / 2f)
                canvas.drawRoundRect(pillRect, 4f, 4f, if (isActive) activeHandleFill else handleFill)
                canvas.drawRoundRect(pillRect, 4f, 4f, handleBorder)
                canvas.drawText(pillText, cutX, pillCy - (pFm.ascent + pFm.descent) / 2f, pillTextPaint)
            }
        }

        // Real-time field highlight overlays
        val overlays = highlightedField?.let { piece.highlightTargets[it] }.orEmpty()
        if (overlays.isNotEmpty()) {
            val haloColor = Color.parseColor("#55FF6D00")
            val accentColor = Color.parseColor("#FF5722")
            val bandFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38FF9800")
                this.style = Paint.Style.FILL
            }
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = haloColor
                this.style = Paint.Style.STROKE
                strokeWidth = 10f * effectiveScale
                strokeCap = Paint.Cap.ROUND
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                this.style = Paint.Style.STROKE
                strokeWidth = 3.2f * effectiveScale
                strokeCap = Paint.Cap.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                this.style = Paint.Style.FILL
            }
            val calloutBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF5722")
                this.style = Paint.Style.FILL
            }
            val calloutText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10f * effectiveScale
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            for (ov in overlays) {
                when (ov) {
                    is HighlightOverlay.Segment -> {
                        val sx1 = toScreenX(ov.start.xCm)
                        val sy1 = toScreenY(ov.start.yCm)
                        val sx2 = toScreenX(ov.end.xCm)
                        val sy2 = toScreenY(ov.end.yCm)
                        canvas.drawLine(sx1, sy1, sx2, sy2, haloPaint)
                        canvas.drawLine(sx1, sy1, sx2, sy2, accentPaint)
                        canvas.drawCircle(sx1, sy1, 4f * effectiveScale, dotPaint)
                        canvas.drawCircle(sx2, sy2, 4f * effectiveScale, dotPaint)
                        drawDimensionPill(
                            canvas,
                            (sx1 + sx2) / 2f,
                            (sy1 + sy2) / 2f,
                            ov.label,
                            calloutText,
                            calloutBg,
                            calloutBg,
                        )
                    }
                    is HighlightOverlay.Polyline -> {
                        if (ov.points.size >= 2) {
                            val p = Path()
                            ov.points.forEachIndexed { idx, pt ->
                                val sx = toScreenX(pt.xCm)
                                val sy = toScreenY(pt.yCm)
                                if (idx == 0) p.moveTo(sx, sy) else p.lineTo(sx, sy)
                            }
                            canvas.drawPath(p, haloPaint)
                            canvas.drawPath(p, accentPaint)
                        }
                    }
                    is HighlightOverlay.Band -> {
                        val left = min(toScreenX(ov.x1Cm), toScreenX(ov.x2Cm))
                        val right = max(toScreenX(ov.x1Cm), toScreenX(ov.x2Cm))
                        val top = min(toScreenY(ov.y1Cm), toScreenY(ov.y2Cm))
                        val bottom = max(toScreenY(ov.y1Cm), toScreenY(ov.y2Cm))
                        val r = RectF(left, top, right, bottom)
                        canvas.drawRect(r, bandFill)
                        canvas.drawRect(r, accentPaint)
                        drawDimensionPill(
                            canvas,
                            r.centerX(),
                            r.centerY(),
                            ov.label,
                            calloutText,
                            calloutBg,
                            calloutBg,
                        )
                    }
                }
            }
        }
    }

    private fun drawPlacedHorizontalPill(
        canvas: Canvas,
        placed: PlacedLabel,
        anchorX: Float,
        anchorY: Float,
        text: String,
        textPaint: Paint,
        bgPaint: Paint,
        borderPaint: Paint,
        padH: Float,
        padV: Float,
        drawLeader: Boolean = true,
    ) {
        if (drawLeader && placed.movedFromAnchor) {
            val leaderPaint = Paint(borderPaint).apply { alpha = 150; strokeWidth = 0.7f }
            canvas.drawLine(anchorX, anchorY, placed.cx, placed.cy, leaderPaint)
        }
        val rect = RectF(placed.box.left, placed.box.top, placed.box.right, placed.box.bottom)
        canvas.drawRoundRect(rect, 3.5f, 3.5f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.75f }
        canvas.drawRoundRect(rect, 3.5f, 3.5f, strokeOnly)
        val fm = textPaint.fontMetrics
        val baseline = placed.cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, placed.cx, baseline, textPaint)
    }

    private fun drawPlacedRotatedPill(
        canvas: Canvas,
        placed: PlacedLabel,
        text: String,
        textPaint: Paint,
        bgPaint: Paint,
        borderPaint: Paint,
        padH: Float,
        padV: Float,
    ) {
        val textW = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        canvas.save()
        canvas.rotate(-90f, placed.cx, placed.cy)
        val localRect = RectF(
            placed.cx - textW / 2f - padH,
            placed.cy - textH / 2f - padV,
            placed.cx + textW / 2f + padH,
            placed.cy + textH / 2f + padV,
        )
        canvas.drawRoundRect(localRect, 3.5f, 3.5f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.75f }
        canvas.drawRoundRect(localRect, 3.5f, 3.5f, strokeOnly)
        val baseline = placed.cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, placed.cx, baseline, textPaint)
        canvas.restore()
    }

    private fun drawArrowHeads(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        paint: Paint,
        size: Float,
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = kotlin.math.hypot(dx, dy)
        if (len < size * 2.2f) return
        val ux = dx / len
        val uy = dy / len
        val px = -uy
        val py = ux
        val wing = size * 0.45f

        canvas.drawLine(x1, y1, x1 + ux * size + px * wing, y1 + uy * size + py * wing, paint)
        canvas.drawLine(x1, y1, x1 + ux * size - px * wing, y1 + uy * size - py * wing, paint)
        canvas.drawLine(x2, y2, x2 - ux * size + px * wing, y2 - uy * size + py * wing, paint)
        canvas.drawLine(x2, y2, x2 - ux * size - px * wing, y2 - uy * size - py * wing, paint)
    }

    private fun formatAnnotationLabel(ann: DimensionAnnotation, mode: DrawingUnitMode): String {
        val core = when (mode) {
            DrawingUnitMode.CM -> ann.labelCm
            DrawingUnitMode.STITCHES_ROWS -> ann.labelStitchesOrRows
            DrawingUnitMode.BOTH -> "${ann.labelCm} | ${ann.labelStitchesOrRows}"
            DrawingUnitMode.MACHINE_NEEDLES -> ann.labelNeedles ?: ann.labelStitchesOrRows
        }
        return if (ann.prefix.isNotBlank()) "${ann.prefix} $core" else core
    }

    private fun drawDimensionPill(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        text: String,
        textPaint: Paint,
        bgPaint: Paint,
        borderPaint: Paint,
    ) {
        val textW = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val padH = 5f
        val padV = 2.5f
        val rect = RectF(
            cx - textW / 2f - padH,
            cy - textH / 2f - padV,
            cx + textW / 2f + padH,
            cy + textH / 2f + padV,
        )
        canvas.drawRoundRect(rect, 4f, 4f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }
        canvas.drawRoundRect(rect, 4f, 4f, strokeOnly)
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
    }
}
