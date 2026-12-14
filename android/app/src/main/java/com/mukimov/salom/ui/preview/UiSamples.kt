package com.mukimov.salom.ui.preview

import com.mukimov.salom.Message
import com.mukimov.salom.Person
import com.mukimov.salom.chats.InboxChatRow
import com.mukimov.salom.channels.CategoryBadge
import com.mukimov.salom.channels.CategoryCover
import com.mukimov.salom.channels.ChannelCategoryRail
import com.mukimov.salom.profile.CircleIconButton
import com.mukimov.salom.profile.EditProfileScreen
import com.mukimov.salom.profile.InfoRow
import com.mukimov.salom.profile.LogoutButton
import com.mukimov.salom.profile.PillButton
import com.mukimov.salom.profile.ProfileAction
import com.mukimov.salom.profile.ProfileCover
import com.mukimov.salom.profile.ProfileDivider
import com.mukimov.salom.profile.ProfileThemePicker
import com.mukimov.salom.profile.SalomCard
import com.mukimov.salom.profile.ScreenTopBar
import com.mukimov.salom.settings.SettingsLinks
import com.mukimov.salom.settings.SettingsPage
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.unit.sp
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.conversation.ChatMessage
import com.mukimov.salom.conversation.ChatEmptyState
import com.mukimov.salom.conversation.ChatHeader
import com.mukimov.salom.conversation.ComposerActionButton
import com.mukimov.salom.conversation.ComposerField
import com.mukimov.salom.conversation.ComposerQuoteBar
import com.mukimov.salom.conversation.ErrorBanner
import com.mukimov.salom.conversation.MissedCallsBanner
import com.mukimov.salom.conversation.TypingBubble
import com.mukimov.salom.conversation.UploadBanner
import com.mukimov.salom.ui.components.Header
import com.mukimov.salom.ui.components.GroupAvatar
import com.mukimov.salom.ui.components.GroupGlyph
import com.mukimov.salom.ui.components.membersLabel
import com.mukimov.salom.ui.components.SalomBottomBar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme

/*
 * Образцы экранов на фейковых данных.
 * Используются в @Preview (Android Studio) и в скриншот-тестах
 * (UiScreenshotTest.kt → PNG в папке app/src/test/screenshots).
 * Меняешь стиль — смотри эти картинки.
 */

private val sampleMe = Person("me", "Мухаммад", "М", Color(0xFFD7D2F0), "")

private val samplePeople = listOf(
    Person("1", "Алия Каримова", "АК", Color(0xFFB9D7F0), ""),
    Person("2", "Тимур", "Т", Color(0xFFF0D3B9), ""),
    Person("3", "Команда SALOM", "КS", Color(0xFFC9E8C4), ""),
    Person("4", "Мама", "М", Color(0xFFE8C4DC), ""),
)

private val sampleMessages = listOf(
    Message("Салом! Как дела?", mine = false, time = "09:41", myReaction = "❤️"),
    Message("Привет! Всё отлично, работаю над новым дизайном 🙂", mine = true, time = "09:42", receipt = "read",
        myReaction = "🔥", peerReaction = "🔥"),
    Message("Покажешь скриншоты? Хочу посмотреть, как выглядит новый список чатов и пузыри сообщений.", mine = false, time = "09:43"),
    Message("Конечно, вот ссылка: https://mukimov.site", mine = true, time = "09:44", receipt = "delivered",
        replyToId = 3, replyAuthor = "Алия Каримова", replyPreview = "Покажешь скриншоты?"),
    Message("https://mukimov.site/s/0f8fad5b-d9cb-469f-a165-70867728950e\nКакой красивый вид!", mine = false, time = "09:45"),
    Message("Отправляю…", mine = true, time = "09:46", receipt = "sent", edited = true),
)

