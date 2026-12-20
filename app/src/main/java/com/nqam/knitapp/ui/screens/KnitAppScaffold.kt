package com.nqam.knitapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nqam.knitapp.data.ProjectFileCodec
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import com.nqam.knitapp.ui.viewmodel.PdfUiState
import com.nqam.knitapp.ui.viewmodel.UpdateUiState

enum class AppTab(
    val titleRu: String,
    val icon: ImageVector,
) {
    PROJECTS("Проекты", Icons.Default.Folder),
    DESIGNER("Конструктор", Icons.Default.DesignServices),
    BLUEPRINT("Чертеж", Icons.Default.Architecture),
    INSTRUCTIONS("Таблицы", Icons.AutoMirrored.Filled.MenuBook),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun KnitAppScaffold(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pattern by viewModel.calculatedPattern.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val trashedProjects by viewModel.trashedProjects.collectAsStateWithLifecycle()
    val unitMode by viewModel.selectedDrawingUnit.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showStartupUpdate by viewModel.showStartupUpdateDialog.collectAsStateWithLifecycle()
    val pdfState by viewModel.pdfState.collectAsStateWithLifecycle()
    val projectFileMessage by viewModel.projectFileMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.PROJECTS) }
    var projectPendingSave by remember { mutableStateOf<SweaterProject?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            viewModel.savePdfToUserUri(uri)
        }
    }

    val saveProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val target = projectPendingSave
        projectPendingSave = null
        if (uri != null && target != null) {
            viewModel.exportProjectToUri(target, uri)
        }
    }

    val openProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importProjectFromUri(uri) {
                currentTab = AppTab.DESIGNER
            }
        }
    }

    LaunchedEffect(projectFileMessage) {
        val msg = projectFileMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearProjectFileMessage()
        }
    }

    LaunchedEffect(pdfState) {
        when (val st = pdfState) {
            is PdfUiState.Error -> {
                snackbarHostState.showSnackbar(st.message)
                viewModel.clearPdfState()
            }
            is PdfUiState.SavedToUserLocation -> {
                snackbarHostState.showSnackbar("PDF выкройка сохранена")
                viewModel.clearPdfState()
            }
            else -> Unit
        }
    }

    // Startup auto-update dialog
    if (showStartupUpdate && updateState is UpdateUiState.UpdateAvailable) {
        val release = (updateState as UpdateUiState.UpdateAvailable).release
        AlertDialog(
            onDismissRequest = { viewModel.dismissStartupUpdateDialog() },
            title = { Text("Доступно обновление ${release.tagName}") },
            text = {
                Column {
                    Text(release.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(release.changelog, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissStartupUpdateDialog()
                        currentTab = AppTab.SETTINGS
                        viewModel.downloadAndInstallUpdate(release)
                    },
                ) {
                    Text("Обновить")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissStartupUpdateDialog() }) {
                    Text("Позже")
                }
            },
        )
    }

    // PDF generating indicator
    if (pdfState is PdfUiState.Generating) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Формирование PDF") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Text("Создаем чертежи, формулы и таблицы...")
                }
            },
            confirmButton = {},
        )
    }

    // PDF ready quick action dialog
    if (pdfState is PdfUiState.Ready) {
        val ready = pdfState as PdfUiState.Ready
        AlertDialog(
            onDismissRequest = { viewModel.clearPdfState() },
            title = { Text("PDF выкройка готова") },
            text = { Text("Файл ${ready.file.name} сформирован со всеми чертежами, формулами и таблицами.") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            viewModel.sharePdf(ready.uri)
                            viewModel.clearPdfState()
                        },
                    ) {
                        Text("Поделиться")
                    }
                    Button(
                        onClick = {
                            viewModel.openPdf(ready.uri)
                            viewModel.clearPdfState()
                        },
                    ) {
                        Text("Открыть")
                    }
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            savePdfLauncher.launch(ready.file.name)
                            viewModel.clearPdfState()
                        },
                    ) {
                        Text("Сохранить в...")
                    }
                    TextButton(onClick = { viewModel.clearPdfState() }) {
                        Text("Закрыть")
                    }
                }
            },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layoutInfo = AdaptiveLayoutInfo.fromConstraints(maxWidth, maxHeight)

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!layoutInfo.isTabletLandscape) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.titleRu) },
                                label = { Text(tab.titleRu, maxLines = 1) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                if (layoutInfo.isTabletLandscape) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(10.dp))
                        AppTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.titleRu) },
                                label = { Text(tab.titleRu) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        AppTab.DESIGNER -> DesignerScreen(
                            viewModel = viewModel,
                            pattern = pattern,
                            settings = settings,
                            unitMode = unitMode,
                            layoutInfo = layoutInfo,
                            onExportPdf = { viewModel.exportPdf() },
                            onOpenFullBlueprint = { currentTab = AppTab.BLUEPRINT },
                            onSaveProjectFile = {
                                projectPendingSave = pattern.project
                                saveProjectLauncher.launch(ProjectFileCodec.suggestedFileName(pattern.project))
                            },
                            onOpenProjectFile = {
                                openProjectLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        )
                        AppTab.BLUEPRINT -> BlueprintScreen(
                            viewModel = viewModel,
                            pattern = pattern,
                            settings = settings,
                            unitMode = unitMode,
                            layoutInfo = layoutInfo,
                            onExportPdf = { viewModel.exportPdf() },
                        )
                        AppTab.INSTRUCTIONS -> InstructionsScreen(
                            viewModel = viewModel,
                            pattern = pattern,
                            layoutInfo = layoutInfo,
                            onExportPdf = { viewModel.exportPdf() },
                        )
                        AppTab.PROJECTS -> ProjectsScreen(
                            viewModel = viewModel,
                            projects = projects,
                            trashedProjects = trashedProjects,
                            activeProjectId = pattern.project.id,
                            layoutInfo = layoutInfo,
                            onOpenProject = { currentTab = AppTab.DESIGNER },
                            onSaveProjectFile = { proj ->
                                projectPendingSave = proj
                                saveProjectLauncher.launch(ProjectFileCodec.suggestedFileName(proj))
                            },
                            onOpenProjectFile = {
                                openProjectLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            settings = settings,
                            updateState = updateState,
                            layoutInfo = layoutInfo,
                        )
                    }
                }
            }
        }
    }
}
