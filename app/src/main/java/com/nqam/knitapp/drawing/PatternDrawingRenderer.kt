package com.nqam.knitapp.drawing

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DimensionAnnotation
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.HighlightOverlay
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
            titleText = Color.parseColor("#FFFFFF"),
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
    ) {
        val colors = themeColorsFor(style)
        val bgPaint = Paint().apply { color = colors.background }
        canvas.drawRect(bounds, bgPaint)

        val pieces = pattern.pieces
        if (pieces.isEmpty()) return

        val aspect = bounds.width() / bounds.height().coerceAtLeast(1f)
        val cols = when {
            pieces.size == 1 -> 1
            aspect >= 1.45f && pieces.size == 3 -> 3
            aspect <= 0.72f && bounds.width() < 700f -> 1
            else -> 2
        }
        val rows = (pieces.size + cols - 1) / cols
        val cellW = bounds.width() / cols
        val cellH = bounds.height() / rows

        // Use uniform scale across all pieces so proportions match visually
        val cellScale = (min(cellW, cellH) / 360f).coerceIn(0.65f, 1.25f) * textScale
        val maxPieceW = pieces.maxOf { it.maxWidthCm }.coerceAtLeast(10.0)
        val maxPieceH = pieces.maxOf { it.maxHeightCm }.coerceAtLeast(10.0)
        val marginPx = 56f * cellScale
        val availW = (cellW - 2f * marginPx).coerceAtLeast(40f)
        val availH = (cellH - 2f * marginPx - 28f * cellScale).coerceAtLeast(40f)
        val uniformPxPerCm = min(availW / maxPieceW.toFloat(), availH / maxPieceH.toFloat())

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
    ) {
        val colors = themeColorsFor(style)
        if (drawBackground) {
            canvas.drawRect(bounds, Paint().apply { color = colors.background })
        }

        val effectiveScale = (min(bounds.width(), bounds.height()) / 380f).coerceIn(0.62f, 1.32f) * textScale
        val padX = 76f * effectiveScale
        val padTop = 74f * effectiveScale
        val padBottom = 56f * effectiveScale
        val availW = (bounds.width() - 2f * padX).coerceAtLeast(40f)
        val availH = (bounds.height() - padTop - padBottom).coerceAtLeast(40f)

        val pxPerCm = forcedPxPerCm ?: min(
            availW / piece.maxWidthCm.toFloat().coerceAtLeast(1f),
            availH / piece.maxHeightCm.toFloat().coerceAtLeast(1f),
        )

        val drawW = piece.maxWidthCm.toFloat() * pxPerCm
        val drawH = piece.maxHeightCm.toFloat() * pxPerCm
        val originX = bounds.left + (bounds.width() - drawW) / 2f
        val originBottomY = bounds.top + padTop + (availH - drawH) / 2f + drawH

        fun toScreenX(xCm: Double): Float = originX + (xCm.toFloat() * pxPerCm)
        fun toScreenY(yCm: Double): Float = originBottomY - (yCm.toFloat() * pxPerCm)

        // Optional 5cm / 1cm grid
        if (showGrid || highlightedField == MeasurementField.GAUGE) {
            val isGaugeHighlight = highlightedField == MeasurementField.GAUGE
            val minorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isGaugeHighlight) Color.parseColor("#66FF6D00") else colors.gridMinor
                strokeWidth = if (isGaugeHighlight) 1.6f else 1f
            }
            val majorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isGaugeHighlight) Color.parseColor("#CCFF6D00") else colors.gridMajor
                strokeWidth = if (isGaugeHighlight) 2.2f else 1.5f
            }
            val stepCm = if (pxPerCm >= 8f) 2 else 5
            var x = 0
            while (x <= piece.maxWidthCm.toInt() + stepCm) {
                val sx = toScreenX(x.toDouble())
                val p = if (x % 10 == 0) majorPaint else minorPaint
                canvas.drawLine(sx, originBottomY - drawH - 12f, sx, originBottomY + 12f, p)
                x += stepCm
            }
            var y = 0
            while (y <= piece.maxHeightCm.toInt() + stepCm) {
                val sy = toScreenY(y.toDouble())
                val p = if (y % 10 == 0) majorPaint else minorPaint
                canvas.drawLine(originX - 12f, sy, originX + drawW + 12f, sy, p)
                y += stepCm
            }
        }

        // Piece title & quick spec scaled proportionally
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.titleText
            textSize = 14f * effectiveScale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.subtitleText
            textSize = 10f * effectiveScale
            textAlign = Paint.Align.CENTER
        }
        val qtyStr = if (piece.quantity > 1) " (×${piece.quantity})" else ""
        canvas.drawText(
            "${piece.title}$qtyStr",
            bounds.centerX(),
            bounds.top + 18f * effectiveScale,
            titlePaint,
        )
        canvas.drawText(
            "Набор: ${piece.castOnStitches} п. | Всего: ${piece.totalRows} р. | ${piece.castOnNeedles}",
            bounds.centerX(),
            bounds.top + 32f * effectiveScale,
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
                strokeWidth = 2.4f * textScale
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }

        // Center symmetry axis
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.centerAxis
            this.style = Paint.Style.STROKE
            strokeWidth = 1.2f * textScale
            pathEffect = DashPathEffect(floatArrayOf(8f * textScale, 6f * textScale), 0f)
        }
        val centerX = toScreenX(piece.maxWidthCm / 2.0)
        canvas.drawLine(centerX, originBottomY + 6f, centerX, originBottomY - drawH - 6f, axisPaint)

        // Internal construction guides
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.guide
            this.style = Paint.Style.STROKE
            strokeWidth = 1.4f * textScale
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

        // Dimension annotations (ГОСТ/ЕСКД arrows + multi-tier chains)
        val dimLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.dimensionLine
            strokeWidth = 1.25f * effectiveScale
        }
        val activeDimLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF5722")
            strokeWidth = 2.0f * effectiveScale
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.labelText
            textSize = 9.2f * effectiveScale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val activeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f * effectiveScale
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

        val placedPillRects = mutableListOf<RectF>()

        for (ann in piece.annotations) {
            val isHighlighted = highlightedField != null && ann.field == highlightedField
            val lineP = if (isHighlighted) activeDimLinePaint else dimLinePaint
            val txtP = if (isHighlighted) activeLabelPaint else labelPaint
            val bgP = if (isHighlighted) activeLabelBgPaint else labelBgPaint
            val label = formatAnnotationLabel(ann, unitMode)
            val x1 = toScreenX(ann.start.xCm)
            val y1 = toScreenY(ann.start.yCm)
            val x2 = toScreenX(ann.end.xCm)
            val y2 = toScreenY(ann.end.yCm)
            val off = ann.offsetMm * effectiveScale
            val pillW = txtP.measureText(label) + 14f

            when (ann.orientation) {
                AnnotationOrientation.HORIZONTAL_BOTTOM -> {
                    val ly = max(y1, y2) + off
                    canvas.drawLine(x1, y1, x1, ly + 4f, lineP)
                    canvas.drawLine(x2, y2, x2, ly + 4f, lineP)
                    canvas.drawLine(x1, ly, x2, ly, lineP)
                    drawArrowHeads(canvas, x1, ly, x2, ly, lineP, 4.5f * effectiveScale)
                    drawNonOverlappingPill(
                        canvas, (x1 + x2) / 2f, ly, label, txtP, bgP, lineP,
                        nudgeDx = 0f, nudgeDy = 14f * effectiveScale, placed = placedPillRects,
                    )
                }
                AnnotationOrientation.HORIZONTAL_TOP -> {
                    val ly = min(y1, y2) - off
                    canvas.drawLine(x1, y1, x1, ly - 4f, lineP)
                    canvas.drawLine(x2, y2, x2, ly - 4f, lineP)
                    canvas.drawLine(x1, ly, x2, ly, lineP)
                    drawArrowHeads(canvas, x1, ly, x2, ly, lineP, 4.5f * effectiveScale)
                    drawNonOverlappingPill(
                        canvas, (x1 + x2) / 2f, ly, label, txtP, bgP, lineP,
                        nudgeDx = 0f, nudgeDy = -14f * effectiveScale, placed = placedPillRects,
                    )
                }
                AnnotationOrientation.VERTICAL_LEFT -> {
                    val lx = min(x1, x2) - off
                    val segLen = kotlin.math.abs(y2 - y1)
                    canvas.drawLine(x1, y1, lx - 4f, y1, lineP)
                    canvas.drawLine(x2, y2, lx - 4f, y2, lineP)
                    canvas.drawLine(lx, y1, lx, y2, lineP)
                    drawArrowHeads(canvas, lx, y1, lx, y2, lineP, 4.5f * effectiveScale)
                    val midY = (y1 + y2) / 2f
                    if (segLen < pillW + 8f) {
                        // Short vertical segment -> horizontal leader outward to the left
                        val leaderEnd = lx - 10f * effectiveScale
                        canvas.drawLine(lx, midY, leaderEnd, midY, lineP)
                        drawNonOverlappingPill(
                            canvas, leaderEnd - pillW / 2f, midY, label, txtP, bgP, lineP,
                            nudgeDx = 0f, nudgeDy = 13f * effectiveScale, placed = placedPillRects,
                        )
                    } else {
                        drawNonOverlappingRotatedPill(
                            canvas, lx, midY, label, txtP, bgP, lineP,
                            nudgeDx = -14f * effectiveScale, placed = placedPillRects,
                        )
                    }
                }
                AnnotationOrientation.VERTICAL_RIGHT -> {
                    val lx = max(x1, x2) + off
                    val segLen = kotlin.math.abs(y2 - y1)
                    canvas.drawLine(x1, y1, lx + 4f, y1, lineP)
                    canvas.drawLine(x2, y2, lx + 4f, y2, lineP)
                    canvas.drawLine(lx, y1, lx, y2, lineP)
                    drawArrowHeads(canvas, lx, y1, lx, y2, lineP, 4.5f * effectiveScale)
                    val midY = (y1 + y2) / 2f
                    if (segLen < pillW + 8f) {
                        // Short vertical segment -> horizontal leader outward to the right
                        val leaderEnd = lx + 10f * effectiveScale
                        canvas.drawLine(lx, midY, leaderEnd, midY, lineP)
                        drawNonOverlappingPill(
                            canvas, leaderEnd + pillW / 2f, midY, label, txtP, bgP, lineP,
                            nudgeDx = 0f, nudgeDy = -13f * effectiveScale, placed = placedPillRects,
                        )
                    } else {
                        drawNonOverlappingRotatedPill(
                            canvas, lx, midY, label, txtP, bgP, lineP,
                            nudgeDx = 14f * effectiveScale, placed = placedPillRects,
                        )
                    }
                }
                AnnotationOrientation.INTERNAL_HORIZONTAL -> {
                    canvas.drawLine(x1, y1, x2, y2, lineP)
                    drawArrowHeads(canvas, x1, y1, x2, y2, lineP, 4.5f * effectiveScale)
                    drawNonOverlappingPill(
                        canvas, (x1 + x2) / 2f, (y1 + y2) / 2f, label, txtP, bgP, lineP,
                        nudgeDx = 0f, nudgeDy = 14f * effectiveScale, placed = placedPillRects,
                    )
                }
                AnnotationOrientation.INTERNAL_VERTICAL -> {
                    canvas.drawLine(x1, y1, x2, y2, lineP)
                    drawArrowHeads(canvas, x1, y1, x2, y2, lineP, 4.5f * effectiveScale)
                    val segLen = kotlin.math.abs(y2 - y1)
                    val targetY = if (segLen < 28f * effectiveScale) {
                        max(y1, y2) + 14f * effectiveScale
                    } else {
                        (y1 + y2) / 2f
                    }
                    if (segLen < 28f * effectiveScale) {
                        canvas.drawLine((x1 + x2) / 2f, max(y1, y2), (x1 + x2) / 2f, targetY - 6f, lineP)
                    }
                    drawNonOverlappingPill(
                        canvas, (x1 + x2) / 2f, targetY, label, txtP, bgP, lineP,
                        nudgeDx = 0f, nudgeDy = 14f * effectiveScale, placed = placedPillRects,
                    )
                }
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
                strokeWidth = 11f * effectiveScale
                strokeCap = Paint.Cap.ROUND
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                this.style = Paint.Style.STROKE
                strokeWidth = 3.6f * effectiveScale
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
                textSize = 11f * effectiveScale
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
                        canvas.drawCircle(sx1, sy1, 4.5f * effectiveScale, dotPaint)
                        canvas.drawCircle(sx2, sy2, 4.5f * effectiveScale, dotPaint)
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

        // Start arrowhead pointing toward (x1, y1)
        canvas.drawLine(x1, y1, x1 + ux * size + px * wing, y1 + uy * size + py * wing, paint)
        canvas.drawLine(x1, y1, x1 + ux * size - px * wing, y1 + uy * size - py * wing, paint)

        // End arrowhead pointing toward (x2, y2)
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

    private fun drawNonOverlappingPill(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        text: String,
        textPaint: Paint,
        bgPaint: Paint,
        borderPaint: Paint,
        nudgeDx: Float,
        nudgeDy: Float,
        placed: MutableList<RectF>,
    ) {
        val textW = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val padH = 5f
        val padV = 2.5f
        var curX = cx
        var curY = cy
        var rect = RectF(
            curX - textW / 2f - padH,
            curY - textH / 2f - padV,
            curX + textW / 2f + padH,
            curY + textH / 2f + padV,
        )
        for (attempt in 0 until 6) {
            if (placed.none { RectF.intersects(it, rect) }) break
            curX += nudgeDx
            curY += nudgeDy
            rect = RectF(
                curX - textW / 2f - padH,
                curY - textH / 2f - padV,
                curX + textW / 2f + padH,
                curY + textH / 2f + padV,
            )
        }
        placed.add(rect)
        canvas.drawRoundRect(rect, 4f, 4f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }
        canvas.drawRoundRect(rect, 4f, 4f, strokeOnly)
        val baseline = curY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, curX, baseline, textPaint)
    }

    private fun drawNonOverlappingRotatedPill(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        text: String,
        textPaint: Paint,
        bgPaint: Paint,
        borderPaint: Paint,
        nudgeDx: Float,
        placed: MutableList<RectF>,
    ) {
        val textW = textPaint.measureText(text)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val padH = 5f
        val padV = 2.5f
        var curX = cx
        var rect = RectF(
            curX - textH / 2f - padV,
            cy - textW / 2f - padH,
            curX + textH / 2f + padV,
            cy + textW / 2f + padH,
        )
        for (attempt in 0 until 4) {
            if (placed.none { RectF.intersects(it, rect) }) break
            curX += nudgeDx
            rect = RectF(
                curX - textH / 2f - padV,
                cy - textW / 2f - padH,
                curX + textH / 2f + padV,
                cy + textW / 2f + padH,
            )
        }
        placed.add(rect)
        canvas.save()
        canvas.rotate(-90f, curX, cy)
        val localRect = RectF(
            curX - textW / 2f - padH,
            cy - textH / 2f - padV,
            curX + textW / 2f + padH,
            cy + textH / 2f + padV,
        )
        canvas.drawRoundRect(localRect, 4f, 4f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }
        canvas.drawRoundRect(localRect, 4f, 4f, strokeOnly)
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, curX, baseline, textPaint)
        canvas.restore()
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
        val padH = 6f
        val padV = 3f
        val rect = RectF(
            cx - textW / 2f - padH,
            cy - textH / 2f - padV,
            cx + textW / 2f + padH,
            cy + textH / 2f + padV,
        )
        canvas.drawRoundRect(rect, 5f, 5f, bgPaint)
        val strokeOnly = Paint(borderPaint).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }
        canvas.drawRoundRect(rect, 5f, 5f, strokeOnly)
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, textPaint)
    }
}
