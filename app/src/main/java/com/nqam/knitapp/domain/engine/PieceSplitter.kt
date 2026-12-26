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

object PieceSplitter {

    const val MACHINE_MAX_NEEDLES = 200

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)

    fun splitPieceVertically(
        piece: PiecePattern,
        splitColumn: Int,
        pp: Double,
        pr: Double,
    ): Pair<PiecePattern, PiecePattern> {
        val safeSplitCol = splitColumn.coerceIn(1, (piece.maxStitches - 1).coerceAtLeast(1))
        val part2MaxSts = (piece.maxStitches - safeSplitCol).coerceAtLeast(1)
        val xSplitCm = (safeSplitCol / pp).coerceIn(0.5, (piece.maxWidthCm - 0.5).coerceAtLeast(0.5))
        val part2WidthCm = (piece.maxWidthCm - xSplitCm).coerceAtLeast(0.5)

        val leftPoly = clipPolygonHalfPlane(piece.contourPoints, xSplitCm, keepLeft = true)
        val rightPolyRaw = clipPolygonHalfPlane(piece.contourPoints, xSplitCm, keepLeft = false)
        val rightPoly = rightPolyRaw.map { it.copy(xCm = (it.xCm - xSplitCm).coerceAtLeast(0.0)) }

        val seamPoints = leftPoly.filter { abs(it.xCm - xSplitCm) < 1e-3 }
        val seamMinY = seamPoints.minOfOrNull { it.yCm } ?: 0.0
        val seamMaxY = seamPoints.maxOfOrNull { it.yCm } ?: piece.maxHeightCm
        val seamHeightCm = (seamMaxY - seamMinY).coerceAtLeast(0.0)
        val seamRows = (seamHeightCm * pr).roundToInt().coerceAtLeast(1)

        // Helper: split centered stitch count at xSplitCm preserving exact sum
        fun splitRowStitches(origSts: Int): Pair<Int, Int> {
            if (origSts <= 0) return 0 to 0
            if (origSts >= piece.maxStitches) return safeSplitCol to (origSts - safeSplitCol)
            val halfW = (origSts / pp) / 2.0
            val cx = piece.maxWidthCm / 2.0
            val leftEdge = (cx - halfW).coerceAtLeast(0.0)
            val rightEdge = (cx + halfW).coerceAtMost(piece.maxWidthCm)
            val leftSpanCm = (xSplitCm - leftEdge).coerceIn(0.0, rightEdge - leftEdge)
            val p1Sts = (leftSpanCm * pp).roundToInt().coerceIn(0, origSts)
            val p2Sts = (origSts - p1Sts).coerceAtLeast(0)
            return p1Sts to p2Sts
        }

        val (p1CastOnSts, p2CastOnSts) = splitRowStitches(piece.castOnStitches)
        val p1CastOnCm = p1CastOnSts / pp
        val p2CastOnCm = p2CastOnSts / pp

        // Clip internal construction guides
        val p1Guides = mutableListOf<Pair<Point2D, Point2D>>()
        val p2Guides = mutableListOf<Pair<Point2D, Point2D>>()
        for ((a, b) in piece.internalGuides) {
            val minX = min(a.xCm, b.xCm)
            val maxX = max(a.xCm, b.xCm)
            if (minX < xSplitCm - 1e-4) {
                p1Guides.add(
                    Point2D(a.xCm.coerceAtMost(xSplitCm), a.yCm) to
                        Point2D(b.xCm.coerceAtMost(xSplitCm), b.yCm),
                )
            }
            if (maxX > xSplitCm + 1e-4) {
                p2Guides.add(
                    Point2D((a.xCm - xSplitCm).coerceAtLeast(0.0), a.yCm) to
                        Point2D((b.xCm - xSplitCm).coerceAtLeast(0.0), b.yCm),
                )
            }
        }
        p1Guides.add(Point2D(xSplitCm, seamMinY) to Point2D(xSplitCm, seamMaxY))
        p2Guides.add(Point2D(0.0, seamMinY) to Point2D(0.0, seamMaxY))

        // Build clean annotations for Part 1 (left) and Part 2 (right)
        val p1Annotations = mutableListOf<DimensionAnnotation>(
            DimensionAnnotation(
                start = Point2D(max(0.0, xSplitCm - p1CastOnCm), 0.0),
                end = Point2D(xSplitCm, 0.0),
                labelCm = "${f1(p1CastOnCm)} см",
                labelStitchesOrRows = "$p1CastOnSts п.",
                labelNeedles = formatNeedleRange(p1CastOnSts),
                orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                offsetMm = 14f,
                prefix = "Низ ч.1",
            ),
            DimensionAnnotation(
                start = Point2D(0.0, piece.maxHeightCm * 0.48),
                end = Point2D(xSplitCm, piece.maxHeightCm * 0.48),
                labelCm = "${f1(xSplitCm)} см",
                labelStitchesOrRows = "$safeSplitCol п.",
                labelNeedles = formatNeedleRange(safeSplitCol),
                orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                prefix = "Шир. ч.1",
            ),
            DimensionAnnotation(
                start = Point2D(xSplitCm, seamMinY),
                end = Point2D(xSplitCm, seamMaxY),
                labelCm = "${f1(seamHeightCm)} см",
                labelStitchesOrRows = "$seamRows р.",
                orientation = AnnotationOrientation.VERTICAL_RIGHT,
                offsetMm = 14f,
                prefix = "Шов разд.",
            ),
        )
        for (ann in piece.annotations) {
            if (ann.orientation == AnnotationOrientation.VERTICAL_LEFT) {
                p1Annotations.add(
                    ann.copy(
                        start = Point2D(0.0, ann.start.yCm),
                        end = Point2D(0.0, ann.end.yCm),
                    )
                )
            }
        }

        val p2Annotations = mutableListOf<DimensionAnnotation>(
            DimensionAnnotation(
                start = Point2D(0.0, 0.0),
                end = Point2D(min(part2WidthCm, p2CastOnCm), 0.0),
                labelCm = "${f1(p2CastOnCm)} см",
                labelStitchesOrRows = "$p2CastOnSts п.",
                labelNeedles = formatNeedleRange(p2CastOnSts),
                orientation = AnnotationOrientation.HORIZONTAL_BOTTOM,
                offsetMm = 14f,
                prefix = "Низ ч.2",
            ),
            DimensionAnnotation(
                start = Point2D(0.0, piece.maxHeightCm * 0.48),
                end = Point2D(part2WidthCm, piece.maxHeightCm * 0.48),
                labelCm = "${f1(part2WidthCm)} см",
                labelStitchesOrRows = "$part2MaxSts п.",
                labelNeedles = formatNeedleRange(part2MaxSts),
                orientation = AnnotationOrientation.INTERNAL_HORIZONTAL,
                prefix = "Шир. ч.2",
            ),
            DimensionAnnotation(
                start = Point2D(0.0, seamMinY),
                end = Point2D(0.0, seamMaxY),
                labelCm = "${f1(seamHeightCm)} см",
                labelStitchesOrRows = "$seamRows р.",
                orientation = AnnotationOrientation.VERTICAL_LEFT,
                offsetMm = 14f,
                prefix = "Шов разд.",
            ),
        )
        for (ann in piece.annotations) {
            if (ann.orientation == AnnotationOrientation.VERTICAL_RIGHT) {
                p2Annotations.add(
                    ann.copy(
                        start = Point2D(part2WidthCm, ann.start.yCm),
                        end = Point2D(part2WidthCm, ann.end.yCm),
                    )
                )
            }
        }

        // Split checkpoints and row table
        val p1Checkpoints = mutableListOf<ControlCheckpoint>()
        val p2Checkpoints = mutableListOf<ControlCheckpoint>()
        for (cp in piece.checkpoints) {
            val (s1, s2) = splitRowStitches(cp.stitches)
            p1Checkpoints.add(cp.copy(widthCm = s1 / pp, stitches = s1, needleRange = formatNeedleRange(s1)))
            p2Checkpoints.add(cp.copy(widthCm = s2 / pp, stitches = s2, needleRange = formatNeedleRange(s2)))
        }

        val p1Rows = mutableListOf<RowInstruction>()
        val p2Rows = mutableListOf<RowInstruction>()
        for (row in piece.rowTable) {
            val (s1, s2) = splitRowStitches(row.totalStitches)
            p1Rows.add(
                row.copy(
                    widthCm = s1 / pp,
                    totalStitches = s1,
                    needleRange = formatNeedleRange(s1),
                    machineAction = if (row.rowNumber == 1) {
                        "Набрать $s1 п. (${formatNeedleRange(s1)}); правый край — вертикальный шов разделения"
                    } else {
                        "${row.machineAction} (часть 1: $s1 п.)"
                    },
                )
            )
            p2Rows.add(
                row.copy(
                    widthCm = s2 / pp,
                    totalStitches = s2,
                    needleRange = formatNeedleRange(s2),
                    machineAction = if (row.rowNumber == 1) {
                        "Набрать $s2 п. (${formatNeedleRange(s2)}); левый край — вертикальный шов разделения"
                    } else {
                        "${row.machineAction} (часть 2: $s2 п.)"
                    },
                )
            )
        }

        val p1HeaderStep = ShapingStep(
            startRow = 1,
            endRow = 1,
            everyNRows = 1,
            repeatCount = 1,
            stitchesPerAction = safeSplitCol,
            isIncrease = false,
            bothSides = false,
            handText = "Левая часть после вертикального разделения (ширина $safeSplitCol п., правый край — шов).",
            machineText = "Вертикальное разделение после $safeSplitCol-го ряда: вязать левую часть (макс. $safeSplitCol п., ${formatNeedleRange(safeSplitCol)}). Правый край — прямой вертикальный шов (+1 кромочная для сшивания).",
        )
        val p2HeaderStep = ShapingStep(
            startRow = 1,
            endRow = 1,
            everyNRows = 1,
            repeatCount = 1,
            stitchesPerAction = part2MaxSts,
            isIncrease = false,
            bothSides = false,
            handText = "Правая отсечённая часть (ширина $part2MaxSts п., левый край — шов).",
            machineText = "Отсечённая 2-я часть после $safeSplitCol-го вертикального ряда: вязать правую часть (макс. $part2MaxSts п., ${formatNeedleRange(part2MaxSts)}). Левый край — прямой вертикальный шов (+1 кромочная для сшивания с 1-й частью).",
        )

        val part1 = piece.copy(
            id = "${piece.id}_part1",
            title = "${piece.title} — Часть 1 (левая)",
            maxWidthCm = xSplitCm,
            castOnStitches = p1CastOnSts,
            maxStitches = safeSplitCol,
            castOnNeedles = formatNeedleRange(p1CastOnSts),
            contourPoints = leftPoly,
            internalGuides = p1Guides,
            annotations = p1Annotations,
            shapingSteps = listOf(p1HeaderStep) + piece.shapingSteps,
            rowTable = p1Rows,
            checkpoints = p1Checkpoints,
            summaryNotes = listOf(
                "Часть 1 из 2 (до $safeSplitCol-го вертикального ряда включительно)",
                "Набор: $p1CastOnSts п. (${formatNeedleRange(p1CastOnSts)}), макс. $safeSplitCol п.",
                "Правый вертикальный край сшивается со 2-й частью матрасным или кеттельным швом",
            ),
            highlightTargets = emptyMap(),
            isSplitPart = true,
        )

        val part2 = piece.copy(
            id = "${piece.id}_part2",
            title = "${piece.title} — Часть 2 (правая)",
            maxWidthCm = part2WidthCm,
            castOnStitches = p2CastOnSts,
            maxStitches = part2MaxSts,
            castOnNeedles = formatNeedleRange(p2CastOnSts),
            contourPoints = rightPoly,
            internalGuides = p2Guides,
            annotations = p2Annotations,
            shapingSteps = listOf(p2HeaderStep) + piece.shapingSteps,
            rowTable = p2Rows,
            checkpoints = p2Checkpoints,
            summaryNotes = listOf(
                "Часть 2 из 2 (ряды, отсечённые после $safeSplitCol-го вертикального ряда)",
                "Набор: $p2CastOnSts п. (${formatNeedleRange(p2CastOnSts)}), макс. $part2MaxSts п.",
                "Левый вертикальный край сшивается с 1-й частью матрасным или кеттельным швом",
            ),
            highlightTargets = emptyMap(),
            isSplitPart = true,
        )

        return part1 to part2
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

        // Deduplicate consecutive near-identical vertices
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
