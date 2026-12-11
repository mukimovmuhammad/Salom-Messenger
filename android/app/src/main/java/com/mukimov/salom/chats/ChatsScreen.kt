package com.mukimov.salom.chats

import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.stories
import com.mukimov.salom.data.visibleError
import com.mukimov.salom.ui.components.rememberConnecting
import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.data.ConversationPreview
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.GroupSummary
import com.mukimov.salom.data.LocalChatCache
import com.mukimov.salom.data.Store
import com.mukimov.salom.groups.GroupChatScreen
import com.mukimov.salom.groups.GroupCreateDialog
import com.mukimov.salom.savedPerson
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.components.CompactSearch
import com.mukimov.salom.ui.components.Header
import com.mukimov.salom.ui.components.NavIcon
import com.mukimov.salom.ui.components.GroupAvatar
import com.mukimov.salom.ui.components.GroupGlyph
import com.mukimov.salom.ui.components.membersLabel

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun chatListTime(seconds: Long, nowSeconds: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
    if (seconds !in 1L..253_402_300_799L) return ""
    val calendar = java.util.GregorianCalendar(zone).apply { timeInMillis = nowSeconds * 1_000 }
    val year = calendar.get(java.util.Calendar.YEAR)
    val day = calendar.get(java.util.Calendar.DAY_OF_YEAR)
    calendar.timeInMillis = seconds * 1_000
    val today = calendar.get(java.util.Calendar.YEAR) == year && calendar.get(java.util.Calendar.DAY_OF_YEAR) == day
    return java.text.SimpleDateFormat(if (today) "HH:mm" else "dd.MM.yyyy", java.util.Locale.ROOT)
        .apply { timeZone = zone }.format(calendar.time)
}

