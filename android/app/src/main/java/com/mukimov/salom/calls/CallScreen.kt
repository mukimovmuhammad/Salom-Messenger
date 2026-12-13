package com.mukimov.salom.calls

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.ui.theme.SalomSpace
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import com.mukimov.salom.Person
import com.mukimov.salom.conversation.ChatGlyph
import com.mukimov.salom.ui.components.Avatar

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.CountDownLatch
import kotlin.math.roundToInt

internal data class CallScreenActions(
    val minimize: (() -> Unit)?,
    val end: () -> Unit,
    val answer: (() -> Unit)?,
    val answerVideo: (() -> Unit)?,
    val mic: (() -> Unit)?,
    val speaker: (() -> Unit)?,
    val camera: (() -> Unit)?,
    val switchCamera: (() -> Unit)?
)

@Composable
internal fun CallScreen(
    person: Person, status: String, duration: String?, engine: CallEngine?,
    showVideo: Boolean, muted: Boolean, speaker: Boolean, camera: Boolean,
    actions: CallScreenActions
) {
    // Звонок всегда в тёмной теме: спокойный фон, белый текст.
    SalomTheme(dark = true) {
        Dialog(
            onDismissRequest = { actions.minimize?.invoke() },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false,
                dismissOnBackPress = actions.minimize != null, decorFitsSystemWindows = false)
        ) { CallContent(person, status, duration, engine, showVideo, muted, speaker, camera, actions) }
    }
}

/** Содержимое экрана звонка (отдельно от окна — для превью и скриншотов). */
@Composable
internal fun CallContent(
    person: Person, status: String, duration: String?, engine: CallEngine?,
    showVideo: Boolean, muted: Boolean, speaker: Boolean, camera: Boolean,
    actions: CallScreenActions
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var remoteHasFrame by remember(engine) { mutableStateOf(false) }
    val canHide = showVideo && actions.answer == null && duration != null
    val showControls = !canHide || controlsVisible
    val incoming = actions.answer != null
    run {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val avatarSize = minOf(132.dp, maxHeight / 4, maxWidth / 2.6f).value.toInt().coerceAtLeast(1)
            if (showVideo && engine != null) {
                AndroidView(factory = { ctx ->
                    CallVideoView(ctx, mirror = false, onFirstFrame = { remoteHasFrame = true })
                        .also { engine.attachRemoteRenderer(it) }
                }, modifier = Modifier.fillMaxSize(), onRelease = {
                    engine.attachRemoteRenderer(null)
                    it.release()
                })
            }
            if (canHide) {
                Box(Modifier.fillMaxSize().clickable(
                    onClickLabel = if (showControls) "Скрыть управление" else "Показать управление",
                    onClick = { controlsVisible = !controlsVisible }))
            }
            if (showControls && remoteHasFrame && showVideo) Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = .6f), .3f to Color.Transparent,
                    .65f to Color.Transparent, 1f to Color.Black.copy(alpha = .7f))))
            // Верх: свернуть.
            if (showControls) actions.minimize?.let { minimize ->
                IconButton(onClick = minimize, modifier = Modifier.align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(SalomSpace.sm).semantics { contentDescription = "Свернуть звонок" }) {
                    ChatGlyph("back", MaterialTheme.colorScheme.onBackground)
                }
            }
            // Центр (без видео): аватарка с мягкими волнами, имя, статус или время.
            val videoShown = showVideo && remoteHasFrame
            if (showControls || !videoShown) Column(
                Modifier.align(if (videoShown) Alignment.TopCenter else Alignment.Center)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(top = if (videoShown) SalomSpace.lg else 0.dp, bottom = if (videoShown) 0.dp else 120.dp)
                    .padding(horizontal = SalomSpace.xl),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (!videoShown) {
                    CallPulse(active = duration == null, size = avatarSize) { Avatar(person, avatarSize) }
                    Spacer(Modifier.height(SalomSpace.xl))
                }
                Text(person.name, style = SalomTheme.type.display, color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(SalomSpace.xs))
                Text(duration ?: status, style = SalomTheme.type.body,
                    color = if (duration != null) SalomTheme.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center)
                if (duration != null && status.startsWith("Восстанавливаем")) Text(status, style = SalomTheme.type.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            if (showVideo && engine != null && camera && engine.hasLocalVideo) {
                DragPreview(engine, Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 12.dp, top = 92.dp, end = 12.dp, bottom = if (showControls) 200.dp else 12.dp))
            }
            if (showControls) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = SalomSpace.xl, vertical = SalomSpace.xl),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (incoming) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallControl("phone", "Отклонить", SalomTheme.colors.danger, big = true, hangup = true, onClick = actions.end)
                        actions.answerVideo?.let { CallControl("video", "Видео", SalomTheme.colors.accent, big = true, onClick = it) }
                        CallControl("phone", "Ответить", SalomTheme.colors.accent, big = true, onClick = actions.answer!!)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        actions.mic?.let { CallControl("mic", "Микрофон", null, selected = muted, off = muted, onClick = it) }
                        actions.speaker?.let { CallControl("speaker", "Динамик", null, selected = speaker, onClick = it) }
                        actions.camera?.let { CallControl("video", "Камера", null, selected = camera, off = !camera, onClick = it) }
                        if (camera) actions.switchCamera?.let { CallControl("switch_camera", "Повернуть", null, onClick = it) }
                    }
                    Spacer(Modifier.height(SalomSpace.xl))
                    CallControl("phone", "Завершить", SalomTheme.colors.danger, big = true, hangup = true, onClick = actions.end)
                }
            }
        }
    }
}

