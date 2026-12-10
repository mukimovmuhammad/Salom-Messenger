package com.mukimov.salom.conversation

import com.mukimov.salom.ui.components.ConnectingLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mukimov.salom.Person
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.components.surfacePanel
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomTheme

/** Шапка переписки: назад, аватар и статус, звонки, меню диалога. */
@Composable
internal fun ChatHeader(
    person: Person, saved: Boolean, busy: Boolean, peerOnline: Boolean, connecting: Boolean = false,
    onBack: () -> Unit, onOpenProfile: () -> Unit, onCall: (video: Boolean) -> Unit,
    onWallpapers: () -> Unit, onClear: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 2.dp)
            .surfacePanel(RoundedCornerShape(SalomRadius.xl)).heightIn(min = 52.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChatHeaderAction("back", "Назад", onClick = onBack)
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(SalomRadius.md))
            .clickable(enabled = !saved && !busy, role = Role.Button, onClickLabel = "Открыть профиль", onClick = onOpenProfile),
            verticalAlignment = Alignment.CenterVertically) {
            Avatar(person, size = 30)
            Column(Modifier.weight(1f).padding(start = 7.dp, end = 3.dp)) {
                Text(person.name, color = colors.onSurface, style = SalomTheme.type.subtitle, fontSize = 16.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when {
                    saved -> "Только для тебя"
                    peerOnline -> "в сети"
                    else -> "не в сети"
                }
                if (connecting) ConnectingLabel()
                else Text(status, color = if (!saved && peerOnline) colors.primary else colors.onSurfaceVariant,
                    style = SalomTheme.type.label.copy(fontWeight = FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!saved) {
            ChatHeaderAction("video", "Видеозвонок", enabled = !busy) { onCall(true) }
            ChatHeaderAction("phone", "Аудиозвонок", enabled = !busy) { onCall(false) }
        }
        Box {
            ChatHeaderAction("menu", "Меню диалога", enabled = !busy) { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Фон чата") }, onClick = { menu = false; onWallpapers() })
                DropdownMenuItem(text = { Text("Очистить диалог") }, onClick = { menu = false; onClear() })
            }
        }
    }
}
