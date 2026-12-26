package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.drawing.Box2D
import com.nqam.knitapp.drawing.PatternDrawingLayout
import com.nqam.knitapp.pdf.PatternPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PieceSplitterTest {

    private fun wideProject(
        mode: KnittingMode,
        splitColumn: Int? = null,
        construction: ConstructionType = ConstructionType.SET_IN,
        neckline: NecklineType = NecklineType.ROUND,
    ) = SweaterProject(
        id = "wide-${mode.name}",
        name = "Wide Sweater",
        gender = GarmentGender.MALE,
        sizePreset = SizePreset.XXXXL,
        construction = construction,
        neckline = neckline,
        knittingMode = mode,
        gauge = Gauge(stitchesPerCm = 3.8, rowsPerCm = 5.0),
        measurements = SizePresets.measurementsFor(SizePreset.XXXXL, GarmentGender.MALE),
        machineVerticalSplitColumn = splitColumn,
    )

    @Test
    fun `machine mode splits pieces exceeding 200 stitches into two parts with exact stitch conservation`() {
        val unsplit = PatternCalculator.calculate(wideProject(KnittingMode.BOTH))
        assertFalse(unsplit.hasMachineOversizedPiece)
        assertNull(unsplit.effectiveMachineSplitColumn)
        val origBack = unsplit.pieces.first { it.id == "back" }
        assertTrue(origBack.maxStitches > PieceSplitter.MACHINE_MAX_NEEDLES)

        val splitRes = PatternCalculator.calculate(wideProject(KnittingMode.MACHINE))
        assertTrue(splitRes.hasMachineOversizedPiece)
        assertEquals(origBack.maxStitches, splitRes.maxUnSplitWidthStitches)
        assertNotNull(splitRes.effectiveMachineSplitColumn)

        val backP1 = splitRes.pieces.first { it.id == "back_part1" }
        val backP2 = splitRes.pieces.first { it.id == "back_part2" }
        val frontP1 = splitRes.pieces.first { it.id == "front_part1" }
        val frontP2 = splitRes.pieces.first { it.id == "front_part2" }

        assertTrue(backP1.isSplitPart && backP2.isSplitPart)
        assertTrue(frontP1.isSplitPart && frontP2.isSplitPart)
        assertEquals(origBack.maxStitches, backP1.maxStitches + backP2.maxStitches)
        assertEquals(origBack.castOnStitches, backP1.castOnStitches + backP2.castOnStitches)
        assertTrue(backP1.maxStitches <= PieceSplitter.MACHINE_MAX_NEEDLES)
        assertTrue(backP2.maxStitches <= PieceSplitter.MACHINE_MAX_NEEDLES)
        assertTrue(backP1.contourPoints.size >= 4)
        assertTrue(backP2.contourPoints.size >= 4)
        assertTrue(backP1.rowTable.isNotEmpty() && backP2.rowTable.isNotEmpty())
        assertTrue(splitRes.formulas.any { it.title.contains("разделение", ignoreCase = true) })
    }

    @Test
    fun `hand and universal modes do not split pieces exceeding 200 stitches`() {
        for (mode in listOf(KnittingMode.HAND, KnittingMode.BOTH)) {
            val res = PatternCalculator.calculate(wideProject(mode))
            assertFalse("Mode $mode must not split pieces", res.hasMachineOversizedPiece)
            assertEquals(3, res.pieces.size)
            assertTrue(res.pieces.none { it.isSplitPart })
        }
    }

    @Test
    fun `custom split column is respected and unbalanced split emits warning`() {
        val balanced = PatternCalculator.calculate(wideProject(KnittingMode.MACHINE, splitColumn = 180))
        val backP1 = balanced.pieces.first { it.id == "back_part1" }
        val backP2 = balanced.pieces.first { it.id == "back_part2" }
        assertEquals(180, backP1.maxStitches)
        assertEquals(balanced.maxUnSplitWidthStitches - 180, backP2.maxStitches)
        assertTrue(balanced.warnings.none { it.title.contains("Несбалансированный") })

        val unbalanced = PatternCalculator.calculate(wideProject(KnittingMode.MACHINE, splitColumn = 210))
        assertEquals(210, unbalanced.pieces.first { it.id == "back_part1" }.maxStitches)
        assertTrue(unbalanced.warnings.any { it.title.contains("Несбалансированный") && it.consequences.isNotBlank() })
    }

    @Test
    fun `split pieces across all constructions and necklines stay inside A4 PDF bounds without overlaps`() {
        val left = 36f
        val top = 84f
        val right = 559f
        val bottom = 802f
        val boundsW = right - left
        val boundsH = bottom - top
        val textScale = PatternPdfGenerator.PDF_DRAWING_TEXT_SCALE

        for (construction in ConstructionType.entries) {
            for (neckline in listOf(NecklineType.ROUND, NecklineType.V_NECK, NecklineType.SQUARE)) {
                val pattern = PatternCalculator.calculate(
                    wideProject(
                        mode = KnittingMode.MACHINE,
                        splitColumn = 140,
                        construction = construction,
                        neckline = neckline,
                    )
                )
                val mainPieces = pattern.pieces.filter { !it.id.startsWith("collar") }
                val uniformPx = PatternDrawingLayout.computeUniformPxPerCm(
                    boundsW = boundsW,
                    boundsH = boundsH,
                    maxPieceW = mainPieces.maxOf { it.maxWidthCm }.coerceAtLeast(10.0),
                    maxPieceH = mainPieces.maxOf { it.maxHeightCm }.coerceAtLeast(10.0),
                    textScale = textScale,
                )
                val metrics = PatternDrawingLayout.computeMetrics(boundsW, boundsH, textScale)
                val eff = metrics.effectiveScale
                val padH = 3.5f * eff.coerceIn(0.75f, 1.15f)
                val padV = 1.8f * eff.coerceIn(0.75f, 1.15f)
                val clipBounds = Box2D(left + 3f, top + 3f, right - 3f, bottom - 3f)

                for (piece in pattern.pieces) {
                    assertTrue(piece.contourPoints.size >= 4)
                    val drawW = piece.maxWidthCm.toFloat() * uniformPx
                    val drawH = piece.maxHeightCm.toFloat() * uniformPx
                    val originX = left + (boundsW - drawW) / 2f
                    val originBottomY = top + metrics.padTop + (metrics.availH - drawH) / 2f + drawH
                    fun sx(xCm: Double) = originX + xCm.toFloat() * uniformPx
                    fun sy(yCm: Double) = originBottomY - yCm.toFloat() * uniformPx

                    val placed = mutableListOf(Box2D(left, top, right, top + 33f * eff.coerceAtLeast(0.85f)))
                    val maxLeftOff = piece.annotations.filter { it.orientation == AnnotationOrientation.VERTICAL_LEFT }.maxOfOrNull { it.offsetMm } ?: 14f
                    val maxRightOff = piece.annotations.filter { it.orientation == AnnotationOrientation.VERTICAL_RIGHT }.maxOfOrNull { it.offsetMm } ?: 14f

                    for (ann in piece.annotations) {
                        val text = "${ann.prefix} ${ann.labelCm} | ${ann.labelStitchesOrRows}".trim()
                        val pillW = text.length * metrics.labelTextSize * 0.56f + 2f * padH
                        val pillH = metrics.labelTextSize * 1.15f + 2f * padV
                        val x1 = sx(ann.start.xCm)
                        val y1 = sy(ann.start.yCm)
                        val x2 = sx(ann.end.xCm)
                        val y2 = sy(ann.end.yCm)
                        val off = ann.offsetMm * eff

                        val placedLabel = when (ann.orientation) {
                            AnnotationOrientation.HORIZONTAL_BOTTOM -> {
                                val ly = (max(y1, y2) + off).coerceAtMost(clipBounds.bottom - pillH / 2f - 2f)
                                PatternDrawingLayout.placeLabel((x1 + x2) / 2f, ly, pillW, pillH, 0f, pillH + 3f, clipBounds, placed)
                            }
                            AnnotationOrientation.HORIZONTAL_TOP -> {
                                val ly = (min(y1, y2) - off).coerceAtLeast(top + 36f * eff.coerceAtLeast(0.85f) + pillH / 2f)
                                PatternDrawingLayout.placeLabel((x1 + x2) / 2f, ly, pillW, pillH, 0f, -(pillH + 3f), clipBounds, placed)
                            }
                            AnnotationOrientation.VERTICAL_LEFT -> {
                                val lx = (min(x1, x2) - off).coerceAtLeast(clipBounds.left + pillH / 2f + 2f)
                                val segLen = abs(y2 - y1)
                                val midY = (y1 + y2) / 2f
                                if (segLen < pillW + 4f) {
                                    val outerX = (min(x1, x2) - maxLeftOff * eff - 7f * eff).coerceAtLeast(clipBounds.left + pillW + 4f)
                                    PatternDrawingLayout.placeLabel(outerX - pillW / 2f, midY, pillW, pillH, 0f, pillH + 3f, clipBounds, placed)
                                } else {
                                    PatternDrawingLayout.placeLabel(lx, midY, pillH, pillW, -(pillH + 4f), 0f, clipBounds, placed)
                                }
                            }
                            AnnotationOrientation.VERTICAL_RIGHT -> {
                                val lx = (max(x1, x2) + off).coerceAtMost(clipBounds.right - pillH / 2f - 2f)
                                val segLen = abs(y2 - y1)
                                val midY = (y1 + y2) / 2f
                                if (segLen < pillW + 4f) {
                                    val outerX = (max(x1, x2) + maxRightOff * eff + 7f * eff).coerceAtMost(clipBounds.right - pillW - 4f)
                                    PatternDrawingLayout.placeLabel(outerX + pillW / 2f, midY, pillW, pillH, 0f, -(pillH + 3f), clipBounds, placed)
                                } else {
                                    PatternDrawingLayout.placeLabel(lx, midY, pillH, pillW, pillH + 4f, 0f, clipBounds, placed)
                                }
                            }
                            AnnotationOrientation.INTERNAL_HORIZONTAL -> {
                                PatternDrawingLayout.placeLabel((x1 + x2) / 2f, (y1 + y2) / 2f, pillW, pillH, 0f, pillH + 3f, clipBounds, placed)
                            }
                            AnnotationOrientation.INTERNAL_VERTICAL -> {
                                val segLen = abs(y2 - y1)
                                val ay = if (segLen < pillH + 10f) max(y1, y2) + pillH + 6f else (y1 + y2) / 2f
                                PatternDrawingLayout.placeLabel((x1 + x2) / 2f, ay, pillW, pillH, 0f, pillH + 3f, clipBounds, placed)
                            }
                        }

                        assertTrue(placedLabel.box.left >= clipBounds.left - 0.5f && placedLabel.box.right <= clipBounds.right + 0.5f)
                        assertTrue(placedLabel.box.top >= clipBounds.top - 0.5f && placedLabel.box.bottom <= clipBounds.bottom + 0.5f)
                    }

                    for (i in placed.indices) {
                        for (j in i + 1 until placed.size) {
                            assertFalse(placed[i].intersects(placed[j], gap = 0f))
                        }
                    }
                }
            }
        }
    }
}