@Composable
internal fun SampleChatList(storiesOpen: Boolean = false) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Header("Чаты", "4 диалога") {
            // Свёрнутые истории: маленькая стопка аватарок в шапке.
            if (!storiesOpen) com.mukimov.salom.chats.StoriesPile(sampleMe, "me", com.mukimov.salom.data.StoryFeed.people) {}
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                GroupGlyph(MaterialTheme.colorScheme.onSurface, Modifier.size(26.dp))
            }
        }
        // Истории: я (есть история), Алия (новая — синее кольцо), Тимур (просмотрена — серое), Дилноза.
        androidx.compose.runtime.DisposableEffect(Unit) {
            val now = System.currentTimeMillis() / 1000.0
            fun person(id: String, name: String, viewed: Boolean) = com.mukimov.salom.data.StoryPerson(
                com.mukimov.salom.data.StoryOwner(id, name, "", ""),
                listOf(com.mukimov.salom.data.StoryItem("s$id", "photo", "image/jpeg", 3000, now - 600, now + 3600, viewed, false)),
                viewed)
            com.mukimov.salom.data.StoryFeed.preview(listOf(person("me", "Я", false), person("1", "Алия Каримова", false),
                person("5", "Дилноза", false), person("2", "Тимур", true)))
            onDispose { com.mukimov.salom.data.StoryFeed.preview(emptyList()) }
        }
        if (storiesOpen) com.mukimov.salom.chats.StoriesRow(sampleMe, "me",
            com.mukimov.salom.data.StoryFeed.people, onAdd = {}, onOpen = {})
        // Третья строка — группа: аватарка с двумя людьми и число участников.
        val previews = listOf("Покажешь скриншоты?", "Голосовое сообщение", membersLabel(5), "Позвони, когда сможешь")
        val times = listOf("09:43", "Вчера", "", "12.11")
        samplePeople.forEachIndexed { i, person ->
            InboxChatRow(person, previews[i], times[i], unread = listOf(2, 0, 0, 0)[i],
                leading = if (i == 2) ({ GroupAvatar() }) else null) {}
            if (i < samplePeople.lastIndex) HorizontalDivider(Modifier.padding(start = 70.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
        }
    }
}

@Composable
internal fun SampleConversation() {
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 8.dp, vertical = 6.dp)) {
        val bubbleWidth = maxWidth * .82f
        Column {
            sampleMessages.forEachIndexed { i, message ->
                val newer = sampleMessages.getOrNull(i + 1)
                ChatMessage(message, bubbleWidth, media = null, player = null,
                    grouped = newer != null && newer.mine == message.mine, peerName = "Алия Каримова")
            }
        }
    }
}

/** Просмотр истории: 9:16, три полоски (вторая идёт), аватарка, username и «12 мин». */
@Composable
internal fun SampleStory() {
    val now = 1_765_400_000.0
    val items = (1..3).map { com.mukimov.salom.data.StoryItem("s$it", "photo", "image/jpeg", 3000,
        now - 720, now + 3600, viewed = it < 2, liked = false) }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        com.mukimov.salom.stories.StoryFrame(com.mukimov.salom.data.StoryOwner("1", "Алия Каримова", "aliya", ""),
            items, 1, .45f, now, onClose = {}, modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f),
            bottom = {
                com.mukimov.salom.stories.StoryActions(own = false, liked = true, onSend = {}, onLike = {}, onShare = {},
                    onTyping = {}, modifier = Modifier.align(Alignment.BottomCenter))
            }) {
            Box(Modifier.fillMaxSize().background(SalomTheme.colors.accent.copy(alpha = .35f)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.mukimov.salom.R.drawable.login_cubes),
                    null, Modifier.size(240.dp))
            }
        }
    }
}

/** Своя история: снизу «глаз» с числом, свайп вверх — шторка «кто посмотрел». */
@Composable
internal fun SampleStoryViewers() {
    val now = System.currentTimeMillis() / 1000.0
    val items = listOf(com.mukimov.salom.data.StoryItem("own", "photo", "image/jpeg", 3000, now - 3000, now + 3600,
        viewed = true, liked = false, views = 4, likes = 2))
    fun view(id: String, name: String, user: String, ago: Int, liked: Boolean) =
        com.mukimov.salom.data.StoryView(id, name, user, "", now - ago, liked)
    val data = com.mukimov.salom.data.StoryViews(4, 2, listOf(
        view("a", "Алия Каримова", "aliya", 60, true), view("b", "Тимур Ахмедов", "timur", 420, true),
        view("c", "Дилноза", "dilnoza", 1500, false), view("d", "Рустам", "", 4000, false)))
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        com.mukimov.salom.stories.StoryFrame(com.mukimov.salom.data.StoryOwner("me", "Мухаммад", "mukimov", ""),
            items, 0, .6f, now, onClose = {}, modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f),
            bottom = {
                com.mukimov.salom.stories.StoryViewersSheet(null, "own", onClose = {},
                    Modifier.align(Alignment.BottomCenter), preview = data)
            }) {
            Box(Modifier.fillMaxSize().background(SalomTheme.colors.accent.copy(alpha = .35f)))
        }
    }
}

