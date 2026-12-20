package com.nqam.knitapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nqam.knitapp.data.AppFontFamily

object AppTypography {

    fun build(fontChoice: AppFontFamily, scale: Float): Typography {
        val headingFamily = when (fontChoice) {
            AppFontFamily.SANS_SERIF -> FontFamily.SansSerif
            AppFontFamily.SERIF -> FontFamily.Serif
            AppFontFamily.MONOSPACE -> FontFamily.Monospace
            AppFontFamily.EDITORIAL_ROUNDED -> FontFamily.Serif
        }
        val bodyFamily = when (fontChoice) {
            AppFontFamily.SANS_SERIF -> FontFamily.SansSerif
            AppFontFamily.SERIF -> FontFamily.Serif
            AppFontFamily.MONOSPACE -> FontFamily.Monospace
            AppFontFamily.EDITORIAL_ROUNDED -> FontFamily.SansSerif
        }
        val letterSpacingDelta = if (fontChoice == AppFontFamily.EDITORIAL_ROUNDED) 0.25.sp else 0.sp

        return Typography(
            headlineLarge = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (26f * scale).sp,
                lineHeight = (32f * scale).sp,
                letterSpacing = letterSpacingDelta,
            ),
            headlineMedium = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (22f * scale).sp,
                lineHeight = (28f * scale).sp,
                letterSpacing = letterSpacingDelta,
            ),
            titleLarge = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (19f * scale).sp,
                lineHeight = (25f * scale).sp,
            ),
            titleMedium = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (16f * scale).sp,
                lineHeight = (22f * scale).sp,
            ),
            bodyLarge = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (15f * scale).sp,
                lineHeight = (21f * scale).sp,
            ),
            bodyMedium = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (13.5f * scale).sp,
                lineHeight = (19f * scale).sp,
            ),
            labelLarge = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (13.5f * scale).sp,
                lineHeight = (18f * scale).sp,
            ),
            labelSmall = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (11f * scale).sp,
                lineHeight = (15f * scale).sp,
            ),
        )
    }
}
