package com.mukimov.salom.conversation

import com.mukimov.salom.data.Attachment
import com.mukimov.salom.media.ChatAudioPlayer
import com.mukimov.salom.media.audioTime

import com.mukimov.salom.ui.theme.SalomTheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val VoiceTimeStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
internal fun VoiceRecordingPanel(
    elapsedMs: Long,
    levels: List<Int>,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val recordingColor = SalomTheme.colors.recording
    Row(modifier.fillMaxWidth().heightIn(min = 46.dp).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ChatAction("close", "Отменить запись", compact = true, onClick = onCancel)
        Box(Modifier.size(7.dp).background(recordingColor, CircleShape))
        Text(audioTime(elapsedMs), Modifier.padding(start = 6.dp, end = 10.dp), color = colors.onSurface,
            fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, style = VoiceTimeStyle)
        Waveform(levels, 1f, colors.primary, Modifier.weight(1f).height(24.dp), live = true)
        Text("‹ Свайп влево", Modifier.padding(start = 10.dp), fontSize = 11.sp,
            lineHeight = 14.sp, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
internal fun MediaDownloadProgress(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            when {
                progress >= 1f -> "Открываю…"
                progress > 0f -> "Загрузка · ${(progress * 100).toInt()}%"
                else -> "Загрузка…"
            },
            color = color, fontSize = 11.sp, lineHeight = 14.sp
        )
        if (progress > 0f) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp), color = color)
        else LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = color)
    }
}

@Composable
internal fun AudioBubble(attachment: Attachment, player: ChatAudioPlayer, color: Color, onLongPress: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val active = player.activeId == attachment.id
    val loading = active && player.loading
    val playing = active && player.playing
    val duration = if (active && player.durationMs > 0) player.durationMs else attachment.durationMs
    val position = if (active) player.positionMs else 0L
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val voice = attachment.kind == "voice" || attachment.kind == "group_voice"
    val elapsedColor = color.copy(alpha = .82f)
    val trackColor = color.copy(alpha = .68f)
    LaunchedEffect(playing, active) { while (playing && active) { player.tick(); delay(120) } }
    Column(Modifier.width(232.dp).padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = if (playing) .23f else .14f))
                .combinedClickable(role = Role.Button, onLongClick = onLongPress,
                    onLongClickLabel = "Действия с сообщением") { scope.launch { player.toggle(attachment) } }
                .semantics { contentDescription = if (loading) "Загрузка аудио" else if (playing) "Пауза голосового" else "Воспроизвести аудио" }, contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator(Modifier.size(21.dp), color = color, strokeWidth = 2.dp)
                else ChatGlyph(if (playing) "pause" else "play", color)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                if (!voice) Text(attachment.name, fontSize = 12.sp, lineHeight = 16.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Waveform(
                    attachment.waveform, fraction, color, Modifier.fillMaxWidth().height(if (voice) 30.dp else 20.dp),
                    enabled = active && !loading && player.durationMs > 0 && player.error == null,
                    onSeek = player::seek,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        when {
                            active && duration > 0 -> audioTime(position)
                            duration > 0 -> audioTime(duration)
                            else -> "Аудио · ${(attachment.size + 1023) / 1024} КБ"
                        },
                        fontSize = 11.sp, lineHeight = 14.sp, color = elapsedColor, style = VoiceTimeStyle,
                    )
                    if (active && duration > 0) {
                        Text(audioTime(duration), fontSize = 11.sp, lineHeight = 14.sp,
                            color = trackColor, style = VoiceTimeStyle)
                    }
                }
            }
        }
        if (loading) MediaDownloadProgress(player.downloadProgress, color, Modifier.fillMaxWidth().padding(top = 4.dp))
        if (active) player.error?.let { Text(it, fontSize = 10.sp, lineHeight = 13.sp, color = color, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun Waveform(
    peaks: List<Int>,
    progress: Float,
    color: Color,
    modifier: Modifier,
    enabled: Boolean = false,
    live: Boolean = false,
    onSeek: (Float) -> Unit = {},
) {
    val shownProgress by animateFloatAsState(progress, tween(130, easing = LinearEasing), label = "audio-position")
    val seek by rememberUpdatedState(onSeek)
    Canvas(modifier
        .semantics { if (enabled) { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f); setProgress { onSeek(it); true }; contentDescription = "Перемотка аудио" } }
        .pointerInput(enabled) { if (enabled) detectTapGestures { if (size.width > 0) seek((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(enabled) { if (enabled) detectHorizontalDragGestures { change, _ ->
            change.consume()
            if (size.width > 0) seek((change.position.x / size.width).coerceIn(0f, 1f))
        } }) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        if (live) {
            val slots = 32
            val bars = peaks.takeLast(slots)
            val padding = slots - bars.size
            val step = size.width / slots
            for (index in 0 until slots) {
                val value = bars.getOrElse(index - padding) { 0 }
                val height = 2.dp.toPx() + size.height * .72f * value.coerceIn(0, 100) / 100f
                drawRoundRect(
                    color.copy(alpha = if (index < padding) .24f else .86f),
                    Offset(index * step, (size.height - height) / 2f),
                    Size(step * .56f, height), CornerRadius(step * .28f),
                )
            }
            return@Canvas
        }
        if (peaks.isEmpty()) {
            drawRoundRect(color.copy(alpha=.25f), Offset(0f, size.height*.45f), Size(size.width,size.height*.1f), CornerRadius(size.height*.05f))
            if (shownProgress > 0) drawRoundRect(color, Offset(0f,size.height*.45f), Size(size.width*shownProgress,size.height*.1f), CornerRadius(size.height*.05f))
        } else {
            val step = size.width / peaks.size
            peaks.forEachIndexed { index, value ->
                val height = (size.height * (.12f + .78f * value.coerceIn(0,100)/100f)).coerceAtLeast(2.dp.toPx())
                drawRoundRect(if ((index+.5f)/peaks.size <= shownProgress) color else color.copy(alpha=.33f), Offset(index*step,(size.height-height)/2), Size((step*.56f).coerceAtLeast(1f),height), CornerRadius(step*.28f))
            }
        }
    }
}
