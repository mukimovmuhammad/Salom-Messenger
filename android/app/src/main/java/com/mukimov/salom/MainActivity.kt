package com.mukimov.salom

import android.content.Context
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.launch

internal val SalomAccent = Color(0xFFE0E0E0)

internal val Ink = Color(0xFF242424)
private val Soft = Color(0xFFF2F2F2)
internal data class Person(val id: String, val name: String, val initials: String, val color: Color, val preview: String, val username: String = "", val avatarUrl: String = "")
internal data class Message(val text: String, val mine: Boolean, val time: String = "", val remoteId: Long = 0, val attachment: Attachment? = null, val receipt: String = "sent", val replyToId: Long? = null, val replyAuthor: String? = null, val replyPreview: String? = null, val edited: Boolean = false, val locationId: String? = null, val clientId: String? = null, val myReaction: String? = null, val peerReaction: String? = null, val peerId: String? = null, val savedAt: Long = 0)
internal data class IncomingCallIntent(val callId: String, val peerId: String, val peerName: String, val action: String? = null, val video: Boolean = false)
private val savedPerson = Person("saved", "Избранное", "★", SalomAccent, "Сообщения и заметки для себя")

class MainActivity : ComponentActivity() {
    internal companion object {
        @Volatile var visible = false
            private set
    }
    private val updater by lazy { androidx.lifecycle.ViewModelProvider(this)[AppUpdater::class.java] }
    private var notificationPeer by mutableStateOf<String?>(null)
    private var incomingCall by mutableStateOf<IncomingCallIntent?>(null)
    private var profileLink by mutableStateOf<ProfileLinkRequest?>(null)
    private var openChannels by mutableStateOf(false)
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationPeer = intent.getStringExtra("peer_id")
        incomingCall = readCallIntent(intent)
        openChannels = intent.getBooleanExtra("open_channels", false)
        val linkedUsername = if (savedInstanceState == null) readProfileLink(intent)
            else savedInstanceState.getString("pending_profile_username")
        profileLink = linkedUsername?.let(::ProfileLinkRequest)
        enableEdgeToEdge()
        PushNotifications.createChannel(this)
        setContent {
            SalomApp(this, updater, notificationPeer, incomingCall, profileLink, openChannels,
                onNotificationHandled = { notificationPeer = null },
                onCallIntentHandled = { incomingCall = null },
                onProfileLinkHandled = { request -> if (profileLink === request) profileLink = null },
                onChannelsHandled = { openChannels = false })
        }
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readProfileLink(intent)?.let {
            profileLink = ProfileLinkRequest(it)
            return
        }
        notificationPeer = intent.getStringExtra("peer_id")
        incomingCall = readCallIntent(intent)
        openChannels = intent.getBooleanExtra("open_channels", false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pending_profile_username", profileLink?.username)
    }

    private fun readProfileLink(intent: android.content.Intent) =
        intent.dataString?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let(ProfileLinks::username)

    private fun readCallIntent(intent: android.content.Intent) = intent.getStringExtra("incoming_call_id")?.let { callId ->
        val peerId = intent.getStringExtra("incoming_call_peer") ?: return@let null
        IncomingCallIntent(callId, peerId, intent.getStringExtra("incoming_call_name") ?: "Входящий звонок", intent.getStringExtra("incoming_call_action"), intent.getBooleanExtra("incoming_call_video", false))
    }
    override fun onStart() {
        super.onStart()
        visible = true
    }
    override fun onResume() {
        super.onResume()
        PushNotifications.sync(this)
        updater.onResume()
    }
    override fun onStop() {
        visible = false
        super.onStop()
    }
}

