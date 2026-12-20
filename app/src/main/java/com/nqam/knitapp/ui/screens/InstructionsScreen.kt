package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun InstructionsScreen(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    onExportPdf: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Сводка и контроль", "Формулы расчета", "Вязание по рядам")

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Расчеты и таблицы: ${pattern.project.name}",
                style = MaterialTheme.typography.titleLarge,
            )
            Button(onClick = onExportPdf) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Экспорт PDF")
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) },
                )
            }
        }

        when (selectedTab) {
            0 -> SummaryTab(pattern)
            1 -> FormulasTab(pattern)
            2 -> RowByRowTab(viewModel, pattern)
        }
    }
}

@Composable
private fun SummaryTab(pattern: CalculatedPattern) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pattern.warnings.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Проверка посадки и параметров", style = MaterialTheme.typography.titleMedium)
                        pattern.warnings.forEach { w ->
                            Text("• ${w.title}: ${w.message}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        if (pattern.armholePerimeterCm != null && pattern.sleeveCapPerimeterCm != null) {
            val diff = pattern.sleeveCapPerimeterCm - pattern.armholePerimeterCm
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Контроль втачивания рукава", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Длина проймы: ${String.format(Locale.US, "%.1f", pattern.armholePerimeterCm)} см  •  " +
                                "Длина оката: ${String.format(Locale.US, "%.1f", pattern.sleeveCapPerimeterCm)} см  •  " +
                                "Посадка: ${if (diff >= 0) "+" else ""}${String.format(Locale.US, "%.1f", diff)} см",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Сводная таблица деталей", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp),
                    ) {
                        Text("Деталь", Modifier.weight(1.4f), fontWeight = FontWeight.Bold)
                        Text("Кол-во", Modifier.weight(0.6f), fontWeight = FontWeight.Bold)
                        Text("Набор", Modifier.weight(0.8f), fontWeight = FontWeight.Bold)
                        Text("Макс.", Modifier.weight(0.8f), fontWeight = FontWeight.Bold)
                        Text("Ряды", Modifier.weight(0.8f), fontWeight = FontWeight.Bold)
                        Text("Иглы (Л—П)", Modifier.weight(1.5f), fontWeight = FontWeight.Bold)
                    }
                    pattern.pieces.forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                        ) {
                            Text(p.title, Modifier.weight(1.4f))
                            Text("${p.quantity}", Modifier.weight(0.6f))
                            Text("${p.castOnStitches} п.", Modifier.weight(0.8f))
                            Text("${p.maxStitches} п.", Modifier.weight(0.8f))
                            Text("${p.totalRows} р.", Modifier.weight(0.8f))
                            Text(p.castOnNeedles, Modifier.weight(1.5f))
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        items(pattern.pieces) { piece ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Контрольные точки: ${piece.title}", style = MaterialTheme.typography.titleMedium)
                    piece.checkpoints.forEach { cp ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(cp.label, Modifier.weight(1.6f), style = MaterialTheme.typography.bodyMedium)
                            Text("${String.format(Locale.US, "%.1f", cp.heightCm)} см", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                            Text("Ряд ${cp.rowNumber}", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                            Text("${cp.stitches} п.", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                            Text(cp.needleRange, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormulasTab(pattern: CalculatedPattern) {
    val grouped = pattern.formulas.groupBy { it.category }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        grouped.forEach { (category, entries) ->
            item {
                Text(
                    text = category,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(entries) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium)
                        Text("Формула: ${entry.symbolicFormula}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Подстановка: ${entry.substitutedFormula}  =  ${entry.resultText}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (entry.note.isNotBlank()) {
                            Text(entry.note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowByRowTab(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
) {
    var selectedPieceId by remember(pattern.pieces) {
        mutableStateOf(pattern.pieces.firstOrNull()?.id ?: "back")
    }
    val piece: PiecePattern = pattern.pieces.firstOrNull { it.id == selectedPieceId } ?: pattern.pieces.first()
    val currentRow = (pattern.project.trackerRows[piece.id] ?: 1).coerceIn(1, piece.totalRows)
    val mode = pattern.project.knittingMode

    val nextMilestone = piece.rowTable.firstOrNull { it.rowNumber >= currentRow && it.isMilestone }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Piece & Mode selectors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pattern.pieces.forEach { p ->
                FilterChip(
                    selected = p.id == piece.id,
                    onClick = { selectedPieceId = p.id },
                    label = { Text(p.title) },
                )
            }
            Spacer(Modifier.width(12.dp))
            KnittingMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { viewModel.setKnittingMode(m) },
                    label = { Text(m.shortRu) },
                )
            }
        }

        // Interactive Row Counter Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Счетчик рядов — ${piece.title}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Ряд $currentRow из ${piece.totalRows}  •  " +
                                (nextMilestone?.let { "Ближайший ориентир (р. ${it.rowNumber}): ${if (mode == KnittingMode.MACHINE) it.machineAction else it.handAction}" }
                                    ?: "Завершение детали"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { viewModel.updateTrackerRow(piece.id, currentRow - 1) }) {
                            Icon(Icons.Default.Remove, contentDescription = "Минус 1 ряд")
                        }
                        Text(
                            text = "$currentRow",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        FilledTonalIconButton(onClick = { viewModel.updateTrackerRow(piece.id, (currentRow + 1).coerceAtMost(piece.totalRows)) }) {
                            Icon(Icons.Default.Add, contentDescription = "Плюс 1 ряд")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (currentRow.toFloat() / piece.totalRows.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Row-by-row table
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Схема убавок и прибавок (${piece.title})", style = MaterialTheme.typography.titleMedium)
                        piece.shapingSteps.forEach { step ->
                            val text = when (mode) {
                                KnittingMode.HAND -> "• ${step.handText}"
                                KnittingMode.MACHINE -> "• ${step.machineText}"
                                KnittingMode.BOTH -> "• Спицы: ${step.handText}\n  Машина: ${step.machineText}"
                            }
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(8.dp),
                ) {
                    Text("Ряд", Modifier.width(54.dp), fontWeight = FontWeight.Bold)
                    Text("См", Modifier.width(54.dp), fontWeight = FontWeight.Bold)
                    Text("Петли", Modifier.width(64.dp), fontWeight = FontWeight.Bold)
                    Text("Иглы (Л—П)", Modifier.width(120.dp), fontWeight = FontWeight.Bold)
                    Text("Действие / Контроль", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                }
            }

            items(piece.rowTable) { row ->
                val isCurrent = row.rowNumber == currentRow
                val bg = when {
                    isCurrent -> MaterialTheme.colorScheme.primaryContainer
                    row.isMilestone -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surface
                }
                val actionText = when (mode) {
                    KnittingMode.HAND -> row.handAction
                    KnittingMode.MACHINE -> row.machineAction
                    KnittingMode.BOTH -> "${row.handAction} / ${row.machineAction}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${row.rowNumber}", Modifier.width(54.dp), fontWeight = if (row.isMilestone) FontWeight.Bold else FontWeight.Normal)
                    Text(String.format(Locale.US, "%.1f", row.heightCm), Modifier.width(54.dp))
                    Text("${row.totalStitches} п.", Modifier.width(64.dp))
                    Text(row.needleRange, Modifier.width(120.dp))
                    Text(actionText, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
    }
}
