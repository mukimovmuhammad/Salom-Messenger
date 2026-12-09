package com.mukimov.salom.profile

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.chats.SalomAccount
import com.mukimov.salom.conversation.AvatarViewer
import com.mukimov.salom.conversation.ChatGlyph
import com.mukimov.salom.conversation.profileJoinedDate
import com.mukimov.salom.conversation.salomWallpaper
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.SalomPhotos
import com.mukimov.salom.data.Store
import com.mukimov.salom.ui.components.Avatar

import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun Profile(store: Store, version: Int, directory: DirectoryClient, syncError: String?, dark: Boolean,
    onDark: (Boolean) -> Unit, onSettings: () -> Unit, onLogout: () -> Unit, onVerify: () -> Unit, onChanged: () -> Unit, onChannels: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    val name = remember(version) { store.text("name", "Твой профиль") }
    val about = remember(version) { store.text("about") }
    val username = remember(version) { store.text("username") }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val photos = remember(context) { SalomPhotos(context) }
    var avatarBusy by remember { mutableStateOf(false) }
    var avatarMessage by remember { mutableStateOf<String?>(null) }
    var avatarDraft by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var showAccount by rememberSaveable { mutableStateOf(false) }
    var showAvatar by rememberSaveable { mutableStateOf(false) }
    var showShare by rememberSaveable { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    val shareUrl = ProfileLinks.shareUrl(username)
    var profileDetails by remember(directory.ownId) { mutableStateOf<SalomAccount?>(null) }
    LaunchedEffect(directory) {
        try { profileDetails = directory.peer(directory.ownId) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* The local profile remains available offline. */ }
    }
    val aboutSync = remember(version) { store.text("about_pending") }
    val serverAbout = profileDetails?.about
    val visibleAbout = when {
        aboutSync == "yes" || serverAbout == null -> about
        aboutSync.isEmpty() && serverAbout.isEmpty() -> about
        else -> serverAbout
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) scope.launch {
            avatarBusy = true
            avatarMessage = null
            try {
                avatarDraft = photos.avatarSource(uri)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { avatarMessage = "Не удалось открыть выбранное фото." }
            finally { avatarBusy = false }
        }
    }
    val palette = MaterialTheme.colorScheme
    val avatarUrl = remember(version) { store.text("avatar_url") }
    val phone = remember(version) { store.text("phone") }
    val email = remember(version) { store.text("email") }
    val choosePhoto = {
        picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(195.dp)) {
            Box(Modifier.fillMaxWidth().height(144.dp).salomWallpaper("mountains", dark))
            Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                Surface(shape = CircleShape, color = palette.surface) {
                    IconButton(onClick = { showProfileMenu = true },
                        modifier = Modifier.semantics { contentDescription = "Меню профиля" }) {
                        ChatGlyph("menu", palette.onSurface)
                    }
                }
                DropdownMenu(expanded = showProfileMenu, onDismissRequest = { showProfileMenu = false }) {
                    DropdownMenuItem(text = { Text("Сменить фото профиля") }, enabled = !avatarBusy,
                        onClick = { showProfileMenu = false; choosePhoto() })
                    DropdownMenuItem(text = { Text("Поделиться профилем") },
                        onClick = {
                            showProfileMenu = false
                            if (shareUrl == null) {
                                android.widget.Toast.makeText(context, "Сначала укажи имя пользователя в профиле.",
                                    android.widget.Toast.LENGTH_SHORT).show()
                                edit = true
                            } else showShare = true
                        })
                }
            }
            Box(
                Modifier.align(Alignment.BottomCenter).size(110.dp).shadow(9.dp, CircleShape)
                    .clip(CircleShape).background(palette.surface)
                    .clickable(enabled = !avatarBusy, role = Role.Button,
                        onClick = { if (avatarUrl.isBlank()) choosePhoto() else showAvatar = true })
                    .semantics { contentDescription = if (avatarUrl.isBlank()) "Добавить фото профиля" else "Посмотреть фото профиля" },
                contentAlignment = Alignment.Center
            ) {
                Avatar(Person("me", name, name.trim().take(1).uppercase().ifEmpty { "С" }, AvatarDefault, "", avatarUrl = avatarUrl), 102)
                if (avatarBusy) CircularProgressIndicator(Modifier.size(28.dp), color = palette.onSurface, strokeWidth = 3.dp)
            }
        }
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(14.dp))
            Text(name, style = MaterialTheme.typography.headlineMedium, fontSize = 30.sp, lineHeight = 36.sp,
                letterSpacing = (-.55).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (username.isNotBlank()) {
                Text("@$username", modifier = Modifier.padding(top = 4.dp),
                    fontSize = 14.sp, color = palette.onSurfaceVariant, fontWeight = FontWeight.Medium)
            }
            Button(onClick = { edit = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                shape = RoundedCornerShape(13.dp)) { Text("Редактировать") }
            avatarMessage?.let { Text(it, color = palette.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center) }
            syncError?.let { Text(it, color = palette.error, fontSize = 12.sp, modifier = Modifier.padding(8.dp)) }

            val details = listOfNotNull(
                phone.takeIf(String::isNotBlank)?.let { "Телефон" to it },
                email.takeIf(String::isNotBlank)?.let { "Email" to it },
                visibleAbout.takeIf(String::isNotBlank)?.let { "О себе" to it },
                profileJoinedDate(profileDetails?.joinedAt)?.let { "В Саломе с" to it },
            )
            if (details.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = palette.surface) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
                        details.forEachIndexed { index, (label, value) ->
                            if (index != 0) HorizontalDivider(color = palette.outlineVariant.copy(alpha = .55f))
                            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(label, Modifier.weight(.36f), color = palette.onSurfaceVariant, fontSize = 14.sp)
                                Text(value, Modifier.weight(.64f), fontSize = 14.sp, lineHeight = 20.sp,
                                    textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(20.dp), color = palette.surface) {
                Column(Modifier.fillMaxWidth()) {
                    ProfileAction("Тёмная тема", "moon", checked = dark, onClick = { onDark(!dark) }) {
                        Switch(dark, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = SalomTheme.colors.accent, checkedThumbColor = SalomTheme.colors.onAccent))
                    }
                    ProfileDivider()
                    ProfileAction("Аккаунт", "person", onClick = { showAccount = true })
                    ProfileDivider()
                    ProfileAction("Мои каналы", "channels", onClick = onChannels)
                    ProfileDivider()
                    ProfileAction("Настройки", "settings", onClick = onSettings)
                    ProfileDivider()
                    ProfileAction("Выйти из профиля", "exit", color = palette.error, onClick = { confirmLogout = true })
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
    if (showAccount) ProfileAccountDialog(directory, onClose = { showAccount = false }, onVerify = {
        showAccount = false
        onVerify()
    })
    avatarDraft?.let { bitmap ->
        AvatarCropDialog(bitmap, onDismiss = { avatarDraft = null }) { crop ->
            avatarDraft = null
            avatarBusy = true
            scope.launch {
                try {
                    val jpeg = photos.avatarJpeg(bitmap, crop)
                    val url = directory.uploadAvatar(jpeg)
                    store.save("avatar_url", url)
                    onChanged()
                    try {
                        photos.rememberAvatar(url, jpeg)
                        if (android.os.Build.VERSION.SDK_INT >= 29) photos.saveAvatar(url)
                        avatarMessage = "Фото профиля обновлено"
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { avatarMessage = "Фото профиля обновлено. Сохранить копию в галерее не удалось." }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { avatarMessage = "Не удалось сменить фото профиля. Проверь подключение." }
                finally { avatarBusy = false }
            }
        }
    }
    if (confirmLogout) LogoutConfirmation(onDismiss = { confirmLogout = false }, onLogout = onLogout)
    if (showAvatar && avatarUrl.isNotBlank()) AvatarViewer(avatarUrl) { showAvatar = false }
    if (showShare && shareUrl != null) ShareProfileScreen(name, shareUrl) { showShare = false }
    if (edit) {
        var newName by remember { mutableStateOf(name) }; var newAbout by remember { mutableStateOf(visibleAbout) }; var newUsername by remember { mutableStateOf(username) }
        val usernameValid = newUsername.isEmpty() || newUsername.matches(Regex("[a-zA-Z][a-zA-Z0-9_]{3,23}"))
        var saving by remember { mutableStateOf(false) }
        var saveError by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { if (!saving) edit = false }, title = { Text("Твой профиль") }, text = { Column {
            OutlinedTextField(newName, { newName = it.take(40) }, label = { Text("Имя") }, singleLine = true)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(newUsername, { newUsername = it.removePrefix("@").take(24) }, label = { Text("@username") }, singleLine = true, isError = !usernameValid, supportingText = { Text("4–24: латинские буквы, цифры и _") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(newAbout, { newAbout = it.take(160) }, label = { Text("О себе") }, maxLines = 3)
            saveError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Text("Имя, username и «О себе» видны в профиле. Email виден только тебе.", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        } }, confirmButton = { TextButton(onClick = {
            saving = true; saveError = null
            val saveName = newName.trim(); val saveUsername = newUsername; val saveAbout = newAbout.trim()
            scope.launch {
                try {
                    val profile = directory.publish(saveName, saveUsername, saveAbout)
                    profileDetails = profile
                    store.save("name", saveName); store.save("about", saveAbout); store.save("username", saveUsername)
                    store.save("about_pending", if (profile.about == null) "yes" else "no")
                    if (profile.about == null && saveAbout.isNotBlank()) {
                        avatarMessage = "«О себе» сохранено на телефоне. Другие увидят его после обновления сервера и повторного сохранения."
                    }
                    onChanged(); edit = false
                } catch (exception: DirectoryException) { saveError = exception.message }
                finally { saving = false }
            }
        }, enabled = !saving && newName.isNotBlank() && usernameValid) { Text(if (saving) "Сохраняем…" else "Сохранить", color = MaterialTheme.colorScheme.onSurface) } }, dismissButton = { TextButton(onClick = { if (!saving) edit = false }, enabled = !saving) { Text("Отмена", color = MaterialTheme.colorScheme.onSurface) } })
    }
}

@Composable
private fun LogoutConfirmation(onDismiss: () -> Unit, onLogout: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выйти из профиля?") },
        text = { Text("Локальные сообщения останутся на этом телефоне.") },
        confirmButton = { TextButton(onClick = { onDismiss(); onLogout() }) { Text("Выйти", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = MaterialTheme.colorScheme.onSurface) } }
    )
}
