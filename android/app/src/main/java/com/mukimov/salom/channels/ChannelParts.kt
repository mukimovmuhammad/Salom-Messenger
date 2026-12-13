package com.mukimov.salom.channels

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.conversation.linkedMessage
import com.mukimov.salom.data.SalomPhotos
import com.mukimov.salom.profile.PillButton
import com.mukimov.salom.profile.SalomCard
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Иконки каналов — SVG-пути в сетке 24×24, линия 1.8. */
private val channelIconPaths = mapOf(
    "heart" to "M12 20s-7.5-4.6-7.5-10.1A4.3 4.3 0 0 1 12 7.3a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z",
    "comment" to "M20 15a1.5 1.5 0 0 1-1.5 1.5H8.5L4.5 20V6A1.5 1.5 0 0 1 6 4.5h12.5A1.5 1.5 0 0 1 20 6z",
    "share" to "M12 3.5v11M8 7.5l4-4 4 4M5 12.5v6A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5v-6",
    "download" to "M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14",
    "trash" to "M4.5 7h15M9.5 7V4.8h5V7M6.5 7l.9 12.2A1 1 0 0 0 8.4 20h7.2a1 1 0 0 0 1-.8L17.5 7M10.2 10.5v6M13.8 10.5v6",
    "eye" to "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM12 9.2a2.8 2.8 0 1 0 0 5.6 2.8 2.8 0 1 0 0-5.6z",
    "bell" to "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5a2 2 0 0 0 4 0",
    "bell-off" to "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5a2 2 0 0 0 4 0M4 4l16 16",
    "camera" to "M4 8.5A1.5 1.5 0 0 1 5.5 7H8l1.5-2h5L16 7h2.5A1.5 1.5 0 0 1 20 8.5v9a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 17.5zM12 10a3 3 0 1 0 0 6 3 3 0 1 0 0-6z",
    "plus" to "M12 5v14M5 12h14",
    "check" to "M5 12.5l4.5 4.5L19 7.5",
    "chevron" to "M9.5 6l6 6-6 6",
)

@Composable
internal fun ChannelIcon(name: String, tint: Color, modifier: Modifier = Modifier.size(20.dp), filled: Boolean = false) {
    val vector = remember(name, filled) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(channelIconPaths.getValue(name)),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
    Icon(vector, null, modifier, tint = tint)
}

@Composable
private fun rememberRemoteImage(url: String): Bitmap? {
    val context = LocalContext.current
    val photos = remember(context) { SalomPhotos(context) }
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url.isBlank()) null else try { photos.avatar(url) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
    }
    return bitmap
}

/** Фото канала: картинка владельца или первая буква на мягком синем фоне. */
@Composable
internal fun ChannelAvatar(url: String, title: String, size: Int, modifier: Modifier = Modifier) {
    val photo = rememberRemoteImage(url)
    val accent = SalomTheme.colors.accent
    Box(modifier.size(size.dp).clip(CircleShape).background(accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(title.trim().take(1).uppercase(), color = accent,
            style = if (size >= 64) SalomTheme.type.display else SalomTheme.type.subtitle)
    }
}

internal fun subscribersLabel(count: Int): String {
    val last = count % 10
    val word = when {
        count % 100 in 11..14 -> "подписчиков"
        last == 1 -> "подписчик"
        last in 2..4 -> "подписчика"
        else -> "подписчиков"
    }
    return "$count $word"
}

private fun postTime(seconds: Double): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru")).format(Date((seconds * 1000).toLong()))

@Composable
private fun CircleAction(icon: String, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(SalomTheme.colors.card)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f), CircleShape)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        ChannelIcon(icon, MaterialTheme.colorScheme.onSurface)
    }
}

/** Шапка канала: баннер, фото, название, подписчики, описание и действия. */
@Composable
internal fun ChannelHeader(
    title: String, description: String, subscribers: Int, avatarUrl: String, bannerUrl: String,
    isOwner: Boolean, subscribed: Boolean, notifyOn: Boolean, busy: Boolean,
    onSubscribe: () -> Unit, onNotify: () -> Unit, onWrite: () -> Unit, onShare: () -> Unit,
    onAvatar: () -> Unit, onBanner: () -> Unit, isMain: Boolean = false, onMakeMain: (() -> Unit)? = null,
) {
    val palette = MaterialTheme.colorScheme
    val banner = rememberRemoteImage(bannerUrl)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(184.dp)) {
            Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(SalomRadius.xl))
                .background(SalomTheme.colors.accent.copy(alpha = .12f))) {
                if (banner != null) Image(banner.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (isOwner) Box(Modifier.align(Alignment.TopEnd).padding(SalomSpace.md)) {
                    CircleAction("camera", "Изменить баннер", onBanner)
                }
            }
            Box(Modifier.align(Alignment.BottomStart).padding(start = SalomSpace.lg).size(96.dp).clip(CircleShape)
                .background(palette.background).padding(4.dp)
                .then(if (isOwner) Modifier.clickable(role = Role.Button, onClick = onAvatar)
                    .semantics { contentDescription = "Изменить фото канала" } else Modifier)) {
                ChannelAvatar(avatarUrl, title, 88)
            }
        }
        Text(title, Modifier.padding(top = SalomSpace.md), style = SalomTheme.type.display, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = SalomSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(subscribersLabel(subscribers), style = SalomTheme.type.bodySmall, color = palette.onSurfaceVariant)
            if (isMain) Text("  ·  Главный канал", style = SalomTheme.type.bodySmall, color = SalomTheme.colors.accent)
            else if (isOwner && onMakeMain != null) Text("  ·  Сделать главным", Modifier.clip(RoundedCornerShape(SalomRadius.sm))
                .clickable(enabled = !busy, role = Role.Button, onClick = onMakeMain).padding(vertical = SalomSpace.xs),
                style = SalomTheme.type.bodySmall, color = SalomTheme.colors.accent)
        }
        if (description.isNotBlank()) Text(description, Modifier.padding(top = SalomSpace.md), style = SalomTheme.type.body)
        Row(Modifier.fillMaxWidth().padding(top = SalomSpace.lg), horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm),
            verticalAlignment = Alignment.CenterVertically) {
            when {
                isOwner -> PillButton("Новая публикация", Modifier.weight(1f).heightIn(min = 44.dp), filled = true, onClick = onWrite)
                subscribed -> PillButton("Вы подписаны", Modifier.weight(1f).heightIn(min = 44.dp), enabled = !busy, onClick = onSubscribe)
                else -> PillButton("Подписаться", Modifier.weight(1f).heightIn(min = 44.dp), filled = true, enabled = !busy, onClick = onSubscribe)
            }
            if (!isOwner && subscribed) CircleAction(if (notifyOn) "bell" else "bell-off",
                if (notifyOn) "Выключить уведомления" else "Включить уведомления", onNotify)
            CircleAction("share", "Поделиться каналом", onShare)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PostAction(icon: String, label: String, count: Int?, tint: Color, filled: Boolean = false,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(SalomRadius.lg))
        .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
        .semantics { contentDescription = label }.padding(horizontal = SalomSpace.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChannelIcon(icon, tint, filled = filled)
        if (count != null && count > 0) Text("$count", style = SalomTheme.type.label, color = tint)
    }
}