internal class Store(context: Context) {
    val prefs = context.getSharedPreferences("salom_local", Context.MODE_PRIVATE)
    private val identity = context.getSharedPreferences("salom_directory", Context.MODE_PRIVATE)
    init {
        val owner = identity.getString("device_id", "").orEmpty()
        if (owner.isNotEmpty() && !prefs.getBoolean("notes_scoped", false)) {
            val legacy = prefs.getString("messages_saved", null)
            prefs.edit().apply { if (legacy != null) putString("messages_saved_$owner", legacy); remove("messages_saved"); putBoolean("notes_scoped", true) }.commit()
        }
    }
    fun text(key: String, fallback: String = "") = prefs.getString(key, fallback) ?: fallback
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun messages(id: String): List<Message> {
        val raw = text("messages_${id}_${identity.getString("device_id", "")}")
        if (raw.isEmpty()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { val item = array.getJSONObject(it); Message(item.getString("text"), item.getBoolean("mine"), item.optString("time", ""), attachment = item.optJSONObject("attachment")?.let { Attachment.from(it) }, savedAt = item.optLong("savedAt")) }.filter { it.mine }
        }.getOrDefault(emptyList())
    }
    fun clearMessages(id: String) {
        check(prefs.edit().remove("messages_${id}_${identity.getString("device_id", "")}").commit()) { "Не удалось очистить сообщения" }
    }
    fun saveMessages(id: String, messages: List<Message>) {
        val array = JSONArray()
        messages.forEach { array.put(JSONObject().put("text", it.text).put("mine", it.mine).put("time", it.time).put("savedAt", it.savedAt).apply { it.attachment?.let { attachment -> put("attachment", attachment.json()) } }) }
        save("messages_${id}_${identity.getString("device_id", "")}", array.toString())
    }
}

private class ProfileLinkRequest(val username: String)

