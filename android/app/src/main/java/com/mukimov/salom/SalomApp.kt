package com.mukimov.salom

import com.mukimov.salom.ui.theme.SalomThemeMode
import com.mukimov.salom.ui.theme.SalomTextSize
import com.mukimov.salom.ui.theme.SalomFonts
import com.mukimov.salom.settings.AppearanceChoice
import com.mukimov.salom.data.isConnection
import com.mukimov.salom.data.Connection
import com.mukimov.salom.auth.AuthClient
import com.mukimov.salom.auth.AuthScreen
import com.mukimov.salom.calls.CallSessionManager
import com.mukimov.salom.channels.ChannelScreen
import com.mukimov.salom.chats.Chats
import com.mukimov.salom.chats.PhoneContacts
import com.mukimov.salom.chats.SalomAccount
import com.mukimov.salom.conversation.Conversation
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.Store
import com.mukimov.salom.profile.Profile
import com.mukimov.salom.settings.Settings
import com.mukimov.salom.settings.SettingsPage
import com.mukimov.salom.ui.components.SalomBottomBar

import android.content.Context
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import com.mukimov.salom.ui.theme.SalomTheme

internal class ProfileLinkRequest(val username: String)

@Composable
internal fun SalomApp(context: Context, updater: AppUpdater, notificationPeer: String?, incomingCall: IncomingCallIntent?,
    profileLink: ProfileLinkRequest?, openChannels: Boolean, onNotificationHandled: () -> Unit, onCallIntentHandled: () -> Unit,
    onProfileLinkHandled: (ProfileLinkRequest) -> Unit, onChannelsHandled: () -> Unit) {
    var credentialVersion by remember { mutableIntStateOf(0) }
    val directory = remember(credentialVersion) { DirectoryClient(context) }
    val store = remember { Store(context) }
    val appScope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var securingAccount by remember { mutableStateOf(false) }
    var directoryError by remember { mutableStateOf<String?>(null) }
    var signedIn by remember { mutableStateOf(store.text("signed_in") == "yes") }
    // Тема: «yes» тёмная, «no» светлая, «system» — как в Android.
    var themeMode by remember { mutableStateOf(store.text("dark", SalomThemeMode.DARK)) }
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dark = if (themeMode == SalomThemeMode.SYSTEM) systemDark else themeMode == SalomThemeMode.DARK
    var fontId by remember { mutableStateOf(store.text("app_font", "system")) }
    var textStep by remember { mutableIntStateOf(store.text("text_step", "0").toIntOrNull()?.coerceIn(-2, 2) ?: 0) }
    val textScale by androidx.compose.animation.core.animateFloatAsState(SalomTextSize.scale(textStep),
        androidx.compose.animation.core.tween(260), label = "textScale")
    val appearance = AppearanceChoice(
        themeMode, { themeMode = it; store.save("dark", it) },
        fontId, { fontId = it; store.save("app_font", it) },
        textStep, { textStep = it; store.save("text_step", it.toString()) })
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (tab == 5) tab = 0 }
    LaunchedEffect(Unit) { Connection.start(context) }
    var myChannels by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.MENU) }
    var settingsReturnTab by rememberSaveable { mutableIntStateOf(0) }
    var activeChat by remember { mutableStateOf<Person?>(null) }
    // Открытая группа — во весь экран, как личный чат (без нижнего меню).
    var activeGroup by remember { mutableStateOf<com.mukimov.salom.data.GroupSummary?>(null) }
    var lightWallpaper by rememberSaveable { mutableStateOf(store.text("chat_wallpaper_light", "mountains")) }
    var darkWallpaper by rememberSaveable { mutableStateOf(store.text("chat_wallpaper_dark", "mountains")) }
    val chatWallpaper = if (dark) darkWallpaper else lightWallpaper
    var profileVersion by remember { mutableIntStateOf(0) }

    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        PushNotifications.sync(context)
        if (granted) UpdateCheckWorker.checkAfterPermissionGranted(context)
    }
    LaunchedEffect(signedIn) {
        PushNotifications.sync(context)
        if (signedIn && android.os.Build.VERSION.SDK_INT >= 33 && store.text("notification_permission_asked") != "yes") {
            store.save("notification_permission_asked", "yes")
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(notificationPeer, signedIn) {
        if (signedIn && notificationPeer != null) {
            if (notificationPeer == UpdateNotifications.OPEN_UPDATES) {
                if (!CallSessionManager.hasActiveCall()) {
                    activeChat = null
                    settingsPage = SettingsPage.UPDATES
                    if (tab != 2) settingsReturnTab = tab
                    tab = 2
                }
                onNotificationHandled()
                return@LaunchedEffect
            }
            try {
                val account = directory.peer(notificationPeer)
                tab = 0
                activeChat = Person(account.id, account.name, account.name.take(1).uppercase(), AvatarDefault, "", account.username, account.avatarUrl)
            } catch (exception: DirectoryException) {
                android.widget.Toast.makeText(context, exception.message, android.widget.Toast.LENGTH_LONG).show()
            }
            onNotificationHandled()
        }
    }
    LaunchedEffect(incomingCall, signedIn) {
        incomingCall?.let { call ->
            if (activeChat?.id != call.peerId) {
                activeChat = Person(call.peerId, call.peerName, call.peerName.take(1).uppercase(), AvatarDefault, "Звонок", avatarUrl = "")
            }
        }
    }
    // Push канала: экран каналов теперь не во вкладках — открываем его сами.
    LaunchedEffect(com.mukimov.salom.channels.ChannelLinks.pending, signedIn) {
        if (signedIn && com.mukimov.salom.channels.ChannelLinks.pending != null) { activeChat = null; activeGroup = null; tab = 4 }
    }
    // Ссылка mukimov.site/r/<id>: открываем вкладку Shorts, она сама поставит это видео первым.
    LaunchedEffect(com.mukimov.salom.shorts.ShortLinks.pending, signedIn) {
        if (signedIn && com.mukimov.salom.shorts.ShortLinks.pending != null) { activeChat = null; activeGroup = null; tab = 6 }
    }
    LaunchedEffect(openChannels, signedIn) {
        if (signedIn && openChannels) {
            activeChat = null
            myChannels = false
            tab = 4
            onChannelsHandled()
        }
    }
    val accounts = remember(profileVersion, signedIn) { listOf(SalomAccount("self", store.text("name"), store.text("username"), store.text("phone"), is_active = signedIn)) }
    LaunchedEffect(profileVersion, signedIn) {
        if (signedIn) {
            try { directory.syncLocal(); directoryError = null }
            catch (exception: DirectoryException) {
                // Ошибки связи показывает «Соединение…», красный текст — только для настоящих ошибок.
                directoryError = exception.message.takeUnless { exception.isConnection }
                if (exception.status == 401 && store.text("account_verified") == "yes") { signedIn = false; activeChat = null }
            }
        }
    }
    LaunchedEffect(signedIn, directory) {
        if (signedIn) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    try { directory.heartbeat() } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { }
                    delay(20_000)
                }
            }
        }
    }
    LaunchedEffect(signedIn, directory) {
        if (signedIn) runCatching { directory.missedCalls() }.getOrNull()?.let { count ->
            if (count > 0) android.widget.Toast.makeText(context,
                if (count == 1) "Пропущенный звонок" else "Пропущенные звонки ($count)", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val openAccount: (SalomAccount) -> Unit = { account -> activeChat = if (account.id == "self") savedPerson else Person(account.id, account.name, account.name.take(1).uppercase(), AvatarDefault, "", account.username, account.avatarUrl) }
    LaunchedEffect(profileLink, signedIn, securingAccount, incomingCall, directory) {
        val request = profileLink ?: return@LaunchedEffect
        if (!signedIn || securingAccount || incomingCall != null) return@LaunchedEffect
        try {
            val ownProfile = request.username.equals(store.text("username"), ignoreCase = true)
            val callWasActive = CallSessionManager.hasActiveCall()
            val account = if (ownProfile || callWasActive) null else
                directory.search(request.username).firstOrNull { it.username.equals(request.username, ignoreCase = true) }
            if (callWasActive || CallSessionManager.hasActiveCall()) {
                android.widget.Toast.makeText(context, "Заверши звонок, чтобы открыть ссылку на профиль.",
                    android.widget.Toast.LENGTH_LONG).show()
            } else if (ownProfile) {
                tab = 3
                activeChat = null
            } else if (account != null) {
                tab = 0
                openAccount(account)
            } else {
                android.widget.Toast.makeText(context, "Профиль @${request.username} не найден.",
                    android.widget.Toast.LENGTH_LONG).show()
            }
        } catch (exception: DirectoryException) {
            android.widget.Toast.makeText(context, exception.message, android.widget.Toast.LENGTH_LONG).show()
        }
        onProfileLinkHandled(request)
    }
    val changeTheme: (Boolean) -> Unit = { appearance.onThemeMode(if (it) SalomThemeMode.DARK else SalomThemeMode.LIGHT) }
    val logout: () -> Unit = {
        appScope.launch { AuthClient(context, directory).logout(); activeChat = null; signedIn = false; securingAccount = false; tab = 0 }
    }
    SideEffect {
        store.prefs.edit().putString("active_peer_id", activeChat?.id?.takeUnless { it == "saved" }).apply()
        (context as? ComponentActivity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    SalomTheme(dark, font = SalomFonts.byId(fontId).family.takeUnless { fontId == "system" }, textScale = textScale) {
            val scheme = MaterialTheme.colorScheme
            // Окно группового звонка — поверх любого экрана, пока звонок развёрнут.
            com.mukimov.salom.groups.GroupCallScreen()
            Surface(Modifier.fillMaxSize(), color = scheme.background) {
            Box(Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding()) {
            if (!signedIn || securingAccount) {
                AuthScreen(context, directory, securingAccount, onSuccess = {
                    credentialVersion++; profileVersion++; directoryError = null; activeChat = null; signedIn = true; securingAccount = false
                }, onCancel = if (securingAccount) ({ securingAccount = false }) else null)
            } else if (activeChat != null) {
                BackHandler { activeChat = null }
                key(activeChat!!.id) {
                    Conversation(activeChat!!, store, directory, chatWallpaper, incomingCall, onCallIntentHandled, { value ->
                        if (dark) darkWallpaper = value else lightWallpaper = value
                        store.save(if (dark) "chat_wallpaper_dark" else "chat_wallpaper_light", value)
                    }) { activeChat = null }
                }
            } else if (activeGroup != null) {
                key(activeGroup!!.id) {
                    com.mukimov.salom.groups.GroupChatScreen(directory, activeGroup!!,
                        onOpenPerson = { person -> activeGroup = null; activeChat = person }) { activeGroup = null }
                }
            } else {
                val tabs = listOf(0 to "Чаты", 6 to "Shorts", 2 to "Настройки", 3 to "Профиль")
                Scaffold(containerColor = scheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0), bottomBar = {
                    SalomBottomBar(tabs, tab) { index ->
                        if (index == 4) myChannels = false
                        if (index == 2) {
                            if (tab != 2) settingsReturnTab = tab
                            settingsPage = SettingsPage.MENU
                        }
                        tab = index
                    }
                }) { padding ->
                    AnimatedContent(targetState = tab, transitionSpec = {
                        val from = tabs.indexOfFirst { it.first == initialState }
                        val to = tabs.indexOfFirst { it.first == targetState }
                        if (from < 0 || to < 0) fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                        else {
                            val direction = if (to > from) 1 else -1
                            (fadeIn(tween(210)) + slideInHorizontally(tween(230)) { direction * it / 12 })
                                .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(190)) { -direction * it / 16 })
                        }
                    }, modifier = Modifier.padding(padding).clipToBounds(), label = "navigation") { page ->
                        when (page) {
                            0 -> Column {
                                val updateStatus by updater.status.collectAsState()
                                if (updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.Ready) {
                                    TextButton(onClick = { settingsPage = SettingsPage.UPDATES; settingsReturnTab = 0; tab = 2 },
                                        modifier = Modifier.fillMaxWidth()) { Text("Доступно обновление Салома →") }
                                }
                                Box(Modifier.weight(1f)) { Chats(context, store, accounts, directory, openAccount, { activeChat = it }, { tab = 1 }, { tab = 3 }, onOpenGroup = { activeGroup = it }) }
                            }
                            1 -> Column {
                                BackHandler(enabled = tab == 1) { tab = 0 }
                                TextButton(onClick = { tab = 0 }) { Text("Назад") }
                                Box(Modifier.weight(1f)) { PhoneContacts(context, accounts, openAccount) }
                            }
                            // Каналы открываются из профиля («Мои каналы», «Все каналы») и по push; выход — в профиль.
                            4 -> key(myChannels) { ChannelScreen(directory, dark, myChannels, visible = tab == page) {
                                tab = 3
                                myChannels = false
                            } }
                            6 -> com.mukimov.salom.shorts.ShortsScreen(directory, onCreateChannel = { myChannels = true; tab = 4 })
                            2 -> Settings(updater, store, directory, profileVersion, dark, changeTheme,
                                lightWallpaper, darkWallpaper,
                                { lightWallpaper = it; store.save("chat_wallpaper_light", it) },
                                { darkWallpaper = it; store.save("chat_wallpaper_dark", it) },
                                settingsPage,
                                onPage = { settingsPage = it }, onExit = { tab = settingsReturnTab }, onProfile = { tab = 3 },
                                onVerify = { securingAccount = true },
                                active = tab == 2, appearance = appearance)
                            else -> Profile(store, profileVersion, directory, directoryError, dark, changeTheme,
                                onSettings = { settingsPage = SettingsPage.MENU; settingsReturnTab = 3; tab = 2 },
                                onLogout = logout, onVerify = { securingAccount = true },
                                onChanged = { directoryError = null; profileVersion++ },
                                onChannels = { myChannels = true; tab = 4 },
                                onAllChannels = { myChannels = false; tab = 4 })
                        }
                    }
                }
            }
        }
    }
    // История, открытая по ссылке https://mukimov.site/s/<id>.
    if (signedIn) com.mukimov.salom.stories.StoryLinks.pending?.let { storyId ->
        com.mukimov.salom.stories.StoryLinkViewer(directory, storyId) { com.mukimov.salom.stories.StoryLinks.pending = null }
    }
  }
}