/** Экран звонка: входящий (incoming = true) или идёт разговор. Всегда тёмный. */
@Composable
internal fun SampleCall(incoming: Boolean) {
    val person = Person("p1", "Алия Каримова", "А", com.mukimov.salom.AvatarDefault, "", "aliya")
    SalomTheme(dark = true) {
        com.mukimov.salom.calls.CallContent(person, if (incoming) "Входящий аудиозвонок" else "Аудиозвонок",
            if (incoming) null else "02:14", null, showVideo = false, muted = true, speaker = false, camera = false,
            actions = com.mukimov.salom.calls.CallScreenActions(minimize = if (incoming) null else ({}), end = {},
                answer = if (incoming) ({}) else null, answerVideo = if (incoming) ({}) else null,
                mic = {}, speaker = {}, camera = null, switchCamera = null))
    }
}

/** Экран входа: кубики, «Салом», Google, почта, карточки и подпись. */
@Composable
internal fun SampleAuth() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 28.dp, vertical = 46.dp)) {
        com.mukimov.salom.auth.AuthWelcome(binding = false, busy = false, onGoogle = {}, onEmail = {})
    }
}

/** Меню реакций: крупные смайлики в карточке, выбранный — в синем кольце. */
@Composable
internal fun SampleReactionPicker() {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
        Box(Modifier.width(288.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 6.dp)) {
            com.mukimov.salom.conversation.ReactionPickerRow("❤️") {}
        }
    }
}

@Composable
internal fun SampleConversationChrome() {
    val bubble = MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        ChatHeader(samplePeople[0], saved = false, busy = false, peerOnline = true,
            onBack = {}, onOpenProfile = {}, onCall = {}, onWallpapers = {}, onClear = {})
        ErrorBanner("Файл слишком большой для отправки", "Повторить") {}
        UploadBanner(.42f) {}
        MissedCallsBanner(visible = true, count = 2, background = bubble) {}
        Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) { TypingBubble(bubble) }
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { ChatEmptyState(saved = false) }
    }
}

/** Поле ввода: пустое (кнопка микрофона), с ответом и текстом (кнопка отправки). */
@Composable
internal fun SampleComposer() {
    val bubble = MaterialTheme.colorScheme.surface
    @Composable fun line(draft: String, action: String) = Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        ComposerField(draft, {}, "Сообщение", enabled = true, focused = false, onFocusChanged = {},
            recording = false, blockInput = false, onSend = {}, attachEnabled = true, onAttach = {},
            modifier = Modifier.weight(1f))
        ComposerActionButton(action, waiting = false, gesture = Modifier, onSend = {})
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 8.dp)) {
        line("", "mic")
        line("", "video")
        Spacer(Modifier.height(16.dp))
        ComposerQuoteBar("Ответ Алия Каримова", "Покажешь скриншоты?", bubble) {}
        line("Конечно, сейчас пришлю", "send")
    }
}

