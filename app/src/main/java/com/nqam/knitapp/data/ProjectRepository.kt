package com.nqam.knitapp.data

import android.content.Context
import com.nqam.knitapp.domain.engine.SizePresets
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.TrashedProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.ceil

object ProjectTrashPolicy {
    const val RETENTION_DAYS = 30
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    const val RETENTION_MILLIS = RETENTION_DAYS * DAY_MILLIS

    fun purgeExpired(
        items: List<TrashedProject>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<TrashedProject> = items.filter { item ->
        nowMillis - item.deletedAtMillis < RETENTION_MILLIS
    }

    fun daysRemaining(
        deletedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val remainingMillis = (deletedAtMillis + RETENTION_MILLIS) - nowMillis
        if (remainingMillis <= 0L) return 0
        return ceil(remainingMillis.toDouble() / DAY_MILLIS.toDouble())
            .toInt()
            .coerceIn(1, RETENTION_DAYS)
    }
}

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val file: File
        get() = File(context.filesDir, "projects.json")

    private val trashFile: File
        get() = File(context.filesDir, "projects_trash.json")

    private val _projects = MutableStateFlow<List<SweaterProject>>(emptyList())
    val projects: StateFlow<List<SweaterProject>> = _projects.asStateFlow()

    private val _trashedProjects = MutableStateFlow<List<TrashedProject>>(emptyList())
    val trashedProjects: StateFlow<List<TrashedProject>> = _trashedProjects.asStateFlow()

    suspend fun load(): List<SweaterProject> = withContext(Dispatchers.IO) {
        val rawTrash = if (trashFile.exists()) {
            runCatching {
                json.decodeFromString<List<TrashedProject>>(trashFile.readText())
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val activeTrash = ProjectTrashPolicy.purgeExpired(rawTrash)
        _trashedProjects.value = activeTrash
        if (activeTrash.size != rawTrash.size || (trashFile.exists() && activeTrash.isEmpty() && rawTrash.isNotEmpty())) {
            persistTrash(activeTrash)
        }

        val finalList = if (file.exists()) {
            runCatching {
                json.decodeFromString<List<SweaterProject>>(file.readText())
            }.getOrNull().orEmpty()
        } else {
            seedProjects().also { persist(it) }
        }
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
            sizePreset = SizePreset.CUSTOM,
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

    suspend fun moveToTrash(id: String): SweaterProject? = withContext(Dispatchers.IO) {
        val target = _projects.value.firstOrNull { it.id == id } ?: return@withContext null
        val updatedProjects = _projects.value.filterNot { it.id == id }
        val now = System.currentTimeMillis()
        val updatedTrash = listOf(TrashedProject(project = target, deletedAtMillis = now)) +
            ProjectTrashPolicy.purgeExpired(_trashedProjects.value, now)
                .filterNot { it.project.id == id }
        _projects.value = updatedProjects
        _trashedProjects.value = updatedTrash
        persist(updatedProjects)
        persistTrash(updatedTrash)
        target
    }

    suspend fun restoreFromTrash(id: String): SweaterProject? = withContext(Dispatchers.IO) {
        val entry = _trashedProjects.value.firstOrNull { it.project.id == id } ?: return@withContext null
        val restored = entry.project.copy(updatedAtMillis = System.currentTimeMillis())
        val updatedTrash = _trashedProjects.value.filterNot { it.project.id == id }
        val updatedProjects = (listOf(restored) + _projects.value.filterNot { it.id == id })
            .sortedByDescending { it.updatedAtMillis }
        _trashedProjects.value = updatedTrash
        _projects.value = updatedProjects
        persistTrash(updatedTrash)
        persist(updatedProjects)
        restored
    }

    suspend fun permanentlyDeleteFromTrash(id: String) = withContext(Dispatchers.IO) {
        val updatedTrash = _trashedProjects.value.filterNot { it.project.id == id }
        _trashedProjects.value = updatedTrash
        persistTrash(updatedTrash)
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        _trashedProjects.value = emptyList()
        persistTrash(emptyList())
    }

    suspend fun deleteProject(id: String) {
        moveToTrash(id)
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

    private fun persistTrash(list: List<TrashedProject>) {
        runCatching {
            trashFile.writeText(json.encodeToString(list))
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
