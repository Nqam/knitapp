package com.nqam.knitapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import com.nqam.knitapp.ui.viewmodel.PdfUiState
import com.nqam.knitapp.ui.viewmodel.UpdateUiState

enum class AppTab(
    val titleRu: String,
    val icon: ImageVector,
) {
    DESIGNER("Конструктор", Icons.Default.DesignServices),
    BLUEPRINT("Чертеж", Icons.Default.Architecture),
    INSTRUCTIONS("Таблицы", Icons.Default.MenuBook),
    PROJECTS("Проекты", Icons.Default.Folder),
    SETTINGS("Настройки", Icons.Default.Settings),
}

@Composable
fun KnitAppScaffold(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val pattern by viewModel.calculatedPattern.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val unitMode by viewModel.selectedDrawingUnit.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showStartupUpdate by viewModel.showStartupUpdateDialog.collectAsStateWithLifecycle()
    val pdfState by viewModel.pdfState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.DESIGNER) }
    val snackbarHostState = remember { SnackbarHostState() }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            viewModel.savePdfToUserUri(uri)
        }
    }

    LaunchedEffect(pdfState) {
        when (val st = pdfState) {
            is PdfUiState.Error -> {
                snackbarHostState.showSnackbar(st.message)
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

    // PDF ready quick action dialog
    if (pdfState is PdfUiState.Ready) {
        val ready = pdfState as PdfUiState.Ready
        AlertDialog(
            onDismissRequest = { viewModel.clearPdfState() },
            title = { Text("PDF выкройка готова") },
            text = { Text("Файл ${ready.file.name} сформирован со всеми чертежами, формулами и таблицами.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.sharePdf(ready.uri)
                        viewModel.clearPdfState()
                    },
                ) {
                    Text("Поделиться")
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
        val isTabletWide = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isTabletWide) {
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
                    .padding(innerPadding),
            ) {
                if (isTabletWide) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(8.dp))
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
                            isTabletWide = isTabletWide,
                            onExportPdf = { viewModel.exportPdf(openImmediately = true) },
                            onOpenFullBlueprint = { currentTab = AppTab.BLUEPRINT },
                        )
                        AppTab.BLUEPRINT -> BlueprintScreen(
                            viewModel = viewModel,
                            pattern = pattern,
                            settings = settings,
                            unitMode = unitMode,
                            onExportPdf = { viewModel.exportPdf(openImmediately = true) },
                        )
                        AppTab.INSTRUCTIONS -> InstructionsScreen(
                            viewModel = viewModel,
                            pattern = pattern,
                            onExportPdf = { viewModel.exportPdf(openImmediately = true) },
                        )
                        AppTab.PROJECTS -> ProjectsScreen(
                            viewModel = viewModel,
                            projects = projects,
                            activeProjectId = pattern.project.id,
                            isTabletWide = isTabletWide,
                            onOpenProject = { currentTab = AppTab.DESIGNER },
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            settings = settings,
                            updateState = updateState,
                            isTabletWide = isTabletWide,
                        )
                    }
                }
            }
        }
    }
}
