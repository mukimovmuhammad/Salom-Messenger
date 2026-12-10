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

/** Главный канал аккаунта (один на аккаунт); null — канала нет или сервер недоступен. */
@Composable
internal fun rememberMainChannel(directory: DirectoryClient, profileId: String, refresh: Int = 0): JSONObject? {
    var channel by remember(profileId) { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(profileId, refresh) {
        if (profileId.isBlank()) return@LaunchedEffect
        channel = try {
            withContext(Dispatchers.IO) { directory.request("profiles/$profileId/main-channel", null, "GET") }
                .optJSONObject("channel")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { channel }
    }
    return channel
}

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
