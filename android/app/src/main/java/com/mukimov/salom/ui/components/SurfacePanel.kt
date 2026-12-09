package com.mukimov.salom.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme

/** Однотонная панель (нижнее меню, плавающие панели). Цвета — из SalomTheme.colors. */
@Composable
internal fun Modifier.surfacePanel(shape: RoundedCornerShape): Modifier {
    val colors = SalomTheme.colors
    return clip(shape)
        .background(colors.panel)
        .border(1.dp, colors.panelBorder, shape)
}