/** «Мой профиль» по образцу владельца: тема фоном, круглые кнопки, пилюли, карточки, «Выйти». */
@Composable
internal fun SampleProfile(theme: Int = 1) {
    val dark = SalomTheme.isDark
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(palette.background)) {
        Box(Modifier.fillMaxWidth().height(236.dp)) {
            ProfileCover(theme, dark, Modifier.fillMaxWidth().height(170.dp))
            Box(Modifier.fillMaxWidth().height(170.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to palette.background.copy(alpha = .15f), 1f to palette.background)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Мой профиль", Modifier.weight(1f), style = SalomTheme.type.title)
                CircleIconButton("menu", "Меню") {}
                CircleIconButton("settings", "Настройки") {}
            }
            Box(Modifier.align(Alignment.BottomCenter).size(124.dp).clip(CircleShape).background(palette.background)
                .padding(4.dp), contentAlignment = Alignment.Center) { Avatar(samplePeople[0], 116) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(samplePeople[0].name, Modifier.padding(top = 12.dp), style = SalomTheme.type.title.copy(fontSize = 24.sp))
            Text("@aliya · в Саломе с 12 марта 2026", Modifier.padding(top = 4.dp), style = SalomTheme.type.bodySmall,
                color = palette.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Изменить", Modifier.weight(1.1f), icon = "edit", filled = true) {}
                PillButton("Поделиться", Modifier.weight(1.2f), icon = "qr") {}
                PillButton("Тема", Modifier.weight(.9f), icon = "palette") {}
            }
            Spacer(Modifier.height(16.dp))
            SalomCard { InfoRow("О себе", "Дизайнер, люблю горы ⛰"); ProfileDivider(); InfoRow("Email", "aliya@example.com")
                ProfileDivider(); com.mukimov.salom.profile.EmailPrivacyToggle(true, enabled = true, failed = false) {} }
            Spacer(Modifier.height(12.dp))
            SalomCard {
                ProfileAction("Тёмная тема", "moon", checked = dark, minHeight = 54, onClick = {}) {
                    Switch(dark, onCheckedChange = null, colors = SwitchDefaults.colors(
                        checkedTrackColor = SalomTheme.colors.accent, checkedThumbColor = SalomTheme.colors.onAccent))
                }
                ProfileDivider(); ProfileAction("Мои каналы", "channels", minHeight = 54, onClick = {})
                ProfileDivider(); ProfileAction("Настройки", "settings", minHeight = 54, onClick = {})
            }
            Spacer(Modifier.height(20.dp))
            LogoutButton {}
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Выбор темы профиля (три превью). */
@Composable
internal fun SampleProfileThemePicker(theme: Int = 1) {
    Box(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)) {
        ProfileThemePicker(theme, SalomTheme.isDark) {}
    }
}

@Composable
internal fun SampleEditProfile() = EditProfileScreen("Алия Каримова", "aliya", "Дизайнер, люблю горы",
    "aliya@example.com", "", "", avatarBusy = false, onPhoto = {}, onBack = {}) { _, _, _ -> }

@Composable
internal fun SampleSettingsMenu() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTopBar("Настройки") {}
        SettingsLinks(SettingsPage.ACCOUNT, SettingsPage.PRIVACY, SettingsPage.NOTIFICATIONS, onPage = {})
        SettingsLinks(SettingsPage.UPDATES, SettingsPage.ABOUT, updateAvailable = true, onPage = {})
    }
}

/** Каталог каналов: лента категорий, обложка канала и строки списка. */
@Composable
internal fun SampleChannelCatalog() {
    val accent = SalomTheme.colors.accent
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp)) {
        ChannelCategoryRail("music", accent, {}) {}
        Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(20.dp))) {
            CategoryCover("games", Modifier.matchParentSize())
            Text("Игровой клуб", Modifier.align(Alignment.BottomStart).padding(14.dp),
                style = SalomTheme.type.title, color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        listOf("news" to "Новости дня", "movies" to "Киноман", "other" to "Разное").forEach { (cat, title) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryBadge(cat, 44)
                Text(title, style = SalomTheme.type.subtitle)
            }
        }
    }
}

/** «Соединение…»: над списком чатов и в шапке переписки вместо красного текста. */
@Composable
internal fun SampleConnecting() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(bottom = 12.dp)) {
        Header("Чаты", connecting = true)
        Spacer(Modifier.height(12.dp))
        ChatHeader(samplePeople[0], saved = false, busy = false, peerOnline = true, connecting = true,
            onBack = {}, onOpenProfile = {}, onCall = {}, onWallpapers = {}, onClear = {})
    }
}

/** Профиль друга: обложка, статус, кнопки «Написать / Звонок / Видео» и карточка с данными. */
@Composable
internal fun SamplePeerProfile() {
    Box(Modifier.fillMaxWidth().height(760.dp)) {
        com.mukimov.salom.profile.PeerProfileContent(samplePeople[0].copy(username = "aliya"),
            about = "Дизайнер из Ташкента. Люблю горы и хороший кофе.", since = "12 марта 2025", online = true,
            onBack = {}, onMessage = {}, onCall = {}, onShare = {}, onPhoto = null,
            email = "aliya@example.com",
            channel = { Box(Modifier.padding(top = 12.dp)) {
                com.mukimov.salom.channels.MainChannelCard("Горы и кофе", 342, "") {}
            } })
    }
}

