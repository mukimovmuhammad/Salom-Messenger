package com.mukimov.salom.conversation

import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.MediaFiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

@Composable
internal fun AttachmentBubble(
    attachment: Attachment, media: MediaFiles, contentColor: Color, maxWidth: androidx.compose.ui.unit.Dp,
    onLongPress: (() -> Unit)?, onPreview: ((Attachment) -> Unit)?, photoMeta: (@Composable () -> Unit)?
) {
    val scope = rememberCoroutineScope()
    var bitmap by remember(attachment.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(attachment.id) { mutableStateOf(false) }
    var error by remember(attachment.id) { mutableStateOf<String?>(null) }
    var openJob by remember(attachment.id) { mutableStateOf<Job?>(null) }
    var downloadProgress by remember(attachment.id) { mutableFloatStateOf(0f) }
    var attempt by remember { mutableIntStateOf(0) }
    val preview = attachment.previewKind()
    val photo = preview == PreviewKind.PHOTO
    LaunchedEffect(attachment.id, attempt) {
        if (photo) {
            loading = true
            downloadProgress = 0f
            try {
                bitmap = media.preview(attachment, 640) { downloadProgress = it } ?: throw DirectoryException("Не удалось открыть фото")
                error = null
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = "Нажми, чтобы повторить" }
            finally { loading = false }
        }
    }
    val color = contentColor
    val open: () -> Unit = open@{
        if (photo && error != null && bitmap == null) {
            attempt++
            return@open
        }
        if (preview != null && onPreview != null) {
            onPreview(attachment)
            return@open
        }
        if (loading) return@open
        openJob = scope.launch {
            loading = true; error = null; downloadProgress = 0f
            try { media.open(attachment) { downloadProgress = it } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = (failure as? DirectoryException)?.message ?: "Не удалось открыть файл" }
            finally { loading = false; openJob = null }
        }
    }
    Column(Modifier.widthIn(max = minOf(maxWidth, 248.dp))
        .combinedClickable(role = Role.Button, onLongClick = onLongPress, onClick = open)
        .padding(bottom = if (photo) 0.dp else 3.dp)) {
        val image = bitmap
        if (image != null) {
            val ratio = image.width.toFloat() / image.height
            val width = minOf(maxWidth, 248.dp, 300.dp * ratio)
            Box(Modifier.size(width = width, height = width / ratio).clip(RoundedCornerShape(13.dp))) {
                Image(image.asImageBitmap(), contentDescription = attachment.name, modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit)
                photoMeta?.let { Box(Modifier.align(Alignment.BottomEnd)) { it() } }
            }
        }
        else Row(Modifier.padding(horizontal = if (photo) 10.dp else 0.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = color)
            else Text(if (attachment.mime.startsWith("video/")) "▶" else "↓", fontSize = 24.sp, lineHeight = 28.sp, color = color)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(max = 185.dp)) { Text(attachment.name, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = color); Text(fileSize(attachment.size), fontSize = 10.sp, lineHeight = 13.sp, color = color.copy(alpha = .65f)) }
        }
        if (loading) {
            MediaDownloadProgress(downloadProgress, color, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp))
            if (openJob != null) TextButton(onClick = { openJob?.cancel() }) { Text("Отмена", fontSize = 11.sp) }
        }
        if (photo && image == null) photoMeta?.let { Box(Modifier.align(Alignment.End)) { it() } }
        error?.let { Text(it, fontSize = 10.sp, color = color, modifier = Modifier.padding(horizontal = if (photo) 10.dp else 0.dp)) }
    }
}
