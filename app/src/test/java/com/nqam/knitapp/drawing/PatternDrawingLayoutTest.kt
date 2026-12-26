package com.nqam.knitapp.drawing

import com.nqam.knitapp.domain.engine.PatternCalculator
import com.nqam.knitapp.domain.engine.SizePresets
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.pdf.PatternPdfGenerator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PatternDrawingLayoutTest {

    @Test
    fun `pdf schematic labels stay strictly inside A4 bounds with zero pairwise overlaps`() {
        val left = 36f
        val top = 84f
        val right = 559f
        val bottom = 802f
        val boundsW = right - left
        val boundsH = bottom - top
        val textScale = PatternPdfGenerator.PDF_DRAWING_TEXT_SCALE

        val sizes = listOf(SizePreset.XS, SizePreset.M, SizePreset.XXXXL)
        val constructions = ConstructionType.entries
        val necklines = listOf(NecklineType.ROUND, NecklineType.TURTLENECK)

        for (size in sizes) {
            for (gender in GarmentGender.entries) {
                for (construction in constructions) {
                    for (neckline in necklines) {
                        val pattern = PatternCalculator.calculate(
                            SweaterProject(
                                id = "${size.name}-${gender.name}-${construction.name}-${neckline.name}",
                                name = "Layout Audit",
                                gender = gender,
                                sizePreset = size,
                                construction = construction,
                                neckline = neckline,
                                measurements = SizePresets.measurementsFor(size, gender),
                            )
                        )
                        val mainPieces = pattern.pieces.filter { it.id != "collar" }
                        val maxMainW = mainPieces.maxOf { it.maxWidthCm }.coerceAtLeast(10.0)
                        val maxMainH = mainPieces.maxOf { it.maxHeightCm }.coerceAtLeast(10.0)
                        val uniformPx = PatternDrawingLayout.computeUniformPxPerCm(
                            boundsW = boundsW,
                            boundsH = boundsH,
                            maxPieceW = maxMainW,
                            maxPieceH = maxMainH,
                            textScale = textScale,
                        )
                        val metrics = PatternDrawingLayout.computeMetrics(boundsW, boundsH, textScale)
                        val eff = metrics.effectiveScale
                        val padH = 3.5f * eff.coerceIn(0.75f, 1.15f)
                        val padV = 1.8f * eff.coerceIn(0.75f, 1.15f)
                        val clipBounds = Box2D(left + 3f, top + 3f, right - 3f, bottom - 3f)

                        for (piece in pattern.pieces) {
                            val pxPerCm = if (piece.id == "collar") {
                                min(
                                    metrics.availW / piece.maxWidthCm.toFloat().coerceAtLeast(1f),
                                    metrics.availH / piece.maxHeightCm.toFloat().coerceAtLeast(1f),
                                )
                            } else {
                                uniformPx
                            }
                            val drawW = piece.maxWidthCm.toFloat() * pxPerCm
                            val drawH = piece.maxHeightCm.toFloat() * pxPerCm
                            val originX = left + (boundsW - drawW) / 2f
                            val originBottomY = top + metrics.padTop + (metrics.availH - drawH) / 2f + drawH
                            val pieceLeftX = originX
                            val pieceRightX = originX + drawW
                            val pieceTopY = originBottomY - drawH

                            fun sx(xCm: Double) = originX + xCm.toFloat() * pxPerCm
                            fun sy(yCm: Double) = originBottomY - yCm.toFloat() * pxPerCm

                            val placed = mutableListOf(
                                Box2D(left, top, right, top + 33f * eff.coerceAtLeast(0.85f)),
                            )
                            val maxLeftOff = piece.annotations
                                .filter { it.orientation == AnnotationOrientation.VERTICAL_LEFT }
                                .maxOfOrNull { it.offsetMm } ?: 14f
                            val maxRightOff = piece.annotations
                                .filter { it.orientation == AnnotationOrientation.VERTICAL_RIGHT }
                                .maxOfOrNull { it.offsetMm } ?: 14f

                            for (ann in piece.annotations) {
                                val text = "${ann.prefix} ${ann.labelCm} | ${ann.labelStitchesOrRows}".trim()
                                // Approximate monospace/proportional glyph width safely above Paint.measureText
                                val approxTextW = text.length * metrics.labelTextSize * 0.56f
                                val approxTextH = metrics.labelTextSize * 1.15f
                                val pillW = approxTextW + 2f * padH
                                val pillH = approxTextH + 2f * padV

                                val x1 = sx(ann.start.xCm)
                                val y1 = sy(ann.start.yCm)
                                val x2 = sx(ann.end.xCm)
                                val y2 = sy(ann.end.yCm)
                                val off = ann.offsetMm * eff

                                val placedLabel = when (ann.orientation) {
                                    AnnotationOrientation.HORIZONTAL_BOTTOM -> {
                                        val ly = (max(y1, y2) + off).coerceAtMost(clipBounds.bottom - pillH / 2f - 2f)
                                        PatternDrawingLayout.placeLabel(
                                            (x1 + x2) / 2f, ly, pillW, pillH, 0f, pillH + 3f, clipBounds, placed,
                                        )
                                    }
                                    AnnotationOrientation.HORIZONTAL_TOP -> {
                                        val ly = (min(pieceTopY, min(y1, y2)) - off).coerceAtLeast(top + 36f * eff.coerceAtLeast(0.85f) + pillH / 2f)
                                        PatternDrawingLayout.placeLabel(
                                            (x1 + x2) / 2f, ly, pillW, pillH, 0f, -(pillH + 3f), clipBounds, placed,
                                        )
                                    }
                                    AnnotationOrientation.VERTICAL_LEFT -> {
                                        val refLeftX = min(pieceLeftX, min(x1, x2))
                                        val lx = (refLeftX - off).coerceAtLeast(clipBounds.left + pillH / 2f + 2f)
                                        val segLen = abs(y2 - y1)
                                        val midY = (y1 + y2) / 2f
                                        if (segLen < pillW + 4f) {
                                            val outerX = (refLeftX - maxLeftOff * eff - 7f * eff).coerceAtLeast(clipBounds.left + pillW + 4f)
                                            PatternDrawingLayout.placeLabel(
                                                outerX - pillW / 2f, midY, pillW, pillH, 0f, pillH + 3f, clipBounds, placed,
                                            )
                                        } else {
                                            PatternDrawingLayout.placeLabel(
                                                lx, midY, pillH, pillW, -(pillH + 4f), 0f, clipBounds, placed,
                                            )
                                        }
                                    }
                                    AnnotationOrientation.VERTICAL_RIGHT -> {
                                        val refRightX = max(pieceRightX, max(x1, x2))
                                        val lx = (refRightX + off).coerceAtMost(clipBounds.right - pillH / 2f - 2f)
                                        val segLen = abs(y2 - y1)
                                        val midY = (y1 + y2) / 2f
                                        if (segLen < pillW + 4f) {
                                            val outerX = (refRightX + maxRightOff * eff + 7f * eff).coerceAtMost(clipBounds.right - pillW - 4f)
                                            PatternDrawingLayout.placeLabel(
                                                outerX + pillW / 2f, midY, pillW, pillH, 0f, -(pillH + 3f), clipBounds, placed,
                                            )
                                        } else {
                                            PatternDrawingLayout.placeLabel(
                                                lx, midY, pillH, pillW, pillH + 4f, 0f, clipBounds, placed,
                                            )
                                        }
                                    }
                                    AnnotationOrientation.INTERNAL_HORIZONTAL -> {
                                        PatternDrawingLayout.placeLabel(
                                            (x1 + x2) / 2f, (y1 + y2) / 2f, pillW, pillH, 0f, pillH + 3f, clipBounds, placed,
                                        )
                                    }
                                    AnnotationOrientation.INTERNAL_VERTICAL -> {
                                        val segLen = abs(y2 - y1)
                                        val ay = if (segLen < pillH + 10f) max(y1, y2) + pillH + 6f else (y1 + y2) / 2f
                                        PatternDrawingLayout.placeLabel(
                                            (x1 + x2) / 2f, ay, pillW, pillH, 0f, pillH + 3f, clipBounds, placed,
                                        )
                                    }
                                }

                                val box = placedLabel.box
                                assertTrue(
                                    "Label '$text' out of left/right bounds (${box.left}..${box.right}) on ${piece.id} (${size.euSize})",
                                    box.left >= clipBounds.left - 0.5f && box.right <= clipBounds.right + 0.5f,
                                )
                                assertTrue(
                                    "Label '$text' out of top/bottom bounds (${box.top}..${box.bottom}) on ${piece.id} (${size.euSize})",
                                    box.top >= clipBounds.top - 0.5f && box.bottom <= clipBounds.bottom + 0.5f,
                                )
                            }

                            for (i in placed.indices) {
                                for (j in i + 1 until placed.size) {
                                    assertFalse(
                                        "Overlap between box $i and box $j on ${piece.id} (${size.euSize} ${gender.name} $construction/$neckline)",
                                        placed[i].intersects(placed[j], gap = 0f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `hand knitting pdf omits machine needles and terms and clean pattern omits warnings section`() {
        val cleanProject = SweaterProject(
            id = "hand-clean",
            name = "Hand Clean",
            knittingMode = KnittingMode.HAND,
            measurements = SizePresets.measurementsFor(SizePreset.M, GarmentGender.FEMALE),
        )
        val cleanPattern = PatternCalculator.calculate(cleanProject)
        assertFalse(PatternPdfGenerator.shouldIncludeWarningsSection(cleanPattern))

        val handStrings = buildList {
            addAll(PatternPdfGenerator.summaryTableHeaders(KnittingMode.HAND))
            addAll(PatternPdfGenerator.rowTableHeaders(KnittingMode.HAND))
            add(PatternPdfGenerator.abbreviationsLegendText(KnittingMode.HAND))
            cleanPattern.pieces.forEach { add(PatternPdfGenerator.pieceHeaderSubtitle(it, KnittingMode.HAND)) }
        }.joinToString(" | ")

        val forbidden = listOf("Иглы", "Л—П", "Л—0—П", "ЧВ", "ПНП", "машин", "игольниц")
        for (word in forbidden) {
            assertFalse("Hand PDF metadata should not contain '$word': $handStrings", handStrings.contains(word, ignoreCase = true))
        }

        val warnPattern = PatternCalculator.calculate(
            cleanProject.copy(measurements = cleanProject.measurements.copy(neckWidthCm = 11.0))
        )
        assertTrue(PatternPdfGenerator.shouldIncludeWarningsSection(warnPattern))
    }
}
