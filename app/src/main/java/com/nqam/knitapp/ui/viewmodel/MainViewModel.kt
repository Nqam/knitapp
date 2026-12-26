package com.nqam.knitapp.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.data.GitHubUpdateManager
import com.nqam.knitapp.data.ProjectFileCodec
import com.nqam.knitapp.data.ProjectRepository
import com.nqam.knitapp.data.ReleaseInfo
import com.nqam.knitapp.data.SettingsRepository
import com.nqam.knitapp.data.UpdateCheckResult
import com.nqam.knitapp.data.UpdateInstallBus
import com.nqam.knitapp.domain.engine.PatternCalculator
import com.nqam.knitapp.domain.engine.PieceSplitter
import com.nqam.knitapp.domain.engine.SizePresets
import com.nqam.knitapp.domain.model.BodyMeasurements
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.Gauge
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.TrashedProject
import com.nqam.knitapp.pdf.PatternPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val progress: Float, val bytesRead: Long, val totalBytes: Long) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

sealed interface PdfUiState {
    data object Idle : PdfUiState
    data object Generating : PdfUiState
    data class Ready(val file: File, val uri: Uri) : PdfUiState
    data object SavedToUserLocation : PdfUiState
    data class Error(val message: String) : PdfUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val projectRepo = ProjectRepository(application)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val projects: StateFlow<List<SweaterProject>> = projectRepo.projects
    val trashedProjects: StateFlow<List<TrashedProject>> = projectRepo.trashedProjects

    private val _activeProject = MutableStateFlow(
        SweaterProject(
            id = "loading",
            name = "Классический свитер",
            sizePreset = SizePreset.CUSTOM,
            measurements = SizePresets.measurementsFor(SizePreset.M),
        )
    )
    val activeProject: StateFlow<SweaterProject> = _activeProject.asStateFlow()

    val calculatedPattern: StateFlow<CalculatedPattern> = _activeProject
        .map { PatternCalculator.calculate(it) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            PatternCalculator.calculate(_activeProject.value),
        )

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _showStartupUpdateDialog = MutableStateFlow(false)
    val showStartupUpdateDialog: StateFlow<Boolean> = _showStartupUpdateDialog.asStateFlow()

    private val _pdfState = MutableStateFlow<PdfUiState>(PdfUiState.Idle)
    val pdfState: StateFlow<PdfUiState> = _pdfState.asStateFlow()

    private val _selectedDrawingUnit = MutableStateFlow(DrawingUnitMode.BOTH)
    val selectedDrawingUnit: StateFlow<DrawingUnitMode> = _selectedDrawingUnit.asStateFlow()

    private val _projectFileMessage = MutableStateFlow<String?>(null)
    val projectFileMessage: StateFlow<String?> = _projectFileMessage.asStateFlow()

    val installStatusMessage: StateFlow<String?> = UpdateInstallBus.statusMessage

