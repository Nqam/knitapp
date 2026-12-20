package com.nqam.knitapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.nqam.knitapp.data.ColorPalette

object ColorPalettes {

    fun previewColors(palette: ColorPalette): Pair<Color, Color> = when (palette) {
        ColorPalette.WARM_WOOL -> Color(0xFF9B4D3A) to Color(0xFFF6EFE7)
        ColorPalette.NORDIC_SLATE -> Color(0xFF3B5998) to Color(0xFFEDF2F7)
        ColorPalette.FOREST_SAGE -> Color(0xFF3B6E52) to Color(0xFFEEF3EE)
        ColorPalette.LAVENDER_YARN -> Color(0xFF6B4C8C) to Color(0xFFF4EFF9)
        ColorPalette.BLUEPRINT_NAVY -> Color(0xFF1D4E89) to Color(0xFFEAF2FA)
    }

    fun schemeFor(palette: ColorPalette, dark: Boolean): ColorScheme = when (palette) {
        ColorPalette.WARM_WOOL -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFE69A86),
                onPrimary = Color(0xFF4A1A0E),
                primaryContainer = Color(0xFF6D2E1E),
                onPrimaryContainer = Color(0xFFFFDAD0),
                secondary = Color(0xFFD4B59E),
                background = Color(0xFF1A1412),
                surface = Color(0xFF211A17),
                surfaceVariant = Color(0xFF332924),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF9B4D3A),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFF9DDD5),
                onPrimaryContainer = Color(0xFF3D1409),
                secondary = Color(0xFF6E574A),
                background = Color(0xFFFCF9F5),
                surface = Color(0xFFFFFDF9),
                surfaceVariant = Color(0xFFF1E8E0),
            )
        }

        ColorPalette.NORDIC_SLATE -> if (dark) {
            darkColorScheme(
                primary = Color(0xFF9BB8F3),
                onPrimary = Color(0xFF12264A),
                primaryContainer = Color(0xFF243F72),
                onPrimaryContainer = Color(0xFFD9E5FF),
                secondary = Color(0xFF9AB4C7),
                background = Color(0xFF11161E),
                surface = Color(0xFF171D28),
                surfaceVariant = Color(0xFF252E3E),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF3B5998),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDCE6FA),
                onPrimaryContainer = Color(0xFF11234A),
                secondary = Color(0xFF4F647A),
                background = Color(0xFFF7F9FC),
                surface = Color.White,
                surfaceVariant = Color(0xFFE7ECF4),
            )
        }

        ColorPalette.FOREST_SAGE -> if (dark) {
            darkColorScheme(
                primary = Color(0xFF8FD0A9),
                onPrimary = Color(0xFF0E3822),
                primaryContainer = Color(0xFF215238),
                onPrimaryContainer = Color(0xFFC5F2D6),
                secondary = Color(0xFFB0C9B8),
                background = Color(0xFF111714),
                surface = Color(0xFF171F1B),
                surfaceVariant = Color(0xFF26332C),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF3B6E52),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD5EDE0),
                onPrimaryContainer = Color(0xFF0E331F),
                secondary = Color(0xFF566E60),
                background = Color(0xFFF7FAF8),
                surface = Color.White,
                surfaceVariant = Color(0xFFE5EFE9),
            )
        }

        ColorPalette.LAVENDER_YARN -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFD2B2F5),
                onPrimary = Color(0xFF371C57),
                primaryContainer = Color(0xFF513375),
                onPrimaryContainer = Color(0xFFEFDFFF),
                secondary = Color(0xFFC4B3D6),
                background = Color(0xFF17131D),
                surface = Color(0xFF1E1926),
                surfaceVariant = Color(0xFF2E263A),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF6B4C8C),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEBDDFB),
                onPrimaryContainer = Color(0xFF2A1442),
                secondary = Color(0xFF6C5B7B),
                background = Color(0xFFFAF7FD),
                surface = Color.White,
                surfaceVariant = Color(0xFFEDE6F5),
            )
        }

        ColorPalette.BLUEPRINT_NAVY -> if (dark) {
            darkColorScheme(
                primary = Color(0xFF81B9F5),
                onPrimary = Color(0xFF0B294A),
                primaryContainer = Color(0xFF154070),
                onPrimaryContainer = Color(0xFFD1E7FF),
                secondary = Color(0xFF9AC2E6),
                background = Color(0xFF0D1520),
                surface = Color(0xFF131E2E),
                surfaceVariant = Color(0xFF1F3047),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF1D4E89),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD4E6FA),
                onPrimaryContainer = Color(0xFF0A2444),
                secondary = Color(0xFF3D648E),
                background = Color(0xFFF5F8FC),
                surface = Color.White,
                surfaceVariant = Color(0xFFE1EBF5),
            )
        }
    }
}
