package com.mukimov.salom.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * SVG-стикеры реакций (24×24, плоские, без градиентов). Одинаково выглядят на любом телефоне,
 * в отличие от системных эмодзи. Цвета — собственная палитра стикеров, от темы не зависят.
 */
private object StickerColors {
    val face = Color(0xFFFFC93C)
    val ink = Color(0xFF4A3420)
    val tear = Color(0xFF4DA3F5)
    val tongue = Color(0xFFF0606E)
    val heart = Color(0xFFF23B4E)
    val shine = Color(0x99FFFFFF)
    val flame = Color(0xFFFF6A1F)
    val core = Color(0xFFFFC93C)
    val sleeve = Color(0xFF3D7BF5)
    val crease = Color(0xFFE0A21C)
}

private class Part(val d: String, val fill: Color? = null, val stroke: Color? = null, val width: Float = 1.6f)

private const val FACE = "M1 12a11 11 0 1 0 22 0a11 11 0 1 0-22 0Z"

private val stickers: Map<String, List<Part>> = with(StickerColors) { mapOf(
    "👍" to listOf(
        Part("M2.5 10.5h3.5a1 1 0 0 1 1 1v8.5a1 1 0 0 1-1 1H2.5a1 1 0 0 1-1-1v-8.5a1 1 0 0 1 1-1Z", sleeve),
        Part("M8 10.5 11.4 4.3c.5-.9 1.6-1.3 2.5-.9.9.4 1.3 1.4 1 2.3L14 9.2h5.2c1.3 0 2.2 1.1 2 2.3l-1.2 7.6" +
            "c-.2 1.2-1.2 2-2.4 2H8Z", face),
        Part("M14.3 13H20.7M14 16.6h6.1", stroke = crease, width = 1.2f)),
    "❤️" to listOf(
        Part("M12 21s-9.5-5.8-9.5-12.4C2.5 5.6 4.8 3.5 7.4 3.5c1.9 0 3.6 1.1 4.6 2.8 1-1.7 2.7-2.8 4.6-2.8 " +
            "2.6 0 4.9 2.1 4.9 5.1C21.5 15.2 12 21 12 21Z", heart),
        Part("M5.8 8.2c.2-1.2 1-2 2.1-2.2", stroke = shine, width = 1.5f)),
    "😂" to listOf(
        Part(FACE, face),
        Part("M6.5 9.6q1.7-2 3.4 0M14.1 9.6q1.7-2 3.4 0", stroke = ink),
        Part("M6.5 13h11c0 3.6-2.5 6-5.5 6s-5.5-2.4-5.5-6Z", ink),
        Part("M9.2 17.9c.8-.9 4.8-.9 5.6 0-.8.7-1.8 1.1-2.8 1.1s-2-.4-2.8-1.1Z", tongue),
        Part("M3.2 10.6c-1 1.4-1.6 2.7-1 3.7.6.9 2 .7 2.4-.3.4-1-.3-2.2-1.4-3.4Z" +
            "M20.8 10.6c1 1.4 1.6 2.7 1 3.7-.6.9-2 .7-2.4-.3-.4-1 .3-2.2 1.4-3.4Z", tear)),
    "😮" to listOf(
        Part(FACE, face),
        Part("M6.6 6.3q1.7-1.2 3.3-.5M14.1 5.8q1.6-.7 3.3.5", stroke = ink, width = 1.3f),
        Part("M7.2 9.6a1.3 1.8 0 1 0 2.6 0a1.3 1.8 0 1 0-2.6 0Z" +
            "M14.2 9.6a1.3 1.8 0 1 0 2.6 0a1.3 1.8 0 1 0-2.6 0Z", ink),
        Part("M9.6 16.2a2.4 2.9 0 1 0 4.8 0a2.4 2.9 0 1 0-4.8 0Z", ink)),
    "😢" to listOf(
        Part(FACE, face),
        Part("M6.3 7.8 9.7 6.5M14.3 6.5l3.4 1.3", stroke = ink, width = 1.3f),
        Part("M7.3 10.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0Z" +
            "M14.3 10.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0-2.4 0Z", ink),
        Part("M8.3 17.4q3.7-3.2 7.4 0", stroke = ink),
        Part("M16.6 12.8c-.8 1.3-1.3 2.4-.8 3.2.5.8 1.7.6 2-.2.3-.8-.3-1.8-1.2-3Z", tear)),
    "🔥" to listOf(
        Part("M12 22c-4.4 0-7.5-3-7.5-7 0-3.6 2.1-5.7 3.7-7.6.2 1.8 1 3 2.1 3.5-.3-3.7 1.3-6.9 4.3-8.9 " +
            "0 3.2 1.6 5.2 3.1 7.2 1.2 1.6 1.8 3.5 1.8 5.8 0 4-3.1 7-7.5 7Z", flame),
        Part("M12 22c-2.2 0-3.7-1.5-3.7-3.5 0-2.1 1.6-3.3 2.7-4.9.3 1.4 1 2.2 1.9 2.5.2-1.3.7-2.2 1.4-2.9" +
            ".9 1.4 1.4 3 1.4 5.3 0 2-1.5 3.5-3.7 3.5Z", core)),
) }

private val vectors = HashMap<String, ImageVector>()

private fun stickerVector(emoji: String): ImageVector? = vectors[emoji] ?: stickers[emoji]?.let { parts ->
    ImageVector.Builder("reaction-$emoji", 24.dp, 24.dp, 24f, 24f).apply {
        parts.forEach { p ->
            addPath(addPathNodes(p.d), fill = p.fill?.let(::SolidColor), stroke = p.stroke?.let(::SolidColor),
                strokeLineWidth = p.width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build().also { vectors[emoji] = it }
}

/** Есть ли SVG-стикер для этой реакции. */
internal fun hasReactionSticker(emoji: String) = emoji in stickers

/** Реакция как SVG-стикер; для неизвестного смайлика — обычный текст. */
@Composable
internal fun ReactionSticker(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    val vector = stickerVector(emoji)
    if (vector != null) Image(rememberVectorPainter(vector), contentDescription = null, modifier = modifier.size(size))
    else Text(emoji, modifier = modifier)
}
