package com.mukimov.salom.conversation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ChatHeaderAction(kind: String, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp, 48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .065f), CircleShape),
            contentAlignment = Alignment.Center) {
            ChatGlyph(kind, MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .4f))
        }
    }
}

@Composable
internal fun ChatAction(kind: String, label: String, enabled: Boolean = true, compact: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(if (compact) 36.dp else 40.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        ChatGlyph(kind, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .4f))
    }
}

/** SVG-дуга (A) с rx==ry и rotation=0, аппроксимированная кубическими кривыми Безье. */
private fun Path.svgArc(
    x0: Float, y0: Float, rx: Float, ry: Float,
    x: Float, y: Float, largeArc: Boolean, sweep: Boolean
) {
    val dx = x - x0
    val dy = y - y0
    val d = kotlin.math.sqrt(dx * dx + dy * dy)
    if (d < 1e-4f || rx <= 0f || ry <= 0f) { lineTo(x, y); return }
    val r = (rx + ry) / 2f
    val l = d / 2f
    val h = kotlin.math.sqrt(kotlin.math.max(0f, r * r - l * l))
    val ux = dx / d
    val uy = dy / d
    val nx = -uy
    val ny = ux
    val sign = if (sweep != largeArc) 1f else -1f
    val cx = (x0 + x) / 2f + sign * h * nx
    val cy = (y0 + y) / 2f + sign * h * ny
    var theta1 = kotlin.math.atan2(y0 - cy, x0 - cx)
    var theta2 = kotlin.math.atan2(y - cy, x - cx)
    var delta = theta2 - theta1
    val twoPi = 2f * kotlin.math.PI.toFloat()
    if (sweep && delta < 0f) delta += twoPi
    if (!sweep && delta > 0f) delta -= twoPi
    val segments = kotlin.math.ceil(kotlin.math.abs(delta) / (kotlin.math.PI.toFloat() / 2f)).toInt().coerceAtLeast(1)
    val step = delta / segments
    var s = theta1
    var sx = x0
    var sy = y0
    repeat(segments) {
        val e = s + step
        val alpha = (4f / 3f) * kotlin.math.tan(step / 4f)
        val cosS = kotlin.math.cos(s); val sinS = kotlin.math.sin(s)
        val cosE = kotlin.math.cos(e); val sinE = kotlin.math.sin(e)
        val c1x = sx + alpha * r * (-sinS)
        val c1y = sy + alpha * r * cosS
        val ex = cx + r * cosE
        val ey = cy + r * sinE
        val c2x = ex - alpha * r * (-sinE)
        val c2y = ey - alpha * r * cosE
        cubicTo(c1x, c1y, c2x, c2y, ex, ey)
        s = e
        sx = ex
        sy = ey
    }
}
@Composable
internal fun ChatGlyph(kind: String, color: Color) {
    Canvas(Modifier.size(21.dp)) {
        val w = size.width; val h = size.height; val line = w * .075f
        when (kind) {
            "switch_camera" -> {
                drawRoundRect(color, Offset(w * .10f, h * .28f), Size(w * .80f, h * .52f),
                    androidx.compose.ui.geometry.CornerRadius(w * .10f), style = Stroke(line))
                drawPath(Path().apply {
                    moveTo(w*.31f,h*.27f); lineTo(w*.40f,h*.15f); lineTo(w*.60f,h*.15f); lineTo(w*.69f,h*.27f)
                    moveTo(w*.67f,h*.47f); lineTo(w*.70f,h*.61f); lineTo(w*.55f,h*.59f)
                    moveTo(w*.33f,h*.64f); lineTo(w*.30f,h*.50f); lineTo(w*.45f,h*.52f)
                }, color, style = Stroke(line))
                drawArc(color, 195f, 130f, false, Offset(w*.33f,h*.39f), Size(w*.34f,h*.32f), style = Stroke(line))
                drawArc(color, 15f, 130f, false, Offset(w*.33f,h*.39f), Size(w*.34f,h*.32f), style = Stroke(line))
            }
            "video" -> {
                // Видеокамера: корпус + объектив-треугольник справа.
                drawRoundRect(color, Offset(w * .08f, h * .26f), Size(w * .58f, h * .48f),
                    androidx.compose.ui.geometry.CornerRadius(w * .12f), style = Stroke(line))
                drawPath(Path().apply {
                    moveTo(w * .66f, h * .43f); lineTo(w * .92f, h * .29f)
                    lineTo(w * .92f, h * .71f); lineTo(w * .66f, h * .57f); close()
                }, color, style = Stroke(line, join = StrokeJoin.Round))
            }
            "phone" -> drawPath(Path().apply {
                moveTo(w * .19f, h * .10f)
                quadraticTo(w * .10f, h * .11f, w * .12f, h * .25f)
                cubicTo(w * .19f, h * .59f, w * .49f, h * .87f, w * .82f, h * .89f)
                quadraticTo(w * .91f, h * .90f, w * .91f, h * .80f)
                lineTo(w * .90f, h * .69f); lineTo(w * .68f, h * .60f)
                lineTo(w * .56f, h * .71f)
                quadraticTo(w * .40f, h * .64f, w * .29f, h * .44f)
                lineTo(w * .40f, h * .33f); lineTo(w * .32f, h * .11f); close()
            }, color)
            "mic" -> {
                drawRoundRect(color, Offset(w * .354f, h * .083f), Size(w * .292f, h * .542f),
                    androidx.compose.ui.geometry.CornerRadius(w * .146f), style = Stroke(line))
                val cup = Path().apply {
                    moveTo(w * .208f, h * .458f)
                    lineTo(w * .208f, h * .5f)
                    svgArc(w * .208f, h * .5f, w * (7f / 24f), h * (7f / 24f),
                        w * .792f, h * .5f, largeArc = false, sweep = false)
                    lineTo(w * .792f, h * .458f)
                }
                drawPath(cup, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(color, Offset(w * .5f, h * .792f), Offset(w * .5f, h * .917f), line)
            }
            "speaker" -> {
                drawPath(Path().apply {
                    moveTo(w * .09f, h * .38f); lineTo(w * .29f, h * .38f); lineTo(w * .52f, h * .19f)
                    lineTo(w * .52f, h * .81f); lineTo(w * .29f, h * .62f); lineTo(w * .09f, h * .62f); close()
                }, color)
                drawArc(color, -52f, 104f, false, Offset(w * .37f, h * .29f), Size(w * .36f, h * .42f), style = Stroke(line))
                drawArc(color, -52f, 104f, false, Offset(w * .31f, h * .12f), Size(w * .60f, h * .76f), style = Stroke(line))
            }
            "play" -> drawPath(Path().apply { moveTo(w*.3f,h*.16f); lineTo(w*.8f,h*.5f); lineTo(w*.3f,h*.84f); close() },color)
            "pause" -> { drawRoundRect(color,Offset(w*.28f,h*.18f),Size(w*.15f,h*.64f),androidx.compose.ui.geometry.CornerRadius(w*.03f)); drawRoundRect(color,Offset(w*.57f,h*.18f),Size(w*.15f,h*.64f),androidx.compose.ui.geometry.CornerRadius(w*.03f)) }
            "stop" -> drawRoundRect(color,Offset(w*.23f,h*.23f),Size(w*.54f,h*.54f),androidx.compose.ui.geometry.CornerRadius(w*.08f))
            "menu" -> for (y in listOf(.22f, .5f, .78f)) drawCircle(color, w*.065f, Offset(w*.5f, h*y))
            "back" -> { drawLine(color, Offset(w*.65f,h*.2f), Offset(w*.35f,h*.5f), line); drawLine(color, Offset(w*.35f,h*.5f), Offset(w*.65f,h*.8f), line) }
            "close" -> { drawLine(color, Offset(w*.28f,h*.28f), Offset(w*.72f,h*.72f), line); drawLine(color, Offset(w*.72f,h*.28f), Offset(w*.28f,h*.72f), line) }
            "send" -> { drawPath(Path().apply { moveTo(w*.22f,h*.24f); lineTo(w*.83f,h*.5f); lineTo(w*.22f,h*.76f); lineTo(w*.34f,h*.5f); close() }, color); drawLine(Color.White.copy(alpha=.6f), Offset(w*.34f,h*.5f), Offset(w*.66f,h*.5f), w*.035f) }
            "attach" -> {
                val cx = w / 2f
                val cy = h / 2f
                val k = w / 24f * 1.15f
                fun tx(v: Float) = (v - 12f) * k + cx
                fun ty(v: Float) = (v - 12f) * k + cy
                drawPath(Path().apply {
                    moveTo(tx(8f), ty(13.5f))
                    lineTo(tx(14.5f), ty(7f))
                    svgArc(tx(14.5f), ty(7f), k * 2.5f, k * 2.5f, tx(18f), ty(10.5f), largeArc = false, sweep = true)
                    lineTo(tx(9.5f), ty(19f))
                    svgArc(tx(9.5f), ty(19f), k * 4f, k * 4f, tx(3.8f), ty(13.3f), largeArc = false, sweep = true)
                    lineTo(tx(13f), ty(4.1f))
                    svgArc(tx(13f), ty(4.1f), k * 5.5f, k * 5.5f, tx(20.8f), ty(11.9f), largeArc = false, sweep = true)
                    lineTo(tx(11.5f), ty(21.2f))
                }, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            else -> drawPath(Path().apply { moveTo(w*.37f,h*.61f); lineTo(w*.66f,h*.32f); cubicTo(w*.78f,h*.2f,w*.93f,h*.36f,w*.79f,h*.51f); lineTo(w*.43f,h*.86f); cubicTo(w*.18f,h*1.08f,-w*.03f,h*.76f,w*.17f,h*.55f); lineTo(w*.57f,h*.15f); cubicTo(w*.82f,-h*.1f,w*1.14f,h*.23f,w*.92f,h*.46f); lineTo(w*.53f,h*.85f) }, color, style = Stroke(line))
        }
    }
}
