package com.mukimov.salom.conversation

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Фото или видео из памяти телефона. duration — у видео, в мс. */
internal data class GalleryItem(val uri: Uri, val video: Boolean, val duration: Long)

/** Разрешения на фото и видео для текущей версии Android. */
internal fun galleryPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun hasGalleryAccess(context: Context): Boolean = galleryPermissions().any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/** Все фото и видео, новые сверху (до 5000 штук — только id, картинки грузятся по мере прокрутки). */
internal suspend fun loadGallery(context: Context): List<GalleryItem> = withContext(Dispatchers.IO) {
    val files = MediaStore.Files.getContentUri("external")
    val type = MediaStore.Files.FileColumns.MEDIA_TYPE
    val columns = buildList {
        add(MediaStore.Files.FileColumns._ID); add(type)
        if (Build.VERSION.SDK_INT >= 29) add(MediaStore.MediaColumns.DURATION)
    }.toTypedArray()
    val selection = "$type=${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR $type=${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}"
    try {
        buildList {
            context.contentResolver.query(files, columns, selection, null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                while (size < 5000 && cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val video = cursor.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val duration = if (columns.size > 2 && !cursor.isNull(2)) cursor.getLong(2) else 0L
                    add(GalleryItem(ContentUris.withAppendedId(base, id), video, duration))
                }
            }
        }
    } catch (_: SecurityException) { emptyList() }
}

/**
 * Сетка галереи: первая плитка — «Камера», дальше все фото и видео.
 * Фото отмечаются (до 12, для альбома), видео прикрепляется сразу.
 */
@Composable
internal fun GalleryGrid(items: List<GalleryItem>, selected: List<Uri>, onCamera: () -> Unit,
    onToggle: (Uri) -> Unit, onVideo: (Uri) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    LazyVerticalGrid(GridCells.Fixed(3), modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item(key = "camera") {
            Column(Modifier.aspectRatio(1f).clip(RoundedCornerShape(SalomRadius.sm)).background(colors.surfaceContainerHigh)
                .clickable(role = Role.Button, onClickLabel = "Сделать фото", onClick = onCamera),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(SalomTheme.colors.accent), contentAlignment = Alignment.Center) {
                    AttachmentIcon(4, SalomTheme.colors.onAccent)
                }
                Text("Камера", style = SalomTheme.type.label, modifier = Modifier.padding(top = SalomSpace.sm))
            }
        }
        items(items, key = { it.uri.toString() }) { item ->
            val index = selected.indexOf(item.uri)
            GalleryTile(item, index) { if (item.video) onVideo(item.uri) else onToggle(item.uri) }
        }
    }
}

@Composable
private fun GalleryTile(item: GalleryItem, index: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val bitmap by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= 29)
                runCatching { context.contentResolver.loadThumbnail(item.uri, android.util.Size(256, 256), null) }.getOrNull()
            else null
        }
    }
    val border by animateColorAsState(if (index >= 0) SalomTheme.colors.accent else colors.surfaceVariant, label = "tile")
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(SalomRadius.sm)).background(colors.surfaceVariant)
        .border(if (index >= 0) 3.dp else 0.dp, border, RoundedCornerShape(SalomRadius.sm))
        .clickable(role = Role.Button, onClickLabel = if (item.video) "Прикрепить видео" else "Выбрать фото", onClick = onClick)) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AttachmentIcon(if (item.video) 1 else 0) }
        if (item.video) Text(videoLength(item.duration), style = SalomTheme.type.micro, fontWeight = FontWeight.SemiBold,
            color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(SalomSpace.xs)
                .clip(RoundedCornerShape(SalomRadius.xs)).background(SalomTheme.colors.mediaMetaBackground)
                .padding(horizontal = SalomSpace.xs, vertical = SalomSpace.xxs))
        else Box(Modifier.align(Alignment.TopEnd).padding(SalomSpace.xs).size(22.dp).clip(CircleShape)
            .background(if (index >= 0) SalomTheme.colors.accent else SalomTheme.colors.mediaMetaBackground.copy(alpha = .3f))
            .border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            if (index >= 0) Text("${index + 1}", style = SalomTheme.type.micro, fontWeight = FontWeight.Bold, color = SalomTheme.colors.onAccent)
        }
    }
}

private fun videoLength(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
