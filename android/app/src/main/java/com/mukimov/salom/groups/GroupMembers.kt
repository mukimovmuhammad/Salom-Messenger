package com.mukimov.salom.groups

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupMember
import com.mukimov.salom.data.GroupSummary
import com.mukimov.salom.data.visibleError
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Участники группы: шапка с названием, добавление по @username (владелец и админы),
 * список с ролями и «в сети», меню участника (админ / удалить), «Покинуть группу».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupMembersSheet(directory: DirectoryClient, group: GroupSummary, onChanged: () -> Unit,
    onLeft: () -> Unit, onOpenProfile: (GroupMember) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var members by remember { mutableStateOf<List<GroupMember>?>(null) }
    var username by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<GroupMember?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val manager = group.myRole == "owner" || group.myRole == "admin"
    LaunchedEffect(group.id, version) {
        try { members = directory.groupMembers(group.id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.visibleError() }
    }
    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { block(); version++; onChanged() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.visibleError() }
            finally { busy = false }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).padding(horizontal = SalomSpace.lg)) {
            Text(group.title, style = SalomTheme.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (group.description.isNotBlank()) Text(group.description, style = SalomTheme.type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = SalomSpace.xs))
            Text(membersLabel(members?.size ?: group.members), style = SalomTheme.type.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = SalomSpace.md, bottom = SalomSpace.sm))
            if (manager) Row(Modifier.fillMaxWidth().padding(bottom = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(username, { username = it.removePrefix("@").take(32) }, Modifier.weight(1f),
                    placeholder = { Text("@username") }, singleLine = true, shape = RoundedCornerShape(SalomRadius.lg))
                Spacer(Modifier.width(SalomSpace.sm))
                Button(enabled = !busy && username.trim().length >= 3, onClick = {
                    act { directory.addGroupMember(group.id, username = username.trim()); username = "" }
                }) { Text("Добавить") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = SalomTheme.type.bodySmall) }
            val list = members
            if (list == null) Box(Modifier.fillMaxWidth().padding(SalomSpace.xl), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
            } else LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.id }) { member ->
                    MemberRow(member, isMe = member.id == directory.ownId,
                        canManage = manager && member.role != "owner" && member.id != directory.ownId &&
                            (group.myRole == "owner" || member.role == "member"),
                        canPromote = group.myRole == "owner" && member.role != "owner",
                        onOpen = { onOpenProfile(member) },
                        onToggleAdmin = { act { directory.setGroupRole(group.id, member.id, member.role != "admin") } },
                        onRemove = { removing = member })
                }
            }
            if (group.myRole != "owner") TextButton(onClick = { leaving = true }, Modifier.fillMaxWidth().padding(vertical = SalomSpace.sm)) {
                Text("Покинуть группу", color = SalomTheme.colors.danger)
            }
        }
    }
    removing?.let { member ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Удалить из группы?") },
            text = { Text("${member.name} больше не увидит новые сообщения группы.") },
            confirmButton = { TextButton(onClick = { removing = null; act { directory.removeGroupMember(group.id, member.id) } }) {
                Text("Удалить", color = SalomTheme.colors.danger) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Отмена") } })
    }
    if (leaving) AlertDialog(onDismissRequest = { leaving = false }, title = { Text("Покинуть группу?") },
        text = { Text("Вернуться можно, только если тебя снова добавят.") },
        confirmButton = { TextButton(onClick = {
            leaving = false
            scope.launch {
                try { directory.removeGroupMember(group.id, directory.ownId); onLeft() }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { error = failure.visibleError() }
            }
        }) { Text("Покинуть", color = SalomTheme.colors.danger) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Отмена") } })
}

@Composable
internal fun MemberRow(member: GroupMember, isMe: Boolean, canManage: Boolean, canPromote: Boolean,
    onOpen: () -> Unit, onToggleAdmin: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.md)).clickable(onClick = onOpen)
        .padding(vertical = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
        Box {
            Avatar(Person(member.id, member.name, member.name.take(1).uppercase(), AvatarDefault, "", member.username, member.avatarUrl), size = 44)
            if (member.online) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface).padding(2.dp).clip(CircleShape).background(SalomTheme.colors.readCheck))
        }
        Column(Modifier.weight(1f)) {
            Text(if (isMe) "${member.name} (вы)" else member.name, style = SalomTheme.type.body, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (member.online) "в сети" else member.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "",
                style = SalomTheme.type.caption, color = if (member.online) SalomTheme.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (member.role) {
            "owner" -> RoleBadge("владелец")
            "admin" -> RoleBadge("админ")
        }
        if (canManage || canPromote) Box {
            TextButton(onClick = { menu = true }) { Text("⋮", style = SalomTheme.type.title) }
            DropdownMenu(menu, { menu = false }) {
                if (canPromote) DropdownMenuItem(text = { Text(if (member.role == "admin") "Снять админа" else "Сделать админом") },
                    onClick = { menu = false; onToggleAdmin() })
                if (canManage) DropdownMenuItem(text = { Text("Удалить из группы", color = SalomTheme.colors.danger) },
                    onClick = { menu = false; onRemove() })
            }
        }
    }
}

@Composable
private fun RoleBadge(text: String) {
    Text(text, style = SalomTheme.type.micro, fontWeight = FontWeight.SemiBold, color = SalomTheme.colors.accent,
        modifier = Modifier.clip(RoundedCornerShape(SalomRadius.sm)).background(SalomTheme.colors.accent.copy(alpha = .14f))
            .padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xxs))
}
