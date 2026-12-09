package com.mukimov.salom.conversation

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp

internal val chatWallpaperChoices = listOf("mountains" to "Горы", "fog" to "Туман", "texture" to "Текстура")

internal fun Modifier.salomWallpaper(id: String, dark: Boolean) = drawWithCache {
    val sky = if (dark) Color(0xFF1C1C1C) else Color(0xFFF5F5F5)
    val horizon = if (dark) Color(0xFF494949) else Color(0xFFCECECE)
    val mist = if (dark) Color(0xFF909090) else Color.White
    val ridge = if (dark) Color(0xFF191919) else Color(0xFFB8B8B8)
    val diagonal = Brush.linearGradient(listOf(sky, horizon, sky), end = Offset(size.width, size.height))
    val clouds = listOf(Offset(.18f, .26f), Offset(.76f, .48f), Offset(.26f, .64f)).mapIndexed { index, center ->
        Brush.radialGradient(listOf(mist.copy(alpha = if (dark) .28f else .65f), Color.Transparent),
            Offset(center.x * size.width, center.y * size.height), size.maxDimension.coerceAtLeast(1f) * (.32f + .08f * index))
    }
    val profiles = listOf(
        listOf(.77f, .67f, .72f, .58f, .64f, .54f, .65f, .63f, .74f),
        listOf(.57f, .69f, .76f, .80f, .78f, .71f, .68f, .59f, .66f),
        listOf(.83f, .78f, .80f, .88f, .91f, .85f, .82f, .77f, .73f)
    )
    val ridges = profiles.map { profile ->
        Path().apply {
            moveTo(0f, size.height)
            profile.forEachIndexed { index, height ->
                lineTo(size.width * index / profile.lastIndex, size.height * height)
            }
            lineTo(size.width, size.height)
            close()
        }
    }
    val mountainPaints = listOf(
        Brush.verticalGradient(listOf(horizon, ridge), startY = size.height * .48f),
        Brush.verticalGradient(listOf(mist.copy(alpha = .42f), ridge), startY = size.height * .43f),
        Brush.verticalGradient(listOf(horizon, ridge), startY = size.height * .70f)
    )
    onDrawBehind {
        drawRect(diagonal)
        if (id != "texture") clouds.forEach { drawRect(it) }
        if (id == "mountains") ridges.forEachIndexed { index, path -> drawPath(path, mountainPaints[index]) }
        if (id == "texture") {
            val step = 12.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = if ((y / step).toInt() % 2 == 0) step / 2 else step
                while (x < size.width) {
                    drawCircle(mist.copy(alpha = if (dark) .19f else .8f), 0.65.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step
            }
        }
    }
}
