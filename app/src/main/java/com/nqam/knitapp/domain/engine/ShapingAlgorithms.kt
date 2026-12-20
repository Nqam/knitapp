package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.model.ShapingStep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CurveProfile {
    ARMHOLE_CONCAVE,
    NECKLINE_ROUND,
    SLEEVE_CAP_BOTTOM,
    SLEEVE_CAP_TOP,
}

object ShapingAlgorithms {

    fun roundToEven(value: Double, minEven: Int = 2): Int {
        val rounded = max(minEven, value.roundToInt())
        return if (rounded % 2 == 0) rounded else rounded + 1
    }

    fun roundToEvenRows(value: Double, minEven: Int = 2): Int {
        val rounded = max(minEven, value.roundToInt())
        return if (rounded % 2 == 0) rounded else rounded + 1
    }

    fun formatNeedleRange(stitches: Int): String {
        if (stitches <= 0) return "0"
        val left = (stitches + 1) / 2
        val right = stitches / 2
        return "Л$left — 0 — П$right"
    }

    /**
     * Distributes [totalStitchesOneSide] evenly across [totalRows] using Bresenham-style integer distribution,
     * grouping consecutive identical intervals into clean knitting instructions.
     */
    fun distributeEvenShaping(
        totalStitchesOneSide: Int,
        totalRows: Int,
        startRow: Int,
        isIncrease: Boolean,
        bothSides: Boolean = true,
        preferEvenRowSteps: Boolean = true,
    ): List<ShapingStep> {
        if (totalStitchesOneSide <= 0 || totalRows <= 0) return emptyList()

        val sideTextRu = if (bothSides) "с обеих сторон" else "со стороны выреза"
        val actionWordHand = if (isIncrease) "прибавить" else "убавить"
        val actionWordMachine = if (isIncrease) "прибавка деккером" else "убавка деккером"

        // Case 1: Fewer or equal stitches than 2-row cycles -> spread across rows
        val cycleSize = if (preferEvenRowSteps) 2 else 1
        val availableCycles = max(1, totalRows / cycleSize)

        if (totalStitchesOneSide <= availableCycles) {
            // Each event is 1 stitch. Compute row positions evenly across availableCycles.
            val cycleIndices = IntArray(totalStitchesOneSide) { i ->
                if (totalStitchesOneSide == 1) 1
                else ((i.toDouble() * (availableCycles - 1)) / (totalStitchesOneSide - 1)).roundToInt() + 1
            }
            // Ensure strictly increasing cycle indices if possible
            for (i in 1 until cycleIndices.size) {
                if (cycleIndices[i] <= cycleIndices[i - 1]) {
                    cycleIndices[i] = cycleIndices[i - 1] + 1
                }
            }
            val intervals = mutableListOf<Int>()
            var prevCycle = 0
            for (c in cycleIndices) {
                val diffCycles = max(1, c - prevCycle)
                intervals.add(diffCycles * cycleSize)
                prevCycle = c
            }

            // Group consecutive equal intervals
            val result = mutableListOf<ShapingStep>()
            var idx = 0
            var currentRow = startRow
            while (idx < intervals.size) {
                val stepInterval = intervals[idx]
                var count = 1
                while (idx + count < intervals.size && intervals[idx + count] == stepInterval) {
                    count++
                }
                val sRow = currentRow + stepInterval
                val eRow = currentRow + stepInterval * count
                val handDesc = if (count == 1) {
                    "$actionWordHand 1 п. $sideTextRu в $sRow-м р."
                } else {
                    "$actionWordHand по 1 п. $sideTextRu в каждом $stepInterval-м р. × $count раз"
                }
                val machineDesc = if (count == 1) {
                    "$actionWordMachine 1 п. $sideTextRu (р. $sRow)"
                } else {
                    "$actionWordMachine 1 п. $sideTextRu через $stepInterval р. × $count раз (р. $sRow–$eRow)"
                }
                result.add(
                    ShapingStep(
                        startRow = sRow,
                        endRow = eRow,
                        everyNRows = stepInterval,
                        repeatCount = count,
                        stitchesPerAction = 1,
                        isIncrease = isIncrease,
                        bothSides = bothSides,
                        handText = handDesc,
                        machineText = machineDesc,
                    )
                )
                currentRow = eRow
                idx += count
            }
            return result
        }

        // Case 2: More stitches than available 2-row cycles -> multiple stitches per cycle
        val perCycle = IntArray(availableCycles) { totalStitchesOneSide / availableCycles }
        val rem = totalStitchesOneSide % availableCycles
        for (i in 0 until rem) {
            perCycle[i] += 1
        }
        // Reverse if decreasing so steeper decreases happen at start
        if (!isIncrease) perCycle.reverse()

        val result = mutableListOf<ShapingStep>()
        var idx = 0
        var currentRow = startRow
        while (idx < perCycle.size) {
            val sts = perCycle[idx]
            var count = 1
            while (idx + count < perCycle.size && perCycle[idx + count] == sts) {
                count++
            }
            val sRow = currentRow + cycleSize
            val eRow = currentRow + cycleSize * count
            val handDesc = "$actionWordHand по $sts п. $sideTextRu в каждом $cycleSize-м р. × $count раз"
            val machineDesc = if (sts > 2) {
                "Вывести $sts игл(ы) в ПНП / закрыть $sideTextRu через $cycleSize р. × $count раз"
            } else {
                "$actionWordMachine $sts п. $sideTextRu через $cycleSize р. × $count раз"
            }
            result.add(
                ShapingStep(
                    startRow = sRow,
                    endRow = eRow,
                    everyNRows = cycleSize,
                    repeatCount = count,
                    stitchesPerAction = sts,
                    isIncrease = isIncrease,
                    bothSides = bothSides,
                    handText = handDesc,
                    machineText = machineDesc,
                )
            )
            currentRow = eRow
            idx += count
        }
        return result
    }

