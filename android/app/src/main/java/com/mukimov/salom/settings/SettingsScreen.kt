package com.mukimov.salom.settings

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.profile.LogoutButton
import com.mukimov.salom.profile.ScreenTopBar
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.AppUpdater
import com.mukimov.salom.Person
import com.mukimov.salom.UpdateStatus
import com.mukimov.salom.conversation.chatWallpaperChoices
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.SalomPhotos
import com.mukimov.salom.data.Store
import com.mukimov.salom.profile.AccountSection
import com.mukimov.salom.profile.AccountSecurityContent
import com.mukimov.salom.profile.ProfileAction
import com.mukimov.salom.profile.ProfileDivider
import com.mukimov.salom.profile.ProfileIcon
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.components.surfacePanel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class SettingsPage(val title: String, val icon: String = "") {
    MENU("Настройки"), ACCOUNT("Аккаунт", "person"), PRIVACY("Конфиденциальность", "privacy"),
    NOTIFICATIONS("Уведомления", "bell"), STORAGE("Данные и память", "storage"),
    APPEARANCE("Оформление", "moon"), DEVICES("Устройства", "devices"),
    LINKED("Связанные аккаунты", "linked"), UPDATES("Обновить приложение", "update"),
    ABOUT("О приложении", "info")
}

@Composable
internal fun Settings(
    updater: AppUpdater, store: Store, directory: DirectoryClient, profileVersion: Int, dark: Boolean, onDark: (Boolean) -> Unit,
    lightWallpaper: String, darkWallpaper: String,
    onLightWallpaperChange: (String) -> Unit, onDarkWallpaperChange: (String) -> Unit,
    page: SettingsPage, onPage: (SettingsPage) -> Unit, onExit: () -> Unit, onProfile: () -> Unit,
    onVerify: () -> Unit, onLogout: () -> Unit, active: Boolean
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = MaterialTheme.colorScheme
    val photos = remember(context) { SalomPhotos(context) }
    var autoSave by remember { mutableStateOf(photos.autoSave) }
    var privatePreview by remember {
        mutableStateOf(store.prefs.getBoolean("private_notification_preview", false))
    }
    val changePrivatePreview: (Boolean) -> Unit = {
        privatePreview = it
        store.prefs.edit().putBoolean("private_notification_preview", it).apply()
    }
    var showOnline by remember { mutableStateOf(store.prefs.getBoolean("privacy_show_online", true)) }
    var profileVisible by remember { mutableStateOf(store.prefs.getBoolean("privacy_profile_visible", true)) }
    var contactsVisible by remember { mutableStateOf(store.prefs.getBoolean("privacy_contacts_visible", false)) }
    fun storePrivacy(key: String, value: Boolean) { store.prefs.edit().putBoolean(key, value).apply() }
    var confirmLogout by remember { mutableStateOf(false) }
    val goBack = { if (page == SettingsPage.MENU) onExit() else onPage(SettingsPage.MENU) }
    BackHandler(enabled = active, onBack = goBack)
    val updateStatus by updater.status.collectAsState()
    val menuScroll = rememberScrollState()
    var systemSettingsError by remember(page) { mutableStateOf(false) }
    val hasUpdate = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.Ready
    fun openAndroidSettings(notifications: Boolean) {
        val intent = if (notifications && android.os.Build.VERSION.SDK_INT >= 26) {
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null))
        }
        systemSettingsError = try {
            context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            false
        } catch (_: android.content.ActivityNotFoundException) {
            true
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 560.dp).fillMaxWidth()) { ScreenTopBar(page.title, goBack) }
        key(page) {
            val scroll = if (page == SettingsPage.MENU) menuScroll else rememberScrollState()
            Column(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (page) {
                    SettingsPage.MENU -> {
                        val person = remember(profileVersion) {
                            val name = store.text("name").ifBlank { "Мой профиль" }
                            Person("settings-profile", name, name.take(1).uppercase(), AvatarDefault, "",
                                username = store.text("username").trim().trimStart('@'), avatarUrl = store.text("avatar_url"))
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SalomTheme.colors.card)
                            .clickable(role = Role.Button, onClickLabel = "Открыть профиль", onClick = onProfile)
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(person, 54)
                            Column(Modifier.weight(1f)) {
                                Text(person.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(person.username.takeIf(String::isNotEmpty)?.let { "@$it" } ?: "Мой профиль",
                                    fontSize = 13.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            ProfileIcon("chevron", colors.onSurfaceVariant)
                        }
                        SettingsLinks(SettingsPage.ACCOUNT, SettingsPage.PRIVACY, SettingsPage.NOTIFICATIONS,
                            SettingsPage.STORAGE, SettingsPage.APPEARANCE, onPage = onPage)
                        SettingsLinks(SettingsPage.DEVICES, SettingsPage.LINKED, onPage = onPage)
                        SettingsLinks(SettingsPage.UPDATES, SettingsPage.ABOUT, updateAvailable = hasUpdate, onPage = onPage)
                        Spacer(Modifier.height(12.dp))
                        LogoutButton(onClick = { confirmLogout = true })
                    }
                    SettingsPage.ACCOUNT, SettingsPage.DEVICES, SettingsPage.LINKED -> SettingsGroup {
                        val section = when (page) {
                            SettingsPage.DEVICES -> AccountSection.DEVICES
                            SettingsPage.LINKED -> AccountSection.LINKED
                            else -> AccountSection.SIGN_IN
                        }
                        Box(Modifier.padding(16.dp)) {
                            AccountSecurityContent(directory, section, onVerify)
                        }
                    }
                    SettingsPage.PRIVACY -> SettingsGroup {
                        SettingsSwitch("Скрывать текст уведомлений", "privacy", privatePreview, changePrivatePreview)
                        ProfileDivider()
                        SettingsSwitch("Показывать статус «в сети»", "devices", showOnline) { showOnline = it; storePrivacy("privacy_show_online", it) }
                        SettingsSwitch("Показывать профиль в поиске", "person", profileVisible) { profileVisible = it; storePrivacy("privacy_profile_visible", it) }
                        SettingsSwitch("Показывать контакты другим", "linked", contactsVisible) { contactsVisible = it; storePrivacy("privacy_contacts_visible", it) }
                    }
                    SettingsPage.NOTIFICATIONS -> SettingsGroup {
                        ProfileAction("Настройки уведомлений Android", "bell", minHeight = 50,
                            onClick = { openAndroidSettings(notifications = true) })
                        ProfileDivider()
                        SettingsSwitch("Скрывать текст уведомлений", "privacy", privatePreview, changePrivatePreview)
                    }
                    SettingsPage.STORAGE -> SettingsGroup {
                        if (android.os.Build.VERSION.SDK_INT >= 29) {
                            SettingsSwitch("Сохранять свои фото из чатов", "photo", autoSave) {
                                autoSave = it
                                photos.autoSave = it
                            }
                            ProfileDivider()
                        }
                        ProfileAction("Открыть сведения о приложении в Android", "storage", minHeight = 50,
                            onClick = { openAndroidSettings(notifications = false) })
                    }
                    SettingsPage.APPEARANCE -> SettingsGroup {
                        Text("Тема", fontSize = 12.sp, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ThemePreviewCard("Светлая", darkTheme = false, selected = !dark) { onDark(false) }
                            ThemePreviewCard("Тёмная", darkTheme = true, selected = dark) { onDark(true) }
                        }
                        ProfileDivider()
                        Text("Обои · светлая тема", fontSize = 12.sp, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chatWallpaperChoices.forEach { (id, name) ->
                                WallpaperChoice(id, name, darkTheme = false, selected = lightWallpaper == id) { onLightWallpaperChange(id) }
                            }
                        }
                        Text("Обои · тёмная тема", fontSize = 12.sp, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chatWallpaperChoices.forEach { (id, name) ->
                                WallpaperChoice(id, name, darkTheme = true, selected = darkWallpaper == id) { onDarkWallpaperChange(id) }
                            }
                        }
                    }
                    SettingsPage.UPDATES -> SettingsGroup {
                        UpdateCard(updater)
                    }
                    SettingsPage.ABOUT -> SettingsGroup {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Салом", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                            Text("Версия ${updater.installedDisplayVersion}", fontSize = 14.sp, color = colors.onSurfaceVariant)
                        }
                    }
                }
                if (systemSettingsError) {
                    Text("Не удалось открыть системные настройки Android.", color = colors.error,
                        modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
    if (confirmLogout) com.mukimov.salom.profile.LogoutConfirmation(onDismiss = { confirmLogout = false }, onLogout = onLogout)
}