/** «Поделиться профилем»: спокойная карточка с QR и три действия. */
@Composable
internal fun SampleShareProfile() {
    val url = "https://mukimov.site/aliya"
    val qr = androidx.compose.runtime.remember { com.mukimov.salom.profile.ProfileQr.bitmap(url) }
    Box(Modifier.fillMaxWidth().height(760.dp)) {
        com.mukimov.salom.profile.ShareProfileContent("Алия Каримова", "aliya", url, qr, {}, {}, {}, {})
    }
}

/** Канал: шапка с баннером и фото, публикации с лайком, комментариями, «поделиться» и «скачать». */
@Composable
internal fun SampleChannel() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        com.mukimov.salom.channels.ChannelHeader("Новости SALOM",
            "Обновления приложения, советы и ответы на частые вопросы.", 1284, "", "",
            isOwner = false, subscribed = true, notifyOn = true, busy = false,
            onSubscribe = {}, onNotify = {}, onWrite = {}, onShare = {}, onAvatar = {}, onBanner = {}, isMain = true)
        com.mukimov.salom.channels.ChannelPostCard("Вышла версия 0.20.12: новый экран «Поделиться профилем» и аккуратные каналы.",
            1_765_370_000.0, liked = true, likes = 48, comments = 12, views = 1530,
            attachment = null, onLike = {}, onComments = {}, onShare = {}, onDownload = null)
        com.mukimov.salom.channels.ChannelPostCard("Инструкция по переносу чатов на новый телефон — в файле.",
            1_765_280_000.0, liked = false, likes = 7, comments = 0, views = 640,
            attachment = null, onLike = {}, onComments = {}, onShare = {}, onDownload = {})
        com.mukimov.salom.channels.ChannelCommentRow("Алия Каримова", "Спасибо, всё работает!", 1_765_371_000.0)
    }
}

@Composable
internal fun SampleBottomBar() {
    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
        SalomBottomBar(listOf(0 to "Чаты", 6 to "Shorts", 2 to "Настройки", 3 to "Профиль"), tab = 0) {}
    }
}

/** Нижнее меню с разными выбранными вкладками: короткая и самая длинная подпись. */
@Composable
internal fun SampleBottomBars() {
    val tabs = listOf(0 to "Чаты", 6 to "Shorts", 2 to "Настройки", 3 to "Профиль")
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = 8.dp)) {
        listOf(0, 6, 2, 3).forEach { SalomBottomBar(tabs, tab = it) {} }
    }
}

@Composable
internal fun SampleStoriesOpen() = SampleChatList(storiesOpen = true)

@Composable
internal fun SampleMainScreen() {
    Column(Modifier.background(MaterialTheme.colorScheme.background)) {
        SampleChatList()
        Spacer(Modifier.height(12.dp))
        SampleBottomBar()
    }
}

/** Тема + фон как в MainActivity (Surface задаёт цвет текста по умолчанию). */
@Composable
internal fun SamplePage(dark: Boolean, content: @Composable () -> Unit) = SalomTheme(dark) {
    Surface(color = MaterialTheme.colorScheme.background) { content() }
}

@Preview(name = "Чаты — светлая", widthDp = 360)
@Composable private fun ChatListLightPreview() = SamplePage(false) { SampleMainScreen() }

@Preview(name = "Чаты — тёмная", widthDp = 360)
@Composable private fun ChatListDarkPreview() = SamplePage(true) { SampleMainScreen() }

@Preview(name = "Переписка — светлая", widthDp = 360)
@Composable private fun ConversationLightPreview() = SamplePage(false) { SampleConversation() }

@Preview(name = "Шапка и плашки", widthDp = 360)
@Composable private fun ConversationChromePreview() = SamplePage(false) { SampleConversationChrome() }

@Preview(name = "Поле ввода", widthDp = 360)
@Composable private fun ComposerPreview() = SamplePage(false) { SampleComposer() }

@Preview(name = "Темы профиля", widthDp = 360)
@Composable private fun ProfileThemesPreview() = SamplePage(true) { SampleProfile() }

@Preview(name = "Каталог каналов", widthDp = 360)
@Composable private fun ChannelCatalogPreview() = SamplePage(false) { SampleChannelCatalog() }

@Preview(name = "Переписка — тёмная", widthDp = 360)
@Composable private fun ConversationDarkPreview() = SamplePage(true) { SampleConversation() }

