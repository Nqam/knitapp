package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternCalculatorTest {

    @Test
    fun `all 15 construction and neckline combinations calculate cleanly`() {
        val baseMeas = SizePresets.measurementsFor(SizePreset.M)
        for (construction in ConstructionType.entries) {
            for (neckline in NecklineType.entries) {
                val project = SweaterProject(
                    id = "test-${construction.name}-${neckline.name}",
                    name = "Test Sweater",
                    construction = construction,
                    neckline = neckline,
                    knittingMode = KnittingMode.BOTH,
                    gauge = Gauge(2.2, 3.0),
                    measurements = baseMeas,
                )
                val result = PatternCalculator.calculate(project)
                val expectedPieces = if (neckline == NecklineType.TURTLENECK) 4 else 3
                assertEquals(
                    "Unexpected piece count for $construction / $neckline",
                    expectedPieces,
                    result.pieces.size,
                )
                assertTrue(result.formulas.isNotEmpty())
                for (piece in result.pieces) {
                    assertTrue(piece.castOnStitches > 0)
                    assertTrue(piece.totalRows > 0)
                    assertTrue(piece.contourPoints.size >= 4)
                    assertTrue(piece.rowTable.isNotEmpty())
                    assertTrue(piece.checkpoints.isNotEmpty())
                }
                if (construction == ConstructionType.SET_IN) {
                    assertNotNull(result.armholePerimeterCm)
                    assertNotNull(result.sleeveCapPerimeterCm)
                }
            }
        }
    }

    @Test
    fun `validation warns on overly wide neckline`() {
        val meas = SizePresets.measurementsFor(SizePreset.M).copy(neckWidthCm = 42.0)
        val project = SweaterProject(
            id = "warn-test",
            name = "Wide Neck",
            measurements = meas,
        )
        val result = PatternCalculator.calculate(project)
        assertTrue(result.warnings.any { it.title.contains("горловин", ignoreCase = true) })
    }
}