    /**
     * Generates smooth curved bind-off / decrease steps (e.g. 4-3-2-1-1) conserving exact [totalStitchesOneSide].
     */
    fun distributeCurvedShaping(
        totalStitchesOneSide: Int,
        totalRows: Int,
        startRow: Int,
        curveType: CurveProfile,
        startBindOffStitches: Int = 0,
        bothSides: Boolean = true,
    ): List<ShapingStep> {
        if (totalStitchesOneSide <= 0) return emptyList()
        val steps = mutableListOf<ShapingStep>()
        val sideText = if (bothSides) "с обеих сторон" else "со стороны выреза"

        var remaining = totalStitchesOneSide
        var currentRow = startRow

        if (startBindOffStitches > 0 && remaining > 0) {
            val bo = min(startBindOffStitches, remaining)
            steps.add(
                ShapingStep(
                    startRow = currentRow,
                    endRow = currentRow,
                    everyNRows = 1,
                    repeatCount = 1,
                    stitchesPerAction = bo,
                    isIncrease = false,
                    bothSides = bothSides,
                    handText = "Закрыть сразу $bo п. $sideText в $currentRow-м р.",
                    machineText = "Закрыть/вывести в ПНП $bo п. $sideText в $currentRow-м р.",
                )
            )
            remaining -= bo
            currentRow += 2
        }

        if (remaining <= 0) return steps

        val cycles = max(1, totalRows / 2)
        // Sample elliptic curve across cycles so total decrements == remaining
        val weights = DoubleArray(cycles) { idx ->
            val t0 = idx.toDouble() / cycles
            val t1 = (idx + 1).toDouble() / cycles
            when (curveType) {
                CurveProfile.ARMHOLE_CONCAVE, CurveProfile.NECKLINE_ROUND, CurveProfile.SLEEVE_CAP_BOTTOM -> {
                    // Steep at start, gentle at end: quarter-circle derivative
                    (1.0 - cos(t1 * PI / 2.0)) - (1.0 - cos(t0 * PI / 2.0))
                }
                CurveProfile.SLEEVE_CAP_TOP -> {
                    // Gentle at start, steep at top
                    sin(t1 * PI / 2.0) - sin(t0 * PI / 2.0)
                }
            }
        }
        // Invert weights for concave/neckline so index 0 is steepest
        if (curveType != CurveProfile.SLEEVE_CAP_TOP) {
            weights.reverse()
        }

        val weightSum = weights.sum().coerceAtLeast(1e-6)
        val rawCounts = IntArray(cycles) { i ->
            ((weights[i] / weightSum) * remaining).toInt()
        }
        var diff = remaining - rawCounts.sum()
        var cursor = 0
        while (diff > 0) {
            rawCounts[cursor % cycles] += 1
            diff--
            cursor++
        }

        // Convert rawCounts into grouped ShapingSteps
        var idx = 0
        while (idx < rawCounts.size) {
            val sts = rawCounts[idx]
            if (sts == 0) {
                idx++
                currentRow += 2
                continue
            }
            var count = 1
            while (idx + count < rawCounts.size && rawCounts[idx + count] == sts) {
                count++
            }
            val sRow = currentRow
            val eRow = currentRow + (count - 1) * 2
            val handDesc = if (count == 1) {
                "Убавить / закрыть $sts п. $sideText в $sRow-м р."
            } else {
                "Убавить по $sts п. $sideText в каждом 2-м р. × $count раз"
            }
            val machineDesc = if (sts >= 2) {
                "ЧВ (ПНП) / закрыть по $sts п. $sideText через 2 р. × $count раз (р. $sRow–$eRow)"
            } else {
                "Убавка деккером по 1 п. $sideText через 2 р. × $count раз (р. $sRow–$eRow)"
            }
            steps.add(
                ShapingStep(
                    startRow = sRow,
                    endRow = eRow,
                    everyNRows = 2,
                    repeatCount = count,
                    stitchesPerAction = sts,
                    isIncrease = false,
                    bothSides = bothSides,
                    handText = handDesc,
                    machineText = machineDesc,
                )
            )
            currentRow += count * 2
            idx += count
        }

        return steps
    }

    /**
     * Distributes shoulder stitches into short-row / stepped bind-off groups across [slopeRows].
     */
    fun distributeShoulderSlope(
        shoulderStitches: Int,
        slopeRows: Int,
        startRow: Int,
    ): List<ShapingStep> {
        if (shoulderStitches <= 0) return emptyList()
        val turns = max(1, min(shoulderStitches, max(2, slopeRows / 2)))
        val base = shoulderStitches / turns
        val rem = shoulderStitches % turns
        val groups = IntArray(turns) { i -> base + if (i < rem) 1 else 0 }

        val groupSummary = groups.joinToString(" – ")
        val endRow = startRow + turns * 2 - 2
        return listOf(
            ShapingStep(
                startRow = startRow,
                endRow = endRow,
                everyNRows = 2,
                repeatCount = turns,
                stitchesPerAction = base,
                isIncrease = false,
                bothSides = true,
                handText = "Скос плеча укороченными рядами (или ступенчатое закрытие): по группам [$groupSummary] п. в каждом 2-м р. (с $startRow-го по $endRow-й р.)",
                machineText = "Скос плеча ЧВ (ПНП с обвитием): выдвигать от края к горловине [$groupSummary] игл в каждом 2-м р., затем сглаживающий ряд и закрытие.",
            )
        )
    }
}