@Composable
private fun SalomApp(context: Context, updater: AppUpdater, notificationPeer: String?, incomingCall: IncomingCallIntent?,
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
    var dark by remember { mutableStateOf(store.text("dark", "yes") == "yes") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (tab == 5) tab = 0 }
    var myChannels by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.MENU) }
    var settingsReturnTab by rememberSaveable { mutableIntStateOf(0) }
    var activeChat by remember { mutableStateOf<Person?>(null) }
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
                activeChat = Person(account.id, account.name, account.name.take(1).uppercase(), SalomAccent, "", account.username, account.avatarUrl)
            } catch (exception: DirectoryException) {
                android.widget.Toast.makeText(context, exception.message, android.widget.Toast.LENGTH_LONG).show()
            }
            onNotificationHandled()
        }
    }
    LaunchedEffect(incomingCall, signedIn) {
        incomingCall?.let { call ->
            if (activeChat?.id != call.peerId) {
                activeChat = Person(call.peerId, call.peerName, call.peerName.take(1).uppercase(), SalomAccent, "Звонок", avatarUrl = "")
            }
        }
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
                directoryError = exception.message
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
    val openAccount: (SalomAccount) -> Unit = { account -> activeChat = if (account.id == "self") savedPerson else Person(account.id, account.name, account.name.take(1).uppercase(), SalomAccent, "", account.username, account.avatarUrl) }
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
    val changeTheme: (Boolean) -> Unit = { dark = it; store.save("dark", if (it) "yes" else "no") }
    val logout: () -> Unit = {
        appScope.launch { AuthClient(context, directory).logout(); activeChat = null; signedIn = false; securingAccount = false; tab = 0 }
    }
    val scheme = if (dark) darkColorScheme(
        primary = SalomAccent, onPrimary = Color(0xFF191919), primaryContainer = Color(0xFF3D3D3D),
        onPrimaryContainer = Color(0xFFF5F5F5), background = Color(0xFF151515),
        surface = Color(0xFF222222), surfaceVariant = Color(0xFF333333), onSurface = Color(0xFFF2F2F2),
        onSurfaceVariant = Color(0xFFC1C1C1),
        secondary = Color(0xFFD0D0D0), onSecondary = Color(0xFF252525),
        secondaryContainer = Color(0xFF363636), onSecondaryContainer = Color(0xFFF2F2F2),
        tertiary = Color(0xFFC0C0C0), onTertiary = Color(0xFF242424),
        tertiaryContainer = Color(0xFF393939), onTertiaryContainer = Color(0xFFF0F0F0),
        inversePrimary = Color(0xFF393939), inverseSurface = Color(0xFFE7E7E7),
        inverseOnSurface = Color(0xFF262626), surfaceTint = SalomAccent,
        surfaceDim = Color(0xFF151515), surfaceBright = Color(0xFF393939),
        surfaceContainerLowest = Color(0xFF101010), surfaceContainerLow = Color(0xFF1D1D1D),
        surfaceContainer = Color(0xFF242424), surfaceContainerHigh = Color(0xFF2C2C2C),
        surfaceContainerHighest = Color(0xFF343434),
        outline = Color(0xFF737373), outlineVariant = Color(0xFF404040)
    ) else lightColorScheme(
        primary = Color(0xFF343434), onPrimary = Color.White, primaryContainer = Color(0xFFE3E3E3),
        onPrimaryContainer = Ink, background = Soft, surface = Color(0xFFFCFCFC),
        surfaceVariant = Color(0xFFEAEAEA), onSurface = Ink, onSurfaceVariant = Color(0xFF555555),
        secondary = Color(0xFF505050), onSecondary = Color.White,
        secondaryContainer = Color(0xFFE3E3E3), onSecondaryContainer = Ink,
        tertiary = Color(0xFF595959), onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE6E6E6), onTertiaryContainer = Ink,
        inversePrimary = SalomAccent, inverseSurface = Color(0xFF282828),
        inverseOnSurface = Color(0xFFF4F4F4), surfaceTint = Color(0xFF343434),
        surfaceDim = Color(0xFFDADADA), surfaceBright = Color(0xFFFCFCFC),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5),
        surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFEAEAEA),
        surfaceContainerHighest = Color(0xFFE3E3E3),
        outline = Color(0xFF747474), outlineVariant = Color(0xFFD1D1D1)
    )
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
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
    MaterialTheme(colorScheme = scheme, shapes = shapes, typography = Typography()) {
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
            } else {
                val tabs = listOf(0 to "Чаты", 4 to "Каналы", 2 to "Настройки", 3 to "Профиль")
                Scaffold(containerColor = scheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0), bottomBar = {
                    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                        val shell = RoundedCornerShape(28.dp)
                        BoxWithConstraints(Modifier.widthIn(max = 460.dp).padding(horizontal = 10.dp, vertical = 5.dp)
                            .fillMaxWidth().shadow(6.dp, shell).frostedPanel(shell)) {
                            val slot = maxWidth / tabs.size
                            val selected = tabs.indexOfFirst { it.first == tab || tab == 1 && it.first == 0 }
                            val indicatorWidth = (slot - 8.dp).coerceAtLeast(0.dp)
                            val indicatorOffset by animateDpAsState(
                                slot * selected.coerceAtLeast(0) + (slot - indicatorWidth) / 2,
                                animationSpec = androidx.compose.animation.core.spring(dampingRatio = .82f, stiffness = 420f),
                                label = "tabIndicatorPosition")
                            val indicatorColor by animateColorAsState(
                                if (selected >= 0) scheme.primary.copy(alpha = .22f) else Color.Transparent,
                                animationSpec = tween(180), label = "tabIndicatorColor")
                            Box(Modifier.align(Alignment.CenterStart).offset(x = indicatorOffset).size(indicatorWidth, 54.dp)
                                .background(indicatorColor, RoundedCornerShape(22.dp)))
                            Row(Modifier.fillMaxWidth().selectableGroup()) {
                                tabs.forEach { (index, title) ->
                                    val interaction = remember { MutableInteractionSource() }
                                    val pressed by interaction.collectIsPressedAsState()
                                    val touchScale by animateFloatAsState(if (pressed) .86f else 1f, tween(150), label = "tabTouch")
                                    val isSelected = tab == index || (tab == 1 && index == 0)
                                    val selectedScale by animateFloatAsState(if (isSelected) 1.1f else 1f, tween(200), label = "tabSelectedScale")
                                    Column(Modifier.weight(1f).heightIn(min = 64.dp)
                                        .selectable(selected = isSelected, role = Role.Tab, interactionSource = interaction,
                                            indication = LocalIndication.current, onClick = {
                                            if (index == 4) myChannels = false
                                            if (index == 2) {
                                                if (tab != 2) settingsReturnTab = tab
                                                settingsPage = SettingsPage.MENU
                                            }
                                            tab = index
                                        }).padding(horizontal = 2.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center) {
                                        val tint by animateColorAsState(
                                            if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                                            animationSpec = tween(180), label = "tabTint")
                                        Box(Modifier.height(29.dp), contentAlignment = Alignment.Center) {
                                            NavIcon(if (index == 0) 5 else index, tint,
                                                Modifier.size(25.dp).graphicsLayer { scaleX = touchScale * selectedScale; scaleY = touchScale * selectedScale })
                                        }
                                        Text(title, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint)
                                    }
                                }
                            }
                        }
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
                                Box(Modifier.weight(1f)) { Chats(context, store, accounts, directory, openAccount, { activeChat = it }, { tab = 1 }, { tab = 3 }) }
                            }
                            1 -> Column {
                                BackHandler(enabled = tab == 1) { tab = 0 }
                                TextButton(onClick = { tab = 0 }) { Text("Назад") }
                                Box(Modifier.weight(1f)) { PhoneContacts(context, accounts, openAccount) }
                            }
                            4 -> ChannelScreen(directory, dark, myChannels, visible = tab == page) {
                                tab = if (myChannels) 3 else 0
                                myChannels = false
                            }
                            2 -> Settings(updater, store, directory, profileVersion, dark, changeTheme,
                                lightWallpaper, darkWallpaper,
                                { lightWallpaper = it; store.save("chat_wallpaper_light", it) },
                                { darkWallpaper = it; store.save("chat_wallpaper_dark", it) },
                                settingsPage,
                                onPage = { settingsPage = it }, onExit = { tab = settingsReturnTab }, onProfile = { tab = 3 },
                                onVerify = { securingAccount = true },
                                active = tab == 2)
                            else -> Profile(store, profileVersion, directory, directoryError, dark, changeTheme,
                                onSettings = { settingsPage = SettingsPage.MENU; settingsReturnTab = 3; tab = 2 },
                                onLogout = logout, onVerify = { securingAccount = true },
                                onChanged = { directoryError = null; profileVersion++ },
                                onChannels = { myChannels = true; tab = 4 })
                        }
                    }
                }
            }
        }
    }
  }
}

