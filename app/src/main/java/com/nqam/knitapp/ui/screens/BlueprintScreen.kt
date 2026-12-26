package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.drawing.BlueprintStyle
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.components.PatternCanvasView
import com.nqam.knitapp.ui.viewmodel.MainViewModel

@Composable
fun BlueprintScreen(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    settings: AppSettings,
    unitMode: DrawingUnitMode,
    layoutInfo: AdaptiveLayoutInfo,
    onExportPdf: () -> Unit,
) {
    var selectedPieceId by rememberSaveable { mutableStateOf<String?>(null) }
    var editSplitLinesMode by rememberSaveable { mutableStateOf(true) }
    val sourcePieces = if (editSplitLinesMode) pattern.basePieces else pattern.pieces
    val selectedPiece = sourcePieces.firstOrNull { it.id == selectedPieceId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = editSplitLinesMode,
                    onClick = {
                        editSplitLinesMode = true
                        selectedPieceId = null
                    },
                    label = { Text("Разметка отсечений") },
                )
                FilterChip(
                    selected = !editSplitLinesMode,
                    onClick = {
                        editSplitLinesMode = false
                        selectedPieceId = null
                    },
                    label = { Text("Готовые части (${pattern.pieces.size})") },
                )
                Spacer(Modifier.width(6.dp))
                FilterChip(
                    selected = selectedPieceId == null,
                    onClick = { selectedPieceId = null },
                    label = { Text("Все детали") },
                )
                sourcePieces.forEach { piece ->
                    FilterChip(
                        selected = selectedPieceId == piece.id,
                        onClick = { selectedPieceId = piece.id },
                        label = { Text(piece.title) },
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            IconToggleButton(
                checked = settings.showGrid,
                onCheckedChange = { checked -> viewModel.updateSettings { it.copy(showGrid = checked) } },
            ) {
                Icon(Icons.Default.GridOn, contentDescription = "Сетка")
            }

            Spacer(Modifier.width(4.dp))

            Button(onClick = onExportPdf) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (layoutInfo.isTabletLandscape) "Экспорт PDF" else "PDF")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DrawingUnitMode.entries.forEach { mode ->
                FilterChip(
                    selected = unitMode == mode,
                    onClick = { viewModel.setDrawingUnit(mode) },
                    label = { Text(mode.titleRu) },
                )
            }
            Spacer(Modifier.width(10.dp))
            BlueprintStyle.entries.forEach { style ->
                FilterChip(
                    selected = settings.blueprintStyle == style,
                    onClick = { viewModel.updateSettings { it.copy(blueprintStyle = style) } },
                    label = { Text(style.titleRu) },
                )
            }
        }

        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PatternCanvasView(
                pattern = pattern,
                selectedPiece = selectedPiece,
                style = settings.blueprintStyle,
                unitMode = unitMode,
                showGrid = settings.showGrid,
                pieceSplitLines = pattern.project.pieceSplitLines,
                interactiveSplitEnabled = editSplitLinesMode,
                useBasePiecesInGrid = editSplitLinesMode,
                onAddSplitLine = viewModel::addSplitLine,
                onMoveSplitLine = viewModel::updateSplitLine,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (selectedPiece != null) {
            Text(
                text = selectedPiece.summaryNotes.joinToString("  •  "),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
