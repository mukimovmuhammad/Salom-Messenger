package com.mukimov.salom.shorts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mukimov.salom.channels.ChannelAvatar
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.ShortComment
import com.mukimov.salom.data.ShortItem
import com.mukimov.salom.data.addShortComment
import com.mukimov.salom.data.deleteShortComment
import com.mukimov.salom.data.shortComments
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun shortDate(seconds: Double): String =
    SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru")).format(Date((seconds * 1000).toLong()))

/** Комментарии к Shorts: список, новый комментарий, удаление своих (автор видео удаляет любые). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortCommentsSheet(directory: DirectoryClient, item: ShortItem, mine: Boolean, onCount: (Int) -> Unit,
                                onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf<List<ShortComment>?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    suspend fun reload() {
        comments = withContext(Dispatchers.IO) { directory.shortComments(item.id) }
        onCount(comments!!.size)
    }
    LaunchedEffect(item.id) {
        try { reload() } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.message ?: "Комментарии не загрузились"; comments = emptyList() }
    }
    fun act(block: suspend () -> Unit) = scope.launch {
        error = null
        try { block(); reload() } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.message ?: "Не получилось. Проверь интернет" }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.75f).imePadding()) {
            Text("Комментарии" + (comments?.let { " · ${it.size}" } ?: ""), style = SalomTheme.type.subtitle,
                modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm))
            Box(Modifier.weight(1f)) {
                val list = comments
                when {
                    list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    list.isEmpty() -> Text("Пока нет комментариев. Будьте первым", style = SalomTheme.type.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.id }) { comment ->
                            ShortCommentRow(comment, canDelete = comment.mine || mine) {
                                act { withContext(Dispatchers.IO) { directory.deleteShortComment(comment.id) } }
                            }
                        }
                    }
                }
            }
            error?.let { Text(it, style = SalomTheme.type.bodySmall, color = SalomTheme.colors.danger,
                modifier = Modifier.padding(horizontal = SalomSpace.lg)) }
            Row(Modifier.fillMaxWidth().padding(SalomSpace.md), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { if (it.length <= 1000) text = it }, Modifier.weight(1f),
                    placeholder = { Text("Комментарий") }, maxLines = 4, enabled = !sending)
                Spacer(Modifier.width(SalomSpace.sm))
                IconButton(enabled = text.isNotBlank() && !sending, onClick = {
                    val body = text.trim()
                    sending = true
                    act { withContext(Dispatchers.IO) { directory.addShortComment(item.id, body) }; text = "" }
                        .invokeOnCompletion { sending = false }
                }) { SalomSvgIcon("send", SalomTheme.colors.accent) }
            }
        }
    }
}

@Composable
internal fun ShortCommentRow(comment: ShortComment, canDelete: Boolean, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm)) {
        ChannelAvatar(comment.avatarUrl, comment.author, 34)
        Spacer(Modifier.width(SalomSpace.md))
        Column(Modifier.weight(1f)) {
            Text(comment.author + if (comment.edited) " · изменено" else "", style = SalomTheme.type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(comment.body, style = SalomTheme.type.body)
        }
        if (canDelete) TextButton(onDelete) { Text("Удалить") }
    }
}

/** Меню ⋮: полное описание, дата и просмотры; поделиться, скопировать ссылку, удалить своё или пожаловаться. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortMenuSheet(item: ShortItem, mine: Boolean, onDelete: () -> Unit, onReport: (String) -> Unit,
                            onDismiss: () -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var reasons by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        if (reasons) ShortReportContent { onReport(it); onDismiss() }
        else ShortMenuContent(item, mine,
            onShare = { ShortLinks.share(context, item.id, item.channel.title); onDismiss() },
            onCopy = { copyLink(context, item.id); onDismiss() },
            onDelete = { confirm = true }, onReport = { reasons = true })
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Удалить видео?") },
        text = { Text("Видео, лайки и комментарии удалятся навсегда.") },
        confirmButton = { TextButton({ confirm = false; onDelete() }) { Text("Удалить", color = SalomTheme.colors.danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Отмена") } })
}

private fun copyLink(context: Context, id: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("SALOM Shorts", ShortLinks.url(id)))
    Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
}

@Composable
internal fun ShortMenuContent(item: ShortItem, mine: Boolean, onShare: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit,
                              onReport: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = SalomSpace.xl)) {
        Text(item.channel.title, style = SalomTheme.type.subtitle, modifier = Modifier.padding(horizontal = SalomSpace.lg))
        Text("${shortDate(item.created)} · ${compactCount(item.views)} просмотров", style = SalomTheme.type.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs))
        if (item.description.isNotBlank()) Text(item.description, style = SalomTheme.type.body,
            modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm))
        HorizontalDivider(Modifier.padding(vertical = SalomSpace.sm))
        MenuRow("share", "Поделиться", onShare)
        MenuRow("send", "Скопировать ссылку", onCopy)
        if (mine) MenuRow("trash", "Удалить видео", onDelete, danger = true)
        else MenuRow("flag", "Пожаловаться", onReport, danger = true)
    }
}

@Composable
internal fun MenuRow(icon: String?, title: String, onClick: () -> Unit, danger: Boolean = false) {
    val color = if (danger) SalomTheme.colors.danger else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            SalomSvgIcon(icon, color)
            Spacer(Modifier.width(SalomSpace.md))
        }
        Text(title, style = SalomTheme.type.body, color = color)
    }
}
