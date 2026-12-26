package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.drawing.Box2D
import com.nqam.knitapp.drawing.PatternDrawingLayout
import com.nqam.knitapp.pdf.PatternPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PieceSplitterTest {

    private fun wideProject(
        mode: KnittingMode = KnittingMode.MACHINE,
        pieceSplitLines: Map<String, List<Int>> = emptyMap(),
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
        pieceSplitLines = pieceSplitLines,
    )

    @Test
    fun `pieces over 200 stitches emit per-piece split recommendations until split`() {
        val unsplit = PatternCalculator.calculate(wideProject())
        val back = unsplit.basePieces.first { it.id == "back" }
        val front = unsplit.basePieces.first { it.id == "front" }
        assertTrue(back.maxStitches > 200 && front.maxStitches > 200)
        assertTrue(unsplit.warnings.any { it.title.contains("Рекомендуется разделить: Спинка") })
        assertTrue(unsplit.warnings.any { it.title.contains("Рекомендуется разделить: Перед") })

        val splitProject = wideProject(
            pieceSplitLines = mapOf(
                "back" to listOf(back.maxStitches / 2),
                "front" to listOf(front.maxStitches / 2),
            )
        )
        val splitRes = PatternCalculator.calculate(splitProject)
        assertTrue(splitRes.warnings.none { it.title.contains("Рекомендуется разделить") })
    }

    @Test
    fun `2-part and 3-part splits add +1 seam stitch to each cut edge and number all parts`() {
        val unsplit = PatternCalculator.calculate(wideProject())
        val origBack = unsplit.basePieces.first { it.id == "back" }
        val origMax = origBack.maxStitches
        val origCastOn = origBack.castOnStitches

        // 2-part split (1 cut): Part 1 gets +1, Part 2 gets +1 => total = orig + 2
        val cut1 = origMax / 2
        val twoPartsRes = PatternCalculator.calculate(wideProject(pieceSplitLines = mapOf("back" to listOf(cut1))))
        val b1 = twoPartsRes.pieces.first { it.id == "back_part1" }
        val b2 = twoPartsRes.pieces.first { it.id == "back_part2" }
        assertEquals("Спинка — Часть 1 из 2", b1.title)
        assertEquals("Спинка — Часть 2 из 2", b2.title)
        assertEquals(1, b1.partNumber)
        assertEquals(2, b2.partNumber)
        assertEquals(2, b1.totalParts)
        assertEquals(1, b1.seamAllowanceStitches)
        assertEquals(1, b2.seamAllowanceStitches)
        assertEquals(origMax + 2, b1.maxStitches + b2.maxStitches)
        assertEquals(origCastOn + 2, b1.castOnStitches + b2.castOnStitches)

        // 3-part split (2 cuts): Part 1 gets +1, Part 2 gets +2, Part 3 gets +1 => total = orig + 4
        val c1 = origMax / 3
        val c2 = (origMax * 2) / 3
        val threePartsRes = PatternCalculator.calculate(wideProject(pieceSplitLines = mapOf("back" to listOf(c1, c2))))
        val p1 = threePartsRes.pieces.first { it.id == "back_part1" }
        val p2 = threePartsRes.pieces.first { it.id == "back_part2" }
        val p3 = threePartsRes.pieces.first { it.id == "back_part3" }
        assertEquals("Спинка — Часть 1 из 3", p1.title)
        assertEquals("Спинка — Часть 2 из 3", p2.title)
        assertEquals("Спинка — Часть 3 из 3", p3.title)
        assertEquals(1, p1.seamAllowanceStitches)
        assertEquals(2, p2.seamAllowanceStitches)
        assertEquals(1, p3.seamAllowanceStitches)
        assertEquals(origMax + 4, p1.maxStitches + p2.maxStitches + p3.maxStitches)
        assertEquals(origCastOn + 4, p1.castOnStitches + p2.castOnStitches + p3.castOnStitches)
    }

    @Test
    fun `unsplit and split front and back preserve armhole depth and shoulder slope strictly on relevant parts`() {
        for (construction in listOf(ConstructionType.SET_IN, ConstructionType.DROP_SHOULDER)) {
            val base = PatternCalculator.calculate(wideProject(construction = construction))
            for (pieceId in listOf("back", "front")) {
                val orig = base.basePieces.first { it.id == pieceId }
                assertTrue(orig.annotations.any { it.field == MeasurementField.ARMHOLE_DEPTH && it.prefix == "Пройма" })
                assertTrue(orig.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE && it.prefix == "Скос" })
                if (construction == ConstructionType.SET_IN) {
                    assertTrue(orig.annotations.any { it.orientation == AnnotationOrientation.HORIZONTAL_TOP && it.prefix == "Выемка" })
                }
            }
        }

        // Case A: SET_IN with cuts inside the armhole curve (12 sts from each side)
        val baseSetIn = PatternCalculator.calculate(wideProject(construction = ConstructionType.SET_IN))
        val origBack = baseSetIn.basePieces.first { it.id == "back" }
        val armholeCut = listOf(12, origBack.maxStitches - 12)
        val resArmhole = PatternCalculator.calculate(
            wideProject(
                construction = ConstructionType.SET_IN,
                pieceSplitLines = mapOf("back" to armholeCut, "front" to armholeCut),
            )
        )
        val origArmholeSpan = origBack.annotations.first { it.field == MeasurementField.ARMHOLE_DEPTH }.let {
            it.end.yCm - it.start.yCm
        }
        for (pieceId in listOf("back", "front")) {
            val p1 = resArmhole.pieces.first { it.id == "${pieceId}_part1" }
            val p2 = resArmhole.pieces.first { it.id == "${pieceId}_part2" }
            val p3 = resArmhole.pieces.first { it.id == "${pieceId}_part3" }

            // Edge parts have partial armhole depth, no shoulder slope
            val p1Arm = p1.annotations.firstOrNull { it.field == MeasurementField.ARMHOLE_DEPTH }
            val p3Arm = p3.annotations.firstOrNull { it.field == MeasurementField.ARMHOLE_DEPTH }
            assertTrue("${p1.id} should have partial Пройма", p1Arm != null)
            assertTrue("${p3.id} should have partial Пройма", p3Arm != null)
            assertTrue("${p1.id} should NOT have Скос", p1.annotations.none { it.field == MeasurementField.SHOULDER_SLOPE })
            assertTrue("${p3.id} should NOT have Скос", p3.annotations.none { it.field == MeasurementField.SHOULDER_SLOPE })

            // Middle part has remaining armhole depth + full shoulder slope + explicit height
            val p2Arms = p2.annotations.filter { it.field == MeasurementField.ARMHOLE_DEPTH }
            assertTrue("${p2.id} should have remaining Пройма", p2Arms.isNotEmpty())
            assertTrue("${p2.id} should have Скос", p2.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE })
            assertTrue("${p2.id} should have Высота ч.2", p2.annotations.any { it.prefix == "Высота ч.2" })

            val sumArm = (p1Arm!!.end.yCm - p1Arm.start.yCm) + (p2Arms.first().end.yCm - p2Arms.first().start.yCm)
            assertEquals(origArmholeSpan, sumArm, 0.25)
        }

        // Case B: SET_IN with cuts inside the shoulders (55 sts from each side)
        val shoulderCut = listOf(55, origBack.maxStitches - 55)
        val resShoulder = PatternCalculator.calculate(
            wideProject(
                construction = ConstructionType.SET_IN,
                pieceSplitLines = mapOf("back" to shoulderCut, "front" to shoulderCut),
            )
        )
        for (pieceId in listOf("back", "front")) {
            val p1 = resShoulder.pieces.first { it.id == "${pieceId}_part1" }
            val p2 = resShoulder.pieces.first { it.id == "${pieceId}_part2" }
            val p3 = resShoulder.pieces.first { it.id == "${pieceId}_part3" }

            assertTrue("${p1.id} should have full Пройма", p1.annotations.any { it.field == MeasurementField.ARMHOLE_DEPTH })
            assertTrue("${p1.id} should have partial Скос", p1.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE })
            assertTrue("${p3.id} should have full Пройма", p3.annotations.any { it.field == MeasurementField.ARMHOLE_DEPTH })
            assertTrue("${p3.id} should have partial Скос", p3.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE })

            assertTrue("${p2.id} should NOT have Пройма", p2.annotations.none { it.field == MeasurementField.ARMHOLE_DEPTH })
            assertTrue("${p2.id} should have remaining Скос", p2.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE })
            assertTrue("${p2.id} should have Высота ч.2", p2.annotations.any { it.prefix == "Высота ч.2" })
        }
    }

    @Test
    fun `3-part front and back split re-dimensions every part cleanly without leaking middle dimensions onto side parts`() {
        val base = PatternCalculator.calculate(wideProject())
        val origBack = base.basePieces.first { it.id == "back" }
        val origFront = base.basePieces.first { it.id == "front" }

        // Classic 1/3 and 2/3 cuts (outside the neckline) + narrow outer cuts inside armhole/shoulder
        val cutSets = listOf(
            listOf(origBack.maxStitches / 3, (origBack.maxStitches * 2) / 3),
            listOf(28, origBack.maxStitches - 28),
        )

        for (cuts in cutSets) {
            val res = PatternCalculator.calculate(
                wideProject(
                    pieceSplitLines = mapOf(
                        "back" to cuts,
                        "front" to cuts,
                        "sleeve" to listOf(90),
                    )
                )
            )

            for (prefixId in listOf("back", "front")) {
                val p1 = res.pieces.first { it.id == "${prefixId}_part1" }
                val p2 = res.pieces.first { it.id == "${prefixId}_part2" }
                val p3 = res.pieces.first { it.id == "${prefixId}_part3" }
                val isFront = prefixId == "front"

                // Part 1 (left) & Part 3 (right): no neckline/depth leak, own height & seam & shoulder/outer chain
                for ((part, seamPrefix) in listOf(p1 to "Шов П (+1п)", p3 to "Шов Л (+1п)")) {
                    assertTrue(
                        "${part.id} should not contain neckline width 'Горл.'",
                        part.annotations.none { it.prefix.startsWith("Горл.") },
                    )
                    assertTrue(
                        "${part.id} should not contain neckline depth 'Вырез'/'Росток'",
                        part.annotations.none { it.prefix.startsWith("Вырез") || it.prefix.startsWith("Росток") },
                    )
                    assertTrue(part.annotations.any { it.prefix.startsWith("Низ ч.${part.partNumber}") })
                    assertTrue(part.annotations.any { it.prefix.startsWith("Шир. ч.${part.partNumber}") })
                    assertTrue(part.annotations.any { it.prefix == seamPrefix })
                    assertTrue(part.annotations.any { it.prefix == "Рез." })
                    assertTrue(part.annotations.any { it.prefix == "Тело" })
                    assertTrue(part.annotations.any { it.prefix == "Пройма" })
                    assertTrue(part.annotations.any { it.prefix.startsWith("Высота ч.${part.partNumber}") })
                    if (cuts[0] >= 28) {
                        assertTrue(
                            "${part.id} should have shoulder annotation",
                            part.annotations.any { it.orientation == AnnotationOrientation.HORIZONTAL_TOP && it.prefix.startsWith("Плечо") },
                        )
                    }
                }

                // Part 2 (middle): has neckline, depth, rib, both seams, bottom, max width, height
                assertTrue(p2.annotations.any { it.orientation == AnnotationOrientation.HORIZONTAL_TOP && it.prefix == "Горл." })
                assertTrue(
                    p2.annotations.any {
                        it.orientation == AnnotationOrientation.INTERNAL_VERTICAL &&
                            it.prefix == (if (isFront) "Вырез" else "Росток")
                    }
                )
                assertTrue(p2.annotations.any { it.prefix == "Рез." })
                assertTrue(p2.annotations.any { it.prefix == "Шов Л (+1п)" })
                assertTrue(p2.annotations.any { it.prefix == "Шов П (+1п)" })
                assertTrue(p2.annotations.any { it.prefix == "Низ ч.2" })
                assertTrue(p2.annotations.any { it.prefix == "Шир. ч.2" })
            }

            // All split parts across back, front, sleeve: every annotation strictly within [0..maxWidthCm] x [0..maxHeightCm] and non-degenerate
            for (part in res.pieces.filter { it.isSplitPart }) {
                for (ann in part.annotations) {
                    assertTrue(
                        "X out of bounds on ${part.id}: ${ann.prefix} (${ann.start.xCm}..${ann.end.xCm} vs ${part.maxWidthCm})",
                        ann.start.xCm >= -1e-2 && ann.end.xCm >= -1e-2 &&
                            ann.start.xCm <= part.maxWidthCm + 1e-2 && ann.end.xCm <= part.maxWidthCm + 1e-2,
                    )
                    assertTrue(
                        "Y out of bounds on ${part.id}: ${ann.prefix} (${ann.start.yCm}..${ann.end.yCm} vs ${part.maxHeightCm})",
                        ann.start.yCm >= -1e-2 && ann.end.yCm >= -1e-2 &&
                            ann.start.yCm <= part.maxHeightCm + 1e-2 && ann.end.yCm <= part.maxHeightCm + 1e-2,
                    )
                    val len = kotlin.math.hypot(ann.end.xCm - ann.start.xCm, ann.end.yCm - ann.start.yCm)
                    assertTrue("Zero-length annotation on ${part.id}: ${ann.prefix}", len > 0.2)
                }
            }
        }
    }

    @Test
    fun `split 2-part and 3-part pieces with maximized per-piece PDF scaling stay inside A4 bounds without overlaps`() {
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
                        pieceSplitLines = mapOf(
                            "back" to listOf(85, 170),
                            "front" to listOf(85, 170),
                            "sleeve" to listOf(90),
                        ),
                        construction = construction,
                        neckline = neckline,
                    )
                )
                val metrics = PatternDrawingLayout.computeMetrics(boundsW, boundsH, textScale)
                val eff = metrics.effectiveScale
                val padH = 3.5f * eff.coerceIn(0.75f, 1.15f)
                val padV = 1.8f * eff.coerceIn(0.75f, 1.15f)
                val clipBounds = Box2D(left + 3f, top + 3f, right - 3f, bottom - 3f)

                for (piece in pattern.pieces) {
                    assertTrue(piece.contourPoints.size >= 4)
                    val maxPiecePx = PatternDrawingLayout.computeUniformPxPerCm(
                        boundsW = boundsW,
                        boundsH = boundsH,
                        maxPieceW = piece.maxWidthCm,
                        maxPieceH = piece.maxHeightCm,
                        textScale = textScale,
                    )
                    val drawW = piece.maxWidthCm.toFloat() * maxPiecePx
                    val drawH = piece.maxHeightCm.toFloat() * maxPiecePx
                    val originX = left + (boundsW - drawW) / 2f
                    val originBottomY = top + metrics.padTop + (metrics.availH - drawH) / 2f + drawH
                    val pieceLeftX = originX
                    val pieceRightX = originX + drawW
                    val pieceTopY = originBottomY - drawH
                    fun sx(xCm: Double) = originX + xCm.toFloat() * maxPiecePx
                    fun sy(yCm: Double) = originBottomY - yCm.toFloat() * maxPiecePx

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
                                val ly = (min(pieceTopY, min(y1, y2)) - off).coerceAtLeast(top + 36f * eff.coerceAtLeast(0.85f) + pillH / 2f)
                                PatternDrawingLayout.placeLabel((x1 + x2) / 2f, ly, pillW, pillH, 0f, -(pillH + 3f), clipBounds, placed)
                            }
                            AnnotationOrientation.VERTICAL_LEFT -> {
                                val refLeftX = min(pieceLeftX, min(x1, x2))
                                val lx = (refLeftX - off).coerceAtLeast(clipBounds.left + pillH / 2f + 2f)
                                val segLen = abs(y2 - y1)
                                val midY = (y1 + y2) / 2f
                                if (segLen < pillW + 4f) {
                                    val outerX = (refLeftX - maxLeftOff * eff - 7f * eff).coerceAtLeast(clipBounds.left + pillW + 4f)
                                    PatternDrawingLayout.placeLabel(outerX - pillW / 2f, midY, pillW, pillH, 0f, pillH + 3f, clipBounds, placed)
                                } else {
                                    PatternDrawingLayout.placeLabel(lx, midY, pillH, pillW, -(pillH + 4f), 0f, clipBounds, placed)
                                }
                            }
                            AnnotationOrientation.VERTICAL_RIGHT -> {
                                val refRightX = max(pieceRightX, max(x1, x2))
                                val lx = (refRightX + off).coerceAtMost(clipBounds.right - pillH / 2f - 2f)
                                val segLen = abs(y2 - y1)
                                val midY = (y1 + y2) / 2f
                                if (segLen < pillW + 4f) {
                                    val outerX = (refRightX + maxRightOff * eff + 7f * eff).coerceAtMost(clipBounds.right - pillW - 4f)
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
