package com.mukimov.salom.groups

import com.mukimov.salom.conversation.AnimatedReactionLabel
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupMessage
import com.mukimov.salom.data.GroupSummary

import com.mukimov.salom.ui.theme.SalomTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun GroupsBar(directory: DirectoryClient, onCreate: () -> Unit, onOpen: (GroupSummary) -> Unit) {
    var groups by remember { mutableStateOf<List<GroupSummary>?>(null) }
    LaunchedEffect(directory) {
        groups = runCatching { directory.groups() }.getOrNull() ?: emptyList()
    }
    val list = groups
    if (list == null) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Группы", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onCreate) { Text("+ Создать", color = MaterialTheme.colorScheme.primary) }
    }
    if (list.isEmpty()) {
        Text("Групп пока нет. Создай первую!", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { group ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.clickable { onOpen(group) }) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Text(group.title.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(group.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${group.members} участн.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GroupCreateDialog(directory: DirectoryClient, onCreated: (GroupSummary) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новая группа") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(60) }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(700) }, label = { Text("Описание (необязательно)") }, minLines = 2)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && title.trim().length >= 2, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        val created = directory.createGroup(title.trim(), description.trim())
                        onCreated(created)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) { error = failure.message ?: "Не удалось создать группу" }
                    finally { busy = false }
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = { if (!busy) onDismiss() }) { Text("Отмена") } },
    )
}

@Composable
internal fun GroupChatScreen(directory: DirectoryClient, group: GroupSummary, onBack: () -> Unit) {
    var rows by remember(group.id) { mutableStateOf<List<GroupMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var draft by rememberSaveable { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<GroupMessage?>(null) }
    var pinned by remember { mutableStateOf<GroupMessage?>(null) }
    var showMembers by remember { mutableStateOf(false) }
    var members by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            try {
                val (messages, _) = directory.groupMessages(group.id)
                rows = messages
                pinned = directory.groupPin(group.id)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message }
            finally { loading = false }
        }
    }
    LaunchedEffect(group.id) { reload() }
    LaunchedEffect(group.id) {
        runCatching {
            directory.realtime("*").collect { event ->
                if (event.type == "group_event" && event.groupId == group.id) reload()
            }
        }
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        val clientId = java.util.UUID.randomUUID().toString()
        scope.launch {
            try {
                val sent = directory.sendGroupMessage(group.id, text, clientId, replyTo?.id)
                rows = rows + sent
                draft = ""
                replyTo = null
                directory.markGroupRead(group.id, sent.id)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).heightIn(min = 56.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Назад") }
            Column(Modifier.weight(1f)) {
                Text(group.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${group.members} участников", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { showMembers = true }) { Text("Участники") }
        }
        pinned?.let {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .5f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("📌 ", fontSize = 13.sp)
                Column(Modifier.weight(1f)) {
                    Text(it.senderName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(it.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { scope.launch { runCatching { directory.unpinGroup(group.id) }; pinned = null } }) { Text("Снять") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
        Box(Modifier.weight(1f)) {
            if (loading && rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp) }
            } else {
                LazyColumn(reverseLayout = true, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(rows.asReversed(), key = { it.id }) { message ->
                        GroupBubble(message, directory, group, replyTo = { replyTo = message }, onEdit = {
                            scope.launch { runCatching { directory.editGroupMessage(group.id, message.id, it) } }
                        }, onDelete = {
                            scope.launch { runCatching { directory.deleteGroupMessage(group.id, message.id) }; reload() }
                        }, onReact = { emoji ->
                            scope.launch { runCatching { directory.reactGroupMessage(group.id, message.id, emoji) }; reload() }
                        }, onPin = {
                            scope.launch { runCatching { directory.pinGroup(group.id, message.id) }; pinned = message }
                        })
                    }
                }
            }
        }
        replyTo?.let {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ответ: ${it.senderName}: ${it.text}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { replyTo = null }) { Text("×") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(24.dp)
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.take(4000) },
                singleLine = false,
                maxLines = 4,
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    Box(Modifier.weight(1f).clip(shape).background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (draft.isEmpty()) Text("Сообщение группы…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { send() }, shape = CircleShape, modifier = Modifier.size(46.dp), contentPadding = PaddingValues(0.dp), enabled = draft.isNotBlank()) {
                Text("➤", fontSize = 18.sp)
            }
        }
    }

    if (showMembers) {
        MembersDialog(directory, group) { showMembers = false }
    }
}

@Composable
private fun GroupBubble(message: GroupMessage, directory: DirectoryClient, group: GroupSummary,
                        replyTo: () -> Unit, onEdit: (String) -> Unit, onDelete: () -> Unit,
                        onReact: (String) -> Unit, onPin: () -> Unit) {
    val dark = SalomTheme.isDark
    val bubbleColor = if (message.mine) (if (dark) Color(0xFF383838) else Color(0xFFE8E8E8)) else (if (dark) Color(0xFF242424) else Color.White)
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start) {
        Box {
            Surface(shape = RoundedCornerShape(17.dp, 17.dp, if (message.mine) 5.dp else 17.dp, if (message.mine) 17.dp else 5.dp),
                color = bubbleColor, modifier = Modifier.widthIn(max = 300.dp)
                    .combinedClickable(onLongClick = { menu = true }, onLongClickLabel = "Действия с сообщением") { menu = true }) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!message.mine) Text(message.senderName, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Text(message.text, fontSize = 14.sp, lineHeight = 19.sp)
                    AnimatedReactionLabel(message.reactionCounts.entries.sortedBy { it.key }.joinToString(" ") { "${it.key} ${it.value}" },
                        LocalContentColor.current, textModifier = Modifier.padding(top = 2.dp))
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                DropdownMenuItem(text = { Text("Ответить") }, onClick = { menu = false; replyTo() })
                DropdownMenuItem(text = { Text("Реакция ❤️") }, onClick = { menu = false; onReact("❤️") })
                DropdownMenuItem(text = { Text("Реакция 🔥") }, onClick = { menu = false; onReact("🔥") })
                DropdownMenuItem(text = { Text("Закрепить") }, onClick = { menu = false; onPin() })
                if (message.mine) {
                    DropdownMenuItem(text = { Text("Редактировать") }, onClick = { menu = false; onEdit(message.text) })
                }
                DropdownMenuItem(text = { Text("Удалить у себя") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun MembersDialog(directory: DirectoryClient, group: GroupSummary, onDismiss: () -> Unit) {
    var addUsername by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Участники") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(addUsername, { addUsername = it.take(24) }, label = { Text("username") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                directory.addGroupMember(group.id, username = addUsername.trim())
                                addUsername = ""
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (failure: Exception) { error = failure.message ?: "Не удалось добавить" }
                            finally { busy = false }
                        }
                    }) { Text("Добавить") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                Spacer(Modifier.height(6.dp))
                Text("Подробное управление участниками и ролями — в окне группы на ПК/веб-версии. Здесь можно добавить участника по username. (${group.members} участников)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { if (!busy) onDismiss() }) { Text("Готово") } },
    )
}
