package com.mukimov.salom.stories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Маленькая картинка истории: фото — уменьшенное, видео — первый кадр. */
private fun storyThumbnail(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth > 0) {
        var sample = 1
        while (bounds.outWidth / sample > 240) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
    val retriever = MediaMetadataRetriever()
    return try { retriever.setDataSource(file.path); retriever.getFrameAtTime(0) } catch (_: Exception) { null }
    finally { retriever.release() }
}

/**
 * Карточка «Ответ на историю» в пузыре сообщения: миниатюра истории и подпись.
 * Нажатие открывает историю; через 24 часа — «История недоступна».
 */
@Composable
internal fun StoryReplyCard(storyId: String, directory: DirectoryClient?, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var thumbnail by remember(storyId) { mutableStateOf<Bitmap?>(null) }
    var missing by remember(storyId) { mutableStateOf(false) }
    var open by remember(storyId) { mutableStateOf(false) }
    LaunchedEffect(storyId, directory) {
        if (directory == null) return@LaunchedEffect
        try {
            val file = storyFile(context, storyId)
            if (!file.isFile) directory.downloadStory(storyId, file)
            thumbnail = withContext(Dispatchers.IO) { storyThumbnail(file) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: DirectoryException) { if (failure.status == 404) missing = true }
        catch (_: Exception) { }
    }
    Row(modifier.clip(RoundedCornerShape(SalomRadius.md)).background(color.copy(alpha = .08f))
        .clickable(enabled = !missing && directory != null, role = Role.Button, onClickLabel = "Открыть историю") { open = true }
        .padding(SalomSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 36.dp, height = 64.dp).clip(RoundedCornerShape(SalomRadius.sm))
            .background(color.copy(alpha = .12f))) {
            thumbnail?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.padding(horizontal = SalomSpace.sm)) {
            Text("Ответ на историю", style = SalomTheme.type.label, fontWeight = FontWeight.SemiBold, color = color)
            Text(if (missing) "История недоступна" else "Нажми, чтобы посмотреть", style = SalomTheme.type.caption,
                color = color.copy(alpha = .7f))
        }
    }
    if (open && directory != null) StoryLinkViewer(directory, storyId) { open = false }
}
