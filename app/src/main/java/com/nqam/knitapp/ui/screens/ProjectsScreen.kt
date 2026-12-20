package com.nqam.knitapp.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.data.ProjectTrashPolicy
import com.nqam.knitapp.domain.model.SweaterProject
import com.nqam.knitapp.domain.model.TrashedProject
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.adaptive.LayoutClass
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CARD_UNIFORM_HEIGHT = 256.dp

@Composable
fun ProjectsScreen(
    viewModel: MainViewModel,
    projects: List<SweaterProject>,
    trashedProjects: List<TrashedProject>,
    activeProjectId: String,
    layoutInfo: AdaptiveLayoutInfo,
    onOpenProject: () -> Unit,
    onSaveProjectFile: (SweaterProject) -> Unit = {},
    onOpenProjectFile: () -> Unit = {},
) {
    val formatter = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }
    val columns = when (layoutInfo.layoutClass) {
        LayoutClass.TABLET_LANDSCAPE -> 3
        LayoutClass.TABLET_PORTRAIT -> 2
        LayoutClass.COMPACT_PHONE -> 1
    }

    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var projectPendingTrash by remember { mutableStateOf<SweaterProject?>(null) }
    var projectPendingPermanentDelete by remember { mutableStateOf<TrashedProject?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var expandedNoteIds by remember { mutableStateOf(setOf<String>()) }

    // Confirmation dialog: Move project to 30-day trash
    projectPendingTrash?.let { target ->
        AlertDialog(
            onDismissRequest = { projectPendingTrash = null },
            title = { Text("Переместить в корзину?") },
            text = {
                Text(
                    "Проект «${target.name}» будет перемещён в корзину и автоматически удалится через ${ProjectTrashPolicy.RETENTION_DAYS} дней. " +
                        "В течение этого срока его можно восстановить.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProject(target)
                        projectPendingTrash = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("В корзину")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingTrash = null }) {
                    Text("Отмена")
                }
            },
        )
    }

    // Confirmation dialog: Permanently delete a trashed project
    projectPendingPermanentDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { projectPendingPermanentDelete = null },
            title = { Text("Удалить навсегда?") },
            text = {
                Text("Проект «${entry.project.name}» будет удалён без возможности восстановления.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.permanentlyDeleteProject(entry.project.id)
                        projectPendingPermanentDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Удалить навсегда")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingPermanentDelete = null }) {
                    Text("Отмена")
                }
            },
        )
    }

    // Confirmation dialog: Empty entire trash bin
    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Очистить корзину?") },
            text = {
                Text("Все проекты в корзине (${trashedProjects.size}) будут удалены навсегда без возможности восстановления.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.emptyTrash()
                        confirmEmptyTrash = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Очистить")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) {
                    Text("Отмена")
                }
            },
        )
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
                Text(
                    "Выберите проект для редактирования или создайте новый",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("Активные (${projects.size})")
                }
                SegmentedButton(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("Корзина (${trashedProjects.size})")
                }
            }

            if (selectedSubTab == 1 && trashedProjects.isNotEmpty()) {
                OutlinedButton(
                    onClick = { confirmEmptyTrash = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить корзину")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (selectedSubTab == 0) {
            if (projects.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Список активных проектов пуст", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Создайте новый проект, откройте файл .knitapp.json или восстановите удалённый проект из корзины.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(projects, key = { it.id }) { proj ->
                        val isActive = proj.id == activeProjectId
                        val isExpanded = proj.id in expandedNoteIds
                        var hasOverflow by remember(proj.id, proj.notes) { mutableStateOf(false) }

                        Card(
                            onClick = {
                                viewModel.selectProject(proj)
                                onOpenProject()
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                            ),
                            border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .let {
                                    if (isExpanded) it.heightIn(min = CARD_UNIFORM_HEIGHT)
                                    else it.height(CARD_UNIFORM_HEIGHT)
                                }
                                .animateContentSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isActive) {
                                        Spacer(Modifier.width(6.dp))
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Плотность: ${proj.gauge.stitchesPerCm} п/см × ${proj.gauge.rowsPerCm} р/см • ОГ ${proj.measurements.chestCircumferenceCm.toInt()} см",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                if (proj.notes.isNotBlank()) {
                                    Text(
                                        text = proj.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { result ->
                                            if (!isExpanded) {
                                                hasOverflow = result.hasVisualOverflow
                                            }
                                        },
                                    )
                                    if (hasOverflow || isExpanded || proj.notes.length > 78) {
                                        TextButton(
                                            onClick = {
                                                expandedNoteIds = if (isExpanded) {
                                                    expandedNoteIds - proj.id
                                                } else {
                                                    expandedNoteIds + proj.id
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = null,
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = if (isExpanded) "Свернуть" else "Развернуть",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Без описания",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        maxLines = 1,
                                    )
                                }

                                Spacer(Modifier.weight(1f))

                                Text(
                                    text = "Обновлено: ${formatter.format(Date(proj.updatedAtMillis))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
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
                                    IconButton(onClick = { projectPendingTrash = proj }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить в корзину")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                    Text(
                        "Проекты в корзине хранятся ${ProjectTrashPolicy.RETENTION_DAYS} дней, после чего удаляются автоматически.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (trashedProjects.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Корзина пуста", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(trashedProjects, key = { it.project.id }) { entry ->
                        val proj = entry.project
                        val daysLeft = ProjectTrashPolicy.daysRemaining(entry.deletedAtMillis)
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(CARD_UNIFORM_HEIGHT),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Осталось $daysLeft дн.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                Text(
                                    text = "${proj.gender.titleRu} • ${proj.construction.titleRu} • ${proj.neckline.titleRu}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Удалено: ${formatter.format(Date(entry.deletedAtMillis))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                if (proj.notes.isNotBlank()) {
                                    Text(
                                        text = proj.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(onClick = { viewModel.restoreProject(proj.id) }) {
                                        Icon(Icons.Default.RestoreFromTrash, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Восстановить")
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    IconButton(onClick = { projectPendingPermanentDelete = entry }) {
                                        Icon(
                                            Icons.Default.DeleteForever,
                                            contentDescription = "Удалить навсегда",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
