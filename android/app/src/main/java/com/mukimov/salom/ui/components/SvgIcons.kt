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
private class SvgIcon(val stroke: Float, val paths: List<String>)

private val svgIcons = mapOf(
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
        icon.paths.fold(ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)) { builder, path ->
            builder.addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = icon.stroke,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    Icon(vector, null, modifier, tint = tint)
}
