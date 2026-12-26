package com.nqam.knitapp.domain.engine

import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.WarningSeverity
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

    @Test
    fun `deep v-neck starting below armhole has matching contour and row table`() {
        val meas = SizePresets.measurementsFor(SizePreset.M).copy(
            armholeDepthCm = 20.0,
            frontNeckDepthCm = 26.0,
        )
        val project = SweaterProject(
            id = "deep-v",
            name = "Deep V",
            construction = ConstructionType.SET_IN,
            neckline = NecklineType.V_NECK,
            measurements = meas,
        )
        val result = PatternCalculator.calculate(project)
        val front = result.pieces.first { it.id == "front" }
        val armholeStart = front.checkpoints.first { it.label == "Начало проймы" }
        val neckStart = front.checkpoints.first { it.label == "Начало горловины" }
        assertTrue(
            "Deep V-neck (${neckStart.rowNumber}) should start below armhole (${armholeStart.rowNumber})",
            neckStart.rowNumber < armholeStart.rowNumber,
        )
        assertTrue(neckStart.heightCm < armholeStart.heightCm)
    }

    @Test
    fun `raglan stitches decrease monotonically without double-subtracting neckline`() {
        val meas = SizePresets.measurementsFor(SizePreset.M)
        val project = SweaterProject(
            id = "raglan-mono",
            name = "Raglan Test",
            construction = ConstructionType.RAGLAN,
            neckline = NecklineType.ROUND,
            measurements = meas,
        )
        val result = PatternCalculator.calculate(project)
        val back = result.pieces.first { it.id == "back" }
        val topCheckpoint = back.checkpoints.first { it.label == "Верх плеча" }
        assertEquals(0, topCheckpoint.stitches)
        val afterHemRows = back.rowTable.filter { it.rowNumber >= 20 }
        for (i in 1 until afterHemRows.size) {
            assertTrue(
                "Row ${afterHemRows[i].rowNumber} (${afterHemRows[i].totalStitches}) > prev (${afterHemRows[i - 1].totalStitches})",
                afterHemRows[i].totalStitches <= afterHemRows[i - 1].totalStitches,
            )
        }
    }

    @Test
    fun `negative ease is preserved and emits info warning`() {
        val meas = SizePresets.measurementsFor(SizePreset.M).copy(easeCm = -4.0)
        val project = SweaterProject(
            id = "neg-ease",
            name = "Fitted Sweater",
            measurements = meas,
        )
        val result = PatternCalculator.calculate(project)
        assertTrue(result.warnings.any { it.title.contains("Отрицательная", ignoreCase = true) })
        val back = result.pieces.first { it.id == "back" }
        val chestCheckpoint = back.checkpoints.first { it.label == "Начало проймы" }
        assertTrue(chestCheckpoint.widthCm < 48.0)
    }

    @Test
    fun `sleeve ease increases upper sleeve width and populates highlights`() {
        val tightMeas = SizePresets.measurementsFor(SizePreset.M).copy(sleeveEaseCm = 0.0)
        val looseMeas = SizePresets.measurementsFor(SizePreset.M).copy(sleeveEaseCm = 8.0)
        val tightRes = PatternCalculator.calculate(SweaterProject(id = "t", name = "T", measurements = tightMeas))
        val looseRes = PatternCalculator.calculate(SweaterProject(id = "l", name = "L", measurements = looseMeas))

        val tightSleeve = tightRes.pieces.first { it.id == "sleeve" }
        val looseSleeve = looseRes.pieces.first { it.id == "sleeve" }
        assertTrue(looseSleeve.maxStitches > tightSleeve.maxStitches)
        assertTrue(looseSleeve.maxWidthCm > tightSleeve.maxWidthCm)
        assertTrue(looseRes.formulas.any { it.title.contains("свобода облегания", ignoreCase = true) })

        val front = looseRes.pieces.first { it.id == "front" }
        assertTrue(front.highlightTargets.containsKey(MeasurementField.CHEST_WIDTH))
        assertTrue(front.highlightTargets.containsKey(MeasurementField.FRONT_NECK_DEPTH))
        assertTrue(looseSleeve.highlightTargets.containsKey(MeasurementField.UPPER_ARM_WIDTH))
    }

    @Test
    fun `armhole depth excludes shoulder slope and all parts have full dimensions`() {
        val meas = SizePresets.measurementsFor(SizePreset.M)
        val res = PatternCalculator.calculate(
            SweaterProject(
                id = "dim-audit",
                name = "Dim Audit",
                construction = ConstructionType.SET_IN,
                neckline = NecklineType.ROUND,
                measurements = meas,
            )
        )
        val back = res.pieces.first { it.id == "back" }
        val front = res.pieces.first { it.id == "front" }
        val sleeve = res.pieces.first { it.id == "sleeve" }

        assertTrue("Expected >= 10 annotations on Back, got ${back.annotations.size}", back.annotations.size >= 10)
        assertTrue("Expected >= 10 annotations on Front, got ${front.annotations.size}", front.annotations.size >= 10)
        assertTrue("Expected >= 6 annotations on Sleeve, got ${sleeve.annotations.size}", sleeve.annotations.size >= 6)

        val armholeAnn = back.annotations.first { it.field == MeasurementField.ARMHOLE_DEPTH }
        val slopeAnn = back.annotations.first { it.field == MeasurementField.SHOULDER_SLOPE }
        assertEquals(armholeAnn.end.yCm, slopeAnn.start.yCm, 0.01)
        assertTrue(armholeAnn.end.yCm < back.maxHeightCm - 1.0)
    }

    @Test
    fun `smart fit warnings include recommendations and affected fields`() {
        val badMeas = SizePresets.measurementsFor(SizePreset.M).copy(
            shoulderWidthCm = 20.0,
            backNeckDepthCm = 12.0,
            frontNeckDepthCm = 6.0,
            wristCircumferenceCm = 36.0,
        )
        val res = PatternCalculator.calculate(
            SweaterProject(
                id = "bad-fit",
                name = "Bad Fit",
                construction = ConstructionType.SET_IN,
                gauge = Gauge(stitchesPerCm = 22.0, rowsPerCm = 30.0),
                measurements = badMeas,
            )
        )
        assertTrue(res.warnings.any { MeasurementField.GAUGE in it.affectedFields && it.recommendation.isNotBlank() })
        assertTrue(res.warnings.any { MeasurementField.SHOULDER_WIDTH in it.affectedFields && it.recommendation.isNotBlank() })
        assertTrue(res.warnings.any { MeasurementField.BACK_NECK_DEPTH in it.affectedFields && it.recommendation.isNotBlank() })
        assertTrue(res.warnings.any { MeasurementField.WRIST_WIDTH in it.affectedFields && it.recommendation.isNotBlank() })
    }

    @Test
    fun `exact stitch conservation holds across all constructions and necklines`() {
        val meas = SizePresets.measurementsFor(SizePreset.M)
        for (c in ConstructionType.entries) {
            for (n in NecklineType.entries) {
                val res = PatternCalculator.calculate(
                    SweaterProject(
                        id = "cons-${c.name}-${n.name}",
                        name = "Cons",
                        construction = c,
                        neckline = n,
                        measurements = meas,
                    )
                )
                val back = res.pieces.first { it.id == "back" }
                val chestAnn = back.annotations.first { it.field == MeasurementField.CHEST_WIDTH }
                val neckAnn = back.annotations.first { it.field == MeasurementField.NECK_WIDTH }
                val chestSts = chestAnn.labelStitchesOrRows.removeSuffix(" п.").toInt()
                val neckSts = neckAnn.labelStitchesOrRows.removeSuffix(" п.").toInt()
                if (c != ConstructionType.RAGLAN) {
                    val shoulderAnn = back.annotations.first { it.field == MeasurementField.SHOULDER_WIDTH }
                    val shouldersTotalAnn = back.annotations.first { it.prefix == "Плечи" }
                    val shoulderSts = shoulderAnn.labelStitchesOrRows.removeSuffix(" п.").toInt()
                    val shouldersTotalSts = shouldersTotalAnn.labelStitchesOrRows.removeSuffix(" п.").toInt()
                    assertEquals("Total shoulders != 2*shoulder + neck for $c/$n", neckSts + 2 * shoulderSts, shouldersTotalSts)
                    if (c == ConstructionType.DROP_SHOULDER) {
                        assertEquals("Drop-shoulder width conservation failed", chestSts, shouldersTotalSts)
                    } else {
                        assertTrue("Set-in shoulders must leave positive armhole indent", shouldersTotalSts < chestSts)
                    }
                }
            }
        }
    }

    @Test
    fun `waist shaping updates contour and drop-shoulder checks armhole width match`() {
        val waistMeas = SizePresets.measurementsFor(SizePreset.M).copy(
            useWaistShaping = true,
            waistCircumferenceCm = 76.0,
        )
        val setInRes = PatternCalculator.calculate(
            SweaterProject(
                id = "setin-waist",
                name = "SetIn Waist",
                construction = ConstructionType.SET_IN,
                measurements = waistMeas,
            )
        )
        val back = setInRes.pieces.first { it.id == "back" }
        assertTrue(back.annotations.any { it.field == MeasurementField.WAIST_WIDTH })

        val dropMeas = SizePresets.measurementsFor(SizePreset.M).copy(
            armholeDepthCm = 14.0,
            sleeveEaseCm = 10.0,
        )
        val dropRes = PatternCalculator.calculate(
            SweaterProject(
                id = "drop-arm",
                name = "Drop Arm",
                construction = ConstructionType.DROP_SHOULDER,
                measurements = dropMeas,
            )
        )
        assertTrue(dropRes.warnings.any { MeasurementField.UPPER_ARM_WIDTH in it.affectedFields && MeasurementField.ARMHOLE_DEPTH in it.affectedFields })
    }

    @Test
    fun `all 240 combinations of sizes 42 to 60 across male and female constructions and necklines produce zero warnings`() {
        val standardSizes = SizePreset.entries.filter { it != SizePreset.CUSTOM }
        assertEquals(8, standardSizes.size)
        assertTrue(standardSizes.any { it == SizePreset.XXXL && it.euSize == "58" })
        assertTrue(standardSizes.any { it == SizePreset.XXXXL && it.euSize == "60" })

        var totalCombinations = 0
        for (size in standardSizes) {
            for (gender in GarmentGender.entries) {
                val meas = SizePresets.measurementsFor(size, gender)
                for (construction in ConstructionType.entries) {
                    for (neckline in NecklineType.entries) {
                        totalCombinations++
                        val res = PatternCalculator.calculate(
                            SweaterProject(
                                id = "${gender.name}-${size.name}-${construction.name}-${neckline.name}",
                                name = "${gender.titleRu} ${size.euSize}",
                                gender = gender,
                                sizePreset = size,
                                construction = construction,
                                neckline = neckline,
                                measurements = meas,
                            )
                        )
                        assertTrue(
                            "Unexpected warning for ${gender.name} ${size.euSize} $construction/$neckline: ${res.warnings.map { it.title + ": " + it.message }}",
                            res.warnings.isEmpty(),
                        )
                        assertTrue(res.pieces.all { it.castOnStitches > 0 && it.totalRows > 0 })
                    }
                }
            }
        }
        assertEquals(240, totalCombinations)

        for (gender in GarmentGender.entries) {
            val all = standardSizes.map { SizePresets.measurementsFor(it, gender) }
            for (i in 1 until all.size) {
                assertTrue(all[i].chestCircumferenceCm > all[i - 1].chestCircumferenceCm)
                assertTrue(all[i].waistCircumferenceCm > all[i - 1].waistCircumferenceCm)
                assertTrue(all[i].armholeDepthCm >= all[i - 1].armholeDepthCm)
                assertTrue(all[i].shoulderWidthCm > all[i - 1].shoulderWidthCm)
                assertTrue(all[i].upperArmCircumferenceCm > all[i - 1].upperArmCircumferenceCm)
            }
        }

        for (size in standardSizes) {
            val f = SizePresets.measurementsFor(size, GarmentGender.FEMALE)
            val m = SizePresets.measurementsFor(size, GarmentGender.MALE)
            assertTrue("Male length should exceed female for ${size.euSize}", m.totalLengthCm > f.totalLengthCm)
            assertTrue("Male sleeve should exceed female for ${size.euSize}", m.sleeveLengthCm > f.sleeveLengthCm)
            assertTrue("Male shoulder should exceed female for ${size.euSize}", m.shoulderWidthCm > f.shoulderWidthCm)
        }
    }

    @Test
    fun `normal real-world user measurements do not trigger false warnings`() {
        val gauges = listOf(
            Gauge(1.4, 2.0),
            Gauge(2.0, 2.8),
            Gauge(2.2, 3.0),
            Gauge(2.8, 4.0),
            Gauge(3.5, 5.0),
        )
        for (g in gauges) {
            val res = PatternCalculator.calculate(
                SweaterProject(
                    id = "gauge-${g.stitchesPerCm}",
                    name = "Gauge Test",
                    gauge = g,
                    measurements = SizePresets.measurementsFor(SizePreset.M, GarmentGender.FEMALE),
                )
            )
            assertTrue("False warning for gauge $g: ${res.warnings.map { it.title }}", res.warnings.isEmpty())
        }

        val scenarios = listOf(
            "Fitted XS Female" to SweaterProject(
                id = "fit-xs-f",
                name = "Fitted XS F",
                gender = GarmentGender.FEMALE,
                measurements = SizePresets.measurementsFor(SizePreset.XS, GarmentGender.FEMALE)
                    .copy(easeCm = 4.0, sleeveEaseCm = 3.0),
            ),
            "Fitted S Male" to SweaterProject(
                id = "fit-s-m",
                name = "Fitted S M",
                gender = GarmentGender.MALE,
                measurements = SizePresets.measurementsFor(SizePreset.S, GarmentGender.MALE)
                    .copy(easeCm = 6.0),
            ),
            "Oversize Drop-Shoulder" to SweaterProject(
                id = "oversize-drop",
                name = "Oversize Drop",
                construction = ConstructionType.DROP_SHOULDER,
                measurements = SizePresets.measurementsFor(SizePreset.M, GarmentGender.FEMALE)
                    .copy(easeCm = 20.0, hemCircumferenceCm = 94.0),
            ),
            "Cropped Female S" to SweaterProject(
                id = "cropped-s",
                name = "Cropped S",
                measurements = SizePresets.measurementsFor(SizePreset.S, GarmentGender.FEMALE)
                    .copy(totalLengthCm = 46.0),
            ),
            "Relaxed Cap Female 60" to SweaterProject(
                id = "relaxed-cap-60",
                name = "Relaxed Cap 60",
                measurements = SizePresets.measurementsFor(SizePreset.XXXXL, GarmentGender.FEMALE)
                    .copy(sleeveCapHeightCm = 14.0),
            ),
        )
        for ((label, project) in scenarios) {
            val res = PatternCalculator.calculate(project)
            assertTrue(
                "False warning for '$label': ${res.warnings.map { it.title + ": " + it.message }}",
                res.warnings.isEmpty(),
            )
        }

        // Waist shaping enabled across all 16 standard presets (SET_IN)
        for (size in SizePreset.entries.filter { it != SizePreset.CUSTOM }) {
            for (gender in GarmentGender.entries) {
                val res = PatternCalculator.calculate(
                    SweaterProject(
                        id = "waist-${gender.name}-${size.name}",
                        name = "Waist",
                        gender = gender,
                        construction = ConstructionType.SET_IN,
                        measurements = SizePresets.measurementsFor(size, gender).copy(useWaistShaping = true),
                    )
                )
                assertTrue(
                    "False warning with waist shaping for ${gender.name} ${size.euSize}: ${res.warnings.map { it.title }}",
                    res.warnings.isEmpty(),
                )
            }
        }
    }

    @Test
    fun `triggered warnings populate non-empty consequences`() {
        val badMeas = SizePresets.measurementsFor(SizePreset.M, GarmentGender.MALE).copy(
            neckWidthCm = 11.0,
            shoulderWidthCm = 22.0,
            backNeckDepthCm = 10.0,
            frontNeckDepthCm = 5.0,
            wristCircumferenceCm = 35.0,
            sleeveCapHeightCm = 7.0,
        )
        val res = PatternCalculator.calculate(
            SweaterProject(
                id = "cons-warn",
                name = "Warnings With Consequences",
                gender = GarmentGender.MALE,
                measurements = badMeas,
            )
        )
        assertTrue(res.warnings.isNotEmpty())
        assertTrue(res.warnings.all { it.consequences.isNotBlank() })
        assertTrue(res.warnings.all { it.recommendation.isNotBlank() })
    }

    @Test
    fun `custom size preset is first and default`() {
        assertEquals(SizePreset.CUSTOM, SizePreset.entries.first())
        assertEquals("Свой размер", SizePreset.CUSTOM.titleRu)
        val defaultProject = SweaterProject(id = "default-check", name = "Default Check")
        assertEquals(SizePreset.CUSTOM, defaultProject.sizePreset)
    }
}
