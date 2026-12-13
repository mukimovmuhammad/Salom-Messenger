package com.mukimov.salom.stories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.StoryItem
import com.mukimov.salom.data.StoryOwner
import com.mukimov.salom.data.StoryPerson
import com.mukimov.salom.data.StoryRing
import com.mukimov.salom.data.deleteStory
import com.mukimov.salom.data.likeStory
import com.mukimov.salom.data.stories
import com.mukimov.salom.data.markStoryViewed
import com.mukimov.salom.data.story
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val textShadow = Shadow(Color.Black.copy(alpha = .45f), Offset(0f, 1f), 6f)

/** Полоски сверху: сколько историй, столько полосок; текущая заполняется, пока идёт история. */
@Composable
internal fun StoryProgressBars(count: Int, index: Int, progress: Float, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { i ->
            val fill = when { i < index -> 1f; i == index -> progress.coerceIn(0f, 1f); else -> 0f }
            Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .35f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Color.White))
            }
        }
    }
}

/** Аватарка, username и сколько времени назад опубликовано. */
@Composable
internal fun StoryHeader(owner: StoryOwner, created: Double, nowSeconds: Double, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Avatar(Person(owner.id, owner.name, owner.name.take(1).uppercase(), AvatarDefault, "", owner.username,
            owner.avatarUrl), 36, StoryRing.None)
        Column(Modifier.weight(1f).padding(start = SalomSpace.sm)) {
            Text(owner.username.ifBlank { owner.name }, style = SalomTheme.type.subtitle.copy(shadow = textShadow),
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(storyAge(created, nowSeconds), style = SalomTheme.type.caption.copy(shadow = textShadow),
                color = Color.White.copy(alpha = .8f))
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose)
            .semantics { contentDescription = "Закрыть" }
            .drawBehind {
                val arm = 7.dp.toPx(); val c = center; val w = 2.dp.toPx()
                drawLine(Color.White, Offset(c.x - arm, c.y - arm), Offset(c.x + arm, c.y + arm), w, StrokeCap.Round)
                drawLine(Color.White, Offset(c.x - arm, c.y + arm), Offset(c.x + arm, c.y - arm), w, StrokeCap.Round)
            })
    }
}

/** Кадр истории 9:16: картинка/видео, полоски и шапка поверх. */
@Composable
internal fun StoryFrame(
    owner: StoryOwner, items: List<StoryItem>, index: Int, progress: Float, nowSeconds: Double,
    onClose: () -> Unit, modifier: Modifier = Modifier, bottom: @Composable BoxScope.() -> Unit = {},
    media: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.clip(RoundedCornerShape(SalomSpace.md)).background(Color.Black)) {
        media()
        // Лёгкое затемнение сверху и снизу: белые полоски, имя и кнопки видны и на светлом фото.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(120.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .45f)))))
        Column(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.sm, vertical = SalomSpace.sm),
            verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
            StoryProgressBars(items.size, index, progress)
            StoryHeader(owner, items[index].created, nowSeconds, onClose)
        }
        bottom()
    }
}

/** Где на телефоне лежат скачанные истории (кэш, удаляется системой). */
internal fun storyFile(context: android.content.Context, id: String) =
    File(context.cacheDir, "stories").apply { mkdirs() }.let { File(it, id) }

private fun decodePhoto(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 2560) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/**
 * Просмотр историй на весь экран.
 * Касание справа — следующая, слева — предыдущая, держать палец — пауза, свайп вниз — закрыть.
 * После последней истории человека — истории следующего.
 */
