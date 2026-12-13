package com.mukimov.salom.shorts

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val MAX_DESCRIPTION = 2000

internal fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/** Этап публикации: сжатие на телефоне, затем загрузка. */
internal sealed interface ShortStage {
    data class Compressing(val part: Float) : ShortStage
    data class Uploading(val part: Float) : ShortStage
}

/**
 * Новый Shorts: предпросмотр 9:16, выбор куска до 2 минут, описание с #тегами → сжатие → загрузка.
 * [channelId] — канал автора: Shorts публикуются от его имени.
 */
@Composable
internal fun ShortComposer(directory: DirectoryClient, channelId: String, uri: Uri, onClose: () -> Unit, onPublished: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember(uri) { mutableStateOf<ShortMedia.Info?>(null) }
    var start by remember(uri) { mutableFloatStateOf(0f) }
    var description by rememberSaveable { mutableStateOf("") }
    var stage by remember { mutableStateOf<ShortStage?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(uri) {
        val read = withContext(Dispatchers.IO) { ShortMedia.info(context, uri) }
        info = read
        if (read.durationMs < 1000) error = "Видео должно длиться от 1 секунды"
    }
    val duration = info?.durationMs ?: 0L
    val maxStart = (duration - ShortMedia.MAX_MS).coerceAtLeast(0L)
    val startMs = (start * maxStart).toLong()
    LaunchedEffect(startMs, player) { player?.seekTo(startMs.toInt()) }

    fun close() { job?.cancel(); onClose() }

    fun publish() {
        val source = info ?: return
        if (stage != null) return
        error = null
        // Плеер предпросмотра держит аппаратный декодер — на слабых телефонах его не хватит для сжатия.
        player?.stopPlayback()
        player = null
        stage = ShortStage.Compressing(0f)
        job = scope.launch {
            val folder = File(context.cacheDir, "shorts-upload").apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val video = File(folder, "$id.mp4")
            val poster = File(folder, "$id.jpg")
            try {
                val result = ShortMedia.compress(context, uri, source, startMs, video) { stage = ShortStage.Compressing(it) }
                val hasPoster = withContext(Dispatchers.IO) { ShortMedia.poster(video, poster) }
                stage = ShortStage.Uploading(0f)
                withContext(Dispatchers.IO) {
                    directory.uploadShort(channelId, id, result.durationMs, result.width, result.height, description.trim(),
                        video, poster.takeIf { hasPoster }) { stage = ShortStage.Uploading(it) }
                }
                onPublished(id)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                error = failure.message ?: "Не удалось опубликовать видео"
                stage = null
            } finally { withContext(Dispatchers.IO + NonCancellable) { video.delete(); poster.delete() } }
        }
    }

    Dialog(onDismissRequest = ::close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                TextButton(::close) { Text("Отмена") }
                Spacer(Modifier.weight(1f))
                Text("Новый Shorts", style = SalomTheme.type.subtitle)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(88.dp))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = SalomSpace.lg),
                contentAlignment = Alignment.Center) {
                val width = minOf(maxWidth, maxHeight * 9f / 16f)
                Box(Modifier.width(width).height(width * 16f / 9f).clip(RoundedCornerShape(SalomRadius.md)).background(Color.Black)) {
                    if (stage != null) Text("Видео готовится к публикации", Modifier.align(Alignment.Center).padding(SalomSpace.lg),
                        style = SalomTheme.type.bodySmall, color = Color.White)
                    else if (duration >= 1000) AndroidView(factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(uri)
                            setOnPreparedListener { it.isLooping = true; player = this; seekTo(startMs.toInt()); start() }
                        }
                    }, Modifier.align(Alignment.Center).fillMaxSize(), onRelease = { it.stopPlayback() })
                }
            }
            ShortComposerPanel(description, { if (it.length <= MAX_DESCRIPTION) description = it },
                range = if (maxStart > 0) "${clock(startMs)} – ${clock(startMs + ShortMedia.MAX_MS)}" else null,
                start = start, onStart = { start = it }, stage = stage, error = error,
                ready = info != null && duration >= 1000, onPublish = ::publish)
        }
    }
}

/** Нижняя часть редактора без видео — отдельно, чтобы снимать скриншоты на фейковых данных. */
@Composable
internal fun ShortComposerPanel(description: String, onDescription: (String) -> Unit, range: String?, start: Float,
                                onStart: (Float) -> Unit, stage: ShortStage?, error: String?, ready: Boolean,
                                onPublish: () -> Unit) {
    val busy = stage != null
    Column(Modifier.fillMaxWidth().padding(SalomSpace.lg), verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        if (range != null) {
            Text("Видео длиннее 2 минут. Выбери кусок: $range", style = SalomTheme.type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(start, onStart, enabled = !busy)
        }
        OutlinedTextField(description, onDescription, Modifier.fillMaxWidth(), enabled = !busy,
            placeholder = { Text("Описание и #теги") }, maxLines = 4,
            supportingText = { Text("${description.length} / $MAX_DESCRIPTION") })
        error?.let { Text(it, style = SalomTheme.type.bodySmall, color = SalomTheme.colors.danger) }
        when (stage) {
            is ShortStage.Compressing -> Status("Сжатие видео… ${(stage.part * 100).toInt()}%", stage.part)
            is ShortStage.Uploading -> Status("Загрузка… ${(stage.part * 100).toInt()}%", stage.part)
            null -> Unit
        }
        Button(onPublish, Modifier.fillMaxWidth().height(48.dp), enabled = ready && !busy) {
            SalomSvgIcon("send", SalomTheme.colors.onAccent, Modifier.size(20.dp))
            Spacer(Modifier.width(SalomSpace.sm))
            Text(if (busy) "Публикую…" else "Опубликовать")
        }
    }
}

@Composable
private fun Status(text: String, part: Float) {
    Text(text, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator({ part }, Modifier.fillMaxWidth())
}
