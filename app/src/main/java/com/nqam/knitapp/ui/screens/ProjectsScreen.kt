package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.adaptive.LayoutClass
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(
    viewModel: MainViewModel,
    projects: List<SweaterProject>,
    activeProjectId: String,
    layoutInfo: AdaptiveLayoutInfo,
    onOpenProject: () -> Unit,
    onSaveProjectFile: (SweaterProject) -> Unit = {},
    onOpenProjectFile: () -> Unit = {},
) {
    val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
    val columns = when (layoutInfo.layoutClass) {
        LayoutClass.TABLET_LANDSCAPE -> 3
        LayoutClass.TABLET_PORTRAIT -> 2
        LayoutClass.COMPACT_PHONE -> 1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Мои проекты выкроек", style = MaterialTheme.typography.headlineMedium)
                Text("Сохраняются локально на устройстве", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onOpenProjectFile) {
                Icon(Icons.Default.FileOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Открыть файл")
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    viewModel.createNewProject()
                    onOpenProject()
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Новый проект")
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(projects, key = { it.id }) { proj ->
                val isActive = proj.id == activeProjectId
                Card(
                    onClick = {
                        viewModel.selectProject(proj)
                        onOpenProject()
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surface,
                    ),
                    border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = proj.name,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (isActive) {
                                Text(
                                    text = "Активный",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Text(
                            text = "${proj.gender.titleRu} • ${proj.construction.titleRu} • ${proj.neckline.titleRu}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Плотность: ${proj.gauge.stitchesPerCm} п/см × ${proj.gauge.rowsPerCm} р/см • ОГ ${proj.measurements.chestCircumferenceCm.toInt()} см",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (proj.notes.isNotBlank()) {
                            Text(
                                text = proj.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        Text(
                            text = "Обновлено: ${formatter.format(Date(proj.updatedAtMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.selectProject(proj)
                                    onOpenProject()
                                },
                            ) {
                                Text("Открыть")
                            }
                            Spacer(Modifier.width(6.dp))
                            IconButton(onClick = { onSaveProjectFile(proj) }) {
                                Icon(Icons.Default.Save, contentDescription = "Сохранить в файл")
                            }
                            IconButton(onClick = { viewModel.duplicateProject(proj) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Дублировать")
                            }
                            IconButton(onClick = { viewModel.deleteProject(proj) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Удалить")
                            }
                        }
                    }
                }
            }
        }
    }
}
