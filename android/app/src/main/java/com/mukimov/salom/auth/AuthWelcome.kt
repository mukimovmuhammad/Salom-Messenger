package com.mukimov.salom.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mukimov.salom.R
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

private val Pill = RoundedCornerShape(50)

/** Кубики SALOM + название. Плавно появляются при открытии экрана. */
@Composable
internal fun AuthBrand(subtitle: String) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = shown.value; translationY = (1 - shown.value) * 24f },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.login_cubes), contentDescription = null, modifier = Modifier.size(196.dp))
        Text("Салом", style = SalomTheme.type.display, modifier = Modifier.padding(top = SalomSpace.sm))
        Text(subtitle, style = SalomTheme.type.body, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = SalomSpace.sm))
    }
}

/** Кнопка-капсула входа: иконка слева, текст по центру. */
@Composable
internal fun AuthButton(text: String, enabled: Boolean, filled: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    val container = if (filled) Color.White else Color.Transparent
    val content = if (filled) Color.Black.copy(alpha = .87f) else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(Pill).background(container).border(1.dp, outline, Pill)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .graphicsLayer { alpha = if (enabled) 1f else .5f }
        .padding(horizontal = SalomSpace.xl, vertical = SalomSpace.md),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon()
        Spacer(Modifier.width(SalomSpace.md))
        Text(text, style = SalomTheme.type.subtitle, color = content)
    }
}

@Composable
internal fun GoogleAuthButton(enabled: Boolean, onClick: () -> Unit) =
    AuthButton("Войти с Google", enabled, filled = true, onClick = onClick) {
        Icon(painterResource(R.drawable.google_g), null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
    }

@Composable
internal fun EmailAuthButton(enabled: Boolean, onClick: () -> Unit) =
    AuthButton("Войти через почту", enabled, filled = false, onClick = onClick) {
        SalomSvgIcon("mail", MaterialTheme.colorScheme.onSurface, Modifier.size(20.dp))
    }

/** Что есть в SALOM — три спокойные карточки под кнопками, чтобы экран не был пустым. */
@Composable
internal fun AuthFeatures() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        listOf("chats" to "Чаты", "phone" to "Звонки", "video-note" to "Кружки").forEach { (icon, label) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = SalomSpace.md),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
                SalomSvgIcon(icon, SalomTheme.colors.accent, Modifier.size(22.dp))
                Text(label, style = SalomTheme.type.label, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Мелкая подпись внизу: вход без пароля. */
@Composable
internal fun AuthFootnote() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        SalomSvgIcon("lock", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(14.dp))
        Text("Без пароля: вход через Google или код на почту", style = SalomTheme.type.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Главный экран входа (без логики — её даёт AuthScreen). */
@Composable
internal fun AuthWelcome(
    binding: Boolean, busy: Boolean, onGoogle: () -> Unit, onEmail: () -> Unit,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AuthBrand(if (binding) "Подключи Google — username и переписка сохранятся" else "Переписка, звонки и каналы — в одном месте")
        Spacer(Modifier.height(36.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
            GoogleAuthButton(!busy, onGoogle)
            if (!binding) EmailAuthButton(!busy, onEmail)
        }
        extra()
        Spacer(Modifier.height(SalomSpace.xl))
        AuthFeatures()
        Spacer(Modifier.height(SalomSpace.lg))
        AuthFootnote()
    }
}
