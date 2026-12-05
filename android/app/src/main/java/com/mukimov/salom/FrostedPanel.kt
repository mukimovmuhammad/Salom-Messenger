package com.mukimov.salom

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** A translucent surface with a lighter top edge for controls over the chat wallpaper. */
@Composable
internal fun Modifier.frostedPanel(shape: RoundedCornerShape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.red < .5f
    val top = lerp(colors.surfaceVariant, colors.onSurface, if (dark) .12f else .035f)
    return clip(shape)
        .background(Brush.verticalGradient(listOf(top.copy(alpha = .90f), colors.surface.copy(alpha = .97f))))
        .border(1.dp, colors.onSurface.copy(alpha = if (dark) .19f else .13f), shape)
}
