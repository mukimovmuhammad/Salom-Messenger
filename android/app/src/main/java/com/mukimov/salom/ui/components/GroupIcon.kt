package com.mukimov.salom.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme

/** Значок группы: два человека, передний и задний (контур, как остальные иконки SALOM). */
@Composable
internal fun GroupGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * .085f, cap = StrokeCap.Round)
        // Задний человек — справа, чуть выше.
        drawCircle(color, w * .13f, Offset(w * .68f, h * .3f), style = stroke)
        drawArc(color, 200f, 140f, false, Offset(w * .5f, h * .5f), Size(w * .44f, h * .44f), style = stroke)
        // Передний человек — слева, крупнее.
        drawCircle(color, w * .16f, Offset(w * .36f, h * .36f), style = stroke)
        drawArc(color, 180f, 180f, false, Offset(w * .08f, h * .6f), Size(w * .56f, h * .5f), style = stroke)
    }
}

/** Круглая аватарка группы: мягкий синий фон и значок двух людей. */
@Composable
internal fun GroupAvatar(size: Int = 46) {
    val accent = SalomTheme.colors.accent
    Box(Modifier.size(size.dp).clip(CircleShape).background(accent.copy(alpha = .16f)),
        contentAlignment = Alignment.Center) {
        GroupGlyph(accent, Modifier.size((size * .54f).dp))
    }
}

/** «1 участник», «3 участника», «5 участников». */
internal fun membersLabel(count: Int): String {
    val n = count % 100
    val word = when {
        n in 11..14 -> "участников"
        n % 10 == 1 -> "участник"
        n % 10 in 2..4 -> "участника"
        else -> "участников"
    }
    return "$count $word"
}
