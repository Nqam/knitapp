package com.nqam.knitapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nqam.knitapp.BuildConfig
import com.nqam.knitapp.data.AppFontFamily
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.data.ColorPalette
import com.nqam.knitapp.data.FontScaleOption
import com.nqam.knitapp.data.ThemeMode
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.drawing.BlueprintStyle
import com.nqam.knitapp.ui.adaptive.AdaptiveLayoutInfo
import com.nqam.knitapp.ui.theme.ColorPalettes
import com.nqam.knitapp.ui.viewmodel.MainViewModel
import com.nqam.knitapp.ui.viewmodel.UpdateUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    updateState: UpdateUiState,
    layoutInfo: AdaptiveLayoutInfo,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (layoutInfo.isTabletLandscape) {
            Text(
                "Настройки и кастомизация",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppearanceCard(viewModel, settings)
                    BlueprintDefaultsCard(viewModel, settings)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    UpdatesCard(viewModel, settings, updateState)
                }
            }
        } else {
            Column(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Настройки и кастомизация", style = MaterialTheme.typography.headlineMedium)
                AppearanceCard(viewModel, settings)
                BlueprintDefaultsCard(viewModel, settings)
                UpdatesCard(viewModel, settings, updateState)
            }
        }
    }
}

@Composable
private fun AppearanceCard(
    viewModel: MainViewModel,
    settings: AppSettings,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Внешний вид и шрифты", style = MaterialTheme.typography.titleLarge)

            Text("Тема оформления", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.titleRu) },
                    )
                }
            }

            Text("Цветовая палитра", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ColorPalette.entries.forEach { palette ->
                    val (accent, bg) = ColorPalettes.previewColors(palette)
                    val selected = settings.colorPalette == palette
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { viewModel.updateSettings { it.copy(colorPalette = palette) } }
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = MaterialTheme.shapes.medium,
                            )
                            .padding(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .border(4.dp, accent, CircleShape),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(palette.titleRu, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text("Шрифт интерфейса", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppFontFamily.entries.forEach { font ->
                    FilterChip(
                        selected = settings.fontFamily == font,
                        onClick = { viewModel.updateSettings { it.copy(fontFamily = font) } },
                        label = { Text(font.titleRu) },
                    )
                }
            }

            Text("Размер текста", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FontScaleOption.entries.forEach { scale ->
                    FilterChip(
                        selected = settings.fontScale == scale,
                        onClick = { viewModel.updateSettings { it.copy(fontScale = scale) } },
                        label = { Text(scale.titleRu) },
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = "Пример текста: 2.2 п./см × 3.0 р./см → Спинка 114 п. (Л57 — 0 — П57)",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun BlueprintDefaultsCard(
    viewModel: MainViewModel,
    settings: AppSettings,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Чертеж и параметры по умолчанию", style = MaterialTheme.typography.titleLarge)

            Text("Стиль чертежа", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlueprintStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.blueprintStyle == style,
                        onClick = { viewModel.updateSettings { it.copy(blueprintStyle = style) } },
                        label = { Text(style.titleRu) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Показывать координатную сетку", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = settings.showGrid,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(showGrid = checked) } },
                )
            }

            Text("Единицы на чертеже", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DrawingUnitMode.entries.forEach { unit ->
                    FilterChip(
                        selected = settings.defaultDrawingUnit == unit,
                        onClick = { viewModel.updateSettings { it.copy(defaultDrawingUnit = unit) } },
                        label = { Text(unit.titleRu) },
                    )
                }
            }

            Text("Режим вязания для новых проектов", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KnittingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.defaultKnittingMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(defaultKnittingMode = mode) } },
                        label = { Text(mode.shortRu) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdatesCard(
    viewModel: MainViewModel,
    settings: AppSettings,
    updateState: UpdateUiState,
) {
    val installMsg by viewModel.installStatusMessage.collectAsStateWithLifecycle()
    val lastCheckText = if (settings.lastUpdateCheckMillis > 0L) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(settings.lastUpdateCheckMillis))
    } else {
        "еще не выполнялась"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Обновления с GitHub", style = MaterialTheme.typography.titleLarge)
            }

            Text(
                text = "Текущая версия: v${BuildConfig.VERSION_NAME} (код ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "Репозиторий: github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Последняя проверка: $lastCheckText",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Проверять обновления при входе", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = settings.autoCheckUpdatesOnStartup,
                    onCheckedChange = { checked -> viewModel.updateSettings { it.copy(autoCheckUpdatesOnStartup = checked) } },
                )
            }

            Button(
                onClick = { viewModel.checkForUpdates(silent = false) },
                enabled = updateState !is UpdateUiState.Checking && updateState !is UpdateUiState.Downloading,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Проверить обновления")
            }

            when (updateState) {
                UpdateUiState.Idle -> Unit
                UpdateUiState.Checking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Проверка релизов на GitHub...")
                    }
                }
                is UpdateUiState.UpToDate -> {
                    Text(
                        "У вас установлена актуальная версия (v${updateState.version}).",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                is UpdateUiState.UpdateAvailable -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Доступна новая версия: ${updateState.release.tagName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(updateState.release.changelog, style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { viewModel.downloadAndInstallUpdate(updateState.release) }) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Скачать и установить APK")
                            }
                        }
                    }
                }
                is UpdateUiState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Загрузка ${updateState.release.tagName}: ${(updateState.progress * 100).toInt()}%")
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                is UpdateUiState.ReadyToInstall -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("APK загружен и проверен.")
                        Button(onClick = { viewModel.installDownloadedApk(updateState.apkFile) }) {
                            Text("Установить ${updateState.release.tagName}")
                        }
                        Text(
                            text = "Подсказка: если Google Play Защита покажет запрос при установке не из Google Play, нажмите «Подробнее» → «Всё равно установить».",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateUiState.Error -> {
                    Text(
                        text = updateState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!installMsg.isNullOrBlank()) {
                Text(
                    text = installMsg!!,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