/** «Оформление»: тема, размер текста, шрифты, обои. */
@Composable
internal fun SampleAppearance() {
    androidx.compose.foundation.layout.Column {
        com.mukimov.salom.settings.AppearanceSettings(
            com.mukimov.salom.settings.AppearanceChoice("system", {}, "serif", {}, 0, {}),
            "mountains", "mountains", {}, {})
    }
}

/** Галерея вложений: «Камера», фото (2 отмечены) и видео. */
@Composable
internal fun SampleAttachGallery() {
    val items = (1..11).map { index ->
        com.mukimov.salom.conversation.GalleryItem(android.net.Uri.parse("content://sample/$index"), index % 4 == 0, index * 37_000L)
    }
    com.mukimov.salom.conversation.GalleryGrid(items, listOf(items[1].uri, items[0].uri), {}, {}, {},
        androidx.compose.ui.Modifier.padding(com.mukimov.salom.ui.theme.SalomSpace.md))
}

/** Вкладка «Файлы» без доступа: объяснение и кнопки. */
@Composable
internal fun SampleAttachFilesAccess() {
    com.mukimov.salom.conversation.FileBrowser(false, {}, {}, {},
        androidx.compose.ui.Modifier.padding(com.mukimov.salom.ui.theme.SalomSpace.md))
}

/** Переписка группы: серии сообщений с аватаром и именем автора, ответ, реакции, «изменено». */
@Composable
internal fun SampleGroupChat() {
    val now = 1_765_000_000.0
    fun message(id: Long, sender: String, name: String, text: String, mine: Boolean = false, reply: Long? = null,
        reactions: Map<String, Int> = emptyMap(), edited: Boolean = false) = com.mukimov.salom.data.GroupMessage(
        id, "g1", sender, name, text, now + id * 60, mine, reactions, null, reply,
        replyText = if (reply != null) "Кто возьмёт билеты на пятницу?" else null,
        replySenderName = if (reply != null) "Алия" else null, edited = edited)
    val rows = listOf(
        message(1, "a", "Алия", "Всем салом! 👋"),
        message(2, "a", "Алия", "Кто возьмёт билеты на пятницу?"),
        message(3, "b", "Тимур", "Я могу, скинь время", reply = 2, reactions = mapOf("👍" to 2)),
        message(4, "me", "Я", "Сеанс в 19:30, я уже в кинотеатре", mine = true, edited = true),
        message(5, "c", "Дилноза", "Супер, буду!", reactions = mapOf("❤️" to 1)),
    )
    val actions = com.mukimov.salom.groups.GroupBubbleActions({}, {}, {}, null, {}, null, {}, {})
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(com.mukimov.salom.ui.theme.SalomSpace.sm)) {
        rows.forEachIndexed { index, item ->
            com.mukimov.salom.groups.GroupBubble(item, rows.getOrNull(index - 1)?.senderId != item.senderId,
                rows.getOrNull(index + 1)?.senderId != item.senderId, null, null, actions)
        }
    }
}

/** Участники группы: владелец, админ, обычный участник в сети. */
@Composable
internal fun SampleGroupMembers() {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(com.mukimov.salom.ui.theme.SalomSpace.lg)) {
        listOf(com.mukimov.salom.data.GroupMember("a", "Алия Каримова", "aliya", "", "owner", true),
            com.mukimov.salom.data.GroupMember("b", "Тимур", "timur", "", "admin", false),
            com.mukimov.salom.data.GroupMember("c", "Дилноза", "dilnoza", "", "member", true)).forEachIndexed { index, member ->
            com.mukimov.salom.groups.MemberRow(member, isMe = index == 0, canManage = index == 2, canPromote = index > 0,
                onOpen = {}, onToggleAdmin = {}, onRemove = {})
        }
    }
}

/** Групповой звонок: четыре участника, один без звука, один подключается. */
@Composable
internal fun SampleGroupCall() {
    val people = listOf(
        com.mukimov.salom.data.GroupCallMember("me", "Мариям", "maryam", "", false),
        com.mukimov.salom.data.GroupCallMember("a", "Алия", "aliya", "", false),
        com.mukimov.salom.data.GroupCallMember("t", "Тимур", "timur", "", true),
        com.mukimov.salom.data.GroupCallMember("d", "Дилноза", "dilnoza", "", false),
    )
    com.mukimov.salom.groups.GroupCallContent("Семья", people, "me", setOf("a", "t"), muted = false, speaker = true,
        seconds = 754, onMinimize = {}, onMute = {}, onSpeaker = {}, onLeave = {})
}

