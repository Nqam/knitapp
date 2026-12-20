package com.nqam.knitapp.ui.adaptive

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class LayoutClass {
    TABLET_LANDSCAPE,
    TABLET_PORTRAIT,
    COMPACT_PHONE,
}

data class AdaptiveLayoutInfo(
    val layoutClass: LayoutClass,
    val widthDp: Dp,
    val heightDp: Dp,
    val isLandscape: Boolean,
) {
    val isTabletLandscape: Boolean get() = layoutClass == LayoutClass.TABLET_LANDSCAPE
    val isTabletPortrait: Boolean get() = layoutClass == LayoutClass.TABLET_PORTRAIT
    val isTablet: Boolean get() = layoutClass != LayoutClass.COMPACT_PHONE

    companion object {
        fun fromConstraints(maxWidth: Dp, maxHeight: Dp): AdaptiveLayoutInfo {
            val isLandscape = maxWidth > maxHeight
            val layoutClass = when {
                isLandscape && maxWidth >= 800.dp -> LayoutClass.TABLET_LANDSCAPE
                !isLandscape && maxWidth >= 560.dp -> LayoutClass.TABLET_PORTRAIT
                else -> LayoutClass.COMPACT_PHONE
            }
            return AdaptiveLayoutInfo(
                layoutClass = layoutClass,
                widthDp = maxWidth,
                heightDp = maxHeight,
                isLandscape = isLandscape,
            )
        }
    }
}
