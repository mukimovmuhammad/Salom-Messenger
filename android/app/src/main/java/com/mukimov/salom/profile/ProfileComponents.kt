package com.mukimov.salom.profile

import com.mukimov.salom.ui.components.NavIcon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ProfileAction(
    title: String,
    icon: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    checked: Boolean? = null,
    minHeight: Int = 58,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val action = if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() })
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight.dp).then(action).padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileIcon(icon, color)
        Text(title, Modifier.weight(1f), color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
        if (trailing != null) trailing()
        else ProfileIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ProfileDivider() = HorizontalDivider(
    Modifier.padding(horizontal = 16.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f)
)

@Composable
internal fun ProfileIcon(icon: String, color: Color) {
    if (icon == "person" || icon == "settings") {
        NavIcon(if (icon == "person") 3 else 2, color)
        return
    }
    if (icon == "channels") {
        NavIcon(4, color)
        return
    }
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = Stroke(1.75f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val shape = Path().apply {
            fun point(x: Float, y: Float) = lineTo(x * u, y * u)
            fun start(x: Float, y: Float) = moveTo(x * u, y * u)
            when (icon) {
                "moon" -> {
                    start(20.5f, 15f)
                    cubicTo(14f * u, 17.5f * u, 6.5f * u, 10f * u, 9f * u, 3.5f * u)
                    cubicTo(1f * u, 6f * u, 1f * u, 16f * u, 7f * u, 20f * u)
                    cubicTo(12f * u, 23f * u, 18f * u, 20f * u, 20.5f * u, 15f * u)
                    close()
                }
                "exit" -> {
                    start(10f, 4f); point(4f, 4f); point(4f, 20f); point(10f, 20f)
                    start(9f, 12f); point(21f, 12f)
                    start(16f, 7f); point(21f, 12f); point(16f, 17f)
                }
                "back" -> { start(15f, 5f); point(8f, 12f); point(15f, 19f) }
                "update" -> {
                    start(12f, 3f); point(12f, 15f)
                    start(7f, 10f); point(12f, 15f); point(17f, 10f)
                    start(4f, 16f); point(4f, 20f); point(20f, 20f); point(20f, 16f)
                }
                "bell" -> {
                    start(4f, 18f); point(6f, 15f); point(6f, 10f)
                    cubicTo(6f * u, 2.5f * u, 18f * u, 2.5f * u, 18f * u, 10f * u)
                    point(18f, 15f); point(20f, 18f); close()
                    start(10f, 21f); point(14f, 21f)
                }
                "info" -> {
                    addOval(androidx.compose.ui.geometry.Rect(3f * u, 3f * u, 21f * u, 21f * u))
                    start(12f, 11f); point(12f, 16f)
                    start(12f, 8f); point(12.1f, 8f)
                }
                "photo" -> {
                    start(4f, 5f); point(20f, 5f); point(20f, 19f); point(4f, 19f); close()
                    start(4f, 16f); point(9f, 11f); point(13f, 15f); point(16f, 12f); point(20f, 16f)
                }
                "privacy" -> {
                    start(5f, 10f); point(19f, 10f); point(19f, 21f); point(5f, 21f); close()
                    start(8f, 10f); point(8f, 7f)
                    cubicTo(8f * u, 2f * u, 16f * u, 2f * u, 16f * u, 7f * u)
                    point(16f, 10f)
                    start(12f, 15f); point(12f, 17f)
                }
                "storage" -> {
                    start(4f, 6f); point(10f, 6f); point(12f, 9f); point(20f, 9f)
                    point(20f, 19f); point(4f, 19f); close()
                }
                "devices" -> {
                    start(3f, 4f); point(21f, 4f); point(21f, 16f); point(3f, 16f); close()
                    start(12f, 16f); point(12f, 20f)
                    start(8f, 20f); point(16f, 20f)
                }
                "linked" -> {
                    start(10f, 8f); point(14f, 4f)
                    cubicTo(18f * u, 0f, 24f * u, 6f * u, 20f * u, 10f * u)
                    point(16f, 14f)
                    start(8f, 10f); point(4f, 14f)
                    cubicTo(0f, 18f * u, 6f * u, 24f * u, 10f * u, 20f * u)
                    point(14f, 16f)
                    start(9f, 15f); point(15f, 9f)
                }
                "edit" -> {
                    start(4f, 20f); point(4f, 16f); point(15f, 5f); point(19f, 9f); point(8f, 20f); close()
                    start(13f, 7f); point(17f, 11f)
                }
                "qr" -> {
                    start(4f, 4f); point(10f, 4f); point(10f, 10f); point(4f, 10f); close()
                    start(14f, 4f); point(20f, 4f); point(20f, 10f); point(14f, 10f); close()
                    start(4f, 14f); point(10f, 14f); point(10f, 20f); point(4f, 20f); close()
                    start(14f, 14f); point(14f, 20f)
                    start(17f, 14f); point(20f, 14f)
                    start(17f, 17f); point(17f, 20f); point(20f, 20f)
                }
                "palette" -> {
                    start(12f, 3f)
                    cubicTo(4f * u, 3f * u, 2f * u, 12f * u, 6f * u, 17f * u)
                    cubicTo(8f * u, 19.5f * u, 11f * u, 19f * u, 11f * u, 17f * u)
                    cubicTo(11f * u, 15f * u, 13f * u, 14f * u, 15f * u, 15f * u)
                    cubicTo(19f * u, 16f * u, 22f * u, 13f * u, 21f * u, 10f * u)
                    cubicTo(20f * u, 6f * u, 16f * u, 3f * u, 12f * u, 3f * u)
                    close()
                    addOval(androidx.compose.ui.geometry.Rect(7f * u, 9f * u, 9f * u, 11f * u))
                    addOval(androidx.compose.ui.geometry.Rect(11f * u, 6f * u, 13f * u, 8f * u))
                    addOval(androidx.compose.ui.geometry.Rect(15f * u, 8f * u, 17f * u, 10f * u))
                }
                "camera" -> {
                    start(3f, 8f); point(7f, 8f); point(9f, 5f); point(15f, 5f); point(17f, 8f)
                    point(21f, 8f); point(21f, 19f); point(3f, 19f); close()
                    addOval(androidx.compose.ui.geometry.Rect(8.5f * u, 9.5f * u, 15.5f * u, 16.5f * u))
                }
                else -> { start(9f, 7f); point(14f, 12f); point(9f, 17f) }
            }
        }
        drawPath(shape, color, style = stroke)
    }
}
