package com.mukimov.salom.ui.preview

import com.mukimov.salom.Message
import com.mukimov.salom.Person
import com.mukimov.salom.chats.InboxChatRow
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
import com.mukimov.salom.ui.components.SalomBottomBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

private val samplePeople = listOf(
    Person("1", "Алия Каримова", "АК", Color(0xFFB9D7F0), ""),
    Person("2", "Тимур", "Т", Color(0xFFF0D3B9), ""),
    Person("3", "Команда SALOM", "КS", Color(0xFFC9E8C4), ""),
    Person("4", "Мама", "М", Color(0xFFE8C4DC), ""),
)

private val sampleMessages = listOf(
    Message("Салом! Как дела?", mine = false, time = "09:41"),
    Message("Привет! Всё отлично, работаю над новым дизайном 🙂", mine = true, time = "09:42", receipt = "read"),
    Message("Покажешь скриншоты? Хочу посмотреть, как выглядит новый список чатов и пузыри сообщений.", mine = false, time = "09:43"),
    Message("Конечно, вот ссылка: https://mukimov.site", mine = true, time = "09:44", receipt = "delivered",
        replyToId = 3, replyAuthor = "Алия Каримова", replyPreview = "Покажешь скриншоты?"),
    Message("👍", mine = false, time = "09:45"),
    Message("Отправляю…", mine = true, time = "09:46", receipt = "sent", edited = true),
)

@Composable
internal fun SampleChatList() {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Header("Чаты", "4 диалога")
        val previews = listOf("Покажешь скриншоты?", "Голосовое сообщение", "Фото", "Позвони, когда сможешь")
        val times = listOf("09:43", "Вчера", "Пн", "12.11")
        samplePeople.forEachIndexed { i, person ->
            InboxChatRow(person, previews[i], times[i], unread = listOf(2, 0, 128, 0)[i]) {}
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

@Composable
internal fun SampleConversationChrome() {
    val bubble = MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        ChatHeader(samplePeople[0], saved = false, busy = false, peerOnline = true,
            onBack = {}, onOpenProfile = {}, onCall = {}, onWallpapers = {}, onClear = {})
        ErrorBanner("Нет соединения с сервером", "Повторить") {}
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
        Spacer(Modifier.height(16.dp))
        ComposerQuoteBar("Ответ Алия Каримова", "Покажешь скриншоты?", bubble) {}
        line("Конечно, сейчас пришлю", "send")
    }
}

@Composable
internal fun SampleBottomBar() {
    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
        SalomBottomBar(listOf(0 to "Чаты", 4 to "Каналы", 2 to "Настройки", 3 to "Профиль"), tab = 0) {}
    }
}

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

@Preview(name = "Переписка — тёмная", widthDp = 360)
@Composable private fun ConversationDarkPreview() = SamplePage(true) { SampleConversation() }
