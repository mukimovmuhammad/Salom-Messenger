package com.mukimov.salom.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.calls.CallControl
import com.mukimov.salom.conversation.ChatHeaderAction
import com.mukimov.salom.data.GroupCallMember
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.delay

/** Окно группового звонка для GroupCalls. «Назад» сворачивает звонок в плашку. */
@Composable
internal fun GroupCallScreen() {
    val call = GroupCalls.active ?: return
    if (!GroupCalls.expanded) return
    var seconds by remember(call.callId) { mutableLongStateOf(0L) }
    LaunchedEffect(call.callId) {
        while (true) { seconds = (System.currentTimeMillis() - call.startedAt) / 1000; delay(1000) }
    }
    SalomTheme(dark = true) {
        Dialog(onDismissRequest = { GroupCalls.expanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
            GroupCallContent(call.title, GroupCalls.members, GroupCalls.me, GroupCalls.connected, GroupCalls.muted,
                GroupCalls.speaker, seconds, onMinimize = { GroupCalls.expanded = false },
                onMute = GroupCalls::toggleMute, onSpeaker = GroupCalls::toggleSpeaker, onLeave = GroupCalls::leave)
        }
    }
}

/** Содержимое экрана звонка: участники плиткой, внизу микрофон, динамик и «Завершить». */
@Composable
internal fun GroupCallContent(
    title: String, members: List<GroupCallMember>, me: String, connected: Set<String>,
    muted: Boolean, speaker: Boolean, seconds: Long,
    onMinimize: () -> Unit, onMute: () -> Unit, onSpeaker: () -> Unit, onLeave: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xs),
            verticalAlignment = Alignment.CenterVertically) {
            ChatHeaderAction("back", "Свернуть звонок", onClick = onMinimize)
            Column(Modifier.weight(1f).padding(start = SalomSpace.sm)) {
                Text(title, style = SalomTheme.type.subtitle, color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${membersLabel(members.size)} · ${callDuration(seconds)}", style = SalomTheme.type.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyVerticalGrid(GridCells.Fixed(if (members.size <= 4) 2 else 3), Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(SalomSpace.md),
            verticalArrangement = Arrangement.spacedBy(SalomSpace.md),
            horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
            items(members, key = { it.id }) { member ->
                val mine = member.id == me
                val status = when {
                    member.muted || (mine && muted) -> "без звука"
                    mine || member.id in connected -> ""
                    else -> "подключение…"
                }
                ParticipantTile(member, if (mine) "Вы" else member.name.ifBlank { "@" + member.username }, status)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = SalomSpace.xl, top = SalomSpace.md),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            CallControl("mic", "Микрофон", null, selected = muted, off = muted, onClick = onMute)
            CallControl("phone", "Завершить", SalomTheme.colors.danger, big = true, hangup = true, onClick = onLeave)
            CallControl("speaker", "Динамик", null, selected = speaker, onClick = onSpeaker)
        }
    }
}

@Composable
private fun ParticipantTile(member: GroupCallMember, name: String, status: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.lg))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .5f)).padding(vertical = SalomSpace.lg),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(Person(member.id, member.name, member.name.take(1).uppercase(), AvatarDefault, "", member.username, member.avatarUrl), size = 72)
        Spacer(Modifier.height(SalomSpace.sm))
        Text(name, style = SalomTheme.type.label, color = MaterialTheme.colorScheme.onBackground, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = SalomSpace.sm))
        Text(status.ifEmpty { " " }, style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Плашка над чатом: «Идёт звонок · 2 участника» и кнопка «Войти» / «Вернуться». */
@Composable
internal fun GroupCallBar(text: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xxs)
        .clip(RoundedCornerShape(SalomRadius.md)).background(SalomTheme.colors.accent)
        .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
        .padding(horizontal = SalomSpace.md, vertical = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = SalomTheme.type.label, color = SalomTheme.colors.onAccent,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(action, style = SalomTheme.type.label, color = SalomTheme.colors.onAccent)
    }
}

internal fun callDuration(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)
