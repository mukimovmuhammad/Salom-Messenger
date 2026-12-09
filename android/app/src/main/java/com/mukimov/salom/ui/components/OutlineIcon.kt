package com.mukimov.salom.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

internal enum class OutlineIcon(val path: String) {
    ALL("M4 4H10V10H4Z M14 4H20V10H14Z M4 14H10V20H4Z M14 14H20V20H14Z"),
    FILM("M4 10H20V18Q20 20 18 20H6Q4 20 4 18Z M4 10L3 6L19 2L20 6Z M8 5L11 8 M14 3.5L17 6.5"),
    MUSIC("M9 18V6L20 3V15 M9 9L20 6 M9 18C9 19.5 7.5 20.5 6 20.5C4.5 20.5 3.5 19.7 3.5 18.6C3.5 17.3 5 16.5 6.5 16.5C8 16.5 9 17 9 18Z M20 15C20 16.5 18.5 17.5 17 17.5C15.5 17.5 14.5 16.7 14.5 15.6C14.5 14.3 16 13.5 17.5 13.5C19 13.5 20 14 20 15Z"),
    GAMES("M8 7H16C19 7 20.5 9 21 13L21.5 16C21.8 18.3 19.8 19 18.4 17.5L16 15H8L5.6 17.5C4.2 19 2.2 18.3 2.5 16L3 13C3.5 9 5 7 8 7Z M8 9.5V13.5 M6 11.5H10 M15 11.5H15.1 M18 11.5H18.1"),
    NEWS("M4 4H17V18Q17 20 19 20H6Q4 20 4 18Z M17 8H21V18Q21 20 19 20 M8 8H13 M8 12H13 M8 16H11"),
    MORE("M5 12H5.1 M12 12H12.1 M19 12H19.1"),
    ADD("M12 5V19 M5 12H19"),
    REPLY("M10 5L4 11L10 17 M4 11H14C18 11 20 13.5 20 18"),
    COPY("M8 8H20V20H8Z M16 4H4V16"),
    SAVE("M12 3V15 M7 10L12 15L17 10 M4 16V20H20V16"),
    EDIT("M4 16L16 4L20 8L8 20H4Z M13 7L17 11"),
    DELETE("M4 7H20 M9 7V4H15V7 M6 7L7 20H17L18 7 M10 10V17 M14 10V17")
}

@Composable
internal fun OutlineGlyph(icon: OutlineIcon, color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
