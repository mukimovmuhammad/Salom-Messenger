package com.mukimov.salom.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.channels.ChannelIcon
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.StoryView
import com.mukimov.salom.data.StoryViews
import com.mukimov.salom.data.storyViewers
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.data.StoryRing
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException

/** Шторка автора: сколько просмотров и лайков, и список [аватар] [username] [♥] [время]. */
@Composable
internal fun StoryViewersSheet(directory: DirectoryClient?, storyId: String, onClose: () -> Unit,
    modifier: Modifier = Modifier, preview: StoryViews? = null) {
    var data by remember(storyId) { mutableStateOf(preview) }
    var failed by remember(storyId) { mutableStateOf(false) }
    LaunchedEffect(storyId, directory) {
        if (directory == null) return@LaunchedEffect
        try { data = directory.storyViewers(storyId) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    val now = remember { System.currentTimeMillis() / 1000 }
    var drag by remember { mutableFloatStateOf(0f) }
    Column(modifier.fillMaxWidth().fillMaxHeight(.62f)
        .clip(RoundedCornerShape(topStart = SalomRadius.lg, topEnd = SalomRadius.lg))
        .background(MaterialTheme.colorScheme.surface)
        .clickable(enabled = false) {}
        .pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (drag > 80.dp.toPx()) onClose(); drag = 0f },
                onDragCancel = { drag = 0f }) { _, amount -> drag += amount }
        }) {
        Box(Modifier.fillMaxWidth().padding(top = SalomSpace.sm), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.outlineVariant))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
            verticalAlignment = Alignment.CenterVertically) {
            ChannelIcon("eye", MaterialTheme.colorScheme.onSurface, Modifier.size(20.dp))
            Text("${data?.views ?: 0}", Modifier.padding(start = SalomSpace.xs), style = SalomTheme.type.subtitle)
            Spacer(Modifier.width(SalomSpace.lg))
            ChannelIcon("heart", SalomTheme.colors.danger, Modifier.size(20.dp), filled = true)
            Text("${data?.likes ?: 0}", Modifier.padding(start = SalomSpace.xs), style = SalomTheme.type.subtitle)
            Spacer(Modifier.weight(1f))
            Text("Просмотры", style = SalomTheme.type.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val list = data?.viewers
        when {
            list == null && !failed -> Box(Modifier.fillMaxWidth().padding(SalomSpace.xl), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
            }
            list.isNullOrEmpty() -> Text(if (failed) "Не удалось загрузить просмотры" else "Пока никто не посмотрел",
                Modifier.fillMaxWidth().padding(SalomSpace.xl), style = SalomTheme.type.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(Modifier.fillMaxSize()) { items(list, key = { it.id }) { ViewerRow(it, now) } }
        }
    }
}

@Composable
private fun ViewerRow(view: StoryView, now: Long) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Avatar(Person(view.id, view.name, view.name.take(1).uppercase(), AvatarDefault, "", view.username, view.avatarUrl),
            size = 40, ring = StoryRing.None)
        Column(Modifier.weight(1f).padding(horizontal = SalomSpace.md)) {
            Text(view.username.ifBlank { view.name }, style = SalomTheme.type.body, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (view.username.isNotBlank() && view.name.isNotBlank()) Text(view.name, style = SalomTheme.type.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (view.liked) ChannelIcon("heart", SalomTheme.colors.danger, Modifier.size(20.dp), filled = true)
        Text(storyAge(view.viewed, now.toDouble()), Modifier.padding(start = SalomSpace.md).widthIn(min = 52.dp),
            style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
