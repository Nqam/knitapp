package com.nqam.knitapp.data

import android.content.Context
import com.nqam.knitapp.domain.engine.SizePresets
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val file: File
        get() = File(context.filesDir, "projects.json")

    private val _projects = MutableStateFlow<List<SweaterProject>>(emptyList())
    val projects: StateFlow<List<SweaterProject>> = _projects.asStateFlow()

    suspend fun load(): List<SweaterProject> = withContext(Dispatchers.IO) {
        val loaded = if (file.exists()) {
            runCatching {
                json.decodeFromString<List<SweaterProject>>(file.readText())
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val finalList = loaded.ifEmpty { seedProjects() }.also { persist(it) }
        _projects.value = finalList
        finalList
    }

    suspend fun saveProject(project: SweaterProject) = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAtMillis = System.currentTimeMillis())
        val list = _projects.value.toMutableList()
        val idx = list.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            list[idx] = updated
        } else {
            list.add(0, updated)
        }
        val sorted = list.sortedByDescending { it.updatedAtMillis }
        _projects.value = sorted
        persist(sorted)
    }

    suspend fun createNewProject(mode: KnittingMode): SweaterProject {
        val proj = SweaterProject(
            id = UUID.randomUUID().toString(),
            name = "Новый свитер",
            construction = ConstructionType.SET_IN,
            neckline = NecklineType.ROUND,
            knittingMode = mode,
            sizePreset = SizePreset.M,
            gauge = Gauge(2.2, 3.0),
            measurements = SizePresets.measurementsFor(SizePreset.M),
        )
        saveProject(proj)
        return proj
    }

    suspend fun duplicateProject(source: SweaterProject): SweaterProject {
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} (копия)",
            updatedAtMillis = System.currentTimeMillis(),
        )
        saveProject(copy)
        return copy
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        val list = _projects.value.filterNot { it.id == id }
        val nonEmpty = list.ifEmpty { seedProjects() }
        _projects.value = nonEmpty
        persist(nonEmpty)
    }

    suspend fun importProject(project: SweaterProject): SweaterProject = withContext(Dispatchers.IO) {
        val imported = project.copy(
            id = UUID.randomUUID().toString(),
            updatedAtMillis = System.currentTimeMillis(),
        )
        saveProject(imported)
        imported
    }

    private fun persist(list: List<SweaterProject>) {
        runCatching {
            file.writeText(json.encodeToString(list))
        }
    }

    private fun seedProjects(): List<SweaterProject> {
        val now = System.currentTimeMillis()
        return listOf(
            SweaterProject(
                id = "seed-classic-m",
                name = "Классический свитер M",
                notes = "Меринос 100%, спицы 4.0 мм, резинка 2×2",
                updatedAtMillis = now,
                construction = ConstructionType.SET_IN,
                neckline = NecklineType.ROUND,
                knittingMode = KnittingMode.BOTH,
                sizePreset = SizePreset.M,
                gauge = Gauge(stitchesPerCm = 2.2, rowsPerCm = 3.0),
                measurements = SizePresets.measurementsFor(SizePreset.M),
            ),
            SweaterProject(
                id = "seed-oversize-l",
                name = "Оверсайз V-вырез L",
                notes = "Спущенное плечо, свободная посадка +14 см",
                updatedAtMillis = now - 60_000,
                construction = ConstructionType.DROP_SHOULDER,
                neckline = NecklineType.V_NECK,
                knittingMode = KnittingMode.HAND,
                sizePreset = SizePreset.L,
                gauge = Gauge(stitchesPerCm = 1.9, rowsPerCm = 2.6),
                measurements = SizePresets.measurementsFor(SizePreset.L).copy(easeCm = 14.0),
            ),
            SweaterProject(
                id = "seed-raglan-golf",
                name = "Свитер-гольф Реглан (Машина)",
                notes = "Вязальная машина 5 класса, плотность 7, кулирная гладь",
                updatedAtMillis = now - 120_000,
                construction = ConstructionType.RAGLAN,
                neckline = NecklineType.TURTLENECK,
                knittingMode = KnittingMode.MACHINE,
                sizePreset = SizePreset.M,
                gauge = Gauge(stitchesPerCm = 2.8, rowsPerCm = 4.0),
                measurements = SizePresets.measurementsFor(SizePreset.M),
            ),
        )
    }
}