/** Пока идёт вызов — от аватарки расходятся тонкие кольца; после ответа — тишина. */
@Composable
private fun CallPulse(active: Boolean, size: Int, content: @Composable () -> Unit) {
    val accent = SalomTheme.colors.accent
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "callPulse")
    val wave by transition.animateFloat(initialValue = 0f, targetValue = 1f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.LinearEasing)), label = "wave")
    Box(Modifier.size((size * 1.5f).dp), contentAlignment = Alignment.Center) {
        if (active) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val base = size.dp.toPx() / 2
            listOf(wave, (wave + .5f) % 1f).forEach { phase ->
                drawCircle(accent.copy(alpha = (1f - phase) * .35f), radius = base + phase * base * .5f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
        }
        content()
    }
}

/** Круглая кнопка с подписью снизу. big — «Ответить / Отклонить / Завершить». */
@Composable
internal fun CallControl(kind: String, label: String, background: Color?,
    selected: Boolean = false, off: Boolean = false, hangup: Boolean = false, big: Boolean = false, onClick: () -> Unit) {
    val neutral = MaterialTheme.colorScheme.onBackground.copy(alpha = .12f)
    val fill by androidx.compose.animation.animateColorAsState(
        background ?: if (selected) MaterialTheme.colorScheme.onBackground else neutral, label = "callControl")
    val iconColor = when {
        background != null -> Color.White
        selected -> MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.onBackground
    }
    val pressed = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by pressed.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (isPressed) .92f else 1f, label = "press")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (big) 68.dp else 56.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape).background(fill)
            .clickable(pressed, LocalIndication.current, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
            contentAlignment = Alignment.Center) {
            Box(Modifier.rotate(if (hangup) 135f else 0f)) { ChatGlyph(kind, iconColor) }
            if (off) Box(Modifier.rotate(-42f).size(width = 24.dp, height = 2.dp).background(iconColor))
        }
        Spacer(Modifier.height(SalomSpace.xs))
        Text(label, style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DragPreview(engine: CallEngine, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val width = minOf(maxWidth, 104.dp)
        val height = minOf(maxHeight, 144.dp)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val travelX = with(density) { (maxWidth - width).toPx() }
        val travelY = with(density) { (maxHeight - height).toPx() }
        var x by remember(engine) { mutableFloatStateOf(1f) }
        var y by remember(engine) { mutableFloatStateOf(0f) }
        val shape = RoundedCornerShape(14.dp)
        AndroidView(factory = { ctx -> CallVideoView(ctx, mirror = engine.localCameraMirrored).also { engine.attachLocalRenderer(it) } },
            modifier = Modifier.offset { IntOffset((x * travelX).roundToInt(), (y * travelY).roundToInt()) }
                .size(width, height).clip(shape).border(1.dp, Color.White.copy(alpha = .35f), shape)
                .pointerInput(travelX, travelY) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        if (travelX > 0f) x = (x + delta.x / travelX).coerceIn(0f, 1f)
                        if (travelY > 0f) y = (y + delta.y / travelY).coerceIn(0f, 1f)
                    }
                },
            onRelease = { engine.attachLocalRenderer(null); it.release() })
    }
}

// A TextureView participates in the dialog's composition, so controls and the preview can layer above video.
internal class CallVideoView(context: Context, mirror: Boolean, private val onFirstFrame: (() -> Unit)? = null) :
    TextureView(context), TextureView.SurfaceTextureListener, VideoSink {
    private val renderer = EglRenderer("SalomCallVideo")
    private var ready = false
    private var released = false

    init {
        isOpaque = false
        renderer.init(CallWebRtc.egl.eglBaseContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
        renderer.setMirror(mirror)
        surfaceTextureListener = this
    }

    fun setMirror(mirror: Boolean) { renderer.setMirror(mirror) }
    override fun onFrame(frame: VideoFrame) { renderer.onFrame(frame) }
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (released) return
        renderer.createEglSurface(surface)
        onSurfaceTextureSizeChanged(surface, width, height)
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (!released && height > 0) renderer.setLayoutAspectRatio(width.toFloat() / height)
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        if (!released && !ready) {
            ready = true
            onFirstFrame?.invoke()
        }
    }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        if (!released) {
            val done = CountDownLatch(1)
            renderer.releaseEglSurface { done.countDown() }
            org.webrtc.ThreadUtils.awaitUninterruptibly(done)
        }
        return true
    }
    fun release() {
        if (released) return
        released = true
        renderer.release()
    }
}
