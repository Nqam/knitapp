package com.nqam.knitapp.data

import com.nqam.knitapp.domain.engine.SizePresets
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectFileCodecTest {

    @Test
    fun `encode and decode project round-trip preserves all fields`() {
        val original = SweaterProject(
            id = "proj-1",
            name = "Зимний свитер с косами",
            notes = "Пряжа меринос, спицы 4.5",
            construction = ConstructionType.RAGLAN,
            neckline = NecklineType.TURTLENECK,
            knittingMode = KnittingMode.BOTH,
            sizePreset = SizePreset.L,
            gauge = Gauge(stitchesPerCm = 2.1, rowsPerCm = 2.9),
            measurements = SizePresets.measurementsFor(SizePreset.L).copy(sleeveEaseCm = 6.5),
            trackerRows = mapOf("back" to 42, "sleeve" to 18),
        )

        val json = ProjectFileCodec.encodeProject(original)
        val decoded = ProjectFileCodec.decodeProject(json)

        assertEquals(original.name, decoded.name)
        assertEquals(original.notes, decoded.notes)
        assertEquals(original.construction, decoded.construction)
        assertEquals(original.neckline, decoded.neckline)
        assertEquals(6.5, decoded.measurements.sleeveEaseCm, 0.001)
        assertEquals(42, decoded.trackerRows["back"])
        assertEquals(18, decoded.trackerRows["sleeve"])
        assertTrue(ProjectFileCodec.suggestedFileName(original).endsWith(".knitapp.json"))
    }

    @Test
    fun `decode supports legacy raw project json without sleeveEaseCm`() {
        val legacyJson = """
            {
              "id": "legacy-1",
              "name": "Старый проект",
              "gauge": { "stitchesPerCm": 2.0, "rowsPerCm": 3.0 },
              "measurements": { "chestCircumferenceCm": 96.0 }
            }
        """.trimIndent()

        val decoded = ProjectFileCodec.decodeProject(legacyJson)
        assertEquals("Старый проект", decoded.name)
        assertEquals(5.0, decoded.measurements.sleeveEaseCm, 0.001)
    }
}
