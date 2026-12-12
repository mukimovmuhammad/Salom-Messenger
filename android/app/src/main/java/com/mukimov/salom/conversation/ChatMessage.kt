package com.mukimov.salom.conversation

import com.mukimov.salom.stories.StoryLinks
import com.mukimov.salom.stories.StoryReplyCard
import com.mukimov.salom.MainActivity
import com.mukimov.salom.Message
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.MediaFiles
import com.mukimov.salom.media.ChatAudioPlayer
import com.mukimov.salom.media.VoicePolicy
import com.mukimov.salom.profile.ProfileLinks

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomShapes
import com.mukimov.salom.ui.theme.SalomRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatMessage(
    message: Message, maxWidth: androidx.compose.ui.unit.Dp,
    // null только в превью и скриншот-тестах: тогда вложения не рисуются.
    media: MediaFiles?, player: ChatAudioPlayer?,
    grouped: Boolean, onLongPress: (() -> Unit)? = null, onLocation: ((String) -> Unit)? = null,
    peerName: String = "Собеседник", onQuote: ((Long) -> Unit)? = null, onReact: (() -> Unit)? = null,
    onPreview: ((Attachment) -> Unit)? = null, actionsMenu: @Composable () -> Unit = {},
) {
    val salom = SalomTheme.colors
    val type = SalomTheme.type
    val dark = salom.isDark
    val textColor = if (message.mine) salom.onBubbleOut else salom.onBubbleIn
    val bubbleColor = if (message.mine) salom.bubbleOut else salom.bubbleIn
    val reactions = listOfNotNull(message.myReaction, message.peerReaction).groupingBy { it }.eachCount()
    val album = message.attachment?.takeIf { it.extraPhotos.isNotEmpty() }?.photos.orEmpty()
    val photo = message.attachment?.previewKind() == PreviewKind.PHOTO
    val videoNote = message.attachment?.isVideoNote == true
    val actions = Modifier.combinedClickable(
        enabled = onReact != null || onLongPress != null,
        onClickLabel = if (onReact != null) "Поставить реакцию" else null,
        onClick = { (onReact ?: onLongPress)?.invoke() },
        onLongClickLabel = "Действия с сообщением",
        onLongClick = onLongPress,
    )
    val emoji = message.attachment == null && message.replyPreview == null && !message.edited && VoicePolicy.emojiOnly(message.text)
    // Не рисуем пустой пузырь: нет текста, вложений, геопозиции и ответа.
    if (message.text.isBlank() && message.attachment == null && message.locationId == null && message.replyPreview == null) {
        return
    }
    Row(Modifier.fillMaxWidth().padding(top = if (grouped) 1.dp else 5.dp), horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start) {
        if (emoji) Column(actions, horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start) {
            Text(message.text, style = type.emoji, modifier = Modifier.padding(horizontal = 6.dp))
            if (message.time.isNotEmpty()) MessageMeta(message.time, message.receipt, message.mine, dark, Modifier.clip(RoundedCornerShape(SalomRadius.sm)).background(salom.emojiMetaBackground).padding(horizontal = 5.dp, vertical = 1.dp))
            ReactionChips(reactions, message.myReaction, MaterialTheme.colorScheme.onSurface,
                Modifier.padding(horizontal = 6.dp), onClick = onReact)
            actionsMenu()
        } else Column(Modifier.widthIn(max = maxWidth).clip(SalomShapes.bubble(message.mine)).background(if (videoNote) Color.Transparent else bubbleColor).then(actions)
            .padding(horizontal = if (photo || videoNote) 0.dp else SalomSpace.bubbleH, vertical = if (photo || videoNote) 0.dp else SalomSpace.bubbleV)) {
            message.replyPreview?.let { preview ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.xs)).background(salom.quoteBackground)
                    .clickable(enabled = message.replyToId != null && onQuote != null, onClickLabel = "Перейти к сообщению") {
                        message.replyToId?.let { onQuote?.invoke(it) }
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(2.dp).heightIn(min = 27.dp).background(if (message.mine) salom.quoteBarOut else salom.quoteBarIn))
                    Column(Modifier.weight(1f).padding(start = 7.dp, end = 4.dp)) {
                        Text(message.replyAuthor?.takeUnless { it == "Собеседник" } ?: peerName, style = type.micro, fontWeight = FontWeight.SemiBold, color = if (message.mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(preview, style = type.caption, color = textColor.copy(alpha = .88f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            val attachment = message.attachment
            message.locationId?.let { id ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.md)).background(salom.locationBackground).clickable { onLocation?.invoke(id) }.padding(horizontal=10.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("⌖",fontSize=23.sp,color=salom.locationIcon); Column(Modifier.padding(start=8.dp)) {
                        Text("Местоположение",fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=textColor)
                        Text(if(message.mine) "Открыть карту или остановить передачу" else "Открыть в Google Картах",fontSize=10.sp,color=textColor.copy(alpha=.7f))
                    }
                }
                Spacer(Modifier.height(3.dp))
            }
            if (attachment != null && media != null && player != null) {
                if (album.isNotEmpty()) {
                    Column(Modifier.width(maxWidth).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        album.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                row.forEach { image ->
                                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(SalomRadius.xs))
                                        .combinedClickable(onClick = { onPreview?.invoke(image) }, onLongClick = onLongPress)) {
                                        AlbumThumbnail(image, media, textColor)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else if (attachment.isVideoNote) VideoNoteBubble(attachment, media, textColor, player, onLongPress)
                else if (attachment.mime.startsWith("audio/")) AudioBubble(attachment, player, textColor, onLongPress)
                else AttachmentBubble(attachment, media, textColor, maxWidth, onLongPress, onPreview,
                    photoMeta = if (photo && message.time.isNotEmpty()) {
                        {
                            MessageMeta(message.time, message.receipt, message.mine, true,
                                Modifier.padding(6.dp).clip(RoundedCornerShape(SalomRadius.sm))
                                    .background(salom.mediaMetaBackground).padding(horizontal = 6.dp, vertical = 3.dp),
                                Color.White)
                        }
                    } else null)
            }
            // Ответ на историю: первая строка — ссылка на историю, показываем её карточкой.
            val storyReply = remember(message.text) { StoryLinks.splitReply(message.text) }
            val shownText = storyReply?.second ?: message.text
            storyReply?.let { (storyId, _) ->
                StoryReplyCard(storyId, media?.directory, textColor, Modifier.padding(bottom = 4.dp))
            }
            if (shownText.isNotEmpty() && attachment == null) {
                BubbleText(shownText, message.time, message.receipt, message.mine, dark, textColor, maxWidth - 20.dp)
            } else {
                if (shownText.isNotEmpty()) Text(linkedMessage(shownText), color=textColor, style=type.body,
                    modifier=if (photo) Modifier.padding(horizontal = 10.dp, vertical = 6.dp) else Modifier.padding(top=3.dp))
                if ((!photo || album.isNotEmpty()) && message.time.isNotEmpty()) MessageMeta(message.time, message.receipt, message.mine, dark, Modifier.align(Alignment.End).padding(top=2.dp), textColor)
            }
            if (message.edited) Text("изменено",fontSize=9.sp,fontStyle=androidx.compose.ui.text.font.FontStyle.Italic,color=textColor.copy(alpha=.6f),modifier=Modifier.align(Alignment.End).padding(top=1.dp))
            val showReactionAction = onReact != null && (attachment != null || message.locationId != null)
            ReactionChips(reactions, message.myReaction, textColor,
                Modifier.padding(start = if (photo) 10.dp else 0.dp, end = if (photo) 10.dp else 0.dp,
                    bottom = if (photo) 6.dp else 0.dp),
                addHint = showReactionAction, onClick = onReact)
            actionsMenu()
        }
    }
}

@Composable
private fun AlbumThumbnail(image: Attachment, media: MediaFiles, color: Color) {
    var attempt by remember(image.id) { mutableIntStateOf(0) }
    var failed by remember(image.id) { mutableStateOf(false) }
    var progress by remember(image.id) { mutableFloatStateOf(0f) }
    val bitmap by produceState<android.graphics.Bitmap?>(null, image.id, attempt) {
        failed = false
        progress = 0f
        try {
            value = media.preview(image, 420) { progress = it } ?: throw DirectoryException("Не удалось прочитать фото")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val thumbnail = bitmap
        when {
            thumbnail != null -> androidx.compose.foundation.Image(thumbnail.asImageBitmap(), image.name,
                Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            failed -> TextButton(onClick = { attempt++ }) { Text("Повторить", color = color, fontSize = 11.sp) }
            else -> MediaDownloadProgress(progress, color, Modifier.fillMaxWidth().padding(8.dp))
        }
    }
}

@Composable
private fun BubbleText(text: String, time: String, receipt: String, mine: Boolean, dark: Boolean, color: Color, maxWidth: androidx.compose.ui.unit.Dp) {
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val body = linkedMessage(text)
    val style = SalomTheme.type.body
    val width = with(density) { maxWidth.roundToPx().coerceAtLeast(1) }
    val textMeasure = remember(text,width,density.fontScale) { measure.measure(AnnotatedString(text), style, maxLines=2, constraints=Constraints(maxWidth=width)) }
    val clockWidth = measure.measure(AnnotatedString(time), SalomTheme.type.meta).size.width
    val inline = !text.contains('\n') && textMeasure.lineCount == 1 && textMeasure.size.width + clockWidth + with(density) { (if (mine) 25.dp else 9.dp).roundToPx() } <= width
    if (inline) Row(verticalAlignment=Alignment.Bottom) {
        Text(body,color=color,style=style)
        if (time.isNotEmpty()) MessageMeta(time, receipt, mine, dark, Modifier.padding(start=7.dp,bottom=1.dp), color)
    } else Column {
        Text(body,color=color,style=style)
        if (time.isNotEmpty()) MessageMeta(time, receipt, mine, dark, Modifier.align(Alignment.End).padding(top=1.dp), color)
    }
}

@Composable
internal fun linkedMessage(text: String): AnnotatedString {
    val context = LocalContext.current
    return remember(text, context) {
        buildAnnotatedString {
            var end = 0
            webLinks.findAll(text).forEach { match ->
                val label = match.value.trimEnd('.', ',', '!', '?', ';', ':', '…').let {
                    var value = it
                    var extraClosings = value.count { it == ')' } - value.count { it == '(' }
                    while (extraClosings-- > 0 && value.endsWith(')')) value = value.dropLast(1)
                    value
                }
                val url = if (label.startsWith("www.", true)) "https://$label" else label
                val uri = runCatching { java.net.URI(url) }.getOrNull()
                if (uri?.host != null && uri.rawUserInfo == null) {
                    append(text.substring(end, match.range.first))
                    withLink(LinkAnnotation.Clickable(
                        tag = url,
                        styles = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline)),
                        linkInteractionListener = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            if (ProfileLinks.username(url) != null) {
                                intent.setClass(context, MainActivity::class.java)
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            try { context.startActivity(intent) }
                            catch (_: android.content.ActivityNotFoundException) {
                                android.widget.Toast.makeText(context, "Не удалось открыть ссылку", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                    )) { append(label) }
                    end = match.range.first + label.length
                }
            }
            append(text.substring(end))
        }
    }
}

private val webLinks = Regex("""(?<![\p{L}\p{N}_@])(?:https?://|www\.)[^\s<>\[\]{}"«»]+""", RegexOption.IGNORE_CASE)

@Composable
private fun MessageMeta(time: String, receipt: String, mine: Boolean, dark: Boolean, modifier: Modifier = Modifier, contentColor: Color = SalomTheme.colors.bubbleMeta) {
    val meta = SalomTheme.type.meta
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(time, style = meta, color = contentColor.copy(alpha = .66f))
        if (mine) {
            Spacer(Modifier.width(3.dp))
            when (receipt) {
                "pending" -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(9.dp), strokeWidth = 1.dp, color = contentColor.copy(alpha = .72f))
                "queued" -> Text("В очереди", style = meta, color = contentColor.copy(alpha = .72f))
                "failed" -> Text("Не отправлено", style = meta, color = MaterialTheme.colorScheme.error)
                "read" -> DoubleCheck(SalomTheme.colors.readCheck)
                "delivered" -> DoubleCheck(contentColor.copy(alpha = .78f))
                else -> Text("✓", fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, color = contentColor.copy(alpha = .72f))
            }
        }
    }
}

@Composable
private fun DoubleCheck(color: Color) {
    Canvas(Modifier.size(width=14.dp,height=10.dp)) {
        val stroke=size.width*.11f
        fun check(x:Float) { val p=androidx.compose.ui.graphics.Path().apply { moveTo(x,size.height*.52f); lineTo(x+size.width*.16f,size.height*.78f); lineTo(x+size.width*.43f,size.height*.22f) }; drawPath(p,color,style=androidx.compose.ui.graphics.drawscope.Stroke(width=stroke,cap=androidx.compose.ui.graphics.StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round)) }
        check(0f); check(size.width*.42f)
    }
}
