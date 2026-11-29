package com.mukimov.salom

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

private val postFilters = linkedMapOf("all" to "Публикации", "media" to "Медиа", "files" to "Файлы", "links" to "Ссылки")

private suspend fun DirectoryClient.channel(path: String, method: String = "GET", body: JSONObject? = null) =
    withContext(Dispatchers.IO) { request(path, body, method) }

private fun JSONObject.rows(key: String): List<JSONObject> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it) }
}

@Composable
internal fun ChannelScreen(directory: DirectoryClient, dark: Boolean, initiallyMine: Boolean, onExit: () -> Unit) {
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
    var writing by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val media = remember(directory) { MediaFiles(context, directory) }
    var draftFile by remember { mutableStateOf<Attachment?>(null) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }

    val accent = if (dark) Color(0xFFAE97FF) else Color(0xFF6038C5)
    val surface = if (dark) Color(0xFF1D1A28) else Color(0xFFF2EDFD)
    val base = if (dark) Color(0xFF110F18) else Color(0xFFFCFAFF)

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
    BackHandler { back() }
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
            rows = (rows + payload.rows(key)).distinctBy { it.getString("id") }
            more = payload.optBoolean("has_more")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.message ?: "Не удалось загрузить каналы" }
        finally { loading = false }
    }

    Column(Modifier.fillMaxSize().background(base).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { back() }) { Text("Назад", color = accent) }
            Text(if (creating) "Создать канал" else if (discussion != null) "Комментарии"
                else if (active != null) "Канал" else if (mine) "Мои каналы" else "Каналы",
                fontWeight = FontWeight.Bold, fontSize = 25.sp, modifier = Modifier.weight(1f))
            if (active == null && !creating) TextButton(onClick = { creating = true }) { Text("+ Создать", color = accent) }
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6844D6), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
                onClick = { act {
                    val created = directory.channel("channels", "POST",
                        JSONObject().put("title", title).put("description", description).put("category", type))
                    channel = created; postFilter = "all"; active = created.getString("id"); creating = false; reload()
                } }) { Text("Создать канал") }
        } else {
            if (active == null) {
                Row {
                    FilterChip(!mine, { mine = false; page = 0 }, label = { Text("Каталог") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(mine, { mine = true; page = 0 }, label = { Text("Мои каналы") })
                }
                OutlinedTextField(query, { query = it.take(60); page = 0 }, Modifier.fillMaxWidth(),
                    label = { Text("Поиск по названию") }, singleLine = true, shape = RoundedCornerShape(18.dp))
                CategoryRow(category, accent) { category = it; page = 0 }
            }
            error?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { reload() }) { Text("Повторить", color = accent) }
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)) {
                val current = channel.takeIf { active != null && discussion == null }
                current?.let { data ->
                    item("header") {
                        Column(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(24.dp)).padding(18.dp)) {
                            ChannelBadge(data.getString("title"), accent)
                            Text(data.getString("title"), fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                            Text("Подписчики · ${data.getInt("subscribers")}", color = accent)
                            data.optString("description").takeIf(String::isNotBlank)?.let { Text(it, Modifier.padding(top = 8.dp)) }
                            val subscribed = data.optInt("subscribed") == 1
                            if (data.optString("owner_id") == directory.ownId) {
                                TextButton(onClick = { writing = true }) { Text("Новая публикация", color = accent) }
                            } else Button(enabled = !busy, onClick = { act {
                                channel = directory.channel("channels/${data.getString("id")}/subscription?enabled=${!subscribed}", "PUT", JSONObject())
                            } }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6844D6), contentColor = Color.White)) {
                                Text(if (subscribed) "Отписаться" else "Подписаться")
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
                        active == null -> Row(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(16.dp))
                            .clickable { postFilter = "all"; active = id; reload() }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ChannelBadge(data.getString("title"), accent)
                            Column(Modifier.weight(1f)) {
                                Text(data.getString("title"), fontWeight = FontWeight.SemiBold)
                                Text("${categories[data.getString("category")]} · ${data.getInt("subscribers")} подписчиков", color = accent, fontSize = 12.sp)
                            }
                        }
                        else -> Column(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(16.dp)).padding(12.dp)) {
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
                            if (discussion == null) Row {
                                TextButton(enabled = !busy, onClick = { act {
                                    directory.channel("channel-posts/$id/reaction", "PUT",
                                        JSONObject().put("emoji", if (data.isNull("my_reaction")) "❤️" else JSONObject.NULL))
                                    reload()
                                } }) { Text("♥ ${data.getInt("reactions")}", color = accent) }
                                TextButton(onClick = { discussion = id; reload() }) { Text("Комментарии · ${data.getInt("comments")}", color = accent) }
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6844D6), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()) { Text("Прокомментировать") }
        }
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
            FilterChip(current == id, { onSelect(id) }, label = { Text(label, color = if (current == id) accent else MaterialTheme.colorScheme.onSurface) })
        }
    }
}

@Composable
private fun ChannelBadge(title: String, accent: Color) {
    Box(Modifier.size(48.dp).background(accent.copy(alpha = .19f), CircleShape), contentAlignment = Alignment.Center) {
        Text(title.take(2).uppercase(), color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