@Composable
internal fun StoryViewer(directory: DirectoryClient, people: List<StoryPerson>, startOwnerId: String, onClose: () -> Unit) {
    val queue = remember { people.filter { it.stories.isNotEmpty() } }
    if (queue.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    fun firstUnseen(person: StoryPerson) = person.stories.indexOfFirst { !it.viewed }.coerceAtLeast(0)
    var personIndex by remember { mutableIntStateOf(queue.indexOfFirst { it.owner.id == startOwnerId }.coerceAtLeast(0)) }
    var storyIndex by remember { mutableIntStateOf(firstUnseen(queue[personIndex])) }
    var restart by remember { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var viewersOpen by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val paused = holding || typing || viewersOpen || deleting != null
    var likes by remember { mutableStateOf(mapOf<String, Boolean>()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun next() {
        val person = queue[personIndex]
        when {
            storyIndex < person.stories.lastIndex -> storyIndex++
            personIndex < queue.lastIndex -> { personIndex++; storyIndex = firstUnseen(queue[personIndex]) }
            else -> onClose()
        }
    }
    fun previous() {
        when {
            storyIndex > 0 -> storyIndex--
            personIndex > 0 -> { personIndex--; storyIndex = 0 }
            else -> restart++
        }
    }

    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            val width = minOf(maxWidth, maxHeight * 9f / 16f)
            val person = queue[personIndex]
            val story = person.stories[storyIndex]
            key(story.id, restart) {
                var progress by remember { mutableFloatStateOf(0f) }
                var photo by remember { mutableStateOf<Bitmap?>(null) }
                var video by remember { mutableStateOf<File?>(null) }
                var player by remember { mutableStateOf<VideoView?>(null) }
                var error by remember { mutableStateOf<String?>(null) }
                val ready = photo != null || player != null
                var now by remember { mutableDoubleStateOf(System.currentTimeMillis() / 1000.0) }

                LaunchedEffect(Unit) {
                    try {
                        val file = storyFile(context, story.id)
                        if (!file.isFile) directory.downloadStory(story.id, file)
                        if (story.kind == "photo") photo = withContext(Dispatchers.IO) { decodePhoto(file) }
                            ?: throw IllegalStateException()
                        else video = file
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { error = "Не удалось загрузить историю" }
                    // Следующую историю качаем заранее, чтобы не ждать.
                    val upcoming = person.stories.getOrNull(storyIndex + 1) ?: queue.getOrNull(personIndex + 1)?.stories?.firstOrNull()
                    upcoming?.let { item ->
                        scope.launch {
                            val file = storyFile(context, item.id)
                            if (!file.isFile) runCatching { directory.downloadStory(item.id, file) }
                        }
                    }
                }
                LaunchedEffect(ready) {
                    if (!ready) return@LaunchedEffect
                    StoryFeed.markViewed(story.id)
                    // Свои просмотры сервер не считает — отмечаем только у себя, чтобы кольцо стало серым.
                    if (person.owner.id != directory.ownId) runCatching { directory.markStoryViewed(story.id) }
                }
                LaunchedEffect(paused, player) { player?.let { if (paused) it.pause() else it.start() } }
                // Таймер: фото — 3 секунды, видео — по позиции плеера.
                LaunchedEffect(ready) {
                    if (!ready) return@LaunchedEffect
                    var last = withFrameMillis { it }
                    while (true) {
                        val frame = withFrameMillis { it }
                        now = System.currentTimeMillis() / 1000.0
                        val view = player
                        if (view != null) {
                            val duration = view.duration.takeIf { it > 0 } ?: story.durationMs.toInt()
                            progress = view.currentPosition.toFloat() / duration.coerceAtLeast(1)
                        } else if (!paused) {
                            progress += (frame - last) / story.durationMs.coerceAtLeast(1).toFloat()
                            if (progress >= 1f) { next(); break }
                        }
                        last = frame
                    }
                }

                var drag by remember { mutableFloatStateOf(0f) }
                StoryFrame(person.owner, person.stories, storyIndex, progress, now, onClose,
                    Modifier.width(width).height(width * 16f / 9f), bottom = {
                        val own = person.owner.id == directory.ownId
                        val liked = likes[story.id] ?: story.liked
                        StoryActions(own, liked, modifier = Modifier.align(Alignment.BottomCenter).imePadding(),
                            views = story.views, onViews = { viewersOpen = true }, onDelete = { deleting = story.id },
                            onTyping = { typing = it },
                            onSend = { text ->
                                scope.launch {
                                    try {
                                        directory.sendMessage(person.owner.id, StoryLinks.reply(story.id, text), java.util.UUID.randomUUID().toString())
                                        android.widget.Toast.makeText(context, "Ответ отправлен в личку", android.widget.Toast.LENGTH_SHORT).show()
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (_: Exception) {
                                        android.widget.Toast.makeText(context, "Не удалось отправить ответ", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onLike = {
                                val value = !liked
                                likes = likes + (story.id to value)
                                StoryFeed.setLiked(story.id, value)
                                scope.launch {
                                    try { directory.likeStory(story.id, value) }
                                    catch (cancelled: CancellationException) { throw cancelled }
                                    catch (_: Exception) { likes = likes + (story.id to !value); StoryFeed.setLiked(story.id, !value) }
                                }
                            },
                            onShare = { shareStory(context, story.id, person.owner.name) })
                        if (own) androidx.compose.animation.AnimatedVisibility(viewersOpen,
                            Modifier.align(Alignment.BottomCenter),
                            enter = androidx.compose.animation.slideInVertically { it },
                            exit = androidx.compose.animation.slideOutVertically { it }) {
                            androidx.activity.compose.BackHandler { viewersOpen = false }
                            StoryViewersSheet(directory, story.id, onClose = { viewersOpen = false })
                        }
                        if (deleting == story.id) androidx.compose.material3.AlertDialog(onDismissRequest = { deleting = null },
                            title = { Text("Удалить историю?") },
                            text = { Text("Её больше никто не увидит.") },
                            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                                val id = story.id
                                scope.launch {
                                    try {
                                        try { directory.deleteStory(id) }
                                        catch (gone: com.mukimov.salom.data.DirectoryException) {
                                            // 404 — история уже удалена (или истекла): для нас это тоже успех.
                                            if (gone.status != 404) throw gone
                                        }
                                        StoryFeed.remove(id)
                                        storyFile(context, id).delete()
                                        runCatching { StoryFeed.update(directory.stories()) }
                                        onClose()
                                    } catch (cancelled: CancellationException) { throw cancelled }
                                    catch (_: Exception) {
                                        deleting = null
                                        android.widget.Toast.makeText(context, "Не удалось удалить историю", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) { Text("Удалить", color = SalomTheme.colors.danger) } },
                            dismissButton = { androidx.compose.material3.TextButton(onClick = { deleting = null }) { Text("Отмена") } })
                    }) {
                    photo?.let {
                        Image(it.asImageBitmap(), contentDescription = "История", Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop)
                    }
                    video?.let { file ->
                        AndroidView(factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoPath(file.path)
                                setOnPreparedListener { player = this; if (!paused) start() }
                                setOnCompletionListener { next() }
                                setOnErrorListener { _, _, _ -> error = "Не удалось воспроизвести видео"; true }
                            }
                        }, modifier = Modifier.align(Alignment.Center).fillMaxSize(),
                            onRelease = { it.stopPlayback() })
                    }
                    if (!ready && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp),
                        color = Color.White, strokeWidth = 2.dp)
                    error?.let { Text(it, Modifier.align(Alignment.Center).padding(SalomSpace.xl),
                        style = SalomTheme.type.body, color = Color.White) }
                    // Прозрачный слой касаний: поверх картинки, но под шапкой и полем ответа.
                    Box(Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = { holding = true; tryAwaitRelease(); holding = false },
                                onTap = { offset -> if (offset.x < size.width / 3f) previous() else next() })
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(onDragEnd = {
                                // Вниз — закрыть; вверх по своей истории — кто посмотрел.
                                if (drag > 120.dp.toPx()) onClose()
                                else if (drag < -80.dp.toPx() && person.owner.id == directory.ownId) viewersOpen = true
                                drag = 0f },
                                onDragCancel = { drag = 0f }) { _, amount -> drag += amount }
                        })
                }
            }
        }
    }
}

/** История по ссылке: грузим её; если истекла — короткое сообщение. */
@Composable
internal fun StoryLinkViewer(directory: DirectoryClient, storyId: String, onClose: () -> Unit) {
    var person by remember(storyId) { mutableStateOf<StoryPerson?>(null) }
    var missing by remember(storyId) { mutableStateOf(false) }
    LaunchedEffect(storyId) {
        try { person = directory.story(storyId) ?: run { missing = true; null } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { missing = true }
    }
    person?.let { StoryViewer(directory, listOf(it), it.owner.id, onClose) }
    if (missing) androidx.compose.material3.AlertDialog(onDismissRequest = onClose,
        title = { Text("История недоступна") },
        text = { Text("Истории живут 24 часа. Эту уже удалили или срок вышел.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("Понятно") } })
}
