package com.mukimov.salom.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mukimov.salom.ui.theme.SalomShapes
import com.mukimov.salom.ui.theme.SalomTheme

/** Строка ошибки над лентой: текст + кнопка «Повторить» / «Настройки». */
@Composable
internal fun ErrorBanner(error: String, actionLabel: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(error, color = MaterialTheme.colorScheme.error, style = SalomTheme.type.caption, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) { Text(actionLabel, style = SalomTheme.type.caption) }
    }
}

/** Прогресс загрузки вложения с кнопкой «Отмена». */
@Composable
internal fun UploadBanner(progress: Float, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Загрузка ${(progress * 100).toInt()}%", style = SalomTheme.type.label, fontWeight = FontWeight.Normal)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = SalomTheme.colors.accent)
        }
        TextButton(onClick = onCancel) { Text("Отмена") }
    }
}

/** Плашка «Пропущенный звонок» с кнопкой «Скрыть». */
@Composable
internal fun MissedCallsBanner(visible: Boolean, count: Int, background: Color, onDismiss: () -> Unit) {
    AnimatedVisibility(visible = visible,
        enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { -it },
        exit = fadeOut(tween(180))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp)).background(background.copy(alpha = .9f))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatGlyph("phone", MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(if (count == 1) "Пропущенный звонок" else "Пропущенные звонки ($count)",
                modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = SalomTheme.type.bodySmall)
            Text("Скрыть", color = SalomTheme.colors.accent, style = SalomTheme.type.label, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Мигающие заглушки пузырей, пока история загружается. */
@Composable
internal fun ChatLoadingSkeleton(bubble: Color) {
    val shimmer by rememberInfiniteTransition(label = "chat-skeleton").animateFloat(
        initialValue = 0.4f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable<Float>(tween(700), RepeatMode.Reverse), label = "chat-skeleton-alpha")
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(6) { index ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (index % 2 == 0) Arrangement.End else Arrangement.Start) {
                Box(Modifier.width(if (index % 2 == 0) 220.dp else 180.dp).height(54.dp)
                    .clip(RoundedCornerShape(17.dp)).background(bubble.copy(alpha = shimmer)))
            }
        }
    }
}

/** Пустой диалог. */
@Composable
internal fun ChatEmptyState(saved: Boolean) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (saved) "Избранное" else "Начни с «Салом»", fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(if (saved) "Сообщения и файлы для себя" else "Напиши сообщение или отправь фото",
            style = SalomTheme.type.label, fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Пузырь «Печатает…». */
@Composable
internal fun TypingBubble(background: Color) {
    Row(Modifier.clip(SalomShapes.bubble(mine = false))
        .background(background).padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TypingDots()
        Spacer(Modifier.width(6.dp))
        Text("Печатает…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = SalomTheme.type.label, fontWeight = FontWeight.Normal)
    }
}
