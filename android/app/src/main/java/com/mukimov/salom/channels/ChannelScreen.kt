package com.mukimov.salom.channels

import com.mukimov.salom.conversation.AttachmentBubble
import com.mukimov.salom.conversation.AttachmentViewer
import com.mukimov.salom.conversation.ChatGlyph
import com.mukimov.salom.conversation.linkedMessage
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.MediaFiles
import com.mukimov.salom.ui.components.OutlineGlyph

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val postFilters = linkedMapOf("all" to "Публикации", "media" to "Медиа", "files" to "Файлы", "links" to "Ссылки")

private suspend fun DirectoryClient.channel(path: String, method: String = "GET", body: JSONObject? = null) =
    withContext(Dispatchers.IO) { request(path, body, method) }

private fun JSONObject.rows(key: String): List<JSONObject> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it) }
}

@Composable
internal fun ChannelScreen(directory: DirectoryClient, dark: Boolean, initiallyMine: Boolean, visible: Boolean,
    initialChannel: String? = null, onExit: () -> Unit) {
    var mine by rememberSaveable { mutableStateOf(initiallyMine) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var active by rememberSaveable { mutableStateOf(initialChannel) }
    var discussion by rememberSaveable { mutableStateOf<String?>(null) }
    var postFilter by rememberSaveable { mutableStateOf("all") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var channel by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf(listOf("👍", "❤️", "🔥")) }
    var reactionPost by remember { mutableStateOf<JSONObject?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val media = remember(directory) { MediaFiles(context, directory) }
    var draftFile by remember { mutableStateOf<Attachment?>(null) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }

    val accent = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val base = MaterialTheme.colorScheme.background

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val catalog = active == null && !creating && !mine

    fun reload() { page = 0; rows = emptyList(); more = false; loading = true; refresh++ }
    fun back() {
        if (busy) return
        when {
            creating -> creating = false
            discussion != null -> { discussion = null; reload() }
            active != null && initialChannel != null -> onExit()
            active != null -> { active = null; channel = null; reload() }
            else -> onExit()
        }
    }
    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message ?: "Действие не выполнено. Повтори попытку." }
            finally { busy = false }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) act {
            val prepared = media.prepare(uri, durable = true, optimizePhoto = true)
            draftFile?.let { media.removeLocal(it) }
            draftFile = prepared
        }
    }
    var saving by remember { mutableStateOf<Attachment?>(null) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val file = saving
        saving = null
        if (uri != null && file != null) act {
            withContext(Dispatchers.IO) {
                val source = media.file(file)
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "Не удалось сохранить файл" }
                    .use { output -> source.inputStream().use { it.copyTo(output) } }
            }
            android.widget.Toast.makeText(context, "Файл сохранён", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    var imageKind by rememberSaveable { mutableStateOf("avatar") }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = active
        if (uri != null && id != null) act {
            channel = directory.uploadChannelImage(id, imageKind, channelJpeg(context, uri, imageKind == "banner"))
        }
    }
    fun share(text: String) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        context.startActivity(android.content.Intent.createChooser(send, "Поделиться"))
    }
    fun setReaction(id: String, emoji: String?) = act {
        val updated = directory.channel("channel-posts/$id/reaction", "PUT",
            JSONObject().put("emoji", emoji ?: JSONObject.NULL))
        val newCounts = updated.optJSONObject("reaction_counts")
        if (newCounts == null) reload()
        else rows = rows.map { item ->
            if (item.getString("id") != id) item else JSONObject(item.toString())
                .put("my_reaction", updated.opt("emoji"))
                .put("reactions", updated.getInt("reactions"))
                .put("reaction_counts", newCounts)
        }
    }
    if (viewing != null) {
        AttachmentViewer(viewing!!, media) { viewing = null }
        return
    }
    BackHandler(enabled = visible) { back() }
    LaunchedEffect(active, discussion, mine, category, query, page, refresh, postFilter) {
        loading = true
        error = null
        if (page == 0) { rows = emptyList(); more = false }
        try {
            val offset = page * 30
            val current = active
            val post = discussion
            if (current == null && query.isNotBlank()) delay(250)
            val (payload, key) = when {
                post != null -> directory.channel("channel-posts/$post/comments?offset=$offset") to "comments"
                current != null -> {
                    if (page == 0) channel = directory.channel("channels/$current")
                    directory.channel("channels/$current/posts?offset=$offset&kind=$postFilter") to "posts"
                }
                else -> {
                    val filter = category.takeIf(String::isNotBlank)?.let { "&category=" + Uri.encode(it) }.orEmpty()
                    directory.channel("channels?mine=$mine&offset=$offset&q=" + Uri.encode(query) + filter) to "channels"
                }
            }
            payload.optJSONArray("reaction_choices")?.let { reactions ->
                choices = List(reactions.length().coerceAtMost(40)) { reactions.getString(it) }
            }
            rows = (rows + payload.rows(key)).distinctBy { it.getString("id") }
            more = payload.optBoolean("has_more")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.message ?: "Не удалось загрузить каналы" }
        finally { loading = false }
    }

    Column(Modifier.fillMaxSize().background(base).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!catalog) IconButton(onClick = { back() }, modifier = Modifier.semantics { contentDescription = "Назад" }) {
                ChatGlyph("back", MaterialTheme.colorScheme.onSurface)
            }
            Text(if (creating) "Создать канал" else if (discussion != null) "Комментарии"
                else if (active != null) "Канал" else if (mine) "Мои каналы" else "Каналы",
                fontWeight = FontWeight.SemiBold, fontSize = 22.sp, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (catalog) IconButton(onClick = {
                searchOpen = !searchOpen
                if (!searchOpen) { query = ""; reload() }
            }, modifier = Modifier.semantics { contentDescription = "Поиск по каналам" }) {
                Canvas(Modifier.size(20.dp)) {
                    val color = accent
                    drawCircle(color, size.width * .30f, Offset(size.width * .43f, size.height * .43f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    drawLine(color, Offset(size.width * .65f, size.height * .65f),
                        Offset(size.width * .91f, size.height * .91f), 2.dp.toPx())
                }
            }
            if (active == null && !creating) IconButton(onClick = { creating = true },
                modifier = Modifier.semantics { contentDescription = "Создать канал" }) {
                ChannelIcon("plus", accent, Modifier.size(24.dp))
            }
        }
        if (creating) {
            var title by rememberSaveable { mutableStateOf("") }
            var description by rememberSaveable { mutableStateOf("") }
            var type by rememberSaveable { mutableStateOf("other") }
            OutlinedTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Название") }, singleLine = true)
            OutlinedTextField(description, { description = it.take(700) }, Modifier.fillMaxWidth(), label = { Text("Описание") }, minLines = 3)
            CategoryRow(type, accent, includeAll = false) { type = it }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = !busy && title.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                onClick = { act {
                    val created = directory.channel("channels", "POST",
                        JSONObject().put("title", title).put("description", description).put("category", type))
                    channel = created; postFilter = "all"; active = created.getString("id"); creating = false; reload()
                } }) { Text("Создать канал") }
        } else {
            if (active == null) {
                if (searchOpen) OutlinedTextField(query, { query = it.take(60); page = 0 }, Modifier.fillMaxWidth(),
                    label = { Text("Поиск по названию") }, singleLine = true, shape = RoundedCornerShape(18.dp))
                if (catalog) ChannelCategoryRail(category, accent, { creating = true }) { category = it; reload() }
                if (catalog) Text(if (query.isBlank() && category.isBlank()) "Популярные каналы" else "Каталог каналов",
                    Modifier.padding(top = 10.dp, bottom = 8.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            error?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { reload() }) { Text("Повторить", color = accent) }
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (active == null) 2.dp else 9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)) {
                val current = channel.takeIf { active != null && discussion == null }
                current?.let { data ->
                    item("header") {
                        val channelId = data.getString("id")
                        val title = data.getString("title")
                        val description = data.optString("description").takeUnless { it == "null" }.orEmpty()
                        val subscribed = data.optInt("subscribed") == 1
                        val notifyOn = data.optInt("notify_enabled") == 1
                        ChannelHeader(title, description, data.optInt("subscribers"),
                            data.optString("avatar_url"), data.optString("banner_url"),
                            isOwner = data.optString("owner_id") == directory.ownId, subscribed = subscribed,
                            notifyOn = notifyOn, busy = busy,
                            onSubscribe = { act { channel = directory.channel("channels/$channelId/subscription?enabled=${!subscribed}", "PUT", JSONObject()) } },
                            onNotify = { act { channel = directory.channel("channels/$channelId/notify?enabled=${!notifyOn}", "PUT", JSONObject()) } },
                            onWrite = { writing = true },
                            onShare = { share("Канал «$title» в SALOM" + description.takeIf(String::isNotBlank)?.let { "\n\n$it" }.orEmpty()) },
                            onAvatar = { imageKind = "avatar"; pickImage.launch("image/*") },
                            onBanner = { imageKind = "banner"; pickImage.launch("image/*") },
                            isMain = data.optInt("is_main") == 1,
                            onMakeMain = { act { channel = directory.channel("channels/$channelId/main", "PUT", JSONObject()) } })
                    }
                    item("filters") {
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(postFilters.entries.toList()) { (kind, label) ->
                                FilterChip(postFilter == kind, { postFilter = kind; reload() }, label = { Text(label) })
                            }
                        }
                    }
                }
                items(rows, key = { it.getString("id") }) { data ->
                    val id = data.getString("id")
                    when {
                        active == null -> {
                            val cat = data.getString("category")
                            Column {
                                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(14.dp)).clickable { postFilter = "all"; active = id; reload() }
                                    .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    val photo = data.optString("avatar_url").takeUnless { it == "null" }.orEmpty()
                                    if (photo.isNotBlank()) ChannelAvatar(photo, data.getString("title"), 44) else CategoryBadge(cat, 44)
                                    Column(Modifier.weight(1f)) {
                                        Text(data.getString("title"), fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val detail = data.optString("description").takeUnless { it.isBlank() || it == "null" }
                                        Text(detail ?: categories[cat].orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("${data.getInt("subscribers")} подп.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                                }
                                HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                            }
                        }
                        discussion != null -> ChannelCommentRow(data.getString("author"), data.getString("body"),
                            data.optDouble("created"))
                        else -> {
                            val file = if (data.isNull("file_name")) null else Attachment(id, data.getString("file_name"),
                                data.getString("file_mime"), data.getLong("file_size"), kind = "channel")
                            val mine = data.optString("my_reaction").takeUnless { it.isBlank() || it == "null" }
                            val body = data.getString("body")
                            ChannelPostCard(body, data.optDouble("created"), liked = mine != null,
                                likes = data.optInt("reactions"), comments = data.optInt("comments"), views = data.optInt("views"),
                                attachment = file?.let { attached -> {
                                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                                        AttachmentBubble(attached, media, MaterialTheme.colorScheme.onSurface, maxWidth,
                                            onLongPress = null, onPreview = { viewing = it }, photoMeta = null)
                                    }
                                } },
                                onLike = { if (!busy) setReaction(id, if (mine != null) null else "❤️") },
                                onReactions = { if (!busy) reactionPost = data },
                                onComments = { discussion = id; reload() },
                                onShare = { share(listOfNotNull(body.takeIf(String::isNotBlank),
                                    "— канал «${channel?.optString("title").orEmpty()}» в SALOM").joinToString("\n\n")) },
                                onDownload = file?.let { attached -> { saving = attached; saveFile.launch(attached.name) } })
                        }
                    }
                }
                if (loading && rows.isEmpty() && active == null) {
                    item("skeleton") {
                        val shimmer by rememberInfiniteTransition(label = "channel-skeleton").animateFloat(
                            initialValue = 0.45f, targetValue = 0.9f,
                            animationSpec = infiniteRepeatable<Float>(tween(700), RepeatMode.Reverse), label = "channel-skeleton-alpha")
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(4) {
                                Box(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(22.dp)).background(surface.copy(alpha = shimmer)))
                            }
                        }
                    }
                }
                if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent) }
                if (!loading && rows.isEmpty() && error == null) item {
                    Text(if (active == null) "Каналы не найдены" else if (discussion == null) "Публикаций пока нет" else "Комментариев пока нет",
                        Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (more && !loading && error == null) item { TextButton(onClick = { page++ }) { Text("Показать ещё", color = accent) } }
            }
            if (discussion != null) Button(onClick = { writing = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text("Прокомментировать") }
        }
    }

    reactionPost?.let { post ->
        val id = post.getString("id")
        val current = post.optString("my_reaction").let { if (it == "null") "" else it }
        val counts = post.optJSONObject("reaction_counts")
        val quick = remember(post) {
            val top = counts?.let { tally ->
                tally.keys().asSequence().sortedByDescending { tally.optInt(it) }
                    .filter { tally.optInt(it) > 0 }.toList()
            } ?: emptyList()
            (top.take(5) + choices.filterNot { top.contains(it) }).distinct().take(6)
        }
        fun pick(emoji: String) {
            reactionPost = null
            setReaction(id, if (emoji == current) null else emoji)
        }
        AlertDialog(onDismissRequest = { reactionPost = null }, title = { Text("Реакции") },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quick.forEach { emoji ->
                            val selected = emoji == current
                            TextButton(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.textButtonColors(containerColor =
                                    if (selected) accent.copy(alpha = .26f) else Color.Transparent),
                                onClick = { pick(emoji) }) { Text(emoji, fontSize = 22.sp) }
                        }
                    }
                    LazyVerticalGrid(columns = GridCells.Adaptive(44.dp), modifier = Modifier.heightIn(max = 300.dp)) {
                        itemsIndexed(choices) { index, emoji ->
                            var shown by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) { delay(16L * index); shown = true }
                            AnimatedVisibility(visible = shown,
                                enter = scaleIn(initialScale = .55f, animationSpec = spring(dampingRatio = .5f)) + fadeIn(tween(160))) {
                                val selected = emoji == current
                                TextButton(contentPadding = PaddingValues(2.dp),
                                    colors = ButtonDefaults.textButtonColors(containerColor =
                                        if (selected) accent.copy(alpha = .24f) else Color.Transparent),
                                    onClick = { pick(emoji) }) { Text(emoji, fontSize = 24.sp) }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { reactionPost = null }) { Text("Закрыть") } })
    }

    if (writing) {
        fun closeEditor() {
            writing = false
            draftFile?.let { file -> scope.launch { media.removeLocal(file) } }
            draftFile = null
        }
        var text by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = { if (!busy) closeEditor() },
            title = { Text(if (discussion == null) "Новая публикация" else "Комментарий") },
            text = { Column {
                OutlinedTextField(text, { text = it.take(4000) }, label = { Text("Текст") }, minLines = 3)
                if (discussion == null) {
                    TextButton(enabled = !busy, onClick = { pickFile.launch(arrayOf("*/*")) }) {
                        Text(draftFile?.name ?: "Добавить фото, видео или файл")
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(enabled = !busy && (text.isNotBlank() || draftFile != null), onClick = { act {
                val path = discussion?.let { "channel-posts/$it/comments" } ?: "channels/$active/posts"
                val file = draftFile
                if (file == null) directory.channel(path, "POST", JSONObject().put("text", text))
                else {
                    if (text.length > 400) throw DirectoryException("Подпись может содержать до 400 символов")
                    directory.publishChannelFile(checkNotNull(active), file, text, media.file(file))
                }
                closeEditor(); reload()
            } }) { Text("Отправить") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { closeEditor() }) { Text("Отмена") } })
    }
}

@Composable
private fun CategoryRow(current: String, accent: Color, includeAll: Boolean = true, onSelect: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(categories.entries.filter { includeAll || it.key.isNotEmpty() }.toList()) { (id, label) ->
            val color = if (current == id) accent else MaterialTheme.colorScheme.onSurface
            FilterChip(current == id, { onSelect(id) }, label = { Text(label, color = color) },
                leadingIcon = { OutlineGlyph(categoryIcons.getValue(id), color, Modifier.size(17.dp)) })
        }
    }
}
