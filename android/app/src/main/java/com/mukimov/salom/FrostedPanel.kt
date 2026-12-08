package com.mukimov.salom

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Однотонная поверхность без стеклянного эффекта и бликов. */
@Composable
internal fun Modifier.frostedPanel(shape: RoundedCornerShape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.red < .5f
    val surfaceColor = if (dark) Color(0xFF161616) else Color.White
    val borderColor = if (dark) colors.onSurface.copy(alpha = .15f) else colors.outlineVariant.copy(alpha = .8f)
    return clip(shape)
        .background(surfaceColor)
        .border(1.dp, borderColor, shape)
}