    init {
        viewModelScope.launch {
            val loaded = projectRepo.load()
            if (loaded.isNotEmpty()) {
                _activeProject.value = loaded.first()
            }
            val currentSettings = settingsRepo.settingsFlow.first()
            _selectedDrawingUnit.value = currentSettings.defaultDrawingUnit
            if (currentSettings.autoCheckUpdatesOnStartup) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val prevUnit = settings.value.defaultDrawingUnit
        viewModelScope.launch {
            settingsRepo.update(transform)
            val s = settingsRepo.settingsFlow.first()
            if (s.defaultDrawingUnit != prevUnit) {
                _selectedDrawingUnit.value = s.defaultDrawingUnit
            }
        }
    }

    fun setDrawingUnit(mode: DrawingUnitMode) {
        _selectedDrawingUnit.value = mode
    }

    fun updateActiveProject(transform: (SweaterProject) -> SweaterProject) {
        val next = transform(_activeProject.value).copy(updatedAtMillis = System.currentTimeMillis())
        _activeProject.value = next
        viewModelScope.launch {
            projectRepo.saveProject(next)
        }
    }

    fun applySizePreset(preset: SizePreset) {
        if (preset == SizePreset.CUSTOM) {
            updateActiveProject { it.copy(sizePreset = preset) }
        } else {
            val meas = SizePresets.measurementsFor(preset, _activeProject.value.gender)
            updateActiveProject { it.copy(sizePreset = preset, measurements = meas) }
        }
    }

    fun setGender(gender: GarmentGender) {
        updateActiveProject { proj ->
            val updatedMeas = if (proj.sizePreset == SizePreset.CUSTOM) {
                proj.measurements
            } else {
                SizePresets.measurementsFor(proj.sizePreset, gender)
            }
            proj.copy(gender = gender, measurements = updatedMeas)
        }
    }

    fun setConstruction(type: ConstructionType) {
        updateActiveProject { it.copy(construction = type) }
    }

    fun setNeckline(type: NecklineType) {
        updateActiveProject { it.copy(neckline = type) }
    }

    fun setKnittingMode(mode: KnittingMode) {
        updateActiveProject { it.copy(knittingMode = mode) }
    }

    fun setMachineVerticalSplitColumn(column: Int?) {
        updateActiveProject { it.copy(machineVerticalSplitColumn = column) }
    }

    fun addSplitLine(pieceId: String, maxStitches: Int) {
        updateActiveProject { proj ->
            val current = proj.pieceSplitLines[pieceId].orEmpty()
            val newCut = PieceSplitter.suggestNewCutColumn(current, maxStitches)
            val next = PieceSplitter.sanitizeCuts(current + newCut, maxStitches)
            proj.copy(pieceSplitLines = proj.pieceSplitLines + (pieceId to next))
        }
    }

    fun updateSplitLine(pieceId: String, cutIndex: Int, newStitch: Int, maxStitches: Int) {
        updateActiveProject { proj ->
            val current = PieceSplitter.sanitizeCuts(
                proj.pieceSplitLines[pieceId].orEmpty(),
                maxStitches,
            ).toMutableList()
            if (cutIndex !in current.indices) return@updateActiveProject proj
            val minAllowed = if (cutIndex > 0) current[cutIndex - 1] + 2 else 1
            val maxAllowed = if (cutIndex < current.lastIndex) current[cutIndex + 1] - 2 else (maxStitches - 1)
            val clamped = newStitch.coerceIn(minAllowed, maxAllowed.coerceAtLeast(minAllowed))
            current[cutIndex] = clamped
            proj.copy(pieceSplitLines = proj.pieceSplitLines + (pieceId to current))
        }
    }

    fun removeSplitLine(pieceId: String, cutIndex: Int) {
        updateActiveProject { proj ->
            val current = proj.pieceSplitLines[pieceId].orEmpty().toMutableList()
            if (cutIndex !in current.indices) return@updateActiveProject proj
            current.removeAt(cutIndex)
            val nextMap = if (current.isEmpty()) {
                proj.pieceSplitLines - pieceId
            } else {
                proj.pieceSplitLines + (pieceId to current)
            }
            proj.copy(pieceSplitLines = nextMap)
        }
    }

    fun clearSplitLines(pieceId: String) {
        updateActiveProject { proj ->
            proj.copy(pieceSplitLines = proj.pieceSplitLines - pieceId)
        }
    }

    fun updateGauge(gauge: Gauge) {
        updateActiveProject { it.copy(gauge = gauge) }
    }

    fun updateMeasurements(measurements: BodyMeasurements) {
        updateActiveProject { it.copy(sizePreset = SizePreset.CUSTOM, measurements = measurements) }
    }

    fun updateTrackerRow(pieceId: String, row: Int) {
        updateActiveProject { proj ->
            val clamped = row.coerceAtLeast(1)
            val map = proj.trackerRows.toMutableMap().apply { put(pieceId, clamped) }
            proj.copy(trackerRows = map)
        }
    }

    fun selectProject(project: SweaterProject) {
        _activeProject.value = project
    }

    fun createNewProject() {
        viewModelScope.launch {
            val created = projectRepo.createNewProject(settings.value.defaultKnittingMode)
            _activeProject.value = created
        }
    }

    fun duplicateProject(project: SweaterProject) {
        viewModelScope.launch {
            val dup = projectRepo.duplicateProject(project)
            _activeProject.value = dup
        }
    }

    fun deleteProject(project: SweaterProject) {
        viewModelScope.launch {
            projectRepo.moveToTrash(project.id)
            val list = projectRepo.projects.value
            if (_activeProject.value.id == project.id && list.isNotEmpty()) {
                _activeProject.value = list.first()
            }
            _projectFileMessage.value = "Проект «${project.name}» перемещён в корзину на 30 дней"
        }
    }

    fun restoreProject(projectId: String) {
        viewModelScope.launch {
            val restored = projectRepo.restoreFromTrash(projectId)
            if (restored != null) {
                _activeProject.value = restored
                _projectFileMessage.value = "Проект «${restored.name}» восстановлен"
            }
        }
    }

    fun permanentlyDeleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepo.permanentlyDeleteFromTrash(projectId)
            _projectFileMessage.value = "Проект удалён навсегда"
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            projectRepo.emptyTrash()
            _projectFileMessage.value = "Корзина очищена"
        }
    }

    fun exportPdf() {
        viewModelScope.launch {
            _pdfState.value = PdfUiState.Generating
            runCatching {
                val ctx = getApplication<Application>()
                val pattern = calculatedPattern.value
                val file = withContext(Dispatchers.IO) {
                    PatternPdfGenerator.generateToCacheFile(ctx, pattern)
                }
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                _pdfState.value = PdfUiState.Ready(file, uri)
            }.onFailure { err ->
                _pdfState.value = PdfUiState.Error(err.localizedMessage ?: "Ошибка создания PDF")
            }
        }
    }

    fun openPdf(uri: Uri) {
        val ctx = getApplication<Application>()
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(viewIntent) }.onFailure {
            sharePdf(uri)
        }
    }

    fun sharePdf(uri: Uri) {
        val ctx = getApplication<Application>()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Поделиться выкройкой (PDF)")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }

    fun savePdfToUserUri(destUri: Uri) {
        viewModelScope.launch {
            _pdfState.value = PdfUiState.Generating
            runCatching {
                val ctx = getApplication<Application>()
                val pattern = calculatedPattern.value
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(destUri)?.use { out ->
                        PatternPdfGenerator.generateToStream(pattern, out)
                    } ?: error("Не удалось открыть файл для записи")
                }
                _pdfState.value = PdfUiState.SavedToUserLocation
            }.onFailure { err ->
                _pdfState.value = PdfUiState.Error(err.localizedMessage ?: "Ошибка сохранения PDF")
            }
        }
    }

    fun clearPdfState() {
        _pdfState.value = PdfUiState.Idle
    }

    fun clearProjectFileMessage() {
        _projectFileMessage.value = null
    }

    fun exportProjectToUri(project: SweaterProject, destUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val ctx = getApplication<Application>()
                val encoded = ProjectFileCodec.encodeProject(project)
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(destUri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                        writer.write(encoded)
                    } ?: error("Не удалось открыть файл для записи")
                }
                _projectFileMessage.value = "Проект «${project.name}» сохранен в файл"
            }.onFailure { err ->
                _projectFileMessage.value = err.localizedMessage ?: "Ошибка сохранения файла проекта"
            }
        }
    }

    fun importProjectFromUri(srcUri: Uri, onImported: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                val ctx = getApplication<Application>()
                val raw = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(srcUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Не удалось прочитать выбранный файл")
                }
                val decoded = ProjectFileCodec.decodeProject(raw)
                val saved = projectRepo.importProject(decoded)
                _activeProject.value = saved
                _projectFileMessage.value = "Проект «${saved.name}» открыт"
                onImported()
            }.onFailure { err ->
                _projectFileMessage.value = err.localizedMessage ?: "Ошибка открытия файла проекта"
            }
        }
    }

    fun dismissStartupUpdateDialog() {
        _showStartupUpdateDialog.value = false
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            _updateState.value = UpdateUiState.Checking
            val result = GitHubUpdateManager.checkForUpdate()
            settingsRepo.update { it.copy(lastUpdateCheckMillis = System.currentTimeMillis()) }
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateState.value = UpdateUiState.UpdateAvailable(result.release)
                    if (silent) {
                        _showStartupUpdateDialog.value = true
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateState.value = if (silent) UpdateUiState.Idle else UpdateUiState.UpToDate(result.currentVersion)
                }
                is UpdateCheckResult.Error -> {
                    _updateState.value = if (silent) UpdateUiState.Idle else UpdateUiState.Error(result.message)
                }
            }
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _updateState.value = UpdateUiState.Error("В релизе ${release.tagName} не найден APK-файл.")
            return
        }
        viewModelScope.launch {
            runCatching {
                val ctx = getApplication<Application>()
                GitHubUpdateManager.downloadApk(ctx, url, release.tagName).collect { progress ->
                    val file = progress.file
                    if (file == null) {
                        _updateState.value = UpdateUiState.Downloading(
                            release = release,
                            progress = progress.fraction,
                            bytesRead = progress.bytesRead,
                            totalBytes = progress.totalBytes,
                        )
                    } else {
                        _updateState.value = UpdateUiState.ReadyToInstall(release, file)
                        installDownloadedApk(file)
                    }
                }
            }.onFailure { err ->
                _updateState.value = UpdateUiState.Error(err.localizedMessage ?: "Ошибка загрузки обновления")
            }
        }
    }

    fun installDownloadedApk(file: File) {
        val ctx = getApplication<Application>()
        if (!GitHubUpdateManager.canInstallPackages(ctx)) {
            GitHubUpdateManager.openInstallPermissionSettings(ctx)
            return
        }
        val compatError = GitHubUpdateManager.verifyApkCompatible(ctx, file)
        if (compatError != null) {
            _updateState.value = UpdateUiState.Error(compatError)
            return
        }
        UpdateInstallBus.emit(null)
        runCatching {
            GitHubUpdateManager.installApkViaSession(ctx, file)
        }.onFailure {
            runCatching {
                GitHubUpdateManager.launchApkInstaller(ctx, file)
            }.onFailure { err ->
                _updateState.value = UpdateUiState.Error(err.localizedMessage ?: "Ошибка запуска установщика APK")
            }
        }
    }
}
