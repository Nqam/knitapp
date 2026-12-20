package com.nqam.knitapp.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShapingAlgorithmsTest {

    @Test
    fun `roundToEven returns positive even numbers`() {
        assertEquals(2, ShapingAlgorithms.roundToEven(0.4))
        assertEquals(22, ShapingAlgorithms.roundToEven(21.2))
        assertEquals(22, ShapingAlgorithms.roundToEven(21.9))
        assertEquals(24, ShapingAlgorithms.roundToEven(23.6))
    }

    @Test
    fun `formatNeedleRange centers zero correctly`() {
        assertEquals("Л57 — 0 — П57", ShapingAlgorithms.formatNeedleRange(114))
        assertEquals("Л58 — 0 — П57", ShapingAlgorithms.formatNeedleRange(115))
    }

    @Test
    fun `distributeEvenShaping conserves exact stitch count`() {
        for (target in listOf(1, 5, 12, 19, 34)) {
            val steps = ShapingAlgorithms.distributeEvenShaping(
                totalStitchesOneSide = target,
                totalRows = 80,
                startRow = 12,
                isIncrease = true,
                bothSides = true,
            )
            val total = steps.sumOf { it.repeatCount * it.stitchesPerAction }
            assertEquals("Failed for target=$target", target, total)
            assertTrue(steps.all { it.startRow >= 12 })
        }
    }

    @Test
    fun `distributeCurvedShaping conserves exact stitch count`() {
        for (target in listOf(4, 10, 18, 25)) {
            val steps = ShapingAlgorithms.distributeCurvedShaping(
                totalStitchesOneSide = target,
                totalRows = 24,
                startRow = 100,
                curveType = CurveProfile.ARMHOLE_CONCAVE,
                startBindOffStitches = 4,
            )
            val total = steps.sumOf { it.repeatCount * it.stitchesPerAction }
            assertEquals("Failed curved for target=$target", target, total)
        }
    }

    @Test
    fun `distributeShoulderSlope produces valid steps`() {
        val steps = ShapingAlgorithms.distributeShoulderSlope(
            shoulderStitches = 28,
            slopeRows = 10,
            startRow = 170,
        )
        assertEquals(1, steps.size)
        assertTrue(steps.first().handText.contains("28") || steps.first().repeatCount == 5)
    }
}
