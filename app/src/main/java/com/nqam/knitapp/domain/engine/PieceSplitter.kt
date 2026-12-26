package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.engine.ShapingAlgorithms.formatNeedleRange
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.ControlCheckpoint
import com.nqam.knitapp.domain.model.DimensionAnnotation
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.domain.model.Point2D
import com.nqam.knitapp.domain.model.RowInstruction
import com.nqam.knitapp.domain.model.ShapingStep
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SplitPartPreviewInfo(
    val partNumber: Int,
    val totalParts: Int,
    val baseStitches: Int,
    val leftSeamStitches: Int,
    val rightSeamStitches: Int,
    val totalStitches: Int,
    val startBaseStitch: Int,
    val endBaseStitch: Int,
)

object PieceSplitter {

    const val MACHINE_MAX_NEEDLES = 200

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)

    fun sanitizeCuts(cutColumns: List<Int>, maxStitches: Int): List<Int> {
        if (maxStitches < 2) return emptyList()
        return cutColumns
            .map { it.coerceIn(1, maxStitches - 1) }
            .distinct()
            .sorted()
    }

    fun suggestNewCutColumn(existingCuts: List<Int>, maxStitches: Int): Int {
        if (maxStitches < 2) return 1
        val sorted = sanitizeCuts(existingCuts, maxStitches)
        val bounds = listOf(0) + sorted + listOf(maxStitches)
        var bestStart = 0
        var bestSpan = 0
        for (i in 0 until bounds.size - 1) {
            val span = bounds[i + 1] - bounds[i]
            if (span > bestSpan) {
                bestSpan = span
                bestStart = bounds[i]
            }
        }
        return (bestStart + bestSpan / 2).coerceIn(1, maxStitches - 1)
    }

    fun previewPartWidths(maxStitches: Int, cutColumns: List<Int>): List<SplitPartPreviewInfo> {
        val sorted = sanitizeCuts(cutColumns, maxStitches)
        val bounds = listOf(0) + sorted + listOf(maxStitches)
        val n = bounds.size - 1
        return (0 until n).map { i ->
            val leftSeam = if (i > 0) 1 else 0
            val rightSeam = if (i < n - 1) 1 else 0
            val baseSts = (bounds[i + 1] - bounds[i]).coerceAtLeast(1)
            SplitPartPreviewInfo(
                partNumber = i + 1,
                totalParts = n,
                baseStitches = baseSts,
                leftSeamStitches = leftSeam,
                rightSeamStitches = rightSeam,
                totalStitches = baseSts + leftSeam + rightSeam,
                startBaseStitch = bounds[i],
                endBaseStitch = bounds[i + 1],
            )
        }
    }

    fun splitPieceIntoParts(
        piece: PiecePattern,
        cutColumns: List<Int>,
        pp: Double,
        pr: Double,
    ): List<PiecePattern> {
        val sortedCuts = sanitizeCuts(cutColumns, piece.maxStitches)
        if (sortedCuts.isEmpty()) return listOf(piece)

        val boundsSts = listOf(0) + sortedCuts + listOf(piece.maxStitches)
        val n = boundsSts.size - 1
        val boundsCm = boundsSts.mapIndexed { idx, sts ->
            when (idx) {
                0 -> 0.0
                boundsSts.lastIndex -> piece.maxWidthCm
                else -> (sts / pp).coerceIn(0.4, (piece.maxWidthCm - 0.4).coerceAtLeast(0.4))
            }
        }

        // Helper: split centered stitch count across N strips preserving exact base sum + 1 seam stitch per cut edge
        fun splitRowAllParts(origSts: Int): List<Triple<Int, Int, Int>> {
            if (origSts <= 0) return List(n) { Triple(0, 0, 0) }
            val halfW = (origSts / pp) / 2.0
            val cx = piece.maxWidthCm / 2.0
            val origLeft = (cx - halfW).coerceAtLeast(0.0)
            val origRight = (cx + halfW).coerceAtMost(piece.maxWidthCm)

            val rawBase = IntArray(n)
            var sumBase = 0
            var widestIdx = 0
            var widestSpan = -1.0

            for (i in 0 until n) {
                val xL = boundsCm[i]
                val xR = boundsCm[i + 1]
                val overlap = (min(origRight, xR) - max(origLeft, xL)).coerceAtLeast(0.0)
                if (overlap > widestSpan) {
                    widestSpan = overlap
                    widestIdx = i
                }
                val sts = if (origSts >= piece.maxStitches) {
                    boundsSts[i + 1] - boundsSts[i]
                } else {
                    (overlap * pp).roundToInt()
                }
                rawBase[i] = sts
                sumBase += sts
            }

            if (origSts < piece.maxStitches && sumBase != origSts) {
                rawBase[widestIdx] = (rawBase[widestIdx] + (origSts - sumBase)).coerceAtLeast(0)
            }

            return (0 until n).map { i ->
                val base = rawBase[i]
                if (base <= 0) {
                    Triple(0, 0, 0)
                } else {
                    val leftSeam = if (i > 0 && origLeft < boundsCm[i] - 1e-4) 1 else 0
                    val rightSeam = if (i < n - 1 && origRight > boundsCm[i + 1] + 1e-4) 1 else 0
                    Triple(base, leftSeam, rightSeam)
                }
            }
        }

        val castOnSplit = splitRowAllParts(piece.castOnStitches)
        val checkpointsSplit = piece.checkpoints.map { cp -> cp to splitRowAllParts(cp.stitches) }
        val rowsSplit = piece.rowTable.map { row -> row to splitRowAllParts(row.totalStitches) }

        val result = ArrayList<PiecePattern>(n)

        for (i in 0 until n) {
            val partNumber = i + 1
            val hasLeftSeam = i > 0
            val hasRightSeam = i < n - 1
            val leftSeamSts = if (hasLeftSeam) 1 else 0
            val rightSeamSts = if (hasRightSeam) 1 else 0
            val totalSeamSts = leftSeamSts + rightSeamSts
            val leftSeamCm = leftSeamSts / pp
            val rightSeamCm = rightSeamSts / pp

            val xLeftCm = boundsCm[i]
            val xRightCm = boundsCm[i + 1]
            val baseSpanCm = (xRightCm - xLeftCm).coerceAtLeast(0.4)
            val partWidthCm = baseSpanCm + leftSeamCm + rightSeamCm

            // Clip polygon to [xLeftCm .. xRightCm]
            var clipped = piece.contourPoints
            if (hasLeftSeam) {
                clipped = clipPolygonHalfPlane(clipped, xLeftCm, keepLeft = false)
            }
            if (hasRightSeam) {
                clipped = clipPolygonHalfPlane(clipped, xRightCm, keepLeft = true)
            }
            val localPolyRaw = clipped.map { pt ->
                val localX = when {
                    hasLeftSeam && abs(pt.xCm - xLeftCm) < 1e-3 -> 0.0
                    hasRightSeam && abs(pt.xCm - xRightCm) < 1e-3 -> partWidthCm
                    else -> ((pt.xCm - xLeftCm) + leftSeamCm).coerceIn(0.0, partWidthCm)
                }
                pt.copy(xCm = localX)
            }

            // Normalize vertical bounds for THIS part's clipped geometry
            val partMinYCm = localPolyRaw.minOfOrNull { it.yCm } ?: 0.0
            val partMaxYCm = localPolyRaw.maxOfOrNull { it.yCm } ?: piece.maxHeightCm
            val yShift = if (partMinYCm > 0.05) partMinYCm else 0.0
            val localPoly = if (yShift > 0.0) {
                localPolyRaw.map { it.copy(yCm = (it.yCm - yShift).coerceAtLeast(0.0)) }
            } else {
                localPolyRaw
            }
            val partHeightCm = (partMaxYCm - yShift).coerceAtLeast(0.5)
            val partTotalRows = if (yShift == 0.0 && abs(partHeightCm - piece.maxHeightCm) < 1e-3) {
                piece.totalRows
            } else {
                (partHeightCm * pr).roundToInt().coerceIn(1, piece.totalRows)
            }
            fun rowAt(locY: Double): Int =
                if (abs(locY - partHeightCm) < 1e-3) partTotalRows
                else (locY * pr).roundToInt().coerceIn(0, partTotalRows)

            // Seam height on left/right cut edges (in shifted local coordinates)
            val leftSeamPts = if (hasLeftSeam) localPoly.filter { it.xCm < 1e-3 } else emptyList()
            val leftSeamMinY = (leftSeamPts.minOfOrNull { it.yCm } ?: 0.0).coerceIn(0.0, partHeightCm)
            val leftSeamMaxY = (leftSeamPts.maxOfOrNull { it.yCm } ?: partHeightCm).coerceIn(leftSeamMinY, partHeightCm)
            val leftSeamHeightCm = (leftSeamMaxY - leftSeamMinY).coerceAtLeast(0.0)
            val leftSeamRows = (rowAt(leftSeamMaxY) - rowAt(leftSeamMinY)).coerceAtLeast(1)

            val rightSeamPts = if (hasRightSeam) localPoly.filter { abs(it.xCm - partWidthCm) < 1e-3 } else emptyList()
            val rightSeamMinY = (rightSeamPts.minOfOrNull { it.yCm } ?: 0.0).coerceIn(0.0, partHeightCm)
            val rightSeamMaxY = (rightSeamPts.maxOfOrNull { it.yCm } ?: partHeightCm).coerceIn(rightSeamMinY, partHeightCm)
            val rightSeamHeightCm = (rightSeamMaxY - rightSeamMinY).coerceAtLeast(0.0)
            val rightSeamRows = (rowAt(rightSeamMaxY) - rowAt(rightSeamMinY)).coerceAtLeast(1)

            // Clip internal horizontal guides (shifted by yShift) & add seam allowance guides
            val guides = mutableListOf<Pair<Point2D, Point2D>>()
            for ((a, b) in piece.internalGuides) {
                val minX = min(a.xCm, b.xCm)
                val maxX = max(a.xCm, b.xCm)
                val overlapL = max(minX, xLeftCm)
                val overlapR = min(maxX, xRightCm)
                val gyA = a.yCm - yShift
                val gyB = b.yCm - yShift
                if (overlapR > overlapL + 1e-3 && gyA > 0.05 && gyA < partHeightCm - 0.05) {
                    guides.add(
                        Point2D(overlapL - xLeftCm + leftSeamCm, gyA) to
                            Point2D(overlapR - xLeftCm + leftSeamCm, gyB),
                    )
                }
            }
            if (hasLeftSeam && leftSeamHeightCm > 0.05) {
                guides.add(Point2D(leftSeamCm, leftSeamMinY) to Point2D(leftSeamCm, leftSeamMaxY))
            }
            if (hasRightSeam && rightSeamHeightCm > 0.05) {
                guides.add(Point2D(partWidthCm - rightSeamCm, rightSeamMinY) to Point2D(partWidthCm - rightSeamCm, rightSeamMaxY))
            }

            val baseMaxSts = (boundsSts[i + 1] - boundsSts[i]).coerceAtLeast(1)
            val finalMaxSts = baseMaxSts + totalSeamSts

            val (cBase, cL, cR) = castOnSplit[i]
            val pCastOnSts = cBase + cL + cR

            // Extract canonical features from original piece to re-dimension THIS part cleanly
            val origFeatures = extractOriginalFeatures(piece)

            fun toLocalX(origX: Double): Double =
                ((origX - xLeftCm) + leftSeamCm).coerceIn(0.0, partWidthCm)

            fun clipHorizontalSegment(origL: Double, origR: Double): ClippedHoriz? {
                val ovL = max(origL, xLeftCm)
                val ovR = min(origR, xRightCm)
                if (ovR - ovL <= 0.35) return null
                val incLeft = hasLeftSeam && origL < xLeftCm - 1e-3
                val incRight = hasRightSeam && origR > xRightCm + 1e-3
                val locL = if (incLeft) 0.0 else toLocalX(ovL)
                val locR = if (incRight) partWidthCm else toLocalX(ovR)
                val spanCm = (locR - locL).coerceAtLeast(0.0)
                if (spanCm <= 0.35) return null
                val sts = if (ovL <= xLeftCm + 1e-3 && ovR >= xRightCm - 1e-3) {
                    finalMaxSts
                } else {
                    ((ovR - ovL) * pp).roundToInt().coerceAtLeast(1) +
                        (if (incLeft) 1 else 0) +
                        (if (incRight) 1 else 0)
                }
                return ClippedHoriz(locL, locR, spanCm, sts)
            }

            val annotations = mutableListOf<DimensionAnnotation>()

            // 1. Bottom width (from actual clipped polygon at y = 0)
            val botSpan = horizontalSpanAtY(localPoly, 0.0) ?: (0.0 to partWidthCm)
            val botW = (botSpan.second - botSpan.first).coerceAtLeast(0.0)
            if (botW > 0.35) {
                val botSts = if (yShift == 0.0 && pCastOnSts > 0) {
                    pCastOnSts
                } else {
                    (botW * pp).roundToInt().coerceAtLeast(1)
                }
                val botPrefix = when {
                    origFeatures.isCollar -> "Длина ч.$partNumber"
                    origFeatures.isSleeve && yShift == 0.0 -> "Манж. ч.$partNumber"
                    else -> "Низ ч.$partNumber"
                }
                annotations.add(
                    DimensionAnnotation(
                        start = Point2D(botSpan.first, 0.0),
                        end = Point2D(botSpan.second, 0.0),
                        labelCm = "${f1(botW)} см",
                        labelStitchesOrRows = "$botSts п.",
                        labelNeedles = formatNeedleRange(botSts),
                        orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                        offsetMm = 14f,
                        prefix = botPrefix,
                    )
                )
            }

            // 2. Internal max width (for non-collar parts) + waist if present
            val midYRaw = when {
                origFeatures.isBody && origFeatures.armholeStartY != null -> {
                    val ribLoc = ((origFeatures.hemRibEndY ?: 0.0) - yShift).coerceIn(0.0, partHeightCm)
                    val armLoc = (origFeatures.armholeStartY - yShift).coerceIn(ribLoc, partHeightCm)
                    ((ribLoc + armLoc) * 0.52).coerceIn(partHeightCm * 0.18, partHeightCm * 0.72)
                }
                origFeatures.isSleeve && origFeatures.armholeStartY != null -> {
                    (origFeatures.armholeStartY - yShift).coerceIn(partHeightCm * 0.25, partHeightCm * 0.78)
                }
                else -> partHeightCm * 0.48
            }
            if (!origFeatures.isCollar) {
                val midSpan = horizontalSpanAtY(localPoly, midYRaw) ?: (0.0 to partWidthCm)
                if (midSpan.second - midSpan.first > 0.35) {
                    annotations.add(
                        DimensionAnnotation(
                            start = Point2D(midSpan.first, midYRaw),
                            end = Point2D(midSpan.second, midYRaw),
                            labelCm = "${f1(partWidthCm)} см",
                            labelStitchesOrRows = "$finalMaxSts п.",
                            labelNeedles = formatNeedleRange(finalMaxSts),
                            orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                            prefix = "Шир. ч.$partNumber",
                        )
                    )
                }
            }
            origFeatures.waistAnn?.let { waist ->
                val wL = min(waist.start.xCm, waist.end.xCm)
                val wR = max(waist.start.xCm, waist.end.xCm)
                val waistLocY = (waist.start.yCm - yShift).let { rawY ->
                    if (abs(rawY - midYRaw) < 3.0) (midYRaw - 4.0).coerceAtLeast(partHeightCm * 0.15) else rawY
                }
                if (waistLocY in 0.4..(partHeightCm - 0.4)) {
                    clipHorizontalSegment(wL, wR)?.let { clippedWaist ->
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(clippedWaist.locL, waistLocY),
                                end = Point2D(clippedWaist.locR, waistLocY),
                                labelCm = "${f1(clippedWaist.cm)} см",
                                labelStitchesOrRows = "${clippedWaist.sts} п.",
                                orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                                prefix = "Талия ч.$partNumber",
                                field = MeasurementField.WAIST_WIDTH,
                            )
                        )
                    }
                }
            }

            // 3. Top widths (freshly computed for THIS part, tiered cleanly)
            if (origFeatures.isBody) {
                val neckClipped = origFeatures.neckInterval?.let { clipHorizontalSegment(it.first, it.second) }
                val leftShClipped = origFeatures.leftShoulderInterval?.let { clipHorizontalSegment(it.first, it.second) }
                val rightShClipped = origFeatures.rightShoulderInterval?.let { clipHorizontalSegment(it.first, it.second) }
                val leftIndClipped = origFeatures.leftArmholeIndentInterval?.let { clipHorizontalSegment(it.first, it.second) }
                val rightIndClipped = origFeatures.rightArmholeIndentInterval?.let { clipHorizontalSegment(it.first, it.second) }

                val hasNeck = neckClipped != null
                val hasShoulder = leftShClipped != null || rightShClipped != null
                val hasIndent = leftIndClipped != null || rightIndClipped != null

                var nextTopTier = 12f
                if (neckClipped != null) {
                    annotations.add(
                        DimensionAnnotation(
                            start = Point2D(neckClipped.locL, partHeightCm),
                            end = Point2D(neckClipped.locR, partHeightCm),
                            labelCm = "${f1(neckClipped.cm)} см",
                            labelStitchesOrRows = "${neckClipped.sts} п.",
                            labelNeedles = formatNeedleRange(neckClipped.sts),
                            orientation = AnnotationOrientation.HORIZONTAL_TOP,
                            offsetMm = nextTopTier,
                            prefix = "Горл.",
                            field = MeasurementField.NECK_WIDTH,
                        )
                    )
                    nextTopTier += 14f
                }
                if (hasShoulder) {
                    val bothShoulders = leftShClipped != null && rightShClipped != null
                    leftShClipped?.let { sh ->
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(sh.locL, partHeightCm),
                                end = Point2D(sh.locR, partHeightCm),
                                labelCm = "${f1(sh.cm)} см",
                                labelStitchesOrRows = "${sh.sts} п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = nextTopTier,
                                prefix = if (bothShoulders) "Плечо Л" else "Плечо",
                                field = MeasurementField.SHOULDER_WIDTH,
                            )
                        )
                    }
                    rightShClipped?.let { sh ->
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(sh.locL, partHeightCm),
                                end = Point2D(sh.locR, partHeightCm),
                                labelCm = "${f1(sh.cm)} см",
                                labelStitchesOrRows = "${sh.sts} п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = nextTopTier,
                                prefix = if (bothShoulders) "Плечо П" else "Плечо",
                                field = MeasurementField.SHOULDER_WIDTH,
                            )
                        )
                    }
                    nextTopTier += 14f
                }
                if (hasIndent) {
                    val indPrefixBase = if (origFeatures.armholePrefix == "Регл.") "Уб. регл." else "Выемка"
                    val bothIndents = leftIndClipped != null && rightIndClipped != null
                    leftIndClipped?.let { ind ->
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(ind.locL, partHeightCm),
                                end = Point2D(ind.locR, partHeightCm),
                                labelCm = "${f1(ind.cm)} см",
                                labelStitchesOrRows = "${ind.sts} п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = nextTopTier,
                                prefix = if (bothIndents) "$indPrefixBase Л" else indPrefixBase,
                            )
                        )
                    }
                    rightIndClipped?.let { ind ->
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(ind.locL, partHeightCm),
                                end = Point2D(ind.locR, partHeightCm),
                                labelCm = "${f1(ind.cm)} см",
                                labelStitchesOrRows = "${ind.sts} п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = nextTopTier,
                                prefix = if (bothIndents) "$indPrefixBase П" else indPrefixBase,
                            )
                        )
                    }
                }
                if (!hasNeck && !hasShoulder && !hasIndent) {
                    val topSpan = horizontalSpanAtY(localPoly, partHeightCm)
                    if (topSpan != null && topSpan.second - topSpan.first > 0.35) {
                        val topW = topSpan.second - topSpan.first
                        val topSts = (topW * pp).roundToInt().coerceAtLeast(1)
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(topSpan.first, partHeightCm),
                                end = Point2D(topSpan.second, partHeightCm),
                                labelCm = "${f1(topW)} см",
                                labelStitchesOrRows = "$topSts п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = 12f,
                                prefix = "Верх ч.$partNumber",
                            )
                        )
                    }
                }
            } else if (origFeatures.isSleeve) {
                val sleeveTopClipped = origFeatures.sleeveTopAnn?.let {
                    clipHorizontalSegment(min(it.start.xCm, it.end.xCm), max(it.start.xCm, it.end.xCm))
                }
                if (sleeveTopClipped != null) {
                    val pfx = origFeatures.sleeveTopAnn?.prefix?.ifBlank { "Окат" } ?: "Окат"
                    annotations.add(
                        DimensionAnnotation(
                            start = Point2D(sleeveTopClipped.locL, partHeightCm),
                            end = Point2D(sleeveTopClipped.locR, partHeightCm),
                            labelCm = "${f1(sleeveTopClipped.cm)} см",
                            labelStitchesOrRows = "${sleeveTopClipped.sts} п.",
                            labelNeedles = formatNeedleRange(sleeveTopClipped.sts),
                            orientation = AnnotationOrientation.HORIZONTAL_TOP,
                            offsetMm = 12f,
                            prefix = "$pfx ч.$partNumber",
                        )
                    )
                } else {
                    val topSpan = horizontalSpanAtY(localPoly, partHeightCm)
                    if (topSpan != null && topSpan.second - topSpan.first > 0.35) {
                        val topW = topSpan.second - topSpan.first
                        val topSts = (topW * pp).roundToInt().coerceAtLeast(1)
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(topSpan.first, partHeightCm),
                                end = Point2D(topSpan.second, partHeightCm),
                                labelCm = "${f1(topW)} см",
                                labelStitchesOrRows = "$topSts п.",
                                orientation = AnnotationOrientation.HORIZONTAL_TOP,
                                offsetMm = 12f,
                                prefix = "Верх ч.$partNumber",
                            )
                        )
                    }
                }
            }

            // 4. Internal vertical neckline depth (ONLY if neckline center falls inside THIS part)
            origFeatures.neckDepthAnn?.let { nd ->
                val neckCenterX = nd.start.xCm
                if (neckCenterX > xLeftCm + 0.35 && neckCenterX < xRightCm - 0.35) {
                    val neckStartLocY = (nd.start.yCm - yShift).coerceIn(0.0, partHeightCm)
                    val depthCm = partHeightCm - neckStartLocY
                    val depthRows = (partTotalRows - rowAt(neckStartLocY)).coerceAtLeast(1)
                    if (depthCm > 0.3) {
                        annotations.add(
                            DimensionAnnotation(
                                start = Point2D(toLocalX(neckCenterX), neckStartLocY),
                                end = Point2D(toLocalX(neckCenterX), partHeightCm),
                                labelCm = "${f1(depthCm)} см",
                                labelStitchesOrRows = "$depthRows р.",
                                orientation = AnnotationOrientation.INTERNAL_VERTICAL,
                                prefix = nd.prefix,
                                field = nd.field,
                            )
                        )
                    }
                }
            }

            // 5. Left & Right vertical chains (freshly computed for THIS part, never leaked)
            fun addVerticalSegment(
                xLocal: Double,
                y1: Double,
                y2: Double,
                orientation: AnnotationOrientation,
                offsetMm: Float,
                prefix: String,
                field: MeasurementField? = null,
                xEndLocal: Double = xLocal,
            ) {
                val segRows = rowAt(y2) - rowAt(y1)
                if (y2 - y1 <= 0.15 || segRows <= 0) return
                val segCm = y2 - y1
                annotations.add(
                    DimensionAnnotation(
                        start = Point2D(xLocal, y1),
                        end = Point2D(xEndLocal, y2),
                        labelCm = "${f1(segCm)} см",
                        labelStitchesOrRows = "$segRows р.",
                        orientation = orientation,
                        offsetMm = offsetMm,
                        prefix = prefix,
                        field = field,
                    )
                )
            }

            fun contourEdgeAt(yLoc: Double, isRightEdge: Boolean, fallbackX: Double): Double {
                val span = horizontalSpanAtY(localPoly, yLoc) ?: return fallbackX
                return if (isRightEdge) span.second else span.first
            }

            fun addOuterVerticalChain(xLocal: Double, orientation: AnnotationOrientation) {
                val isRightEdge = orientation == AnnotationOrientation.VERTICAL_RIGHT
                when {
                    origFeatures.isBody -> {
                        val hemLoc = ((origFeatures.hemRibEndY ?: 0.0) - yShift).coerceIn(0.0, partHeightCm)
                        val armStartLoc = ((origFeatures.armholeStartY ?: partHeightCm) - yShift).coerceIn(hemLoc, partHeightCm)
                        val armEndLoc = ((origFeatures.armholeEndY ?: partHeightCm) - yShift).coerceIn(armStartLoc, partHeightCm)
                        val armEndX = contourEdgeAt(armEndLoc, isRightEdge, xLocal)
                        val topX = contourEdgeAt(partHeightCm, isRightEdge, armEndX)
                        addVerticalSegment(xLocal, 0.0, hemLoc, orientation, 14f, "Рез.", MeasurementField.HEM_RIB_HEIGHT)
                        addVerticalSegment(xLocal, hemLoc, armStartLoc, orientation, 14f, "Тело")
                        addVerticalSegment(
                            xLocal = xLocal,
                            y1 = armStartLoc,
                            y2 = armEndLoc,
                            orientation = orientation,
                            offsetMm = 14f,
                            prefix = origFeatures.armholePrefix.ifBlank { "Пройма" },
                            field = MeasurementField.ARMHOLE_DEPTH,
                            xEndLocal = armEndX,
                        )
                        if (origFeatures.hasShoulderSlope) {
                            addVerticalSegment(
                                xLocal = armEndX,
                                y1 = armEndLoc,
                                y2 = partHeightCm,
                                orientation = orientation,
                                offsetMm = 14f,
                                prefix = "Скос",
                                field = MeasurementField.SHOULDER_SLOPE,
                                xEndLocal = topX,
                            )
                        }
                    }
                    origFeatures.isSleeve -> {
                        val cuffLoc = ((origFeatures.hemRibEndY ?: 0.0) - yShift).coerceIn(0.0, partHeightCm)
                        val capStartLoc = ((origFeatures.armholeStartY ?: partHeightCm) - yShift).coerceIn(cuffLoc, partHeightCm)
                        val topX = contourEdgeAt(partHeightCm, isRightEdge, xLocal)
                        addVerticalSegment(xLocal, 0.0, cuffLoc, orientation, 14f, "Манж.", MeasurementField.CUFF_RIB_HEIGHT)
                        addVerticalSegment(xLocal, cuffLoc, capStartLoc, orientation, 14f, "Скос")
                        addVerticalSegment(
                            xLocal = xLocal,
                            y1 = capStartLoc,
                            y2 = partHeightCm,
                            orientation = orientation,
                            offsetMm = 14f,
                            prefix = origFeatures.armholePrefix.ifBlank { "Окат" },
                            field = MeasurementField.SLEEVE_CAP_HEIGHT,
                            xEndLocal = topX,
                        )
                    }
                    origFeatures.isCollar -> {
                        if (orientation == AnnotationOrientation.VERTICAL_RIGHT) {
                            addVerticalSegment(xLocal, 0.0, partHeightCm / 2.0, orientation, 14f, "Сгиб")
                        } else {
                            addVerticalSegment(xLocal, 0.0, partHeightCm, orientation, 14f, "Высота ч.$partNumber", MeasurementField.COLLAR_HEIGHT)
                        }
                    }
                }
                if (!origFeatures.isCollar || orientation == AnnotationOrientation.VERTICAL_RIGHT) {
                    addVerticalSegment(xLocal, 0.0, partHeightCm, orientation, 32f, "Высота ч.$partNumber")
                }
            }

            fun addAboveSeamVerticalSegments(
                xLocal: Double,
                seamMaxY: Double,
                cutXOrigCm: Double,
                orientation: AnnotationOrientation,
                sideSuffix: String,
            ) {
                if (partHeightCm <= seamMaxY + 0.15) return
                val insideNeck = origFeatures.neckInterval?.let { cutXOrigCm > it.first + 0.35 && cutXOrigCm < it.second - 0.35 } == true
                if (insideNeck) {
                    val neckPrefix = origFeatures.neckDepthAnn?.prefix?.ifBlank { "Вырез" } ?: "Вырез"
                    addVerticalSegment(xLocal, seamMaxY, partHeightCm, orientation, 14f, "$neckPrefix$sideSuffix", origFeatures.neckDepthAnn?.field)
                    return
                }
                when {
                    origFeatures.isBody -> {
                        val armStartLoc = ((origFeatures.armholeStartY ?: partHeightCm) - yShift).coerceIn(0.0, partHeightCm)
                        val armEndLoc = ((origFeatures.armholeEndY ?: partHeightCm) - yShift).coerceIn(armStartLoc, partHeightCm)
                        if (seamMaxY < armStartLoc - 0.15) {
                            addVerticalSegment(xLocal, seamMaxY, min(armStartLoc, partHeightCm), orientation, 14f, "Тело")
                        }
                        val armFrom = max(seamMaxY, armStartLoc)
                        val armTo = min(armEndLoc, partHeightCm)
                        if (armFrom < armTo - 0.15) {
                            addVerticalSegment(
                                xLocal,
                                armFrom,
                                armTo,
                                orientation,
                                14f,
                                origFeatures.armholePrefix.ifBlank { "Пройма" },
                                MeasurementField.ARMHOLE_DEPTH,
                            )
                        }
                        val slopeFrom = max(seamMaxY, armEndLoc)
                        if (origFeatures.hasShoulderSlope && slopeFrom < partHeightCm - 0.15) {
                            addVerticalSegment(
                                xLocal,
                                slopeFrom,
                                partHeightCm,
                                orientation,
                                14f,
                                "Скос$sideSuffix",
                                MeasurementField.SHOULDER_SLOPE,
                            )
                        }
                    }
                    origFeatures.isSleeve -> {
                        val capStartLoc = ((origFeatures.armholeStartY ?: partHeightCm) - yShift).coerceIn(0.0, partHeightCm)
                        if (seamMaxY < capStartLoc - 0.15) {
                            addVerticalSegment(xLocal, seamMaxY, min(capStartLoc, partHeightCm), orientation, 14f, "Скос")
                        }
                        val capFrom = max(seamMaxY, capStartLoc)
                        if (capFrom < partHeightCm - 0.15) {
                            addVerticalSegment(
                                xLocal,
                                capFrom,
                                partHeightCm,
                                orientation,
                                14f,
                                origFeatures.armholePrefix.ifBlank { "Окат" },
                                MeasurementField.SLEEVE_CAP_HEIGHT,
                            )
                        }
                    }
                    else -> Unit
                }
            }

            if (!hasLeftSeam) {
                addOuterVerticalChain(0.0, AnnotationOrientation.VERTICAL_LEFT)
            } else if (!hasRightSeam) {
                // Rightmost piece with left seam only
                addVerticalSegment(0.0, leftSeamMinY, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 14f, "Шов Л (+1п)")
                addAboveSeamVerticalSegments(0.0, leftSeamMaxY, xLeftCm, AnnotationOrientation.VERTICAL_LEFT, "")
            } else {
                // Middle piece: left inner breakdown + left outer seam
                when {
                    origFeatures.isBody -> {
                        val hemLoc = ((origFeatures.hemRibEndY ?: 0.0) - yShift).coerceIn(0.0, leftSeamMaxY)
                        if (hemLoc > 0.15) {
                            addVerticalSegment(0.0, 0.0, hemLoc, AnnotationOrientation.VERTICAL_LEFT, 14f, "Рез.", MeasurementField.HEM_RIB_HEIGHT)
                        }
                        val neckOverlap = origFeatures.neckInterval?.let { clipHorizontalSegment(it.first, it.second) } != null
                        val neckStartLoc = origFeatures.neckDepthAnn?.let { (it.start.yCm - yShift).coerceIn(0.0, partHeightCm) }
                        if (neckOverlap && neckStartLoc != null && neckStartLoc > hemLoc + 0.8 && neckStartLoc < leftSeamMaxY - 0.3) {
                            val isFront = origFeatures.neckDepthAnn.field == MeasurementField.FRONT_NECK_DEPTH
                            addVerticalSegment(0.0, hemLoc, neckStartLoc, AnnotationOrientation.VERTICAL_LEFT, 14f, if (isFront) "До выреза" else "До ростка")
                            addVerticalSegment(0.0, neckStartLoc, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 14f, if (isFront) "От выреза" else "От ростка")
                        } else {
                            addVerticalSegment(0.0, hemLoc, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 14f, "Полотно")
                        }
                        addAboveSeamVerticalSegments(0.0, leftSeamMaxY, xLeftCm, AnnotationOrientation.VERTICAL_LEFT, " Л")
                        addVerticalSegment(0.0, leftSeamMinY, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 32f, "Шов Л (+1п)")
                    }
                    origFeatures.isSleeve -> {
                        val cuffLoc = ((origFeatures.hemRibEndY ?: 0.0) - yShift).coerceIn(0.0, leftSeamMaxY)
                        val capStartLoc = ((origFeatures.armholeStartY ?: leftSeamMaxY) - yShift).coerceIn(cuffLoc, leftSeamMaxY)
                        if (cuffLoc > 0.15) {
                            addVerticalSegment(0.0, 0.0, cuffLoc, AnnotationOrientation.VERTICAL_LEFT, 14f, "Манж.", MeasurementField.CUFF_RIB_HEIGHT)
                        }
                        addVerticalSegment(0.0, cuffLoc, capStartLoc, AnnotationOrientation.VERTICAL_LEFT, 14f, "Полотно")
                        addVerticalSegment(
                            0.0,
                            capStartLoc,
                            leftSeamMaxY,
                            AnnotationOrientation.VERTICAL_LEFT,
                            14f,
                            origFeatures.armholePrefix.ifBlank { "Окат" },
                            MeasurementField.SLEEVE_CAP_HEIGHT,
                        )
                        addAboveSeamVerticalSegments(0.0, leftSeamMaxY, xLeftCm, AnnotationOrientation.VERTICAL_LEFT, " Л")
                        addVerticalSegment(0.0, leftSeamMinY, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 32f, "Шов Л (+1п)")
                    }
                    else -> {
                        addVerticalSegment(0.0, leftSeamMinY, leftSeamMaxY, AnnotationOrientation.VERTICAL_LEFT, 14f, "Шов Л (+1п)")
                    }
                }
            }

            if (!hasRightSeam) {
                addOuterVerticalChain(partWidthCm, AnnotationOrientation.VERTICAL_RIGHT)
            } else if (!hasLeftSeam) {
                // Leftmost piece with right seam only
                addVerticalSegment(partWidthCm, rightSeamMinY, rightSeamMaxY, AnnotationOrientation.VERTICAL_RIGHT, 14f, "Шов П (+1п)")
                addAboveSeamVerticalSegments(partWidthCm, rightSeamMaxY, xRightCm, AnnotationOrientation.VERTICAL_RIGHT, "")
            } else {
                // Middle piece right side: seam (+ above-seam segments if any) + full height
                addVerticalSegment(partWidthCm, rightSeamMinY, rightSeamMaxY, AnnotationOrientation.VERTICAL_RIGHT, 14f, "Шов П (+1п)")
                addAboveSeamVerticalSegments(partWidthCm, rightSeamMaxY, xRightCm, AnnotationOrientation.VERTICAL_RIGHT, " П")
                addVerticalSegment(partWidthCm, 0.0, partHeightCm, AnnotationOrientation.VERTICAL_RIGHT, 32f, "Высота ч.$partNumber")
            }

            val partCheckpoints = checkpointsSplit
                .map { (cp, triples) ->
                    val (b, l, r) = triples[i]
                    val total = b + l + r
                    cp.copy(widthCm = total / pp, stitches = total, needleRange = formatNeedleRange(total))
                }
                .filter { it.rowNumber <= partTotalRows }

            val seamNoteShort = buildString {
                if (hasLeftSeam && hasRightSeam) append("+1 п. слева и +1 п. справа на шов")
                else if (hasLeftSeam) append("+1 п. слева на шов")
                else if (hasRightSeam) append("+1 п. справа на шов")
            }

            val partRows = rowsSplit
                .filter { (row, _) -> row.rowNumber <= partTotalRows }
                .map { (row, triples) ->
                    val (b, l, r) = triples[i]
                    val total = b + l + r
                    val seamInfo = if (l + r > 0) " (вкл. +${l + r} п. шов)" else ""
                    row.copy(
                        widthCm = total / pp,
                        totalStitches = total,
                        needleRange = formatNeedleRange(total),
                        handAction = if (row.rowNumber == 1) {
                            "Набрать $total п.$seamInfo; $seamNoteShort"
                        } else {
                            "${row.handAction} (ч.$partNumber: $total п.)"
                        },
                        machineAction = if (row.rowNumber == 1) {
                            "Набрать $total п. (${formatNeedleRange(total)})$seamInfo; $seamNoteShort"
                        } else {
                            "${row.machineAction} (ч.$partNumber: $total п.)"
                        },
                    )
                }

            val rangeDesc = "петли ${boundsSts[i]}..${boundsSts[i + 1]} (база $baseMaxSts п. + $totalSeamSts п. на шов = $finalMaxSts п.)"
            val headerStep = ShapingStep(
                startRow = 1,
                endRow = 1,
                everyNRows = 1,
                repeatCount = 1,
                stitchesPerAction = finalMaxSts,
                isIncrease = false,
                bothSides = false,
                handText = "Часть $partNumber из $n: $rangeDesc. $seamNoteShort.",
                machineText = "Часть $partNumber из $n ($rangeDesc, ${formatNeedleRange(finalMaxSts)}). $seamNoteShort для сшивания соседних частей.",
            )

            result.add(
                piece.copy(
                    id = "${piece.id}_part$partNumber",
                    title = "${piece.title} — Часть $partNumber из $n",
                    maxWidthCm = partWidthCm,
                    maxHeightCm = partHeightCm,
                    castOnStitches = pCastOnSts,
                    maxStitches = finalMaxSts,
                    totalRows = partTotalRows,
                    castOnNeedles = formatNeedleRange(pCastOnSts),
                    contourPoints = localPoly,
                    internalGuides = guides,
                    annotations = annotations,
                    shapingSteps = listOf(headerStep) + piece.shapingSteps,
                    rowTable = partRows,
                    checkpoints = partCheckpoints,
                    summaryNotes = listOf(
                        "Часть $partNumber из $n ($rangeDesc)",
                        "Набор: $pCastOnSts п. (${formatNeedleRange(pCastOnSts)}), макс. $finalMaxSts п.",
                        "Высота: ${f1(partHeightCm)} см ($partTotalRows р.)",
                        "Компенсация шва: $seamNoteShort",
                    ),
                    highlightTargets = emptyMap(),
                    isSplitPart = true,
                    parentPieceId = piece.id,
                    partNumber = partNumber,
                    totalParts = n,
                    seamAllowanceStitches = totalSeamSts,
                )
            )
        }

        return result
    }

    private data class ClippedHoriz(
        val locL: Double,
        val locR: Double,
        val cm: Double,
        val sts: Int,
    )

    private data class OriginalPieceFeatures(
        val isBody: Boolean,
        val isSleeve: Boolean,
        val isCollar: Boolean,
        val hemRibEndY: Double?,
        val armholeStartY: Double?,
        val armholeEndY: Double?,
        val armholePrefix: String,
        val hasShoulderSlope: Boolean,
        val neckInterval: Pair<Double, Double>?,
        val neckDepthAnn: DimensionAnnotation?,
        val leftShoulderInterval: Pair<Double, Double>?,
        val rightShoulderInterval: Pair<Double, Double>?,
        val leftArmholeIndentInterval: Pair<Double, Double>?,
        val rightArmholeIndentInterval: Pair<Double, Double>?,
        val sleeveTopAnn: DimensionAnnotation?,
        val waistAnn: DimensionAnnotation?,
    )

    private fun extractOriginalFeatures(piece: PiecePattern): OriginalPieceFeatures {
        val isBody = piece.id == "back" || piece.id == "front"
        val isSleeve = piece.id == "sleeve"
        val isCollar = piece.id == "collar"

        val hemRibEndY = piece.annotations
            .firstOrNull { it.field == MeasurementField.HEM_RIB_HEIGHT || it.field == MeasurementField.CUFF_RIB_HEIGHT }
            ?.end?.yCm
        val armholeAnn = piece.annotations
            .firstOrNull { it.field == MeasurementField.ARMHOLE_DEPTH || it.field == MeasurementField.SLEEVE_CAP_HEIGHT }
        val hasShoulderSlope = piece.annotations.any { it.field == MeasurementField.SHOULDER_SLOPE }
        val neckAnn = piece.annotations.firstOrNull { it.field == MeasurementField.NECK_WIDTH }
        val neckInterval = neckAnn?.let { min(it.start.xCm, it.end.xCm) to max(it.start.xCm, it.end.xCm) }
        val neckDepthAnn = piece.annotations.firstOrNull {
            it.field == MeasurementField.FRONT_NECK_DEPTH || it.field == MeasurementField.BACK_NECK_DEPTH
        }
        val leftShAnn = piece.annotations.firstOrNull { it.field == MeasurementField.SHOULDER_WIDTH }
        val leftShoulderInterval = leftShAnn?.let { min(it.start.xCm, it.end.xCm) to max(it.start.xCm, it.end.xCm) }
        val rightShoulderInterval = leftShoulderInterval?.let {
            (piece.maxWidthCm - it.second) to (piece.maxWidthCm - it.first)
        }
        val topLeftX = leftShoulderInterval?.first ?: neckInterval?.first ?: 0.0
        val leftArmholeIndentInterval = if (isBody && topLeftX > 0.35) 0.0 to topLeftX else null
        val rightArmholeIndentInterval = if (isBody && topLeftX > 0.35) (piece.maxWidthCm - topLeftX) to piece.maxWidthCm else null
        val sleeveTopAnn = if (isSleeve) {
            piece.annotations.firstOrNull { it.orientation == AnnotationOrientation.HORIZONTAL_TOP }
        } else null
        val waistAnn = piece.annotations.firstOrNull { it.field == MeasurementField.WAIST_WIDTH }

        return OriginalPieceFeatures(
            isBody = isBody,
            isSleeve = isSleeve,
            isCollar = isCollar,
            hemRibEndY = hemRibEndY,
            armholeStartY = armholeAnn?.start?.yCm,
            armholeEndY = armholeAnn?.end?.yCm,
            armholePrefix = armholeAnn?.prefix ?: "",
            hasShoulderSlope = hasShoulderSlope,
            neckInterval = neckInterval,
            neckDepthAnn = neckDepthAnn,
            leftShoulderInterval = leftShoulderInterval,
            rightShoulderInterval = rightShoulderInterval,
            leftArmholeIndentInterval = leftArmholeIndentInterval,
            rightArmholeIndentInterval = rightArmholeIndentInterval,
            sleeveTopAnn = sleeveTopAnn,
            waistAnn = waistAnn,
        )
    }

    private fun horizontalSpanAtY(poly: List<Point2D>, yTarget: Double): Pair<Double, Double>? {
        if (poly.size < 2) return null
        val xs = mutableListOf<Double>()
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            if (abs(a.yCm - yTarget) < 1e-3) xs.add(a.xCm)
            if (abs(b.yCm - yTarget) < 1e-3) xs.add(b.xCm)
            val dy = b.yCm - a.yCm
            if (abs(dy) > 1e-9) {
                val minY = min(a.yCm, b.yCm)
                val maxY = max(a.yCm, b.yCm)
                if (yTarget >= minY - 1e-6 && yTarget <= maxY + 1e-6) {
                    val t = ((yTarget - a.yCm) / dy).coerceIn(0.0, 1.0)
                    xs.add(a.xCm + t * (b.xCm - a.xCm))
                }
            }
        }
        val minX = xs.minOrNull() ?: return null
        val maxX = xs.maxOrNull() ?: return null
        return minX to maxX
    }

    private fun clipPolygonHalfPlane(
        points: List<Point2D>,
        xSplitCm: Double,
        keepLeft: Boolean,
    ): List<Point2D> {
        if (points.size < 3) return points
        fun inside(p: Point2D): Boolean =
            if (keepLeft) p.xCm <= xSplitCm + 1e-6 else p.xCm >= xSplitCm - 1e-6

        fun intersect(a: Point2D, b: Point2D): Point2D {
            val dx = b.xCm - a.xCm
            if (abs(dx) < 1e-9) return Point2D(xSplitCm, a.yCm)
            val t = ((xSplitCm - a.xCm) / dx).coerceIn(0.0, 1.0)
            return Point2D(xSplitCm, a.yCm + t * (b.yCm - a.yCm))
        }

        val output = ArrayList<Point2D>(points.size + 2)
        var prev = points.last()
        var prevIn = inside(prev)
        for (curr in points) {
            val currIn = inside(curr)
            if (currIn) {
                if (!prevIn) output.add(intersect(prev, curr))
                output.add(curr)
            } else if (prevIn) {
                output.add(intersect(prev, curr))
            }
            prev = curr
            prevIn = currIn
        }

        val dedup = ArrayList<Point2D>(output.size)
        for (pt in output) {
            val last = dedup.lastOrNull()
            if (last == null || abs(last.xCm - pt.xCm) > 1e-4 || abs(last.yCm - pt.yCm) > 1e-4) {
                dedup.add(pt)
            }
        }
        if (dedup.size >= 2) {
            val first = dedup.first()
            val last = dedup.last()
            if (abs(first.xCm - last.xCm) < 1e-4 && abs(first.yCm - last.yCm) < 1e-4) {
                dedup.removeAt(dedup.lastIndex)
            }
        }
        return dedup
    }
}
