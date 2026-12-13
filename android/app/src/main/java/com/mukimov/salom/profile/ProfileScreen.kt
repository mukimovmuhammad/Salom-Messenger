package com.mukimov.salom.profile

import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.chats.SalomAccount
import com.mukimov.salom.conversation.AvatarViewer
import com.mukimov.salom.conversation.ChatGlyph
import com.mukimov.salom.conversation.profileJoinedDate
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
    onDark: (Boolean) -> Unit, onSettings: () -> Unit, onLogout: () -> Unit, onVerify: () -> Unit, onChanged: () -> Unit, onChannels: () -> Unit,
    onAllChannels: () -> Unit = onChannels) {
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
    var showThemes by rememberSaveable { mutableStateOf(false) }
    var profileTheme by remember { mutableIntStateOf(store.profileTheme()) }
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
    val openShare = {
        if (shareUrl == null) {
            android.widget.Toast.makeText(context, "Сначала укажи имя пользователя в профиле.",
                android.widget.Toast.LENGTH_SHORT).show()
            edit = true
        } else showShare = true
    }
    if (edit) {
        androidx.activity.compose.BackHandler { edit = false }
        EditProfileScreen(name, username, visibleAbout, email, phone, avatarUrl, avatarBusy,
            onPhoto = choosePhoto, onBack = { edit = false }) { saveName, saveUsername, saveAbout ->
            val profile = directory.publish(saveName, saveUsername, saveAbout)
            profileDetails = profile
            store.save("name", saveName); store.save("about", saveAbout); store.save("username", saveUsername)
            store.save("about_pending", if (profile.about == null) "yes" else "no")
            if (profile.about == null && saveAbout.isNotBlank()) {
                avatarMessage = "«О себе» сохранено на телефоне. Другие увидят его после обновления сервера и повторного сохранения."
            }
            onChanged(); edit = false
        }
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Шапка: тема профиля мягким фоном, сверху заголовок и круглые кнопки.
        Box(Modifier.fillMaxWidth().height(236.dp)) {
            ProfileCover(profileTheme, dark, Modifier.fillMaxWidth().height(170.dp))
            Box(Modifier.fillMaxWidth().height(170.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to palette.background.copy(alpha = .15f), 1f to palette.background)))
            Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                Text("Мой профиль", Modifier.weight(1f), style = SalomTheme.type.title)
                Box {
                    CircleIconButton("menu", "Меню профиля") { showProfileMenu = true }
                    DropdownMenu(expanded = showProfileMenu, onDismissRequest = { showProfileMenu = false }) {
                        DropdownMenuItem(text = { Text("Сменить фото профиля") }, enabled = !avatarBusy,
                            onClick = { showProfileMenu = false; choosePhoto() })
                        DropdownMenuItem(text = { Text("Тема профиля") },
                            onClick = { showProfileMenu = false; showThemes = true })
                        DropdownMenuItem(text = { Text("Поделиться профилем") },
                            onClick = { showProfileMenu = false; openShare() })
                    }
                }
                CircleIconButton("settings", "Настройки", onClick = onSettings)
            }
            Box(
                Modifier.align(Alignment.BottomCenter).size(124.dp).clip(CircleShape)
                    .background(palette.background).padding(4.dp).clip(CircleShape)
                    .clickable(enabled = !avatarBusy, role = Role.Button,
                        onClick = { if (avatarUrl.isBlank()) choosePhoto() else showAvatar = true })
                    .semantics { contentDescription = if (avatarUrl.isBlank()) "Добавить фото профиля" else "Посмотреть фото профиля" },
                contentAlignment = Alignment.Center
            ) {
                Avatar(Person("me", name, name.trim().take(1).uppercase().ifEmpty { "С" }, AvatarDefault, "", avatarUrl = avatarUrl), 116,
                    ring = com.mukimov.salom.data.StoryFeed.ring(directory.ownId))
                if (avatarBusy) CircularProgressIndicator(Modifier.size(28.dp), color = SalomTheme.colors.accent, strokeWidth = 3.dp)
            }
        }
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal = SalomSpace.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(name, Modifier.padding(top = SalomSpace.md), style = SalomTheme.type.title.copy(fontSize = 24.sp, lineHeight = 30.sp),
                textAlign = TextAlign.Center)
            val subtitle = listOfNotNull(username.takeIf(String::isNotBlank)?.let { "@$it" },
                profileJoinedDate(profileDetails?.joinedAt)?.let { "в Саломе с $it" }).joinToString(" · ")
            if (subtitle.isNotEmpty()) Text(subtitle, Modifier.padding(top = SalomSpace.xs), style = SalomTheme.type.bodySmall,
                color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = SalomSpace.lg), horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                PillButton("Изменить", Modifier.weight(1.1f), icon = "edit", filled = true) { edit = true }
                PillButton("Поделиться", Modifier.weight(1.2f), icon = "qr", onClick = openShare)
                PillButton("Тема", Modifier.weight(.9f), icon = "palette") { showThemes = true }
            }
            avatarMessage?.let { Text(it, Modifier.padding(top = SalomSpace.sm), color = palette.onSurfaceVariant,
                style = SalomTheme.type.caption, textAlign = TextAlign.Center) }
            syncError?.let { Text(it, Modifier.padding(top = SalomSpace.sm), color = palette.error, style = SalomTheme.type.caption) }

            val details = listOfNotNull(
                visibleAbout.takeIf(String::isNotBlank)?.let { "О себе" to it },
                email.takeIf(String::isNotBlank)?.let { "Email" to it },
                phone.takeIf(String::isNotBlank)?.let { "Телефон" to it },
            )
            if (details.isNotEmpty()) {
                Spacer(Modifier.height(SalomSpace.lg))
                SalomCard {
                    details.forEachIndexed { index, (label, value) ->
                        if (index != 0) ProfileDivider()
                        InfoRow(label, value)
                    }
                    if (email.isNotBlank()) { ProfileDivider(); EmailPrivacyRow(directory) }
                }
            }

            com.mukimov.salom.channels.OwnChannelSection(directory, onCreate = onChannels,
                modifier = Modifier.padding(top = SalomSpace.md))
            Spacer(Modifier.height(SalomSpace.md))
            SalomCard {
                ProfileAction("Тёмная тема", "moon", checked = dark, minHeight = 54, onClick = { onDark(!dark) }) {
                    Switch(dark, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = SalomTheme.colors.accent, checkedThumbColor = SalomTheme.colors.onAccent))
                }
                ProfileDivider()
                ProfileAction("Аккаунт и вход", "person", minHeight = 54, onClick = { showAccount = true })
                ProfileDivider()
                ProfileAction("Мои каналы", "channels", minHeight = 54, onClick = onChannels)
                ProfileDivider()
                ProfileAction("Все каналы", "channels", minHeight = 54, onClick = onAllChannels)
                ProfileDivider()
                ProfileAction("Настройки", "settings", minHeight = 54, onClick = onSettings)
            }
            Spacer(Modifier.height(SalomSpace.xl))
            LogoutButton { confirmLogout = true }
            Spacer(Modifier.height(SalomSpace.xl))
        }
    }
    if (showThemes) ProfileThemeDialog(profileTheme, dark,
        onSelect = { profileTheme = it; store.saveProfileTheme(it) }, onDismiss = { showThemes = false })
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
}

@Composable
internal fun LogoutConfirmation(onDismiss: () -> Unit, onLogout: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выйти из профиля?") },
        text = { Text("Локальные сообщения останутся на этом телефоне.") },
        confirmButton = { TextButton(onClick = { onDismiss(); onLogout() }) { Text("Выйти", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = MaterialTheme.colorScheme.onSurface) } }
    )
}
