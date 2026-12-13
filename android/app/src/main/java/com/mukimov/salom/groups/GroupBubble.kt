package com.mukimov.salom.groups

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.conversation.AttachmentBubble
import com.mukimov.salom.conversation.AudioBubble
import com.mukimov.salom.conversation.ReactionChips
import com.mukimov.salom.conversation.ReactionPickerRow
import com.mukimov.salom.conversation.VideoNoteBubble
import com.mukimov.salom.conversation.linkedMessage
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.GroupMessage
import com.mukimov.salom.data.MediaFiles
import com.mukimov.salom.media.ChatAudioPlayer
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomShapes
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Цвет имени автора: стабильный по id, из спокойной палитры (как в больших мессенджерах). */
@Composable
internal fun authorColor(id: String): Color {
    val palette = SalomTheme.colors.let { listOf(it.accent, it.quoteBarIn, it.locationIcon, it.recording) }
    return palette[(id.hashCode() and 0x7fffffff) % palette.size]
}

/** Действия с сообщением группы из меню удержания. */
internal class GroupBubbleActions(
    val reply: () -> Unit, val react: (String?) -> Unit, val pin: () -> Unit,
    val edit: (() -> Unit)?, val deleteForMe: () -> Unit, val deleteForAll: (() -> Unit)?,
    val openAuthor: () -> Unit, val preview: (Attachment) -> Unit,
)

/**
 * Пузырь группы. Чужие: аватар автора слева (только у последнего в серии), имя цветом сверху
 * (только у первого в серии). Внутри — цитата ответа, вложение, текст, время, реакции.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupBubble(message: GroupMessage, firstInRun: Boolean, lastInRun: Boolean, media: MediaFiles?,
    audio: ChatAudioPlayer?, actions: GroupBubbleActions) {
    val colors = SalomTheme.colors
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val bubble = if (message.mine) colors.bubbleOut else colors.bubbleIn
    val content = if (message.mine) colors.onBubbleOut else colors.onBubbleIn
    val openMenu = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }
    val attachment = message.attachment
    val videoNote = attachment?.isVideoNote == true
    Row(Modifier.fillMaxWidth().padding(top = if (firstInRun) SalomSpace.sm else SalomSpace.xxs),
        horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!message.mine) {
            Box(Modifier.width(36.dp)) {
                if (lastInRun) Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClickLabel = "Профиль автора", onClick = actions.openAuthor)) {
                    Avatar(Person(message.senderId, message.senderName, message.senderName.take(1).uppercase(), AvatarDefault, "",
                        message.senderUsername, message.senderAvatar), size = 32)
                }
            }
            Spacer(Modifier.width(SalomSpace.xs))
        }
        Box {
            Column(Modifier.widthIn(max = 290.dp).clip(SalomShapes.bubble(message.mine))
                .background(if (videoNote) Color.Transparent else bubble)
                .combinedClickable(onClick = {}, onLongClick = openMenu, onLongClickLabel = "Действия с сообщением")
                .padding(horizontal = if (videoNote) 0.dp else SalomSpace.bubbleH, vertical = if (videoNote) 0.dp else SalomSpace.bubbleV + 2.dp)) {
                if (!message.mine && firstInRun && !videoNote) Text(message.senderName, style = SalomTheme.type.label,
                    fontWeight = FontWeight.SemiBold, color = authorColor(message.senderId), maxLines = 1, overflow = TextOverflow.Ellipsis)
                message.replyToId?.let { ReplyQuote(message, content) }
                when {
                    attachment == null || media == null || audio == null -> Unit
                    videoNote -> VideoNoteBubble(attachment, media, content, audio, onLongPress = openMenu)
                    attachment.kind == "group_voice" -> AudioBubble(attachment, audio, content, onLongPress = openMenu)
                    else -> AttachmentBubble(attachment, media, content, 270.dp, onLongPress = openMenu,
                        onPreview = actions.preview, photoMeta = null)
                }
                val caption = message.text.takeUnless { attachment != null && (it == attachment.name || it.isBlank()) }
                if (!caption.isNullOrBlank()) Text(linkedMessage(caption), style = SalomTheme.type.body, color = content,
                    modifier = Modifier.padding(top = if (attachment != null) SalomSpace.xs else 0.dp))
                Text((if (message.edited) "изменено · " else "") + time(message.created), style = SalomTheme.type.micro,
                    color = colors.bubbleMeta, modifier = Modifier.align(Alignment.End).padding(top = SalomSpace.xxs))
                ReactionChips(message.reactionCounts.filterValues { it > 0 }, message.myReaction, content, onClick = openMenu)
            }
            DropdownMenu(menu, { menu = false }) {
                Box(Modifier.width(300.dp)) { ReactionPickerRow(message.myReaction) { menu = false; actions.react(it.takeUnless { it == message.myReaction }) } }
                HorizontalDivider(Modifier.padding(vertical = SalomSpace.xs))
                DropdownMenuItem(text = { Text("Ответить") }, onClick = { menu = false; actions.reply() })
                DropdownMenuItem(text = { Text("Закрепить") }, onClick = { menu = false; actions.pin() })
                actions.edit?.let { edit -> DropdownMenuItem(text = { Text("Редактировать") }, onClick = { menu = false; edit() }) }
                DropdownMenuItem(text = { Text("Удалить у себя") }, onClick = { menu = false; actions.deleteForMe() })
                actions.deleteForAll?.let { delete ->
                    DropdownMenuItem(text = { Text("Удалить у всех", color = colors.danger) }, onClick = { menu = false; delete() })
                }
            }
        }
    }
}

@Composable
private fun ReplyQuote(message: GroupMessage, content: Color) {
    val preview = message.replyText?.takeIf { it.isNotBlank() } ?: when {
        message.replyAttachmentMime?.startsWith("image/") == true -> "Фото"
        message.replyAttachmentMime?.startsWith("audio/") == true -> "Голосовое сообщение"
        message.replyAttachmentMime?.startsWith("video/") == true -> "Видео"
        else -> "Сообщение"
    }
    Row(Modifier.padding(vertical = SalomSpace.xs).clip(RoundedCornerShape(SalomSpace.sm))
        .background(SalomTheme.colors.quoteBackground).height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(SalomTheme.colors.quoteBarIn))
        Column(Modifier.padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xs)) {
            Text(message.replySenderName ?: "Ответ", style = SalomTheme.type.caption, fontWeight = FontWeight.SemiBold,
                color = SalomTheme.colors.quoteBarIn, maxLines = 1)
            Text(preview, style = SalomTheme.type.caption, color = content.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun time(created: Double): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date((created * 1000).toLong()))