@Composable
private fun Header(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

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

internal fun chatListTime(seconds: Long, nowSeconds: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
    if (seconds !in 1L..253_402_300_799L) return ""
    val calendar = java.util.GregorianCalendar(zone).apply { timeInMillis = nowSeconds * 1_000 }
    val year = calendar.get(java.util.Calendar.YEAR)
    val day = calendar.get(java.util.Calendar.DAY_OF_YEAR)
    calendar.timeInMillis = seconds * 1_000
    val today = calendar.get(java.util.Calendar.YEAR) == year && calendar.get(java.util.Calendar.DAY_OF_YEAR) == day
    return java.text.SimpleDateFormat(if (today) "HH:mm" else "dd.MM.yyyy", java.util.Locale.ROOT)
        .apply { timeZone = zone }.format(calendar.time)
}

@Composable
private fun Chats(context: Context, store: Store, accounts: List<SalomAccount>, directory: DirectoryClient, onOpenAccount: (SalomAccount) -> Unit, onOpen: (Person) -> Unit, onNew: () -> Unit, onProfile: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var activeGroup by remember { mutableStateOf<GroupSummary?>(null) }
    var creatingGroup by remember { mutableStateOf(false) }
    var remoteChats by remember { mutableStateOf<List<ConversationPreview>>(emptyList()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var nowSeconds by remember { mutableLongStateOf(System.currentTimeMillis() / 1_000) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                nowSeconds = System.currentTimeMillis() / 1_000
                delay(15_000)
            }
        }
    }
    var inboxError by remember { mutableStateOf<String?>(null) }
    val localCache = remember(context, directory.ownId) { LocalChatCache(context, directory.ownId) }
    LaunchedEffect(directory, localCache) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            remoteChats = localCache.conversations()
            while (isActive) {
                try {
                    val latest = directory.conversations()
                    if (latest != remoteChats) {
                        remoteChats = latest
                        localCache.replaceConversations(latest)
                    }
                    inboxError = null
                }
                catch (exception: CancellationException) { throw exception }
                catch (exception: DirectoryException) { inboxError = exception.message }
                delay(3000)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (activeGroup != null) {
            GroupChatScreen(directory, activeGroup!!) { activeGroup = null }
            return@Box
        }
        Column {
            Header("Чаты") {
                val name = store.text("name", "С").ifBlank { "С" }
                Box(Modifier.size(48.dp).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Открыть профиль", onClick = onProfile),
                    contentAlignment = Alignment.Center) {
                    Avatar(Person("inbox-profile", name, name.take(1).uppercase(), SalomAccent, "",
                        avatarUrl = store.text("avatar_url")), size = 34)
                }
            }
            CompactSearch(search, { search = it }, "Имя, username или номер")
            Spacer(Modifier.height(6.dp))
            if (search.isEmpty()) GroupsBar(directory, { creatingGroup = true }, { activeGroup = it })
            val lastSaved = remember { store.messages("saved").lastOrNull() }
            if (search.isNotBlank()) {
                var searchKind by remember { mutableStateOf("people") }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(searchKind == "people", { searchKind = "people" }, label = { Text("Люди") })
                    FilterChip(searchKind == "messages", { searchKind = "messages" }, label = { Text("Сообщения") })
                }
                if (searchKind == "people") SmartPeopleResults(context, search, accounts, directory, onOpenAccount, onProfile)
                else MessageSearchResults(directory, search, onOpenAccount)
            } else LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
                inboxError?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) } }
                item(key = "saved", contentType = "chat") {
                    val preview = lastSaved?.let { it.text.ifBlank { it.attachment?.name.orEmpty() } } ?: savedPerson.preview
                    InboxChatRow(savedPerson, preview, chatListTime(lastSaved?.savedAt ?: 0, nowSeconds),
                        onClick = { onOpen(savedPerson) })
                }
                items(remoteChats, key = { it.account.id }, contentType = { "chat" }) { conversation ->
                    val account = conversation.account
                    val person = Person(account.id, account.name, account.name.take(1).uppercase(), SalomAccent,
                        "", account.username, account.avatarUrl)
                    InboxChatRow(person, conversation.lastText, chatListTime(conversation.lastMessageAt, nowSeconds),
                        conversation.unreadCount, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                        onClick = { onOpenAccount(account) })
                }
                if (search.isEmpty() && remoteChats.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(60.dp).clip(RoundedCornerShape(20.dp)).background(SalomAccent.copy(alpha = .18f)), contentAlignment = Alignment.Center) { NavIcon(0, MaterialTheme.colorScheme.onSurface, Modifier.size(27.dp)) }
                        Spacer(Modifier.height(16.dp))
                        Text("Начни с «Салом»", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        Text("Открой «Контакты», чтобы начать переписку", fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
                    }
                }
            }
        }
        FloatingActionButton(onClick = onNew, containerColor = SalomAccent, contentColor = Ink, shape = RoundedCornerShape(16.dp), modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).size(48.dp)
            .semantics { contentDescription = "Контакты" }) { NavIcon(1, Ink) }
    }
    if (creatingGroup) GroupCreateDialog(directory, { created -> creatingGroup = false; activeGroup = created }, { creatingGroup = false })
}

