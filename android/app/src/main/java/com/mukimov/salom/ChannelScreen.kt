package com.mukimov.salom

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.graphics.Brush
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

private val categories = linkedMapOf("" to "Все", "news" to "Новости", "music" to "Музыка",
    "movies" to "Кино", "games" to "Игры", "other" to "Другое")
private val categoryIcons = linkedMapOf(
    "" to OutlineIcon.ALL, "movies" to OutlineIcon.FILM, "music" to OutlineIcon.MUSIC,
    "games" to OutlineIcon.GAMES, "news" to OutlineIcon.NEWS, "other" to OutlineIcon.MORE
)

private val postFilters = linkedMapOf("all" to "Публикации", "media" to "Медиа", "files" to "Файлы", "links" to "Ссылки")

private fun categoryBrush(category: String): Brush {
    val from = when (category) {
        "news" -> 0xFF7C4DFF
        "music" -> 0xFFFF6E9C
        "movies" -> 0xFF00B4D8
        "games" -> 0xFF32CD75
        else -> 0xFF8B5CF6
    }
    val to = when (category) {
        "news" -> 0xFF3D1F8E
        "music" -> 0xFF701F4E
        "movies" -> 0xFF004E66
        "games" -> 0xFF146334
        else -> 0xFF4C1D95
    }
    return Brush.verticalGradient(listOf(Color(from), Color(to)))
}

private suspend fun DirectoryClient.channel(path: String, method: String = "GET", body: JSONObject? = null) =
    withContext(Dispatchers.IO) { request(path, body, method) }

private fun JSONObject.rows(key: String): List<JSONObject> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it) }
}