/** Публикация: текст, вложение, время и ряд действий — лайк, комментарии, поделиться, скачать. */
@Composable
internal fun ChannelPostCard(
    body: String, created: Double, liked: Boolean, likes: Int, comments: Int, views: Int,
    attachment: (@Composable () -> Unit)?, onLike: () -> Unit,
    onComments: () -> Unit, onShare: () -> Unit, onDownload: (() -> Unit)?,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    SalomCard {
        Column(Modifier.padding(start = SalomSpace.lg, end = SalomSpace.lg, top = SalomSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
            if (body.isNotBlank()) Text(linkedMessage(body), style = SalomTheme.type.body)
            attachment?.invoke()
            Text(postTime(created), style = SalomTheme.type.caption, color = muted)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xs),
            verticalAlignment = Alignment.CenterVertically) {
            PostAction("heart", if (liked) "Убрать лайк" else "Нравится", likes,
                if (liked) SalomTheme.colors.danger else muted, filled = liked, onClick = onLike)
            PostAction("comment", "Комментарии", comments, muted, onClick = onComments)
            PostAction("share", "Поделиться", null, muted, onClick = onShare)
            if (onDownload != null) PostAction("download", "Скачать", null, muted, onClick = onDownload)
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(end = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
                ChannelIcon("eye", muted, Modifier.size(16.dp))
                Text("$views", style = SalomTheme.type.caption, color = muted)
            }
        }
    }
}

/**
 * Комментарий: буква автора, имя, текст и время. Свой комментарий: удержание —
 * меню «Редактировать / Удалить». Изменённый помечается «изменено».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelCommentRow(author: String, body: String, created: Double, edited: Boolean = false,
    mine: Boolean = false, onEdit: () -> Unit = {}, onDelete: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.md))
        .then(if (mine) Modifier.combinedClickable(onClickLabel = null, onLongClickLabel = "Действия с комментарием",
            onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true },
            onClick = {}) else Modifier)
        .padding(vertical = SalomSpace.sm), horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
        ChannelAvatar("", author, 36)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                Text(author, style = SalomTheme.type.label, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(postTime(created), style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(linkedMessage(body), Modifier.padding(top = SalomSpace.xxs), style = SalomTheme.type.body)
            if (edited) Text("изменено", style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Редактировать") }, onClick = { menu = false; onEdit() })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Удалить", color = SalomTheme.colors.danger) },
            onClick = { menu = false; onDelete() })
    }
    }
}

/** JPEG для фото (512×512) или баннера (1200×400) канала, с обрезкой по центру. */
internal suspend fun channelJpeg(context: Context, uri: Uri, banner: Boolean): ByteArray = withContext(Dispatchers.IO) {
    val (width, height) = if (banner) 1200 to 400 else 512 to 512
    val limit = if (banner) 1024 * 1024 else 512 * 1024
    val source = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val scale = minOf(1.0, 1600.0 / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Не удалось открыть фотографию" }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > 1600) inSampleSize *= 2
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Не удалось открыть фотографию")
    }
    val ratio = width.toFloat() / height
    val cropWidth = minOf(source.width, (source.height * ratio).toInt()).coerceAtLeast(1)
    val cropHeight = minOf(source.height, (source.width / ratio).toInt()).coerceAtLeast(1)
    val cropped = Bitmap.createBitmap(source, (source.width - cropWidth) / 2, (source.height - cropHeight) / 2, cropWidth, cropHeight)
    val scaled = Bitmap.createScaledBitmap(cropped, width, height, true)
    generateSequence(88) { it - 12 }.takeWhile { it >= 40 }.map { quality ->
        java.io.ByteArrayOutputStream().use { output ->
            check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)); output.toByteArray()
        }
    }.firstOrNull { it.size <= limit } ?: error("Картинка слишком большая")
}
