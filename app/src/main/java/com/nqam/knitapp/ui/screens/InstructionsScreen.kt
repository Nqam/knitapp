package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.FormulaEntry
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.PiecePattern
import com.nqam.knitapp.domain.model.WarningSeverity
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.adaptive.LayoutClass
import com.nqam.knitapp.ui.components.AbbreviationsFootnoteCard
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun InstructionsScreen(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    layoutInfo: AdaptiveLayoutInfo,
    onExportPdf: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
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
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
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
            0 -> SummaryTab(pattern, layoutInfo)
            1 -> FormulasTab(pattern, layoutInfo)
            2 -> RowByRowTab(viewModel, pattern, layoutInfo)
        }
    }
}

@Composable
private fun SummaryTab(pattern: CalculatedPattern, layoutInfo: AdaptiveLayoutInfo) {
    val isTwoCols = layoutInfo.isTablet
    var warningsHidden by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pattern.warnings.isNotEmpty() && warningsHidden) {
            item {
                AssistChip(
                    onClick = { warningsHidden = false },
                    leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null) },
                    label = { Text("Рекомендации скрыты (${pattern.warnings.size}) — показать") },
                )
            }
        } else if (pattern.warnings.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Проверка посадки и рекомендации", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { warningsHidden = true }) {
                                Icon(Icons.Default.VisibilityOff, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Скрыть")
                            }
                        }
                        pattern.warnings.forEach { w ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("• ${w.title}: ${w.message}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (w.consequences.isNotBlank()) {
                                    Text(
                                        "  Последствия: ${w.consequences}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (w.severity == WarningSeverity.INFO) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (w.recommendation.isNotBlank()) {
                                    Text("  Совет: ${w.recommendation}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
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
                val hScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .let { if (!isTwoCols) it.horizontalScroll(hScroll) else it },
                ) {
                    Text("Сводная таблица деталей", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val rowMod = if (isTwoCols) Modifier.fillMaxWidth() else Modifier.width(560.dp)
                    Row(
                        modifier = rowMod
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
                        Row(modifier = rowMod.padding(8.dp)) {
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

        if (isTwoCols) {
            val pairs = pattern.pieces.chunked(2)
            items(pairs) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { piece ->
                        CheckpointCard(piece = piece, modifier = Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(pattern.pieces) { piece ->
                CheckpointCard(piece = piece, modifier = Modifier.fillMaxWidth())
            }
        }

        item {
            AbbreviationsFootnoteCard()
        }
    }
}

@Composable
private fun CheckpointCard(piece: PiecePattern, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Контрольные точки: ${piece.title}", style = MaterialTheme.typography.titleMedium)
            piece.checkpoints.forEach { cp ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(cp.label, Modifier.weight(1.5f), style = MaterialTheme.typography.bodyMedium)
                    Text("${String.format(Locale.US, "%.1f", cp.heightCm)} см", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                    Text("Ряд ${cp.rowNumber}", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                    Text("${cp.stitches} п.", Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium)
                    Text(cp.needleRange, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun FormulasTab(pattern: CalculatedPattern, layoutInfo: AdaptiveLayoutInfo) {
    val grouped = pattern.formulas.groupBy { it.category }
    val isTwoCols = layoutInfo.isTablet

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
            if (isTwoCols) {
                items(entries.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { entry ->
                            FormulaCard(entry = entry, modifier = Modifier.weight(1f))
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(entries) { entry ->
                    FormulaCard(entry = entry, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        item {
            AbbreviationsFootnoteCard()
        }
    }
}

@Composable
private fun FormulaCard(entry: FormulaEntry, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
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

@Composable
private fun RowByRowTab(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    layoutInfo: AdaptiveLayoutInfo,
) {
    var selectedPieceId by rememberSaveable {
        mutableStateOf(pattern.pieces.firstOrNull()?.id ?: "back")
    }
    val piece: PiecePattern = pattern.pieces.firstOrNull { it.id == selectedPieceId } ?: pattern.pieces.first()
    val currentRow = (pattern.project.trackerRows[piece.id] ?: 1).coerceIn(1, piece.totalRows)
    val mode = pattern.project.knittingMode
    val nextMilestone = piece.rowTable.firstOrNull { it.rowNumber >= currentRow && it.isMilestone }

    if (layoutInfo.isTabletLandscape) {
        // Two-pane split: Left counter + shaping summary, Right full row table
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(370.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PieceAndModeSelectors(pattern, piece, mode, { selectedPieceId = it }, viewModel::setKnittingMode)
                RowCounterCard(piece, currentRow, mode, nextMilestone) { newRow ->
                    viewModel.updateTrackerRow(piece.id, newRow)
                }
                ShapingSummaryCard(piece, mode)
            }
            VerticalDivider()
            RowTableList(
                piece = piece,
                currentRow = currentRow,
                mode = mode,
                includeShapingHeader = false,
                needsHorizontalScroll = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PieceAndModeSelectors(pattern, piece, mode, { selectedPieceId = it }, viewModel::setKnittingMode)
            RowCounterCard(piece, currentRow, mode, nextMilestone) { newRow ->
                viewModel.updateTrackerRow(piece.id, newRow)
            }
            RowTableList(
                piece = piece,
                currentRow = currentRow,
                mode = mode,
                includeShapingHeader = true,
                needsHorizontalScroll = layoutInfo.layoutClass == LayoutClass.COMPACT_PHONE,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PieceAndModeSelectors(
    pattern: CalculatedPattern,
    piece: PiecePattern,
    mode: KnittingMode,
    onSelectPiece: (String) -> Unit,
    onSelectMode: (KnittingMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        pattern.pieces.forEach { p ->
            FilterChip(
                selected = p.id == piece.id,
                onClick = { onSelectPiece(p.id) },
                label = { Text(p.title) },
            )
        }
        Spacer(Modifier.width(8.dp))
        KnittingMode.entries.forEach { m ->
            FilterChip(
                selected = mode == m,
                onClick = { onSelectMode(m) },
                label = { Text(m.shortRu) },
            )
        }
    }
}

@Composable
private fun RowCounterCard(
    piece: PiecePattern,
    currentRow: Int,
    mode: KnittingMode,
    nextMilestone: com.nqam.knitapp.domain.model.RowInstruction?,
    onRowChange: (Int) -> Unit,
) {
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
                    FilledTonalIconButton(onClick = { onRowChange((currentRow - 1).coerceAtLeast(1)) }) {
                        Icon(Icons.Default.Remove, contentDescription = "Минус 1 ряд")
                    }
                    Text(
                        text = "$currentRow",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                    FilledTonalIconButton(onClick = { onRowChange((currentRow + 1).coerceAtMost(piece.totalRows)) }) {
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
}

@Composable
private fun ShapingSummaryCard(piece: PiecePattern, mode: KnittingMode) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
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
}

@Composable
private fun RowTableList(
    piece: PiecePattern,
    currentRow: Int,
    mode: KnittingMode,
    includeShapingHeader: Boolean,
    needsHorizontalScroll: Boolean,
    modifier: Modifier = Modifier,
) {
    val hScroll = rememberScrollState()
    val containerModifier = if (needsHorizontalScroll) modifier.horizontalScroll(hScroll) else modifier
    val rowWidthMod = if (needsHorizontalScroll) Modifier.width(620.dp) else Modifier.fillMaxWidth()

    LazyColumn(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (includeShapingHeader) {
            item {
                ShapingSummaryCard(piece, mode)
                Spacer(Modifier.height(8.dp))
            }
        }

        item {
            Row(
                modifier = rowWidthMod
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp),
            ) {
                Text("Ряд", Modifier.width(50.dp), fontWeight = FontWeight.Bold)
                Text("См", Modifier.width(50.dp), fontWeight = FontWeight.Bold)
                Text("Петли", Modifier.width(62.dp), fontWeight = FontWeight.Bold)
                Text("Иглы (Л—П)", Modifier.width(116.dp), fontWeight = FontWeight.Bold)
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
                modifier = rowWidthMod
                    .background(bg)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${row.rowNumber}", Modifier.width(50.dp), fontWeight = if (row.isMilestone) FontWeight.Bold else FontWeight.Normal)
                Text(String.format(Locale.US, "%.1f", row.heightCm), Modifier.width(50.dp))
                Text("${row.totalStitches} п.", Modifier.width(62.dp))
                Text(row.needleRange, Modifier.width(116.dp))
                Text(actionText, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
        }
    }
}
