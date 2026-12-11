package com.mukimov.salom.conversation

import com.mukimov.salom.Person
import com.mukimov.salom.chats.SalomAccount
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.personStories
import com.mukimov.salom.data.SalomPhotos
import com.mukimov.salom.profile.ProfileLinks
import com.mukimov.salom.profile.ShareProfileScreen
import com.mukimov.salom.profile.PeerProfileContent
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.ui.components.Avatar

import com.mukimov.salom.ui.theme.SalomTheme
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PeerProfileDialog(person: Person, directory: DirectoryClient, online: Boolean,
    onCall: ((video: Boolean) -> Unit)? = null, onDismiss: () -> Unit) {
    var account by remember(person.id) { mutableStateOf<SalomAccount?>(null) }
    var viewingPhoto by remember(person.id) { mutableStateOf(false) }
    var sharingProfile by remember(person.id) { mutableStateOf(false) }
    LaunchedEffect(person.id, directory) {
        // Истории человека — чтобы показать кольцо, даже если он не из ленты «Чатов».
        runCatching { com.mukimov.salom.data.StoryFeed.remember(person.id, directory.personStories(person.id)) }
    }
    LaunchedEffect(person.id, directory) {
        try { account = directory.peer(person.id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Keep the identity already loaded by the chat. */ }
    }
    val current = account
    val profile = current?.let {
        person.copy(name = it.name, initials = it.name.trim().take(1).uppercase(),
            username = it.username, avatarUrl = it.avatarUrl)
    } ?: person
    val shareUrl = ProfileLinks.shareUrl(profile.username)
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)) {
            PeerProfileContent(profile, current?.about.orEmpty(), profileJoinedDate(current?.joinedAt), online,
                onBack = onDismiss, onMessage = onDismiss,
                onCall = onCall?.let { call -> { video: Boolean -> onDismiss(); call(video) } },
                onShare = shareUrl?.let { { sharingProfile = true } },
                onPhoto = if (profile.avatarUrl.isNotBlank()) ({ viewingPhoto = true }) else null,
                email = current?.email.orEmpty(),
                channel = { com.mukimov.salom.channels.MainChannelSection(directory, person.id,
                    modifier = Modifier.padding(top = com.mukimov.salom.ui.theme.SalomSpace.md)) })
        }
    }
    if (viewingPhoto) AvatarViewer(profile.avatarUrl) { viewingPhoto = false }
    if (sharingProfile && shareUrl != null) ShareProfileScreen(profile.name, shareUrl) { sharingProfile = false }
}

@Composable
internal fun AvatarViewer(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val photos = remember(context) { SalomPhotos(context) }
    var avatar by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    LaunchedEffect(url, attempt) {
        loading = true
        try { avatar = photos.avatar(url) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { avatar = null }
        finally { loading = false }
    }
    PreviewScreen("Фото профиля", dark = true, onClose = onClose) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val image = avatar
            when {
                image != null -> ZoomablePhoto(image, "Фото профиля")
                loading -> CircularProgressIndicator(color = SalomTheme.colors.accent)
                else -> TextButton(onClick = { attempt++ }) { Text("Повторить загрузку", color = SalomTheme.colors.accent) }
            }
        }
    }
}

internal fun profileJoinedDate(seconds: Long?): String? =
    seconds?.takeIf { it in 1..253402300799L }?.let {
        SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru")).format(Date(it * 1000))
    }
