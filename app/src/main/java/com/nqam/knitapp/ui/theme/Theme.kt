package com.nqam.knitapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.nqam.knitapp.data.AppSettings
import com.nqam.knitapp.data.ThemeMode

@Composable
fun KnitAppTheme(
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = ColorPalettes.schemeFor(settings.colorPalette, dark)
    val typography = AppTypography.build(settings.fontFamily, settings.fontScale.scale)

    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        content = content,
    )
}
