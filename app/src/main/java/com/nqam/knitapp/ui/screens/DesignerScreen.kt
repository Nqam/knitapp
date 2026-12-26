package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.domain.engine.PieceSplitter
import com.nqam.knitapp.domain.model.CalculatedPattern
import com.nqam.knitapp.domain.model.ConstructionType
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.GarmentGender
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.domain.model.MeasurementField
import com.nqam.knitapp.domain.model.NecklineType
import com.nqam.knitapp.domain.model.SizePreset
import com.nqam.knitapp.domain.model.WarningSeverity
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.adaptive.LayoutClass
import com.nqam.knitapp.ui.components.AbbreviationsFootnoteCard
import com.nqam.knitapp.ui.components.AbbreviationsGlossaryDialog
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
    onSaveProjectFile: () -> Unit = {},
    onOpenProjectFile: () -> Unit = {},
) {
    var showSwatchDialog by remember { mutableStateOf(false) }
    var showGlossaryDialog by remember { mutableStateOf(false) }
    var focusedField by remember { mutableStateOf<MeasurementField?>(null) }

    if (showSwatchDialog) {
        SwatchCalculatorDialog(
            onDismiss = { showSwatchDialog = false },
            onApply = { pp, pr ->
                viewModel.updateGauge(pattern.project.gauge.copy(stitchesPerCm = pp, rowsPerCm = pr))
            },
        )
    }

    if (showGlossaryDialog) {
        AbbreviationsGlossaryDialog(onDismiss = { showGlossaryDialog = false })
    }

    val onFieldFocus: (MeasurementField, Boolean) -> Unit = { field, isFocused ->
        if (isFocused) {
            focusedField = field
        } else if (focusedField == field) {
            focusedField = null
        }
    }

    val fieldWarnings: Map<MeasurementField, WarningSeverity> = remember(pattern.warnings) {
        val map = mutableMapOf<MeasurementField, WarningSeverity>()
        for (w in pattern.warnings) {
            for (f in w.affectedFields) {
                val existing = map[f]
                if (existing == null || w.severity.ordinal > existing.ordinal) {
                    map[f] = w.severity
                }
            }
        }
        map
    }

    when (layoutInfo.layoutClass) {
        LayoutClass.TABLET_LANDSCAPE -> {
            val leftWidth = (layoutInfo.widthDp * 0.39f).coerceIn(360.dp, 470.dp)
            Row(modifier = Modifier.fillMaxSize()) {
                DesignerInputPanel(
                    viewModel = viewModel,
                    pattern = pattern,
                    columns = 2,
                    onOpenSwatch = { showSwatchDialog = true },
                    onOpenGlossary = { showGlossaryDialog = true },
                    onSaveProjectFile = onSaveProjectFile,
                    onOpenProjectFile = onOpenProjectFile,
                    onFieldFocus = onFieldFocus,
                    fieldWarnings = fieldWarnings,
                    modifier = Modifier
                        .width(leftWidth)
                        .fillMaxHeight(),
                )
                VerticalDivider()
                DesignerPreviewPane(
                    pattern = pattern,
                    settings = settings,
                    unitMode = unitMode,
                    highlightedField = focusedField,
                    onHighlightField = { focusedField = it },
                    onUnitChange = viewModel::setDrawingUnit,
                    onExportPdf = onExportPdf,
                    onOpenFullBlueprint = onOpenFullBlueprint,
                    onAddSplitLine = viewModel::addSplitLine,
                    onMoveSplitLine = viewModel::updateSplitLine,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        LayoutClass.TABLET_PORTRAIT -> {
            var previewExpanded by rememberSaveable { mutableStateOf(true) }
            val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val previewHeight = if (imeVisible) {
                (layoutInfo.heightDp * 0.24f).coerceIn(190.dp, 260.dp)
            } else {
                (layoutInfo.heightDp * 0.36f).coerceIn(280.dp, 420.dp)
            }
            val cols = if (layoutInfo.widthDp >= 720.dp) 3 else 2

            Column(modifier = Modifier.fillMaxSize()) {
                if (previewExpanded) {
                    DesignerPreviewPane(
                        pattern = pattern,
                        settings = settings,
                        unitMode = unitMode,
                        highlightedField = focusedField,
                        onHighlightField = { focusedField = it },
                        onUnitChange = viewModel::setDrawingUnit,
                        onExportPdf = onExportPdf,
                        onOpenFullBlueprint = onOpenFullBlueprint,
                        onAddSplitLine = viewModel::addSplitLine,
                        onMoveSplitLine = viewModel::updateSplitLine,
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
                    onOpenGlossary = { showGlossaryDialog = true },
                    onSaveProjectFile = onSaveProjectFile,
                    onOpenProjectFile = onOpenProjectFile,
                    onFieldFocus = onFieldFocus,
                    fieldWarnings = fieldWarnings,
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
                        onOpenGlossary = { showGlossaryDialog = true },
                        onSaveProjectFile = onSaveProjectFile,
                        onOpenProjectFile = onOpenProjectFile,
                        onFieldFocus = onFieldFocus,
                        fieldWarnings = fieldWarnings,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    DesignerPreviewPane(
                        pattern = pattern,
                        settings = settings,
                        unitMode = unitMode,
                        highlightedField = focusedField,
                        onHighlightField = { focusedField = it },
                        onUnitChange = viewModel::setDrawingUnit,
                        onExportPdf = onExportPdf,
                        onOpenFullBlueprint = onOpenFullBlueprint,
                        onAddSplitLine = viewModel::addSplitLine,
                        onMoveSplitLine = viewModel::updateSplitLine,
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
    onOpenGlossary: () -> Unit,
    onSaveProjectFile: () -> Unit,
    onOpenProjectFile: () -> Unit,
    onFieldFocus: (MeasurementField, Boolean) -> Unit,
    fieldWarnings: Map<MeasurementField, WarningSeverity>,
    modifier: Modifier = Modifier,
) {
    val proj = pattern.project
    val m = proj.measurements
    val g = proj.gauge
    val focusManager = LocalFocusManager.current
    var pendingSizePreset by remember { mutableStateOf<SizePreset?>(null) }

    Surface(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState()),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Параметры свитера", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onSaveProjectFile) {
                    Icon(Icons.Default.Save, contentDescription = "Сохранить проект в файл")
                }
                IconButton(onClick = onOpenProjectFile) {
                    Icon(Icons.Default.FileOpen, contentDescription = "Открыть проект из файла")
                }
                IconButton(onClick = onOpenGlossary) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Сноски и сокращения")
                }
            }

            OutlinedTextField(
                value = proj.name,
                onValueChange = { name -> viewModel.updateActiveProject { it.copy(name = name) } },
                label = { Text("Название модели") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("Типаж свитера")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                GarmentGender.entries.forEachIndexed { index, gender ->
                    SegmentedButton(
                        selected = proj.gender == gender,
                        onClick = { viewModel.setGender(gender) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = GarmentGender.entries.size,
                        ),
                    ) {
                        Text(gender.titleRu)
                    }
                }
            }

            SectionTitle("Типовой размер")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SizePreset.entries.forEach { preset ->
                    key(preset) {
                        val isSelected = proj.sizePreset == preset
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                focusManager.clearFocus(force = true)
                                if (preset == SizePreset.CUSTOM) {
                                    viewModel.applySizePreset(preset)
                                } else if (preset != proj.sizePreset) {
                                    pendingSizePreset = preset
                                }
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                            label = {
                                val label = if (preset == SizePreset.CUSTOM) {
                                    preset.titleRu
                                } else {
                                    "${preset.titleRu} (${preset.euSize})"
                                }
                                Text(label)
                            },
                        )
                    }
                }
            }
            pendingSizePreset?.let { targetPreset ->
                AlertDialog(
                    onDismissRequest = { pendingSizePreset = null },
                    title = { Text("Применить типовой размер ${targetPreset.titleRu} (${targetPreset.euSize})?") },
                    text = {
                        Text(
                            "Текущие введённые мерки будут заменены стандартными параметрами для выбранного размера (${proj.gender.titleRu.lowercase()})."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.applySizePreset(targetPreset)
                                pendingSizePreset = null
                            }
                        ) {
                            Text("Применить")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingSizePreset = null }) {
                            Text("Отмена")
                        }
                    },
                )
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

            PieceSplittingSection(
                pattern = pattern,
                pieceSplitLines = proj.pieceSplitLines,
                onAddSplitLine = viewModel::addSplitLine,
                onUpdateSplitLine = viewModel::updateSplitLine,
                onRemoveSplitLine = viewModel::removeSplitLine,
            )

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
                    warningSeverity = fieldWarnings[MeasurementField.GAUGE],
                    onFocusChange = { onFieldFocus(MeasurementField.GAUGE, it) },
                    modifier = Modifier.weight(1f),
                )
                DecimalInputField(
                    label = "Рядов в 1 см (Пр)",
                    value = g.rowsPerCm,
                    suffix = "р.",
                    decimals = 2,
                    onValueChange = { viewModel.updateGauge(g.copy(rowsPerCm = it)) },
                    warningSeverity = fieldWarnings[MeasurementField.GAUGE],
                    onFocusChange = { onFieldFocus(MeasurementField.GAUGE, it) },
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "* Пп / Пр — плотность по образцу после ВТО (стирки и отпаривания).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            SectionTitle("Мерки корпуса (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват груди (Ог)", m.chestCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(chestCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.CHEST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.CHEST_WIDTH, it) })
                    DecimalInputField("Свобода (Пр_об)", m.easeCm, "см", { viewModel.updateMeasurements(m.copy(easeCm = it)) }, Modifier.weight(1f), allowNegative = true, warningSeverity = fieldWarnings[MeasurementField.CHEST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.CHEST_WIDTH, it) })
                    DecimalInputField("Обхват низа", m.hemCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(hemCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.HEM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.HEM_WIDTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина изделия", m.totalLengthCm, "см", { viewModel.updateMeasurements(m.copy(totalLengthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.TOTAL_LENGTH], onFocusChange = { onFieldFocus(MeasurementField.TOTAL_LENGTH, it) })
                    DecimalInputField("Резинка низа", m.hemRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(hemRibHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.HEM_RIB_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.HEM_RIB_HEIGHT, it) })
                    DecimalInputField("Глубина проймы", m.armholeDepthCm, "см", { viewModel.updateMeasurements(m.copy(armholeDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.ARMHOLE_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.ARMHOLE_DEPTH, it) })
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват груди (Ог)", m.chestCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(chestCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.CHEST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.CHEST_WIDTH, it) })
                    DecimalInputField("Свобода (Пр_об)", m.easeCm, "см", { viewModel.updateMeasurements(m.copy(easeCm = it)) }, Modifier.weight(1f), allowNegative = true, warningSeverity = fieldWarnings[MeasurementField.CHEST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.CHEST_WIDTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват низа", m.hemCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(hemCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.HEM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.HEM_WIDTH, it) })
                    DecimalInputField("Длина изделия", m.totalLengthCm, "см", { viewModel.updateMeasurements(m.copy(totalLengthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.TOTAL_LENGTH], onFocusChange = { onFieldFocus(MeasurementField.TOTAL_LENGTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Резинка низа", m.hemRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(hemRibHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.HEM_RIB_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.HEM_RIB_HEIGHT, it) })
                    DecimalInputField("Глубина проймы", m.armholeDepthCm, "см", { viewModel.updateMeasurements(m.copy(armholeDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.ARMHOLE_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.ARMHOLE_DEPTH, it) })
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
                DecimalInputField("Обхват талии", m.waistCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(waistCircumferenceCm = it)) }, Modifier.fillMaxWidth(), warningSeverity = fieldWarnings[MeasurementField.WAIST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.WAIST_WIDTH, it) })
            }

            SectionTitle("Плечо и горловина (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина плеча", m.shoulderWidthCm, "см", { viewModel.updateMeasurements(m.copy(shoulderWidthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SHOULDER_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.SHOULDER_WIDTH, it) })
                    DecimalInputField("Скос плеча", m.shoulderSlopeCm, "см", { viewModel.updateMeasurements(m.copy(shoulderSlopeCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SHOULDER_SLOPE], onFocusChange = { onFieldFocus(MeasurementField.SHOULDER_SLOPE, it) })
                    DecimalInputField("Ширина горл.", m.neckWidthCm, "см", { viewModel.updateMeasurements(m.copy(neckWidthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.NECK_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.NECK_WIDTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Глубина переда", m.frontNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(frontNeckDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.FRONT_NECK_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.FRONT_NECK_DEPTH, it) })
                    DecimalInputField("Росток спинки", m.backNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(backNeckDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.BACK_NECK_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.BACK_NECK_DEPTH, it) })
                    if (proj.neckline == NecklineType.TURTLENECK) {
                        DecimalInputField("Высота стойки", m.collarHeightCm, "см", { viewModel.updateMeasurements(m.copy(collarHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.COLLAR_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.COLLAR_HEIGHT, it) })
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина плеча", m.shoulderWidthCm, "см", { viewModel.updateMeasurements(m.copy(shoulderWidthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SHOULDER_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.SHOULDER_WIDTH, it) })
                    DecimalInputField("Скос плеча", m.shoulderSlopeCm, "см", { viewModel.updateMeasurements(m.copy(shoulderSlopeCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SHOULDER_SLOPE], onFocusChange = { onFieldFocus(MeasurementField.SHOULDER_SLOPE, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Ширина горл.", m.neckWidthCm, "см", { viewModel.updateMeasurements(m.copy(neckWidthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.NECK_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.NECK_WIDTH, it) })
                    DecimalInputField("Глубина переда", m.frontNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(frontNeckDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.FRONT_NECK_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.FRONT_NECK_DEPTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Росток спинки", m.backNeckDepthCm, "см", { viewModel.updateMeasurements(m.copy(backNeckDepthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.BACK_NECK_DEPTH], onFocusChange = { onFieldFocus(MeasurementField.BACK_NECK_DEPTH, it) })
                    if (proj.neckline == NecklineType.TURTLENECK) {
                        DecimalInputField("Высота стойки", m.collarHeightCm, "см", { viewModel.updateMeasurements(m.copy(collarHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.COLLAR_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.COLLAR_HEIGHT, it) })
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            SectionTitle("Рукав (см)")
            if (columns >= 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина рукава", m.sleeveLengthCm, "см", { viewModel.updateMeasurements(m.copy(sleeveLengthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SLEEVE_LENGTH], onFocusChange = { onFieldFocus(MeasurementField.SLEEVE_LENGTH, it) })
                    DecimalInputField("Манжета", m.cuffRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(cuffRibHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.CUFF_RIB_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.CUFF_RIB_HEIGHT, it) })
                    DecimalInputField("Обхват запястья", m.wristCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(wristCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.WRIST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.WRIST_WIDTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват бицепса", m.upperArmCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(upperArmCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.UPPER_ARM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.UPPER_ARM_WIDTH, it) })
                    DecimalInputField("Свобода рукава", m.sleeveEaseCm, "см", { viewModel.updateMeasurements(m.copy(sleeveEaseCm = it)) }, Modifier.weight(1f), allowNegative = true, warningSeverity = fieldWarnings[MeasurementField.UPPER_ARM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.UPPER_ARM_WIDTH, it) })
                    if (proj.construction == ConstructionType.SET_IN) {
                        DecimalInputField("Высота оката", m.sleeveCapHeightCm, "см", { viewModel.updateMeasurements(m.copy(sleeveCapHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SLEEVE_CAP_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.SLEEVE_CAP_HEIGHT, it) })
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Длина рукава", m.sleeveLengthCm, "см", { viewModel.updateMeasurements(m.copy(sleeveLengthCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SLEEVE_LENGTH], onFocusChange = { onFieldFocus(MeasurementField.SLEEVE_LENGTH, it) })
                    DecimalInputField("Манжета", m.cuffRibHeightCm, "см", { viewModel.updateMeasurements(m.copy(cuffRibHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.CUFF_RIB_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.CUFF_RIB_HEIGHT, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Обхват запястья", m.wristCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(wristCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.WRIST_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.WRIST_WIDTH, it) })
                    DecimalInputField("Обхват бицепса", m.upperArmCircumferenceCm, "см", { viewModel.updateMeasurements(m.copy(upperArmCircumferenceCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.UPPER_ARM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.UPPER_ARM_WIDTH, it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalInputField("Свобода рукава", m.sleeveEaseCm, "см", { viewModel.updateMeasurements(m.copy(sleeveEaseCm = it)) }, Modifier.weight(1f), allowNegative = true, warningSeverity = fieldWarnings[MeasurementField.UPPER_ARM_WIDTH], onFocusChange = { onFieldFocus(MeasurementField.UPPER_ARM_WIDTH, it) })
                    if (proj.construction == ConstructionType.SET_IN) {
                        DecimalInputField("Высота оката", m.sleeveCapHeightCm, "см", { viewModel.updateMeasurements(m.copy(sleeveCapHeightCm = it)) }, Modifier.weight(1f), warningSeverity = fieldWarnings[MeasurementField.SLEEVE_CAP_HEIGHT], onFocusChange = { onFieldFocus(MeasurementField.SLEEVE_CAP_HEIGHT, it) })
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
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

            AbbreviationsFootnoteCard()
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun DesignerPreviewPane(
    pattern: CalculatedPattern,
    settings: AppSettings,
    unitMode: DrawingUnitMode,
    highlightedField: MeasurementField?,
    onHighlightField: (MeasurementField?) -> Unit,
    onUnitChange: (DrawingUnitMode) -> Unit,
    onExportPdf: () -> Unit,
    onOpenFullBlueprint: () -> Unit,
    onAddSplitLine: (pieceId: String, maxStitches: Int) -> Unit,
    onMoveSplitLine: (pieceId: String, cutIndex: Int, newStitch: Int, maxStitches: Int) -> Unit,
    modifier: Modifier = Modifier,
    onToggleCollapse: (() -> Unit)? = null,
    isCollapsed: Boolean = false,
) {
    var warningsExpanded by rememberSaveable { mutableStateOf(false) }
    var warningsHidden by rememberSaveable { mutableStateOf(false) }
    var selectedPreviewBaseId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPreviewPiece = pattern.basePieces.firstOrNull { it.id == selectedPreviewBaseId }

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

        if (pattern.warnings.isNotEmpty() && warningsHidden) {
            Spacer(Modifier.height(6.dp))
            AssistChip(
                onClick = { warningsHidden = false },
                leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null) },
                label = { Text("Рекомендации скрыты (${pattern.warnings.size}) — показать") },
            )
        } else if (pattern.warnings.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            val hasSevere = pattern.warnings.any { it.severity != WarningSeverity.INFO }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (hasSevere) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (hasSevere) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Рекомендации по посадке (${pattern.warnings.size}): ${pattern.warnings.first().title}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pattern.warnings.size > 1) {
                                TextButton(onClick = { warningsExpanded = !warningsExpanded }) {
                                    Text(if (warningsExpanded) "Свернуть" else "Все (${pattern.warnings.size})")
                                }
                            }
                            TextButton(onClick = { warningsHidden = true }) {
                                Icon(Icons.Default.VisibilityOff, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Скрыть")
                            }
                        }
                    }

                    val shownWarnings = if (warningsExpanded) pattern.warnings else listOf(pattern.warnings.first())
                    shownWarnings.forEachIndexed { idx, w ->
                        if (idx > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            Text(
                                text = w.title,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Text(w.message, style = MaterialTheme.typography.bodyMedium)
                        if (w.consequences.isNotBlank()) {
                            Text(
                                text = "Последствия: ${w.consequences}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (w.severity == WarningSeverity.INFO) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                        if (w.recommendation.isNotBlank()) {
                            Text(
                                text = "Совет: ${w.recommendation}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (w.affectedFields.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                w.affectedFields.forEach { f ->
                                    FilterChip(
                                        selected = highlightedField == f,
                                        onClick = {
                                            onHighlightField(if (highlightedField == f) null else f)
                                        },
                                        label = { Text("Показать: ${f.titleRu}") },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = selectedPreviewPiece == null,
                onClick = { selectedPreviewBaseId = null },
                label = { Text("Все детали") },
            )
            pattern.basePieces.forEach { basePiece ->
                val cutsCount = pattern.project.pieceSplitLines[basePiece.id].orEmpty().size
                val suffix = if (cutsCount > 0) " (${cutsCount + 1} ч.)" else ""
                FilterChip(
                    selected = selectedPreviewBaseId == basePiece.id,
                    onClick = { selectedPreviewBaseId = basePiece.id },
                    label = { Text("${basePiece.title}$suffix") },
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PatternCanvasView(
                    pattern = pattern,
                    selectedPiece = selectedPreviewPiece,
                    style = settings.blueprintStyle,
                    unitMode = unitMode,
                    showGrid = settings.showGrid,
                    highlightedField = highlightedField,
                    pieceSplitLines = pattern.project.pieceSplitLines,
                    interactiveSplitEnabled = true,
                    useBasePiecesInGrid = true,
                    onAddSplitLine = onAddSplitLine,
                    onMoveSplitLine = onMoveSplitLine,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PieceSplittingSection(
    pattern: CalculatedPattern,
    pieceSplitLines: Map<String, List<Int>>,
    onAddSplitLine: (pieceId: String, maxStitches: Int) -> Unit,
    onUpdateSplitLine: (pieceId: String, cutIndex: Int, newStitch: Int, maxStitches: Int) -> Unit,
    onRemoveSplitLine: (pieceId: String, cutIndex: Int) -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionTitle("Разделение деталей на части")
        Text(
            text = "Добавьте отсечение для любой детали (кнопка на чертеже или ниже). " +
                "При каждом отсечении добавляется по +1 п. на шов с каждой стороны.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            pattern.basePieces.forEach { piece ->
                val isWide = piece.maxStitches > PieceSplitter.MACHINE_MAX_NEEDLES
                AssistChip(
                    onClick = { onAddSplitLine(piece.id, piece.maxStitches) },
                    leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null) },
                    label = {
                        val warn = if (isWide) " !" else ""
                        Text("+ ${piece.title} (${piece.maxStitches} п.)$warn")
                    },
                )
            }
        }

        for (piece in pattern.basePieces) {
            val cuts = PieceSplitter.sanitizeCuts(pieceSplitLines[piece.id].orEmpty(), piece.maxStitches)
            if (cuts.isEmpty()) continue

            val partsPreview = PieceSplitter.previewPartWidths(piece.maxStitches, cuts)
            val hasOversizedPart = partsPreview.any { it.totalStitches > PieceSplitter.MACHINE_MAX_NEEDLES }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (hasOversizedPart) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    },
                ),
                border = BorderStroke(
                    1.dp,
                    if (hasOversizedPart) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${piece.title} (${partsPreview.size} ч.)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        TextButton(onClick = { onAddSplitLine(piece.id, piece.maxStitches) }) {
                            Text("+ Линия")
                        }
                    }

                    cuts.forEachIndexed { idx, cutSts ->
                        var fieldText by remember(piece.id, idx, cutSts) {
                            mutableStateOf(cutSts.toString())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = fieldText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    fieldText = digits
                                    digits.toIntOrNull()?.let { v ->
                                        onUpdateSplitLine(piece.id, idx, v, piece.maxStitches)
                                    }
                                },
                                label = { Text("Линия ${idx + 1} (петля)") },
                                suffix = { Text("п.") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { state ->
                                        if (state.isFocused) {
                                            scope.launch { bringIntoViewRequester.bringIntoView() }
                                        }
                                    },
                            )
                            IconButton(onClick = { onRemoveSplitLine(piece.id, idx) }) {
                                Icon(Icons.Default.Close, contentDescription = "Удалить линию")
                            }
                        }
                    }

                    val summaryText = partsPreview.joinToString(" • ") { p ->
                        val seam = p.leftSeamStitches + p.rightSeamStitches
                        "№${p.partNumber}: ${p.totalStitches} п. (+$seam ш.)"
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasOversizedPart) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