@Composable
private fun InboxChatRow(
    person: Person, preview: String, timestamp: String, unread: Int = 0,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 66.dp).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(person, size = 46)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(person.name, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preview, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (timestamp.isNotEmpty() || unread > 0) {
            Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (timestamp.isNotEmpty()) Text(timestamp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp, maxLines = 1, softWrap = false)
                if (unread > 0) Box(Modifier.clip(CircleShape).background(SalomAccent)
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center) {
                    Text(if (unread > 99) "99+" else unread.toString(), color = Ink, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun MessageSearchResults(directory: DirectoryClient, query: String, onOpen: (SalomAccount) -> Unit) {
    var results by remember(query) { mutableStateOf<List<Message>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) {
        results = runCatching { directory.searchMessages(query) }.getOrNull() ?: emptyList()
    }
    val list = results
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(26.dp), color = SalomAccent, strokeWidth = 2.dp)
        }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 90.dp)) {
        items(list, key = { it.remoteId }) { message ->
            val peerId = message.peerId
            var name by remember(peerId) { mutableStateOf<String?>(null) }
            LaunchedEffect(peerId) {
                if (peerId != null) name = runCatching { directory.peer(peerId).name }.getOrNull()
            }
            Row(Modifier.fillMaxWidth().clickable {
                val id = peerId
                if (id != null) scope.launch { runCatching { directory.peer(id) }.getOrNull()?.let(onOpen) }
            }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name ?: "Собеседник", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(message.text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(message.time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
        }
    }
}

@Composable
private fun Profile(store: Store, version: Int, directory: DirectoryClient, syncError: String?, dark: Boolean,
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
                Avatar(Person("me", name, name.trim().take(1).uppercase().ifEmpty { "С" }, SalomAccent, "", avatarUrl = avatarUrl), 102)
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
                        Switch(dark, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = SalomAccent, checkedThumbColor = Ink))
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
private fun ProfileAction(
    title: String,
    icon: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    checked: Boolean? = null,
    minHeight: Int = 58,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val action = if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() })
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight.dp).then(action).padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileIcon(icon, color)
        Text(title, Modifier.weight(1f), color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
        if (trailing != null) trailing()
        else ProfileIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileDivider() = HorizontalDivider(
    Modifier.padding(horizontal = 16.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f)
)

@Composable
private fun ProfileIcon(icon: String, color: Color) {
    if (icon == "person" || icon == "settings") {
        NavIcon(if (icon == "person") 3 else 2, color)
        return
    }
    if (icon == "channels") {
        NavIcon(4, color)
        return
    }
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24
        val stroke = Stroke(1.75f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val shape = Path().apply {
            fun point(x: Float, y: Float) = lineTo(x * u, y * u)
            fun start(x: Float, y: Float) = moveTo(x * u, y * u)
            when (icon) {
                "moon" -> {
                    start(20.5f, 15f)
                    cubicTo(14f * u, 17.5f * u, 6.5f * u, 10f * u, 9f * u, 3.5f * u)
                    cubicTo(1f * u, 6f * u, 1f * u, 16f * u, 7f * u, 20f * u)
                    cubicTo(12f * u, 23f * u, 18f * u, 20f * u, 20.5f * u, 15f * u)
                    close()
                }
                "exit" -> {
                    start(10f, 4f); point(4f, 4f); point(4f, 20f); point(10f, 20f)
                    start(9f, 12f); point(21f, 12f)
                    start(16f, 7f); point(21f, 12f); point(16f, 17f)
                }
                "back" -> { start(15f, 5f); point(8f, 12f); point(15f, 19f) }
                "update" -> {
                    start(12f, 3f); point(12f, 15f)
                    start(7f, 10f); point(12f, 15f); point(17f, 10f)
                    start(4f, 16f); point(4f, 20f); point(20f, 20f); point(20f, 16f)
                }
                "bell" -> {
                    start(4f, 18f); point(6f, 15f); point(6f, 10f)
                    cubicTo(6f * u, 2.5f * u, 18f * u, 2.5f * u, 18f * u, 10f * u)
                    point(18f, 15f); point(20f, 18f); close()
                    start(10f, 21f); point(14f, 21f)
                }
                "info" -> {
                    addOval(androidx.compose.ui.geometry.Rect(3f * u, 3f * u, 21f * u, 21f * u))
                    start(12f, 11f); point(12f, 16f)
                    start(12f, 8f); point(12.1f, 8f)
                }
                "photo" -> {
                    start(4f, 5f); point(20f, 5f); point(20f, 19f); point(4f, 19f); close()
                    start(4f, 16f); point(9f, 11f); point(13f, 15f); point(16f, 12f); point(20f, 16f)
                }
                "privacy" -> {
                    start(5f, 10f); point(19f, 10f); point(19f, 21f); point(5f, 21f); close()
                    start(8f, 10f); point(8f, 7f)
                    cubicTo(8f * u, 2f * u, 16f * u, 2f * u, 16f * u, 7f * u)
                    point(16f, 10f)
                    start(12f, 15f); point(12f, 17f)
                }
                "storage" -> {
                    start(4f, 6f); point(10f, 6f); point(12f, 9f); point(20f, 9f)
                    point(20f, 19f); point(4f, 19f); close()
                }
                "devices" -> {
                    start(3f, 4f); point(21f, 4f); point(21f, 16f); point(3f, 16f); close()
                    start(12f, 16f); point(12f, 20f)
                    start(8f, 20f); point(16f, 20f)
                }
                "linked" -> {
                    start(10f, 8f); point(14f, 4f)
                    cubicTo(18f * u, 0f, 24f * u, 6f * u, 20f * u, 10f * u)
                    point(16f, 14f)
                    start(8f, 10f); point(4f, 14f)
                    cubicTo(0f, 18f * u, 6f * u, 24f * u, 10f * u, 20f * u)
                    point(14f, 16f)
                    start(9f, 15f); point(15f, 9f)
                }
                else -> { start(9f, 7f); point(14f, 12f); point(9f, 17f) }
            }
        }
        drawPath(shape, color, style = stroke)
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

private enum class SettingsPage(val title: String, val icon: String = "") {
    MENU("Настройки"), ACCOUNT("Аккаунт", "person"), PRIVACY("Конфиденциальность", "privacy"),
    NOTIFICATIONS("Уведомления", "bell"), STORAGE("Данные и память", "storage"),
    APPEARANCE("Оформление", "moon"), DEVICES("Устройства", "devices"),
    LINKED("Связанные аккаунты", "linked"), UPDATES("Обновить приложение", "update"),
    ABOUT("О приложении", "info")
}

@Composable
private fun Settings(
    updater: AppUpdater, store: Store, directory: DirectoryClient, profileVersion: Int, dark: Boolean, onDark: (Boolean) -> Unit,
    lightWallpaper: String, darkWallpaper: String,
    onLightWallpaperChange: (String) -> Unit, onDarkWallpaperChange: (String) -> Unit,
    page: SettingsPage, onPage: (SettingsPage) -> Unit, onExit: () -> Unit, onProfile: () -> Unit,
    onVerify: () -> Unit, active: Boolean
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
        Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp)) {
            Text(page.title, Modifier.align(Alignment.Center).padding(horizontal = 60.dp),
                textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = goBack, modifier = Modifier.align(Alignment.CenterStart)
                .semantics { contentDescription = "Назад" }) {
                Box(Modifier.size(38.dp).frostedPanel(RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) {
                    ProfileIcon("back", colors.onSurface)
                }
            }
        }
        key(page) {
            val scroll = if (page == SettingsPage.MENU) menuScroll else rememberScrollState()
            Column(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (page) {
                    SettingsPage.MENU -> {
                        val person = remember(profileVersion) {
                            val name = store.text("name").ifBlank { "Мой профиль" }
                            Person("settings-profile", name, name.take(1).uppercase(), SalomAccent, "",
                                username = store.text("username").trim().trimStart('@'), avatarUrl = store.text("avatar_url"))
                        }
                        Row(Modifier.fillMaxWidth().frostedPanel(RoundedCornerShape(20.dp))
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
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().frostedPanel(RoundedCornerShape(18.dp)).padding(vertical = 3.dp),
        content = content)
}

@Composable
private fun SettingsLinks(vararg pages: SettingsPage, updateAvailable: Boolean = false, onPage: (SettingsPage) -> Unit) {
    SettingsGroup {
        pages.forEachIndexed { index, page ->
            if (index > 0) ProfileDivider()
            ProfileAction(page.title, page.icon, minHeight = 49, onClick = { onPage(page) },
                trailing = if (page == SettingsPage.UPDATES && updateAvailable) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Доступно", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            ProfileIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else null)
        }
    }
}

@Composable
private fun SettingsSwitch(title: String, icon: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ProfileAction(title, icon, checked = checked, minHeight = 50, onClick = { onCheckedChange(!checked) }, trailing = {
        Switch(checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = SalomAccent, checkedThumbColor = Ink))
    })
}

@Composable
private fun RowScope.ThemePreviewCard(title: String, darkTheme: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val bg = if (darkTheme) Color(0xFF151515) else Color(0xFFF2F2F2)
    val fg = if (darkTheme) Color(0xFFF2F2F2) else Ink
    Column(
        Modifier.weight(1f).clip(shape).background(bg).clickable(onClick = onClick)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).frostedPanel(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("Aa", color = fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text("$title ${if (selected) "✓" else ""}", color = if (selected) colors.primary else fg,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WallpaperChoice(id: String, name: String, darkTheme: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(11.dp)
    Column(Modifier.width(92.dp).clip(shape).clickable(onClick = onClick).padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(80.dp).clip(shape).salomWallpaper(id, darkTheme)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier))
        Text(if (selected) "$name ✓" else name, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
            textAlign = TextAlign.Center, color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun NavIcon(index: Int, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = Stroke(width = w * .075f)
        when (index) {
            0 -> { drawRoundRect(color, Offset(w*.12f,h*.14f), Size(w*.76f,h*.57f), CornerRadius(w*.18f), style = stroke); drawPath(Path().apply { moveTo(w*.25f,h*.69f); lineTo(w*.23f,h*.88f); lineTo(w*.48f,h*.72f) }, color, style = stroke) }
            1 -> { drawCircle(color,w*.16f,Offset(w*.37f,h*.3f),style=stroke); drawArc(color,180f,180f,false,Offset(w*.08f,h*.52f),Size(w*.6f,h*.6f),style=stroke); drawCircle(color,w*.12f,Offset(w*.77f,h*.36f),style=stroke); drawLine(color,Offset(w*.77f,h*.62f),Offset(w*.91f,h*.83f),w*.075f) }
            2 -> { drawCircle(color,w*.29f,center,style=stroke); drawCircle(color,w*.09f,center,style=stroke); for (i in 0..7) { val a = i * Math.PI / 4; drawLine(color,Offset(w*.5f+(kotlin.math.cos(a)*w*.32f).toFloat(),h*.5f+(kotlin.math.sin(a)*h*.32f).toFloat()),Offset(w*.5f+(kotlin.math.cos(a)*w*.43f).toFloat(),h*.5f+(kotlin.math.sin(a)*h*.43f).toFloat()),w*.09f) } }
            5 -> drawPath(Path().apply {
                moveTo(w * .12f, h * .46f); lineTo(w * .5f, h * .13f); lineTo(w * .88f, h * .46f)
                lineTo(w * .8f, h * .46f); lineTo(w * .8f, h * .86f); lineTo(w * .58f, h * .86f)
                lineTo(w * .58f, h * .62f); lineTo(w * .42f, h * .62f); lineTo(w * .42f, h * .86f)
                lineTo(w * .2f, h * .86f); lineTo(w * .2f, h * .46f); close()
            }, color)
            4 -> { drawPath(Path().apply { moveTo(w*.13f,h*.43f); lineTo(w*.88f,h*.17f); lineTo(w*.74f,h*.84f); lineTo(w*.49f,h*.64f); lineTo(w*.34f,h*.78f); lineTo(w*.3f,h*.55f); close() }, color, style = stroke); drawLine(color,Offset(w*.3f,h*.55f),Offset(w*.88f,h*.17f),w*.075f) }
            else -> { drawCircle(color,w*.18f,Offset(w*.5f,h*.3f),style=stroke); drawArc(color,180f,180f,false,Offset(w*.16f,h*.57f),Size(w*.68f,h*.55f),style=stroke) }
        }
    }
}
