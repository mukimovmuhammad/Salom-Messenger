package com.mukimov.salom.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.channels.ChannelAvatar
import com.mukimov.salom.channels.subscribersLabel
import com.mukimov.salom.data.ChannelHit
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupSummary
import com.mukimov.salom.data.ShortItem
import com.mukimov.salom.data.searchChannels
import com.mukimov.salom.data.searchShorts
import com.mukimov.salom.data.visibleError
import com.mukimov.salom.shorts.ShortPoster
import com.mukimov.salom.shorts.compactCount
import com.mukimov.salom.ui.components.GroupAvatar
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.components.membersLabel
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Разделы SmartSearch в «Чатах». Контакты телефона здесь не ищем — только SALOM. */
internal enum class SmartKind(val title: String) { PEOPLE("Люди"), GROUPS("Группы"), CHANNELS("Каналы"), SHORTS("Shorts"), MESSAGES("Сообщения") }

/** Загрузка с паузой 250 мс после ввода: результат или текст ошибки. */
@Composable
private fun <T> rememberSearch(query: String, load: suspend (String) -> T): Triple<T?, Boolean, String?> {
    var result by remember { mutableStateOf<T?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        loading = true; error = null
        try { delay(250); result = withContext(Dispatchers.IO) { load(query.trim()) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.visibleError() ?: "Поиск недоступен. Проверь интернет" }
        finally { loading = false }
    }
    return Triple(result, loading, error)
}

/** Группы ищем среди своих: они закрытые и видны только участникам. */
@Composable
internal fun SmartGroupResults(query: String, groups: List<GroupSummary>, onOpen: (GroupSummary) -> Unit) {
    val found = remember(query, groups) {
        groups.mapNotNull { group -> smartSearchScore(query, group.title)?.let { group to it } }.sortedBy { it.second }.map { it.first }
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 88.dp)) {
        items(found, key = { it.id }) { group ->
            SmartRow(group.title, group.description.ifBlank { membersLabel(group.members) }, { GroupAvatar() }) { onOpen(group) }
        }
        if (found.isEmpty()) item { SmartEmpty("Среди твоих групп такой нет") }
    }
}

@Composable
internal fun SmartChannelResults(directory: DirectoryClient, query: String, onOpen: (String) -> Unit) {
    val (channels, loading, error) = rememberSearch(query) { directory.searchChannels(it) }
    SmartChannelList(channels.orEmpty(), loading, error, onOpen)
}

@Composable
internal fun SmartChannelList(channels: List<ChannelHit>, loading: Boolean, error: String?, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 88.dp)) {
        items(channels, key = { it.id }) { channel ->
            SmartRow(channel.title, subscribersLabel(channel.subscribers),
                { ChannelAvatar(channel.avatarUrl, channel.title, 46) }) { onOpen(channel.id) }
        }
        smartStatus(channels.isEmpty(), loading, error, "Каналы не найдены")
    }
}

@Composable
internal fun SmartShortResults(directory: DirectoryClient, query: String, onOpen: (String) -> Unit) {
    val (page, loading, error) = rememberSearch(query) { directory.searchShorts(it) }
    SmartShortGrid(page?.shorts.orEmpty(), loading, error, onOpen) { item -> ShortPoster(directory, item) }
}

/** Сетка 3 колонки 9:16: кадр, просмотры и канал снизу. */
@Composable
internal fun SmartShortGrid(shorts: List<ShortItem>, loading: Boolean, error: String?, onOpen: (String) -> Unit,
                            poster: @Composable (ShortItem) -> Unit) {
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = SalomSpace.lg, end = SalomSpace.lg, top = SalomSpace.xs, bottom = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs), verticalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        items(shorts, key = { it.id }) { item ->
            Box(Modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(SalomRadius.sm)).background(Color.Black)
                .clickable { onOpen(item.id) }) {
                poster(item)
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Color.Black.copy(alpha = .45f)).padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SalomSvgIcon("play", Color.White, Modifier.size(12.dp))
                        Spacer(Modifier.width(SalomSpace.xxs))
                        Text(compactCount(item.views), style = SalomTheme.type.caption, color = Color.White, maxLines = 1)
                    }
                    Text(item.channel.title, style = SalomTheme.type.micro, color = Color.White.copy(alpha = .8f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (shorts.isEmpty()) item(span = { GridItemSpan(3) }) {
            when {
                loading -> SmartLabel("Поиск в Салом…")
                error != null -> SmartLabel(error)
                else -> SmartEmpty("Видео не найдены", "Попробуй #тег или название канала")
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.smartStatus(empty: Boolean, loading: Boolean, error: String?, nothing: String) {
    if (!empty) return
    item {
        when {
            loading -> SmartLabel("Поиск в Салом…")
            error != null -> SmartLabel(error)
            else -> SmartEmpty(nothing)
        }
    }
}

@Composable
internal fun SmartRow(title: String, subtitle: String, avatar: @Composable () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        avatar()
        Spacer(Modifier.width(SalomSpace.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = SalomTheme.type.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun SmartLabel(text: String) {
    Text(text, style = SalomTheme.type.label, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm))
}

@Composable
internal fun SmartEmpty(title: String, hint: String = "Попробуй другое слово") {
    Column(Modifier.fillMaxWidth().padding(SalomSpace.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = SalomTheme.type.subtitle)
        Text(hint, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = SalomSpace.sm))
    }
}

/** Разделы поиска одной прокручиваемой строкой: на узком экране все 5 не помещаются. */
@Composable
internal fun SmartKindChips(selected: SmartKind, onSelect: (SmartKind) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs), horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        SmartKind.entries.forEach { kind -> FilterChip(selected == kind, { onSelect(kind) }, label = { Text(kind.title) }) }
    }
}