/** Профиль: «Мой канал» со счётчиками и карточка «Свой канал» без канала. */
@Composable
internal fun SampleOwnChannel() {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp)) {
        com.mukimov.salom.channels.OwnChannelCard("Горы и кофе", "", 342, 28, 12) {}
    }
}

@Composable
internal fun SampleShorts() {
    Box(Modifier.fillMaxWidth().height(600.dp).background(MaterialTheme.colorScheme.background)) {
        com.mukimov.salom.shorts.ShortsPlaceholder(published = false, onAdd = {})
    }
}

private val sampleShort = com.mukimov.salom.data.ShortItem(
    "00000000-0000-0000-0000-000000000001",
    "Закат в горах Фанских. Снимали с вершины, ветер был сильный, но вид того стоил #travel #горы #таджикистан",
    listOf("travel", "горы"), 42_000, 720, 1280, false, 1_797_000_000.0, 12_480, 1_234, 48, liked = true, viewed = false,
    channel = com.mukimov.salom.data.ShortChannel("c1", "Путешествия по Таджикистану", "owner", subscribed = false, avatarUrl = ""))

/** Кадр ленты Shorts: кнопки справа, канал и описание внизу (вместо видео — тёмный фон). */
@Composable
internal fun SampleShortsFeed() {
    Box(Modifier.fillMaxWidth().height(640.dp).background(androidx.compose.ui.graphics.Color.DarkGray)) {
        com.mukimov.salom.shorts.ShortOverlay(sampleShort, mine = false, paused = true, {}, {}, {}, {}, {})
    }
}

/** Меню ⋮ и комментарии к Shorts. */
@Composable
internal fun SampleShortMenu() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        com.mukimov.salom.shorts.ShortMenuContent(sampleShort, mine = true, {}, {}, {}, {})
        com.mukimov.salom.shorts.ShortCommentRow(com.mukimov.salom.data.ShortComment("k1", "Очень красиво! Где это?",
            1_797_000_100.0, edited = false, author = "Dil Ar", avatarUrl = "", mine = false), canDelete = true) {}
        com.mukimov.salom.shorts.ShortCommentRow(com.mukimov.salom.data.ShortComment("k2", "Искандеркуль, летом",
            1_797_000_200.0, edited = true, author = "Maryam", avatarUrl = "", mine = true), canDelete = true) {}
    }
}

@Composable
internal fun SampleShortReport() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        com.mukimov.salom.shorts.ShortMenuContent(sampleShort, mine = false, {}, {}, {}, {})
        com.mukimov.salom.shorts.ShortReportContent {}
    }
}

/** Выбор источника Shorts и нижняя часть редактора во время сжатия. */
@Composable
internal fun SampleShortComposer() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
            com.mukimov.salom.shorts.ShortSourceList({}, {})
        }
        com.mukimov.salom.shorts.ShortComposerPanel("Закат в горах #travel #горы", {}, range = "1:10 – 3:10", start = .4f,
            onStart = {}, stage = com.mukimov.salom.shorts.ShortStage.Compressing(.45f), error = null, ready = true, onPublish = {})
    }
}

@Composable
internal fun SampleSmartSearch() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        com.mukimov.salom.chats.SmartKindChips(com.mukimov.salom.chats.SmartKind.CHANNELS) {}
        Box(Modifier.height(220.dp)) {
            com.mukimov.salom.chats.SmartChannelList(listOf(
                com.mukimov.salom.data.ChannelHit("c1", "Путешествия по Таджикистану", 12400, ""),
                com.mukimov.salom.data.ChannelHit("c2", "Горы и тропы", 318, ""),
                com.mukimov.salom.data.ChannelHit("c3", "Кухня Памира", 1, "")), loading = false, error = null) {}
        }
        com.mukimov.salom.chats.SmartKindChips(com.mukimov.salom.chats.SmartKind.SHORTS) {}
        Box(Modifier.height(360.dp)) {
            com.mukimov.salom.chats.SmartShortGrid(listOf(sampleShort, sampleShort.copy(id = "s2", views = 87),
                sampleShort.copy(id = "s3", views = 1_250_000)), loading = false, error = null, onOpen = {}) {}
        }
    }
}
