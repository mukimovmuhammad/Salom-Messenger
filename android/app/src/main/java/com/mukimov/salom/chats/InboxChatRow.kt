package com.mukimov.salom.chats

import com.mukimov.salom.Person
import com.mukimov.salom.ui.components.Avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.ui.theme.SalomSpace

@Composable
internal fun InboxChatRow(
    person: Person, preview: String, timestamp: String, unread: Int = 0,
    modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 66.dp).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) leading() else Avatar(person, size = 46)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SalomSpace.xxs)) {
            Text(person.name, style = SalomTheme.type.subtitle,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preview, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (timestamp.isNotEmpty() || unread > 0) {
            Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (timestamp.isNotEmpty()) Text(timestamp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = SalomTheme.type.caption, maxLines = 1, softWrap = false)
                if (unread > 0) Box(Modifier.clip(CircleShape).background(SalomTheme.colors.unreadBadge)
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center) {
                    Text(if (unread > 99) "99+" else unread.toString(), color = SalomTheme.colors.onUnreadBadge, style = SalomTheme.type.micro)
                }
            }
        }
    }
}
