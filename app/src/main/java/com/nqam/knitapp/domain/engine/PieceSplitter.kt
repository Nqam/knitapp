package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.engine.ShapingAlgorithms.formatNeedleRange
import com.nqam.knitapp.domain.model.AnnotationOrientation
import com.nqam.knitapp.domain.model.ControlCheckpoint
import com.nqam.knitapp.domain.model.DimensionAnnotation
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
            val localPoly = clipped.map { pt ->
                val localX = when {
                    hasLeftSeam && abs(pt.xCm - xLeftCm) < 1e-3 -> 0.0
                    hasRightSeam && abs(pt.xCm - xRightCm) < 1e-3 -> partWidthCm
                    else -> ((pt.xCm - xLeftCm) + leftSeamCm).coerceIn(0.0, partWidthCm)
                }
                pt.copy(xCm = localX)
            }

            // Seam height on left/right cut edges
            val leftSeamPts = if (hasLeftSeam) localPoly.filter { it.xCm < 1e-3 } else emptyList()
            val leftSeamMinY = leftSeamPts.minOfOrNull { it.yCm } ?: 0.0
            val leftSeamMaxY = leftSeamPts.maxOfOrNull { it.yCm } ?: piece.maxHeightCm
            val leftSeamHeightCm = (leftSeamMaxY - leftSeamMinY).coerceAtLeast(0.0)
            val leftSeamRows = (leftSeamHeightCm * pr).roundToInt().coerceAtLeast(1)

            val rightSeamPts = if (hasRightSeam) localPoly.filter { abs(it.xCm - partWidthCm) < 1e-3 } else emptyList()
            val rightSeamMinY = rightSeamPts.minOfOrNull { it.yCm } ?: 0.0
            val rightSeamMaxY = rightSeamPts.maxOfOrNull { it.yCm } ?: piece.maxHeightCm
            val rightSeamHeightCm = (rightSeamMaxY - rightSeamMinY).coerceAtLeast(0.0)
            val rightSeamRows = (rightSeamHeightCm * pr).roundToInt().coerceAtLeast(1)

            // Clip internal horizontal guides & add seam allowance guides
            val guides = mutableListOf<Pair<Point2D, Point2D>>()
            for ((a, b) in piece.internalGuides) {
                val minX = min(a.xCm, b.xCm)
                val maxX = max(a.xCm, b.xCm)
                val overlapL = max(minX, xLeftCm)
                val overlapR = min(maxX, xRightCm)
                if (overlapR > overlapL + 1e-3) {
                    guides.add(
                        Point2D(overlapL - xLeftCm + leftSeamCm, a.yCm) to
                            Point2D(overlapR - xLeftCm + leftSeamCm, b.yCm),
                    )
                }
            }
            if (hasLeftSeam) {
                guides.add(Point2D(leftSeamCm, leftSeamMinY) to Point2D(leftSeamCm, leftSeamMaxY))
            }
            if (hasRightSeam) {
                guides.add(Point2D(partWidthCm - rightSeamCm, rightSeamMinY) to Point2D(partWidthCm - rightSeamCm, rightSeamMaxY))
            }

            val baseMaxSts = (boundsSts[i + 1] - boundsSts[i]).coerceAtLeast(1)
            val finalMaxSts = baseMaxSts + totalSeamSts

            val (cBase, cL, cR) = castOnSplit[i]
            val pCastOnSts = cBase + cL + cR
            val pCastOnCm = pCastOnSts / pp

            // Clean non-overlapping annotations for this numbered part
            val annotations = mutableListOf<DimensionAnnotation>(
                DimensionAnnotation(
                    start = Point2D(if (hasLeftSeam) 0.0 else max(0.0, partWidthCm - pCastOnCm), 0.0),
                    end = Point2D(if (hasLeftSeam) min(partWidthCm, pCastOnCm) else partWidthCm, 0.0),
                    labelCm = "${f1(pCastOnCm)} см",
                    labelStitchesOrRows = "$pCastOnSts п.",
                    labelNeedles = formatNeedleRange(pCastOnSts),
                    orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                    offsetMm = 14f,
                    prefix = "Низ ч.$partNumber",
                ),
                DimensionAnnotation(
                    start = Point2D(0.0, piece.maxHeightCm * 0.48),
                    end = Point2D(partWidthCm, piece.maxHeightCm * 0.48),
                    labelCm = "${f1(partWidthCm)} см",
                    labelStitchesOrRows = "$finalMaxSts п.",
                    labelNeedles = formatNeedleRange(finalMaxSts),
                    orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                    prefix = "Шир. ч.$partNumber",
                ),
            )

            if (!hasLeftSeam) {
                for (ann in piece.annotations) {
                    if (ann.orientation == AnnotationOrientation.VERTICAL_LEFT) {
                        annotations.add(
                            ann.copy(
                                start = Point2D(0.0, ann.start.yCm),
                                end = Point2D(0.0, ann.end.yCm),
                            )
                        )
                    }
                }
            } else {
                annotations.add(
                    DimensionAnnotation(
                        start = Point2D(0.0, leftSeamMinY),
                        end = Point2D(0.0, leftSeamMaxY),
                        labelCm = "${f1(leftSeamHeightCm)} см",
                        labelStitchesOrRows = "$leftSeamRows р.",
                        orientation = AnnotationOrientation.VERTICAL_LEFT,
                        offsetMm = 14f,
                        prefix = "Шов Л (+1п)",
                    )
                )
            }

            if (!hasRightSeam) {
                for (ann in piece.annotations) {
                    if (ann.orientation == AnnotationOrientation.VERTICAL_RIGHT) {
                        annotations.add(
                            ann.copy(
                                start = Point2D(partWidthCm, ann.start.yCm),
                                end = Point2D(partWidthCm, ann.end.yCm),
                            )
                        )
                    }
                }
            } else {
                annotations.add(
                    DimensionAnnotation(
                        start = Point2D(partWidthCm, rightSeamMinY),
                        end = Point2D(partWidthCm, rightSeamMaxY),
                        labelCm = "${f1(rightSeamHeightCm)} см",
                        labelStitchesOrRows = "$rightSeamRows р.",
                        orientation = AnnotationOrientation.VERTICAL_RIGHT,
                        offsetMm = 14f,
                        prefix = "Шов П (+1п)",
                    )
                )
            }

            val partCheckpoints = checkpointsSplit.map { (cp, triples) ->
                val (b, l, r) = triples[i]
                val total = b + l + r
                cp.copy(widthCm = total / pp, stitches = total, needleRange = formatNeedleRange(total))
            }

            val seamNoteShort = buildString {
                if (hasLeftSeam && hasRightSeam) append("+1 п. слева и +1 п. справа на шов")
                else if (hasLeftSeam) append("+1 п. слева на шов")
                else if (hasRightSeam) append("+1 п. справа на шов")
            }

            val partRows = rowsSplit.map { (row, triples) ->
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
                    castOnStitches = pCastOnSts,
                    maxStitches = finalMaxSts,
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
