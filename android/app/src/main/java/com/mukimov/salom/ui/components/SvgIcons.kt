package com.mukimov.salom.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * SVG-иконки от владельца (24×24, только контур). Цвет — `currentColor`: его задаёт [tint],
 * поэтому на светлом фоне иконка тёмная, на тёмном — светлая, на синей капсуле — цвета onAccent.
 * Круги и прямоугольники из SVG переписаны в пути.
 */
/** [filled] — залитые фигуры (например, треугольник «play»), рисуются тонким контуром и заливкой. */
private class SvgIcon(val stroke: Float, val paths: List<String>, val filled: List<String> = emptyList())

private val svgIcons = mapOf(
    // Shorts: изогнутая лента и «play». Треугольник уже пересчитан из translate(7.36 5.98) scale(0.4488 0.431633).
    "shorts" to SvgIcon(1.8f, listOf(
        "M15.5 3L7 6.5C3 8.2 3.5 13 7.5 14L9 14.4L6.5 15.5C2 17.5 5 23 9 21.2L17.5 17.5" +
            "C21.5 15.8 21 11 17 10L15 9.5L18 8.2C22 6.5 19.5 1.3 15.5 3Z"),
        filled = listOf("M11.4 10.3L13.62 11.81L11.4 13.32Z")),
    // Лента Shorts: лайк (контур и залитый), комментарии, «поделиться», меню ⋮.
    "heart" to SvgIcon(1.8f, listOf("M12 20.2s-7.6-4.5-9.3-9.2C1.6 7.8 3.6 4.5 7.1 4.5c2 0 3.7 1.1 4.9 2.9 1.2-1.8 2.9-2.9 4.9-2.9 3.5 0 5.5 3.3 4.4 6.5-1.7 4.7-9.3 9.2-9.3 9.2Z")),
    "heart-filled" to SvgIcon(1.8f, listOf("M12 20.2s-7.6-4.5-9.3-9.2C1.6 7.8 3.6 4.5 7.1 4.5c2 0 3.7 1.1 4.9 2.9 1.2-1.8 2.9-2.9 4.9-2.9 3.5 0 5.5 3.3 4.4 6.5-1.7 4.7-9.3 9.2-9.3 9.2Z"), filled = listOf("M12 20.2s-7.6-4.5-9.3-9.2C1.6 7.8 3.6 4.5 7.1 4.5c2 0 3.7 1.1 4.9 2.9 1.2-1.8 2.9-2.9 4.9-2.9 3.5 0 5.5 3.3 4.4 6.5-1.7 4.7-9.3 9.2-9.3 9.2Z")),
    "comment" to SvgIcon(1.8f, listOf(
        "M4 4.5h16a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5h-9.5L6 21v-3.5H4A1.5 1.5 0 0 1 2.5 16V6A1.5 1.5 0 0 1 4 4.5Z")),
    "share" to SvgIcon(1.8f, listOf("M14 4.5l7 6.5-7 6.5", "M21 11h-8.5A8.5 8.5 0 0 0 4 19.5")),
    "more" to SvgIcon(1.8f, emptyList(), filled = listOf(
        "M10.6 5a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0Z", "M10.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0Z",
        "M10.6 19a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0Z")),
    "play" to SvgIcon(1.8f, emptyList(), filled = listOf("M8 5.5v13l10.5-6.5L8 5.5Z")),
    "trash" to SvgIcon(1.6f, listOf("M4 6.5h16", "M9.5 6.5V4.5h5v2",
        "M6 6.5l1 13a1.5 1.5 0 0 0 1.5 1.5h7a1.5 1.5 0 0 0 1.5-1.5l1-13", "M10 10.5v6m4-6v6")),
    "plus" to SvgIcon(1.8f, listOf("M12 5v14", "M5 12h14")),
    "flag" to SvgIcon(1.6f, listOf("M5 21V4.5", "M5 4.5h11.5l-2 4 2 4H5")),
    "gallery" to SvgIcon(1.6f, listOf(
        "M5 3.5h14a1.5 1.5 0 0 1 1.5 1.5v14a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 19V5A1.5 1.5 0 0 1 5 3.5Z",
        "M3.5 16.5l5-5 4 4 2.5-2.5 5.5 5.5", "M14.5 8a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0Z")),
    "camera" to SvgIcon(1.6f, listOf(
        "M4 7.5h3l1.5-2.5h7L17 7.5h3a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 18V9A1.5 1.5 0 0 1 4 7.5Z",
        "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0Z")),
    "settings" to SvgIcon(1.8f, listOf(
        "M10 3h4l.5 2.5 1.6.9 2.4-.8 2 3.5-1.9 1.7v2.4l1.9 1.7-2 3.5-2.4-.8-1.6.9L14 21h-4l-.5-2.5-1.6-.9" +
            "-2.4.8-2-3.5 1.9-1.7v-2.4L3.5 9.1l2-3.5 2.4.8 1.6-.9L10 3Z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0Z")),
    "video-note" to SvgIcon(1.5f, listOf(
        "M7.75 2.25h8.5a5.5 5.5 0 0 1 5.5 5.5v8.5a5.5 5.5 0 0 1-5.5 5.5h-8.5a5.5 5.5 0 0 1-5.5-5.5v-8.5a5.5 5.5 0 0 1 5.5-5.5Z",
        "M7.75 12a4.25 4.25 0 1 0 8.5 0a4.25 4.25 0 1 0-8.5 0Z")),
    "chats" to SvgIcon(1.5f, listOf(
        "M6 3.5h8a3.5 3.5 0 0 1 3.5 3.5v4a3.5 3.5 0 0 1-3.5 3.5H8l-4 3v-3.7A3.5 3.5 0 0 1 2.5 11V7A3.5 3.5 0 0 1 6 3.5Z",
        "M20.5 8.5a3.5 3.5 0 0 1 1 2.5v4a3.5 3.5 0 0 1-1.5 2.8v3.7l-4-3h-4",
        "M7 8h6m-6 3h4")),
    "mail" to SvgIcon(1.6f, listOf(
        "M4 5.5h16a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 17V7A1.5 1.5 0 0 1 4 5.5Z",
        "M3 7l9 6.5L21 7")),
    "phone" to SvgIcon(1.6f, listOf(
        "M5 3.5h3l1.5 4-2 1.3a11 11 0 0 0 7.7 7.7l1.3-2 4 1.5v3a2 2 0 0 1-2 2A17 17 0 0 1 3 5.5a2 2 0 0 1 2-2Z")),
    "send" to SvgIcon(1.6f, listOf("M21 3 10.5 13.5", "M21 3l-6.5 18-4-7.5L3 9.5 21 3Z")),
    "lock" to SvgIcon(1.6f, listOf(
        "M6.5 10.5h11a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19v-7a1.5 1.5 0 0 1 1.5-1.5Z",
        "M8 10.5V7.5a4 4 0 0 1 8 0v3")),
)

@Composable
internal fun SalomSvgIcon(name: String, tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    val vector = remember(name) {
        val icon = svgIcons.getValue(name)
        val outlined = icon.paths.fold(ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)) { builder, path ->
            builder.addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = icon.stroke,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        icon.filled.fold(outlined) { builder, path ->
            builder.addPath(addPathNodes(path), fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black),
                strokeLineWidth = .45f, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    Icon(vector, null, modifier, tint = tint)
}
