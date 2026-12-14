package com.mukimov.salom.shorts

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mukimov.salom.channels.rememberMainChannelInfo
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.ui.components.Header
import com.mukimov.salom.ui.components.NavIcon
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import java.io.File
import android.widget.Toast
import com.mukimov.salom.data.ShortItem
import com.mukimov.salom.data.deleteShort
import com.mukimov.salom.data.reportShort
import com.mukimov.salom.data.likeShort
import com.mukimov.salom.data.shortById
import com.mukimov.salom.data.shortsFeed
import com.mukimov.salom.data.subscribeChannel
import com.mukimov.salom.data.viewShort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Системная камера с ограничением 2 минуты (если камера его поддерживает; лишнее всё равно обрежем). */
private class CaptureShort : ActivityResultContracts.CaptureVideo() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).putExtra(MediaStore.EXTRA_DURATION_LIMIT, (ShortMedia.MAX_MS / 1000).toInt())
}

/**
 * Вкладка Shorts: лента 9:16 и публикация («+» → галерея или камера → редактор).
 * Shorts выходят от имени канала, поэтому без канала сначала предлагаем его создать.
 * Ссылка mukimov.site/r/<id> ставит это видео первым.
 */
@Composable
internal fun ShortsScreen(directory: DirectoryClient, onCreateChannel: () -> Unit) {
    val context = LocalContext.current
    val info = rememberMainChannelInfo(directory, directory.ownId)
    val channelId = info?.channel?.optString("id").orEmpty()
    var choosing by remember { mutableStateOf(false) }
    var needChannel by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf<Uri?>(null) }
    var published by remember { mutableStateOf(false) }
    var captured by remember { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) composing = uri
    }
    val capture = rememberLauncherForActivityResult(CaptureShort()) { done ->
        if (done) composing = captured
    }
    fun openCamera() {
        val folder = File(context.cacheDir, "shorts").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", File(folder, "capture-${System.currentTimeMillis()}.mp4"))
        captured = uri
        capture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera()
    }
    val scope = rememberCoroutineScope()
    val feed = remember { mutableStateListOf<ShortItem>() }
    var loaded by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var feedKey by remember { mutableIntStateOf(0) }
    var comments by remember { mutableStateOf<ShortItem?>(null) }
    var menu by remember { mutableStateOf<ShortItem?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun update(id: String, change: (ShortItem) -> ShortItem) {
        val index = feed.indexOfFirst { it.id == id }
        if (index >= 0) feed[index] = change(feed[index])
    }
    /** Перезагрузка ленты; [first] — видео, которое надо показать первым (своё новое или по ссылке). */
    suspend fun reload(first: String? = null) {
        try {
            val result = withContext(Dispatchers.IO) { directory.shortsFeed() }
            val top = first?.let { id -> withContext(Dispatchers.IO) { runCatching { directory.shortById(id) }.getOrNull() } }
            feed.clear()
            top?.let { feed.add(it) }
            feed.addAll(result.shorts.filter { it.id != top?.id })
            hasMore = result.hasMore
            page = 0
            feedKey++
            error = null
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { if (feed.isEmpty()) error = failure.message ?: "Лента не загрузилась" }
        loaded = true
    }
    val pendingLink = ShortLinks.pending
    LaunchedEffect(pendingLink) {
        reload(pendingLink)
        ShortLinks.pending = null
    }
    LaunchedEffect(page, feed.size) {
        if (!hasMore || loadingMore || page < feed.size - 3) return@LaunchedEffect
        loadingMore = true
        runCatching { withContext(Dispatchers.IO) { directory.shortsFeed(feed.size) } }.onSuccess { more ->
            val known = feed.map { it.id }.toSet()
            feed.addAll(more.shorts.filter { it.id !in known })
            hasMore = more.hasMore
        }
        loadingMore = false
    }
    fun act(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { Toast.makeText(context, failure.message ?: "Не получилось. Проверь интернет", Toast.LENGTH_SHORT).show() }
    }

    fun add() {
        when {
            info == null -> Unit
            channelId.isBlank() -> needChannel = true
            else -> choosing = true
        }
    }

    if (feed.isEmpty()) {
        if (loaded) ShortsPlaceholder(published, onAdd = ::add, error = error)
        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else Box(Modifier.fillMaxSize()) {
        key(feedKey) {
            ShortsFeed(directory, feed, page, onPage = { page = it },
                onViewed = { item -> act {
                    val views = withContext(Dispatchers.IO) { directory.viewShort(item.id) }
                    update(item.id) { it.copy(viewed = true, views = views) }
                } }) { item, paused ->
                val mine = item.channel.ownerId == directory.ownId
                ShortOverlay(item, mine, paused,
                    onLike = {
                        val liked = !item.liked
                        update(item.id) { it.copy(liked = liked, likes = (it.likes + if (liked) 1 else -1).coerceAtLeast(0)) }
                        act { val likes = withContext(Dispatchers.IO) { directory.likeShort(item.id, liked) }; update(item.id) { it.copy(likes = likes) } }
                    },
                    onComments = { comments = item },
                    onShare = { ShortLinks.share(context, item.id, item.channel.title) },
                    onMenu = { menu = item },
                    onSubscribe = {
                        val channel = item.channel.id
                        feed.indices.filter { feed[it].channel.id == channel }.forEach { feed[it] = feed[it].copy(channel = feed[it].channel.copy(subscribed = true)) }
                        act { withContext(Dispatchers.IO) { directory.subscribeChannel(channel, true) } }
                    })
            }
        }
        ShortsTopBar(onAdd = ::add)
    }

    comments?.let { item ->
        ShortCommentsSheet(directory, item, item.channel.ownerId == directory.ownId,
            onCount = { count -> update(item.id) { it.copy(comments = count) } }) { comments = null }
    }
    menu?.let { item ->
        ShortMenuSheet(item, item.channel.ownerId == directory.ownId, onDismiss = { menu = null }, onReport = { reason ->
            act {
                withContext(Dispatchers.IO) { directory.reportShort(item.id, reason) }
                Toast.makeText(context, "Жалоба отправлена. Спасибо!", Toast.LENGTH_SHORT).show()
            }
        }, onDelete = {
            menu = null
            act {
                withContext(Dispatchers.IO) { directory.deleteShort(item.id) }
                feed.removeAll { it.id == item.id }
                page = page.coerceAtMost((feed.size - 1).coerceAtLeast(0))
                feedKey++
            }
        })
    }

    if (needChannel) AlertDialog(onDismissRequest = { needChannel = false },
        title = { Text("Нужен канал") },
        text = { Text("Shorts публикуются от имени канала. Создайте свой канал, а потом добавьте видео.") },
        confirmButton = { TextButton({ needChannel = false; onCreateChannel() }) { Text("Создать канал") } },
        dismissButton = { TextButton({ needChannel = false }) { Text("Не сейчас") } })

    if (choosing) ShortSourceSheet(onDismiss = { choosing = false },
        onGallery = {
            choosing = false
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        },
        onCamera = {
            choosing = false
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
            else cameraPermission.launch(Manifest.permission.CAMERA)
        })

    composing?.let { uri ->
        ShortComposer(directory, channelId, uri, onClose = { composing = null },
            onPublished = { id -> composing = null; published = true; scope.launch { reload(id) } })
    }
}

/** Экран вкладки без ленты: заголовок с «+» и спокойная подсказка. */
@Composable
internal fun ShortsPlaceholder(published: Boolean, onAdd: () -> Unit, error: String? = null) {
    Column(Modifier.fillMaxSize()) {
        Header("Shorts") {
            Box(Modifier.size(40.dp).clip(CircleShape).background(SalomTheme.colors.accent)
                .clickable(role = Role.Button, onClickLabel = "Добавить видео", onClick = onAdd),
                contentAlignment = Alignment.Center) {
                SalomSvgIcon("plus", SalomTheme.colors.onAccent, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxSize().padding(SalomSpace.xl), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            NavIcon(6, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(48.dp))
            Spacer(Modifier.height(SalomSpace.lg))
            Text(if (published) "Видео опубликовано" else if (error != null) "Лента не загрузилась" else "Пока нет Shorts",
                style = SalomTheme.type.subtitle, textAlign = TextAlign.Center)
            Spacer(Modifier.height(SalomSpace.xs))
            Text(if (published) "Оно появится в вашем канале и в ленте Shorts" else error ?: "Короткие вертикальные видео от каналов",
                style = SalomTheme.type.body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(SalomSpace.lg))
            OutlinedButton(onAdd) { Text("Добавить видео") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortSourceSheet(onDismiss: () -> Unit, onGallery: () -> Unit, onCamera: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        ShortSourceList(onGallery, onCamera)
    }
}

/** Верх ленты поверх видео: название вкладки и «+». */
@Composable
private fun ShortsTopBar(onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Text("Shorts", style = SalomTheme.type.title.copy(shadow = androidx.compose.ui.graphics.Shadow(
            androidx.compose.ui.graphics.Color.Black.copy(alpha = .6f), blurRadius = 6f)), color = androidx.compose.ui.graphics.Color.White)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp).clip(CircleShape).background(SalomTheme.colors.accent)
            .clickable(role = Role.Button, onClickLabel = "Добавить видео", onClick = onAdd),
            contentAlignment = Alignment.Center) {
            SalomSvgIcon("plus", SalomTheme.colors.onAccent, Modifier.size(22.dp))
        }
    }
}

/** Два источника видео: галерея и камера. До 2 минут, длинное видео можно обрезать. */
@Composable
internal fun ShortSourceList(onGallery: () -> Unit, onCamera: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = SalomSpace.xl)) {
        Text("Новый Shorts", style = SalomTheme.type.subtitle, modifier = Modifier.padding(horizontal = SalomSpace.lg))
        Text("Вертикальное видео до 2 минут", style = SalomTheme.type.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs))
        SourceRow("gallery", "Выбрать из галереи", onGallery)
        SourceRow("camera", "Снять на камеру", onCamera)
    }
}

@Composable
private fun SourceRow(icon: String, title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md), verticalAlignment = Alignment.CenterVertically) {
        SalomSvgIcon(icon, MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(SalomSpace.md))
        Text(title, style = SalomTheme.type.body)
    }
}
