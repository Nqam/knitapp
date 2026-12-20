package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.adaptive.LayoutClass
import com.nqam.knitapp.ui.components.DecimalInputField
import com.nqam.knitapp.ui.components.NecklineMiniIcon
import com.nqam.knitapp.ui.components.PatternCanvasView
import com.nqam.knitapp.ui.components.SwatchCalculatorDialog
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun DesignerScreen(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    settings: AppSettings,
    unitMode: DrawingUnitMode,
    layoutInfo: AdaptiveLayoutInfo,
    onExportPdf: () -> Unit,
    onOpenFullBlueprint: () -> Unit,
) {
    var showSwatchDialog by remember { mutableStateOf(false) }

    if (showSwatchDialog) {
        SwatchCalculatorDialog(
            onDismiss = { showSwatchDialog = false },
            onApply = { pp, pr ->
                viewModel.updateGauge(pattern.project.gauge.copy(stitchesPerCm = pp, rowsPerCm = pr))
            },
        )
    }

    when (layoutInfo.layoutClass) {
        LayoutClass.TABLET_LANDSCAPE -> {
            val leftWidth = (layoutInfo.widthDp * 0.38f).coerceIn(360.dp, 460.dp)
            Row(modifier = Modifier.fillMaxSize()) {
                DesignerInputPanel(
                    viewModel = viewModel,
                    pattern = pattern,
                    columns = 2,
                    onOpenSwatch = { showSwatchDialog = true },
                    modifier = Modifier
                        .width(leftWidth)
                        .fillMaxHeight(),
                )
                VerticalDivider()
                DesignerPreviewPane(
                    pattern = pattern,
                    settings = settings,
                    unitMode = unitMode,
                    onUnitChange = viewModel::setDrawingUnit,
                    onExportPdf = onExportPdf,
                    onOpenFullBlueprint = onOpenFullBlueprint,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        LayoutClass.TABLET_PORTRAIT -> {
            var previewExpanded by rememberSaveable { mutableStateOf(true) }
            val previewHeight = (layoutInfo.heightDp * 0.37f).coerceIn(280.dp, 440.dp)
            val cols = if (layoutInfo.widthDp >= 720.dp) 3 else 2

            Column(modifier = Modifier.fillMaxSize()) {
                if (previewExpanded) {
                    DesignerPreviewPane(
                        pattern = pattern,
                        settings = settings,
                        unitMode = unitMode,
                        onUnitChange = viewModel::setDrawingUnit,
                        onExportPdf = onExportPdf,
                        onOpenFullBlueprint = onOpenFullBlueprint,
                        onToggleCollapse = { previewExpanded = false },
                        isCollapsed = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewHeight),
                    )
                } else {
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Чертеж свернут • ${pattern.project.construction.titleRu}, ${pattern.project.neckline.titleRu}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { previewExpanded = true }) {
                                    Icon(Icons.Default.ExpandMore, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Показать чертеж")
                                }
                                Button(onClick = onExportPdf) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("PDF")
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                DesignerInputPanel(
                    viewModel = viewModel,
                    pattern = pattern,
                    columns = cols,
                    onOpenSwatch = { showSwatchDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }

        LayoutClass.COMPACT_PHONE -> {
            var phoneSubTab by rememberSaveable { mutableIntStateOf(0) }
            Column(modifier = Modifier.fillMaxSize()) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    SegmentedButton(
                        selected = phoneSubTab == 0,
                        onClick = { phoneSubTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text("Параметры")
                    }
                    SegmentedButton(
                        selected = phoneSubTab == 1,
                        onClick = { phoneSubTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text("Чертеж")
                    }
                }
                if (phoneSubTab == 0) {
                    DesignerInputPanel(
                        viewModel = viewModel,
                        pattern = pattern,
                        columns = 2,
                        onOpenSwatch = { showSwatchDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    DesignerPreviewPane(
                        pattern = pattern,
                        settings = settings,
                        unitMode = unitMode,
                        onUnitChange = viewModel::setDrawingUnit,
                        onExportPdf = onExportPdf,
                        onOpenFullBlueprint = onOpenFullBlueprint,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesignerInputPanel(
    viewModel: MainViewModel,
    pattern: CalculatedPattern,
    columns: Int,
    onOpenSwatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val proj = pattern.project
    val m = proj.measurements
    val g = proj.gauge

    Surface(
        modifier = modifier.verticalScroll(rememberScrollState()),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Параметры свитера", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = proj.name,
                onValueChange = { name -> viewModel.updateActiveProject { it.copy(name = name) } },
                label = { Text("Название модели") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("Типовой размер")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SizePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = proj.sizePreset == preset,
                        onClick = { viewModel.applySizePreset(preset) },
                        label = {
                            val label = if (preset == SizePreset.CUSTOM) preset.titleRu else "${preset.titleRu} (${preset.euSize})"
                            Text(label)
                        },
                    )
                }
            }

            SectionTitle("Конструкция свитера")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConstructionType.entries.forEach { type ->
                        val selected = proj.construction == type
                        Card(
                            onClick = { viewModel.setConstruction(type) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            ),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(type.titleRu, style = MaterialTheme.typography.titleMedium)
                                Text(type.subtitleRu, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConstructionType.entries.forEach { type ->
                        val selected = proj.construction == type
                        Card(
                            onClick = { viewModel.setConstruction(type) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            ),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(type.titleRu, style = MaterialTheme.typography.titleMedium)
                                Text(type.subtitleRu, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            SectionTitle("Форма воротника / выреза")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NecklineType.entries.forEach { neck ->
                    val selected = proj.neckline == neck
                    Card(
                        onClick = { viewModel.setNeckline(neck) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        ),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.width(126.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            NecklineMiniIcon(
                                neckline = neck,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(neck.titleRu, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }

            SectionTitle("Способ вязания")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                KnittingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = proj.knittingMode == mode,
                        onClick = { viewModel.setKnittingMode(mode) },
                        label = { Text(mode.shortRu) },
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle("Плотность (в 1 см)")
                OutlinedButton(onClick = onOpenSwatch) {
                    Icon(Icons.Default.Calculate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Из образца")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalInputField(
                    label = "Петель в 1 см (Пп)",
                    value = g.stitchesPerCm,
                    suffix = "п.",
                    decimals = 2,
                    onValueChange = { viewModel.updateGauge(g.copy(stitchesPerCm = it)) },
                    modifier = Modifier.weight(1f),
                )
                DecimalInputField(
                    label = "Рядов в 1 см (Пр)",
                    value = g.rowsPerCm,
                    suffix = "р.",
                    decimals = 2,
                    onValueChange = { viewModel.updateGauge(g.copy(rowsPerCm = it)) },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider()

            SectionTitle("Мерки корпуса (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват груди", m.chestCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(chestCircumferenceCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Свобода облег.", m.easeCm, "см", { viewModel.updateMeasurements(m.copy(easeCm = it)) }, Modifier.weight(1f), allowNegative = true)
                    DecimalInputField("Обхват низа", m.hemCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(hemCircumferenceCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина изделия", m.totalLengthCm, "см", { viewModel.updateMeasurements(m.copy(totalLengthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Резинка низа", m.hemRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(hemRibHeightCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Глубина проймы", m.armholeDepthCm, "см", { viewModel.updateMeasurements(m.copy(armholeDepthCm = it)) }, Modifier.weight(1f))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват груди", m.chestCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(chestCircumferenceCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Свобода облег.", m.easeCm, "см", { viewModel.updateMeasurements(m.copy(easeCm = it)) }, Modifier.weight(1f), allowNegative = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват низа", m.hemCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(hemCircumferenceCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Длина изделия", m.totalLengthCm, "см", { viewModel.updateMeasurements(m.copy(totalLengthCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Резинка низа", m.hemRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(hemRibHeightCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Глубина проймы", m.armholeDepthCm, "см", { viewModel.updateMeasurements(m.copy(armholeDepthCm = it)) }, Modifier.weight(1f))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Приталивание", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = m.useWaistShaping,
                    onCheckedChange = { viewModel.updateMeasurements(m.copy(useWaistShaping = it)) },
                )
            }
            if (m.useWaistShaping) {
                DecimalInputField("Обхват талии", m.waistCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(waistCircumferenceCm = it)) }, Modifier.fillMaxWidth())
            }

            SectionTitle("Плечо и горловина (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина плеча", m.shoulderWidthCm, "см", { viewModel.updateMeasurements(m.copy(shoulderWidthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Скос плеча", m.shoulderSlopeCm, "см", { viewModel.updateMeasurements(m.copy(shoulderSlopeCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Ширина горл.", m.neckWidthCm, "см", { viewModel.updateMeasurements(m.copy(neckWidthCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Глубина переда", m.frontNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(frontNeckDepthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Росток спинки", m.backNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(backNeckDepthCm = it)) }, Modifier.weight(1f))
                    if (proj.neckline == NecklineType.TURTLENECK) {
                        DecimalInputField("Высота стойки", m.collarHeightCm, "см", { viewModel.updateMeasurements(m.copy(collarHeightCm = it)) }, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина плеча", m.shoulderWidthCm, "см", { viewModel.updateMeasurements(m.copy(shoulderWidthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Скос плеча", m.shoulderSlopeCm, "см", { viewModel.updateMeasurements(m.copy(shoulderSlopeCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина горл.", m.neckWidthCm, "см", { viewModel.updateMeasurements(m.copy(neckWidthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Глубина переда", m.frontNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(frontNeckDepthCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Росток спинки", m.backNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(backNeckDepthCm = it)) }, Modifier.weight(1f))
                    if (proj.neckline == NecklineType.TURTLENECK) {
                        DecimalInputField("Высота стойки", m.collarHeightCm, "см", { viewModel.updateMeasurements(m.copy(collarHeightCm = it)) }, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            SectionTitle("Рукав (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина рукава", m.sleeveLengthCm, "см", { viewModel.updateMeasurements(m.copy(sleeveLengthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Манжета", m.cuffRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(cuffRibHeightCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Обхват запястья", m.wristCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(wristCircumferenceCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват бицепса", m.upperArmCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(upperArmCircumferenceCm = it)) }, Modifier.weight(1f))
                    if (proj.construction == ConstructionType.SET_IN) {
                        DecimalInputField("Высота оката рукава", m.sleeveCapHeightCm, "см", { viewModel.updateMeasurements(m.copy(sleeveCapHeightCm = it)) }, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.weight(1f))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина рукава", m.sleeveLengthCm, "см", { viewModel.updateMeasurements(m.copy(sleeveLengthCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Манжета", m.cuffRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(cuffRibHeightCm = it)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват запястья", m.wristCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(wristCircumferenceCm = it)) }, Modifier.weight(1f))
                    DecimalInputField("Обхват бицепса", m.upperArmCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(upperArmCircumferenceCm = it)) }, Modifier.weight(1f))
                }
                if (proj.construction == ConstructionType.SET_IN) {
                    DecimalInputField("Высота оката рукава", m.sleeveCapHeightCm, "см", { viewModel.updateMeasurements(m.copy(sleeveCapHeightCm = it)) }, Modifier.fillMaxWidth())
                }
            }

            OutlinedTextField(
                value = proj.notes,
                onValueChange = { notes -> viewModel.updateActiveProject { it.copy(notes = notes) } },
                label = { Text("Заметки (пряжа, спицы/плотность машины)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DesignerPreviewPane(
    pattern: CalculatedPattern,
    settings: AppSettings,
    unitMode: DrawingUnitMode,
    onUnitChange: (DrawingUnitMode) -> Unit,
    onExportPdf: () -> Unit,
    onOpenFullBlueprint: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleCollapse: (() -> Unit)? = null,
    isCollapsed: Boolean = false,
) {
    Column(modifier = modifier.padding(12.dp)) {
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
            ) {
                DrawingUnitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = unitMode == mode,
                        onClick = { onUnitChange(mode) },
                        label = { Text(mode.titleRu) },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (onToggleCollapse != null && !isCollapsed) {
                TextButton(onClick = onToggleCollapse) {
                    Icon(Icons.Default.ExpandLess, contentDescription = null)
                    Text("Свернуть")
                }
                Spacer(Modifier.width(4.dp))
            }
            Button(onClick = onExportPdf) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("PDF выкройка")
            }
        }

        if (pattern.warnings.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${pattern.warnings.first().title}: ${pattern.warnings.first().message}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PatternCanvasView(
                    pattern = pattern,
                    selectedPiece = null,
                    style = settings.blueprintStyle,
                    unitMode = unitMode,
                    showGrid = settings.showGrid,
                    modifier = Modifier.fillMaxSize(),
                )
                AssistChip(
                    onClick = onOpenFullBlueprint,
                    label = { Text("На весь экран") },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pattern.pieces.forEach { piece ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            "${piece.title}${if (piece.quantity > 1) " ×${piece.quantity}" else ""}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            "Набор ${piece.castOnStitches} п. • ${piece.totalRows} р. • ${String.format(Locale.US, "%.1f×%.1f", piece.maxWidthCm, piece.maxHeightCm)} см",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}
