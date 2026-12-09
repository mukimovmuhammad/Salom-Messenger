package com.mukimov.salom.ui.components

import com.mukimov.salom.Ink
import com.mukimov.salom.Person
import com.mukimov.salom.data.SalomPhotos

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

@Composable
internal fun Avatar(person: Person, size: Int = 46) {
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
