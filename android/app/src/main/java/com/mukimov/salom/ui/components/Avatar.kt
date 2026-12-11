package com.mukimov.salom.ui.components

import com.mukimov.salom.Ink
import com.mukimov.salom.Person
import com.mukimov.salom.data.SalomPhotos
import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.StoryRing
import com.mukimov.salom.ui.theme.SalomTheme
import androidx.compose.foundation.border

import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Аватарка. Если у человека есть истории — вокруг синее кольцо (просмотренные — серое).
 * Внешний размер не меняется: фото внутри кольца становится чуть меньше.
 */
@Composable
internal fun Avatar(person: Person, size: Int = 46, ring: StoryRing = StoryFeed.ring(person.id)) {
    if (ring == StoryRing.None) { AvatarPhoto(person, size); return }
    val stroke = (size * .05f).coerceIn(2f, 4f)
    val gap = (size * .045f).coerceIn(1.5f, 4f)
    val color = if (ring == StoryRing.Unseen) SalomTheme.colors.accent else MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(size.dp).border(stroke.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        AvatarPhoto(person, (size - 2 * (stroke + gap)).toInt())
    }
}

@Composable
private fun AvatarPhoto(person: Person, size: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val photos = remember(context) { SalomPhotos(context) }
    var photo by remember(person.avatarUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(person.avatarUrl) {
        photo = try { photos.avatar(person.avatarUrl) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(person.color), contentAlignment = Alignment.Center) {
        if(photo!=null) androidx.compose.foundation.Image(photo!!.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        else Text(person.initials, color = Ink, fontSize = (size * .37).sp, fontWeight = FontWeight.SemiBold)
    }
}
