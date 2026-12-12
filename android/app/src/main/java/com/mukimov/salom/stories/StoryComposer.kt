package com.mukimov.salom.stories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.stories
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/** Выбранное фото или видео → предпросмотр 9:16 → «Опубликовать». Видео длиннее 2 минут — выбрать начало. */
@Composable
internal fun StoryComposer(directory: DirectoryClient, uri: Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val video = remember(uri) { context.contentResolver.getType(uri).orEmpty().startsWith("video/") }
    var preview by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var duration by remember(uri) { mutableLongStateOf(0L) }
    var start by remember(uri) { mutableFloatStateOf(0f) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            if (video) duration = StoryMedia.videoDuration(context, uri)
            else runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 1080) sample *= 2
                preview = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }
        }
        if (video && duration < 1000) error = "Видео должно длиться от 1 секунды"
        else if (!video && preview == null) error = "Не удалось открыть фото"
    }
    val maxStart = (duration - StoryMedia.MAX_VIDEO_MS).coerceAtLeast(0L)
    val startMs = (start * maxStart).toLong()
    LaunchedEffect(startMs, player) { player?.seekTo(startMs.toInt()) }

    fun publish() {
        if (progress != null) return
        progress = 0f
        error = null
        scope.launch {
            val folder = File(context.cacheDir, "story-upload").apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val file = File(folder, id)
            try {
                val length = withContext(Dispatchers.IO) {
                    if (video) StoryMedia.trimVideo(context, uri, startMs, file) else { StoryMedia.photo(context, uri, file); 3000L }
                }
                if (file.length() > StoryMedia.MAX_BYTES) throw StoryMedia.StoryMediaException("История может весить до 40 МБ")
                directory.uploadStory(id, if (video) "video" else "photo", length, if (video) "video/mp4" else "image/jpeg", file) {
                    progress = it
                }
                // Копию оставляем в кэше просмотра — своя история откроется сразу, без скачивания.
                withContext(Dispatchers.IO) { file.copyTo(storyFile(context, id), overwrite = true) }
                runCatching { StoryFeed.update(directory.stories()) }
                onClose()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                error = failure.message ?: "Не удалось опубликовать историю"
                progress = null
            } finally { withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { file.delete() } }
        }
    }

    Dialog(onDismissRequest = { if (progress == null) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding(), contentAlignment = Alignment.Center) {
            val width = minOf(maxWidth, maxHeight * 9f / 16f)
            Box(Modifier.width(width).height(width * 16f / 9f).clip(RoundedCornerShape(SalomSpace.md)).background(Color.DarkGray)) {
                preview?.let { Image(it.asImageBitmap(), "Новая история", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (video && duration >= 1000) AndroidView(factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(uri)
                        setOnPreparedListener { it.isLooping = true; player = this; seekTo(startMs.toInt()); start() }
                    }
                }, Modifier.align(Alignment.Center).fillMaxSize(), onRelease = { it.stopPlayback() })
                Box(Modifier.align(Alignment.TopEnd).padding(SalomSpace.sm).size(44.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .45f))
                    .clickable(enabled = progress == null, role = Role.Button, onClickLabel = "Закрыть", onClick = onClose),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
                        val w = 2.dp.toPx()
                        drawLine(Color.White, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, size.height), w, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Color.White, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), w, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = .45f)).padding(SalomSpace.lg),
                    verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                    if (video && maxStart > 0) {
                        Text("Видео длиннее 2 минут. Выбери кусок: ${clock(startMs)} – ${clock(startMs + StoryMedia.MAX_VIDEO_MS)}",
                            style = SalomTheme.type.bodySmall, color = Color.White)
                        Slider(start, { start = it }, enabled = progress == null)
                    }
                    error?.let { Text(it, style = SalomTheme.type.bodySmall, color = SalomTheme.colors.danger) }
                    progress?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth()) }
                    Button(::publish, Modifier.fillMaxWidth().height(48.dp), enabled = progress == null && error == null) {
                        SalomSvgIcon("send", SalomTheme.colors.onAccent, Modifier.size(20.dp))
                        Spacer(Modifier.width(SalomSpace.sm))
                        Text(if (progress == null) "Опубликовать" else "Публикую…")
                    }
                }
            }
        }
    }
}
