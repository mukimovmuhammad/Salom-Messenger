package com.mukimov.salom.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.profile.SalomCard
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Ответ сервера про главный канал: сам канал (или null), число публикаций и подписок (подписки — только свои). */
internal class MainChannelInfo(val channel: JSONObject?, val posts: Int, val subscriptions: Int?)

/** Главный канал аккаунта (один на аккаунт); null — ещё не загрузили или сервер недоступен. */
@Composable
internal fun rememberMainChannelInfo(directory: DirectoryClient, profileId: String, refresh: Int = 0): MainChannelInfo? {
    var info by remember(profileId) { mutableStateOf<MainChannelInfo?>(null) }
    LaunchedEffect(profileId, refresh) {
        if (profileId.isBlank()) return@LaunchedEffect
        info = try {
            withContext(Dispatchers.IO) { directory.request("profiles/$profileId/main-channel", null, "GET") }.let {
                MainChannelInfo(it.optJSONObject("channel"), it.optInt("posts"),
                    if (it.isNull("subscriptions") || !it.has("subscriptions")) null else it.optInt("subscriptions"))
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { info }
    }
    return info
}

@Composable
internal fun rememberMainChannel(directory: DirectoryClient, profileId: String, refresh: Int = 0): JSONObject? =
    rememberMainChannelInfo(directory, profileId, refresh)?.channel

/** Карточка «Главный канал» для профиля: фото, название и подписчики. */
@Composable
internal fun MainChannelCard(title: String, subscribers: Int, avatarUrl: String, onClick: () -> Unit) {
    SalomCard {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
            ChannelAvatar(avatarUrl, title, 48)
            Column(Modifier.weight(1f)) {
                Text("Главный канал", style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(title, style = SalomTheme.type.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subscribersLabel(subscribers), style = SalomTheme.type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ChannelIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(18.dp))
        }
    }
}

/** Канал на весь экран поверх профиля; «Назад» закрывает его. */
@Composable
internal fun ChannelDialog(directory: DirectoryClient, channelId: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)) {
            ChannelScreen(directory, SalomTheme.isDark, initiallyMine = false, visible = true,
                initialChannel = channelId, onExit = onClose)
        }
    }
}

/** Блок профиля: карточка главного канала и открытие канала. */
@Composable
internal fun MainChannelSection(directory: DirectoryClient, profileId: String, refresh: Int = 0,
    modifier: Modifier = Modifier) {
    val channel = rememberMainChannel(directory, profileId, refresh) ?: return
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        MainChannelCard(channel.optString("title"), channel.optInt("subscribers"),
            channel.optString("avatar_url").takeUnless { it == "null" }.orEmpty()) { open = true }
    }
    if (open) ChannelDialog(directory, channel.getString("id")) { open = false }
}

/** Цифра и подпись под ней: «342 / подписчика». */
@Composable
private fun ChannelStat(value: Int, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = SalomTheme.type.subtitle)
        Text(label, style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Строка счётчиков канала в профиле: подписчики, публикации, подписки. */
@Composable
internal fun ChannelStats(subscribers: Int?, posts: Int?, subscriptions: Int?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.md, vertical = SalomSpace.md)) {
        subscribers?.let { ChannelStat(it, plural(it, "подписчик", "подписчика", "подписчиков"), Modifier.weight(1f)) }
        posts?.let { ChannelStat(it, plural(it, "публикация", "публикации", "публикаций"), Modifier.weight(1f)) }
        subscriptions?.let { ChannelStat(it, plural(it, "подписка", "подписки", "подписок"), Modifier.weight(1f)) }
    }
}

internal fun plural(count: Int, one: String, few: String, many: String): String {
    val last = count % 10
    return when { count % 100 in 11..14 -> many; last == 1 -> one; last in 2..4 -> few; else -> many }
}

/**
 * Свой профиль: главный канал со счётчиками (подписчики, публикации, подписки)
 * или, если канала нет, приглашение создать его. Ниже — «Мои каналы» и «Все каналы» живут в карточке действий профиля.
 */
@Composable
internal fun OwnChannelSection(directory: DirectoryClient, onCreate: () -> Unit, modifier: Modifier = Modifier) {
    val info = rememberMainChannelInfo(directory, directory.ownId) ?: return
    var open by remember { mutableStateOf(false) }
    val channel = info.channel
    Box(modifier) {
        if (channel != null) OwnChannelCard(channel.optString("title"),
            channel.optString("avatar_url").takeUnless { it == "null" }.orEmpty(),
            channel.optInt("subscribers"), info.posts, info.subscriptions) { open = true }
        else SalomCard {
            run {
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onCreate)
                    .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Свой канал", style = SalomTheme.type.subtitle)
                        Text("Создайте канал, чтобы публиковать посты и Shorts", style = SalomTheme.type.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ChannelIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(18.dp))
                }
                info.subscriptions?.let { ChannelStats(null, null, it) }
            }
        }
    }
    if (open && channel != null) ChannelDialog(directory, channel.getString("id")) { open = false }
}

/** Карточка «Мой канал»: фото, название и три счётчика. */
@Composable
internal fun OwnChannelCard(title: String, avatarUrl: String, subscribers: Int, posts: Int, subscriptions: Int?, onClick: () -> Unit) {
    SalomCard {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(start = SalomSpace.lg, end = SalomSpace.lg, top = SalomSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
            ChannelAvatar(avatarUrl, title, 48)
            Column(Modifier.weight(1f)) {
                Text("Мой канал", style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(title, style = SalomTheme.type.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ChannelIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(18.dp))
        }
        ChannelStats(subscribers, posts, subscriptions)
    }
}