@Composable
internal fun ChannelScreen(directory: DirectoryClient, dark: Boolean, initiallyMine: Boolean, visible: Boolean, home: Boolean, onChats: () -> Unit, onExit: () -> Unit) {
    var mine by rememberSaveable { mutableStateOf(initiallyMine) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var active by rememberSaveable { mutableStateOf<String?>(null) }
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
                else if (active != null) "Канал" else if (mine) "Мои каналы" else if (home) "Салом" else "Каналы",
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
                Text("+", color = accent, fontSize = 28.sp)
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
                if (catalog && home) {
                    Row(Modifier.fillMaxWidth().frostedPanel(RoundedCornerShape(18.dp)).padding(3.dp).selectableGroup()) {
                        listOf("Чаты", "Каналы").forEachIndexed { index, title ->
                            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(15.dp))
                                .background(if (index == 1) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .selectable(index == 1, role = Role.Tab, onClick = { if (index == 0) onChats() }),
                                contentAlignment = Alignment.Center) {
                                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                    color = if (index == 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (searchOpen) OutlinedTextField(query, { query = it.take(60); page = 0 }, Modifier.fillMaxWidth(),
                    label = { Text("Поиск по названию") }, singleLine = true, shape = RoundedCornerShape(18.dp))
                if (catalog) ChannelCategoryRail(category, accent, { creating = true }) { category = it; reload() }
                if (catalog) Text(if (home && query.isBlank() && category.isBlank()) "Популярные каналы" else "Каталог каналов",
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
                        val subscribed = data.optInt("subscribed") == 1
                        val notifyOn = data.optInt("notify_enabled") == 1
                        val isOwner = data.optString("owner_id") == directory.ownId
                        Column(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(28.dp), clip = false)
                            .clip(RoundedCornerShape(28.dp)).background(surface)) {
                            Box(Modifier.fillMaxWidth().height(110.dp).background(categoryBrush(data.optString("category"))),
                                contentAlignment = Alignment.BottomStart) {
                                Box(Modifier.padding(start = 16.dp, bottom = 9.dp).size(60.dp)
                                    .background(base, CircleShape).border(2.dp, accent, CircleShape), contentAlignment = Alignment.Center) {
                                Text(data.getString("title").take(2).uppercase(), color = Color.White.copy(alpha = .9f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(Modifier.padding(18.dp)) {
                                Text(data.getString("title"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("Подписчики · ${data.getInt("subscribers")}", color = accent, modifier = Modifier.padding(top = 4.dp))
                                data.optString("description").takeIf(String::isNotBlank)?.let { Text(it, Modifier.padding(top = 8.dp), fontSize = 14.sp) }
                                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (isOwner) {
                                        Button(onClick = { writing = true }, modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(16.dp)) { Text("Новая публикация") }
                                    } else {
                                        Button(enabled = !busy, onClick = { act {
                                            channel = directory.channel("channels/${data.getString("id")}/subscription?enabled=${!subscribed}", "PUT", JSONObject())
                                        } }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) {
                                            Text(if (subscribed) "Отписаться" else "Подписаться")
                                        }
                                        OutlinedButton(onClick = { act {
                                            channel = directory.channel("channels/${data.getString("id")}/notify?enabled=${!notifyOn}", "PUT", JSONObject())
                                        } }, enabled = !busy, shape = RoundedCornerShape(16.dp)) {
                                            Text(if (notifyOn) "🔔 Вкл." else "🔕 Выкл.", fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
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
                                    Box(Modifier.size(40.dp).background(categoryBrush(cat), CircleShape),
                                        contentAlignment = Alignment.Center) {
                                        Text(data.getString("title").take(2).uppercase(), color = Color.White,
                                            fontWeight = FontWeight.Bold)
                                    }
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
                        else -> Column(Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp), clip = false)
                            .clip(RoundedCornerShape(20.dp)).background(surface).padding(14.dp)) {
                            if (discussion != null) Text(data.getString("author"), color = accent, fontWeight = FontWeight.SemiBold)
                            data.getString("body").takeIf(String::isNotBlank)?.let { Text(linkedMessage(it)) }
                            if (discussion == null && !data.isNull("file_name")) {
                                val file = Attachment(id, data.getString("file_name"), data.getString("file_mime"),
                                    data.getLong("file_size"), kind = "channel")
                                BoxWithConstraints(Modifier.fillMaxWidth()) {
                                    AttachmentBubble(file, media, MaterialTheme.colorScheme.onSurface, maxWidth,
                                        onLongPress = null, onPreview = { viewing = it }, photoMeta = null)
                                }
                            }
                            if (discussion == null) Row(verticalAlignment = Alignment.CenterVertically) {
                                val counts = data.optJSONObject("reaction_counts")
                                val top = counts?.let { tally ->
                                    tally.keys().asSequence().sortedByDescending { tally.optInt(it) }
                                        .filter { tally.optInt(it) > 0 }.toList()
                                } ?: emptyList()
                                val summary = top.take(5).joinToString(" ") { "$it ${counts?.optInt(it) ?: 0}" }
                                val selectedEmoji = data.optString("my_reaction").let { if (it == "null") "" else it }
                                var reacting by remember { mutableStateOf(false) }
                                val bump by animateFloatAsState(if (reacting) 1.12f else 1f,
                                    animationSpec = spring(dampingRatio = .45f), label = "reactionBump")
                                TextButton(enabled = !busy, onClick = {
                                    reacting = true
                                    scope.launch { delay(180); reacting = false }
                                    reactionPost = data
                                }, modifier = Modifier.scale(bump)) {
                                    AnimatedContent(targetState = if (summary.isNotBlank()) summary
                                        else if (data.optInt("reactions") > 0) "${selectedEmoji.ifEmpty { "❤️" }} ${data.optInt("reactions")}" else "Реакция",
                                        transitionSpec = { (fadeIn(tween(150)) + scaleIn(tween(190), initialScale = .82f)) togetherWith fadeOut(tween(90)) },
                                        label = "reactionCount") { Text(it, color = accent) }
                                }
                                TextButton(onClick = { discussion = id; reload() }) { Text("Комментарии · ${data.getInt("comments")}", color = accent) }
                                Text("👁 ${data.optInt("views")}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                            }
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
            act {
                val updated = directory.channel("channel-posts/$id/reaction", "PUT",
                    JSONObject().put("emoji", if (emoji == current) JSONObject.NULL else emoji))
                val newCounts = updated.optJSONObject("reaction_counts")
                if (newCounts == null) reload()
                else rows = rows.map { item ->
                    if (item.getString("id") != id) item else JSONObject(item.toString())
                        .put("my_reaction", updated.opt("emoji"))
                        .put("reactions", updated.getInt("reactions"))
                        .put("reaction_counts", newCounts)
                }
            }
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



@Composable
private fun ChannelCategoryRail(selected: String, accent: Color, onCreate: () -> Unit, select: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        items(categoryIcons.entries.toList(), key = { it.key }) { (id, icon) ->
            Column(Modifier.width(59.dp).selectable(selected == id, role = Role.Tab, onClick = { select(id) }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(43.dp).border(1.dp, if (selected == id) accent else Color.Transparent, CircleShape)
                    .padding(3.dp).background(categoryBrush(id), CircleShape), contentAlignment = Alignment.Center) {
                    OutlineGlyph(icon, Color.White)
                }
                Text(if (id.isEmpty()) "Все каналы" else categories.getValue(id), Modifier.padding(top = 5.dp),
                    color = if (selected == id) accent else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
        item("create") {
            Column(Modifier.width(59.dp).clickable(role = Role.Button, onClick = onCreate),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(43.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center) { OutlineGlyph(OutlineIcon.ADD, accent) }
                Text("Добавить", Modifier.padding(top = 5.dp), fontSize = 11.sp)
            }
        }
    }
}
