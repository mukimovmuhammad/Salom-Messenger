package com.mukimov.salom.chats

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.Message
import com.mukimov.salom.data.DirectoryClient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun MessageSearchResults(directory: DirectoryClient, query: String, onOpen: (SalomAccount) -> Unit) {
    var results by remember(query) { mutableStateOf<List<Message>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) {
        results = runCatching { directory.searchMessages(query) }.getOrNull() ?: emptyList()
    }
    val list = results
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(26.dp), color = SalomTheme.colors.accent, strokeWidth = 2.dp)
        }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
        items(list, key = { it.remoteId }) { message ->
            val peerId = message.peerId
            var name by remember(peerId) { mutableStateOf<String?>(null) }
            LaunchedEffect(peerId) {
                if (peerId != null) name = runCatching { directory.peer(peerId).name }.getOrNull()
            }
            Row(Modifier.fillMaxWidth().clickable {
                val id = peerId
                if (id != null) scope.launch { runCatching { directory.peer(id) }.getOrNull()?.let(onOpen) }
            }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name ?: "Собеседник", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(message.text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(message.time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
        }
    }
}
