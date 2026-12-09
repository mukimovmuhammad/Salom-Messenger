package com.mukimov.salom.conversation

import com.mukimov.salom.media.audioTime
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.MediaFiles
import com.mukimov.salom.media.ChatAudioPlayer

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun VideoNotePreview(capture: VideoNoteCapture, owner: LifecycleOwner, modifier: Modifier) {
    var elapsed by remember(capture) { mutableLongStateOf(0L) }
    val startedAt = capture.startedAt
    LaunchedEffect(startedAt, capture.finalizing, capture.cappedDuration) {
        while (startedAt > 0L && !capture.finalizing && capture.cappedDuration == 0L) {
            elapsed = SystemClock.elapsedRealtime() - startedAt
            delay(100)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center) {
    val diameter = minOf(236.dp, maxWidth, (maxHeight - 48.dp).coerceAtLeast(0.dp))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(diameter).clip(CircleShape).background(Color(0xFF292929)), contentAlignment = Alignment.Center) {
            key(capture) {
                AndroidView(factory = { context ->
                    PreviewView(context).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }, update = { capture.attach(it, owner) }, modifier = Modifier.fillMaxSize())
            }
            if (startedAt == 0L || capture.finalizing) {
                CircularProgressIndicator(Modifier.size(23.dp), color = Color.White, strokeWidth = 2.dp)
            }
        }
        Text(
            when {
                capture.cappedDuration > 0L -> "Лимит записи · Отпусти для отправки"
                capture.finalizing -> "Подготовка видео"
                startedAt == 0L -> "Камера включается"
                else -> "${audioTime(elapsed)}  ·  ← Отмена"
            },
            Modifier.padding(top = 10.dp).clip(RoundedCornerShape(15.dp))
                .background(Color(0xEE292929)).padding(horizontal = 12.dp, vertical = 6.dp),
            color = Color.White, fontSize = 12.sp
        )
    }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun VideoNoteBubble(
    attachment: Attachment, media: MediaFiles, color: Color, audio: ChatAudioPlayer,
    onLongPress: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var file by remember(attachment.id) { mutableStateOf<File?>(null) }
    var loading by remember(attachment.id) { mutableStateOf(false) }
    var failed by remember(attachment.id) { mutableStateOf(false) }
    var progress by remember(attachment.id) { mutableFloatStateOf(0f) }
    var load by remember(attachment.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    DisposableEffect(lifecycle, attachment.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { load?.cancel(); file = null }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); load?.cancel() }
    }
    val playing = file
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(148.dp).clip(CircleShape).background(Color(0xFF282828))
            .combinedClickable(role = Role.Button, onLongClick = onLongPress,
                onClickLabel = if (playing != null) "Остановить видео" else "Воспроизвести видеокружок") {
                if (playing != null) file = null
                else if (!loading) {
                    audio.stop()
                    loading = true
                    failed = false
                    progress = 0f
                    load = scope.launch {
                        try { file = media.file(attachment) { progress = it } }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { failed = true }
                        finally { loading = false; load = null }
                    }
                }
            }, contentAlignment = Alignment.Center) {
            if (playing != null) {
                key(playing) {
                    AndroidView(factory = { context ->
                        TextureView(context).apply {
                            surfaceTextureListener = CircleVideoSurface(this, playing) { error ->
                                file = null
                                failed = error
                            }
                        }
                    }, onReset = null, onRelease = { view ->
                        (view.surfaceTextureListener as? CircleVideoSurface)?.release()
                        view.surfaceTextureListener = null
                    }, modifier = Modifier.fillMaxSize())
                }
            } else if (loading) {
                if (progress > 0f) CircularProgressIndicator(progress = { progress }, color = Color.White)
                else CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
            } else ChatGlyph("play", Color.White)
        }
        if (loading) MediaDownloadProgress(progress, color, Modifier.width(130.dp))
        if (failed) Text("Повторить загрузку", color = color, fontSize = 11.sp)
    }
}

private class CircleVideoSurface(
    private val view: TextureView,
    private val file: File,
    private val onFinished: (Boolean) -> Unit,
) : TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        try {
            val mediaPlayer = MediaPlayer().also { player = it }
            mediaPlayer.setDataSource(file.absolutePath)
            Surface(texture).let { surface ->
                try { mediaPlayer.setSurface(surface) } finally { surface.release() }
            }
            mediaPlayer.setOnPreparedListener { video ->
                resize(video.videoWidth, video.videoHeight)
                video.start()
            }
            mediaPlayer.setOnVideoSizeChangedListener { _, w, h -> resize(w, h) }
            mediaPlayer.setOnCompletionListener { onFinished(false) }
            mediaPlayer.setOnErrorListener { _, _, _ -> onFinished(true); true }
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
            release()
            onFinished(true)
        }
    }

    private fun resize(width: Int, height: Int) {
        if (width == 0 || height == 0 || view.width == 0 || view.height == 0) return
        val fit = maxOf(view.width.toFloat() / width, view.height.toFloat() / height)
        view.setTransform(Matrix().apply {
            setScale(width * fit / view.width, height * fit / view.height, view.width / 2f, view.height / 2f)
        })
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) {
        player?.let { resize(it.videoWidth, it.videoHeight) }
    }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { release(); return true }

    fun release() {
        player?.release()
        player = null
    }
}