@Composable
internal fun Chats(context: Context, store: Store, accounts: List<SalomAccount>, directory: DirectoryClient, onOpenAccount: (SalomAccount) -> Unit, onOpen: (Person) -> Unit, onNew: () -> Unit, onProfile: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var activeGroup by remember { mutableStateOf<GroupSummary?>(null) }
    var creatingGroup by remember { mutableStateOf(false) }
    var remoteChats by remember { mutableStateOf<List<ConversationPreview>>(emptyList()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var nowSeconds by remember { mutableLongStateOf(System.currentTimeMillis() / 1_000) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                nowSeconds = System.currentTimeMillis() / 1_000
                delay(15_000)
            }
        }
    }
    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    // Группы показываются прямо в списке чатов. Обновляем раз в 15 секунд и после выхода из группы.
    LaunchedEffect(directory, activeGroup == null) {
        if (activeGroup != null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                try { groups = directory.groups() }
                catch (exception: CancellationException) { throw exception }
                catch (_: Exception) { }
                delay(15_000)
            }
        }
    }
    // Истории: лента обновляется раз в 30 секунд, пока «Чаты» на экране.
    LaunchedEffect(directory) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                try { StoryFeed.update(directory.stories()) }
                catch (exception: CancellationException) { throw exception }
                catch (_: Exception) { }
                delay(30_000)
            }
        }
    }
    var inboxError by remember { mutableStateOf<String?>(null) }
    val localCache = remember(context, directory.ownId) { LocalChatCache(context, directory.ownId) }
    LaunchedEffect(directory, localCache) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            remoteChats = localCache.conversations()
            while (isActive) {
                try {
                    val latest = directory.conversations()
                    if (latest != remoteChats) {
                        remoteChats = latest
                        localCache.replaceConversations(latest)
                    }
                    inboxError = null
                }
                catch (exception: CancellationException) { throw exception }
                catch (exception: DirectoryException) { inboxError = exception.visibleError() }
                delay(3000)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (activeGroup != null) {
            GroupChatScreen(directory, activeGroup!!) { activeGroup = null }
            return@Box
        }
        Column {
            Header("Чаты", connecting = rememberConnecting()) {
                Box(Modifier.size(48.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Новая группа", onClick = { creatingGroup = true })
                    .semantics { contentDescription = "Новая группа" },
                    contentAlignment = Alignment.Center) {
                    GroupGlyph(MaterialTheme.colorScheme.onSurface, Modifier.size(26.dp))
                }
                val name = store.text("name", "С").ifBlank { "С" }
                Box(Modifier.size(48.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Открыть профиль", onClick = onProfile),
                    contentAlignment = Alignment.Center) {
                    Avatar(Person("inbox-profile", name, name.take(1).uppercase(), AvatarDefault, "",
                        avatarUrl = store.text("avatar_url")), size = 38, ring = StoryFeed.ring(directory.ownId))
                }
            }
            CompactSearch(search, { search = it }, "Имя, username или номер")
            Spacer(Modifier.height(6.dp))
            val lastSaved = remember { store.messages("saved").lastOrNull() }
            if (search.isNotBlank()) {
                var searchKind by remember { mutableStateOf("people") }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(searchKind == "people", { searchKind = "people" }, label = { Text("Люди") })
                    FilterChip(searchKind == "messages", { searchKind = "messages" }, label = { Text("Сообщения") })
                }
                if (searchKind == "people") SmartPeopleResults(context, search, accounts, directory, onOpenAccount, onProfile)
                else MessageSearchResults(directory, search, onOpenAccount)
            } else LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
                item(key = "stories", contentType = "stories") {
                    val name = store.text("name", "С").ifBlank { "С" }
                    // Просмотр и добавление историй — следующие группы; пока нажатия ничего не открывают.
                    StoriesRow(Person(directory.ownId, name, name.take(1).uppercase(), AvatarDefault, "",
                        avatarUrl = store.text("avatar_url")), directory.ownId, StoryFeed.people,
                        onAdd = {}, onOpen = {})
                }
                inboxError?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) } }
                item(key = "saved", contentType = "chat") {
                    val preview = lastSaved?.let { it.text.ifBlank { it.attachment?.name.orEmpty() } } ?: savedPerson.preview
                    InboxChatRow(savedPerson, preview, chatListTime(lastSaved?.savedAt ?: 0, nowSeconds),
                        onClick = { onOpen(savedPerson) })
                }
                items(groups, key = { "group:" + it.id }, contentType = { "chat" }) { group ->
                    InboxChatRow(Person("group:" + group.id, group.title, "", AvatarDefault, ""),
                        group.description.ifBlank { membersLabel(group.members) }, "",
                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                        leading = { GroupAvatar() }, onClick = { activeGroup = group })
                }
                items(remoteChats, key = { it.account.id }, contentType = { "chat" }) { conversation ->
                    val account = conversation.account
                    val person = Person(account.id, account.name, account.name.take(1).uppercase(), AvatarDefault,
                        "", account.username, account.avatarUrl)
                    InboxChatRow(person, conversation.lastText, chatListTime(conversation.lastMessageAt, nowSeconds),
                        conversation.unreadCount, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                        onClick = { onOpenAccount(account) })
                }
                if (search.isEmpty() && remoteChats.isEmpty() && groups.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(SalomTheme.colors.accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) { NavIcon(0, MaterialTheme.colorScheme.onSurface, Modifier.size(27.dp)) }
                        Spacer(Modifier.height(16.dp))
                        Text("Начни с «Салом»", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        Text("Открой «Контакты», чтобы начать переписку", fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
                    }
                }
            }
        }
        FloatingActionButton(onClick = onNew, containerColor = SalomTheme.colors.accent, contentColor = SalomTheme.colors.onAccent, shape = RoundedCornerShape(16.dp), modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).size(48.dp)
            .semantics { contentDescription = "Контакты" }) { NavIcon(1, SalomTheme.colors.onAccent) }
    }
    if (creatingGroup) GroupCreateDialog(directory, { created -> creatingGroup = false; activeGroup = created }, { creatingGroup = false })
}
