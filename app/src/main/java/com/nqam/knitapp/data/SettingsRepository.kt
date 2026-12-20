package com.nqam.knitapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nqam.knitapp.domain.model.DrawingUnitMode
import com.nqam.knitapp.domain.model.KnittingMode
import com.nqam.knitapp.drawing.BlueprintStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "knitapp_settings")

enum class ThemeMode(val titleRu: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Темная"),
}

enum class ColorPalette(val titleRu: String) {
    WARM_WOOL("Теплая шерсть"),
    NORDIC_SLATE("Скандинавский индиго"),
    FOREST_SAGE("Лесной шалфей"),
    LAVENDER_YARN("Лавандовая пряжа"),
    BLUEPRINT_NAVY("Чертежный синий"),
}

enum class AppFontFamily(val titleRu: String) {
    SANS_SERIF("Современный (Sans)"),
    SERIF("Книжный (Serif)"),
    MONOSPACE("Технический (Mono)"),
    EDITORIAL_ROUNDED("Мягкий студийный"),
}

enum class FontScaleOption(val titleRu: String, val scale: Float) {
    COMPACT("Компактный (90%)", 0.90f),
    NORMAL("Стандартный (100%)", 1.00f),
    LARGE("Крупный (115%)", 1.15f),
    XLARGE("Очень крупный (130%)", 1.30f),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: ColorPalette = ColorPalette.WARM_WOOL,
    val fontFamily: AppFontFamily = AppFontFamily.SANS_SERIF,
    val fontScale: FontScaleOption = FontScaleOption.NORMAL,
    val blueprintStyle: BlueprintStyle = BlueprintStyle.PAPER,
    val showGrid: Boolean = true,
    val defaultDrawingUnit: DrawingUnitMode = DrawingUnitMode.BOTH,
    val defaultKnittingMode: KnittingMode = KnittingMode.BOTH,
    val autoCheckUpdatesOnStartup: Boolean = true,
    val lastUpdateCheckMillis: Long = 0L,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val BLUEPRINT_STYLE = stringPreferencesKey("blueprint_style")
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val DRAWING_UNIT = stringPreferencesKey("drawing_unit")
        val KNITTING_MODE = stringPreferencesKey("knitting_mode")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            colorPalette = prefs[Keys.COLOR_PALETTE]?.let { runCatching { ColorPalette.valueOf(it) }.getOrNull() } ?: ColorPalette.WARM_WOOL,
            fontFamily = prefs[Keys.FONT_FAMILY]?.let { runCatching { AppFontFamily.valueOf(it) }.getOrNull() } ?: AppFontFamily.SANS_SERIF,
            fontScale = prefs[Keys.FONT_SCALE]?.let { runCatching { FontScaleOption.valueOf(it) }.getOrNull() } ?: FontScaleOption.NORMAL,
            blueprintStyle = prefs[Keys.BLUEPRINT_STYLE]?.let { runCatching { BlueprintStyle.valueOf(it) }.getOrNull() } ?: BlueprintStyle.PAPER,
            showGrid = prefs[Keys.SHOW_GRID] ?: true,
            defaultDrawingUnit = prefs[Keys.DRAWING_UNIT]?.let { runCatching { DrawingUnitMode.valueOf(it) }.getOrNull() } ?: DrawingUnitMode.BOTH,
            defaultKnittingMode = prefs[Keys.KNITTING_MODE]?.let { runCatching { KnittingMode.valueOf(it) }.getOrNull() } ?: KnittingMode.BOTH,
            autoCheckUpdatesOnStartup = prefs[Keys.AUTO_UPDATE] ?: true,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = AppSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
                colorPalette = prefs[Keys.COLOR_PALETTE]?.let { runCatching { ColorPalette.valueOf(it) }.getOrNull() } ?: ColorPalette.WARM_WOOL,
                fontFamily = prefs[Keys.FONT_FAMILY]?.let { runCatching { AppFontFamily.valueOf(it) }.getOrNull() } ?: AppFontFamily.SANS_SERIF,
                fontScale = prefs[Keys.FONT_SCALE]?.let { runCatching { FontScaleOption.valueOf(it) }.getOrNull() } ?: FontScaleOption.NORMAL,
                blueprintStyle = prefs[Keys.BLUEPRINT_STYLE]?.let { runCatching { BlueprintStyle.valueOf(it) }.getOrNull() } ?: BlueprintStyle.PAPER,
                showGrid = prefs[Keys.SHOW_GRID] ?: true,
                defaultDrawingUnit = prefs[Keys.DRAWING_UNIT]?.let { runCatching { DrawingUnitMode.valueOf(it) }.getOrNull() } ?: DrawingUnitMode.BOTH,
                defaultKnittingMode = prefs[Keys.KNITTING_MODE]?.let { runCatching { KnittingMode.valueOf(it) }.getOrNull() } ?: KnittingMode.BOTH,
                autoCheckUpdatesOnStartup = prefs[Keys.AUTO_UPDATE] ?: true,
                lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            )
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.COLOR_PALETTE] = next.colorPalette.name
            prefs[Keys.FONT_FAMILY] = next.fontFamily.name
            prefs[Keys.FONT_SCALE] = next.fontScale.name
            prefs[Keys.BLUEPRINT_STYLE] = next.blueprintStyle.name
            prefs[Keys.SHOW_GRID] = next.showGrid
            prefs[Keys.DRAWING_UNIT] = next.defaultDrawingUnit.name
            prefs[Keys.KNITTING_MODE] = next.defaultKnittingMode.name
            prefs[Keys.AUTO_UPDATE] = next.autoCheckUpdatesOnStartup
            prefs[Keys.LAST_UPDATE_CHECK] = next.lastUpdateCheckMillis
        }
    }
}
