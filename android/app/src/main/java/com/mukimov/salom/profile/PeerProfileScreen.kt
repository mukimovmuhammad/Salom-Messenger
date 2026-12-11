package com.mukimov.salom.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mukimov.salom.Person
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/** Обложка друга: одна из трёх тем, выбирается по id, чтобы у каждого друга она была постоянной. */
internal fun peerCoverTheme(id: String): Int = Math.floorMod(id.hashCode(), ProfileThemeCount) + 1

/**
 * Профиль друга в том же стиле, что и свой: обложка, большая аватарка, имя, статус,
 * кнопки «Написать», «Звонок», «Видео» и карточка с «О себе», username и датой «в Саломе с».
 * Экран без загрузки данных — его можно показать в образцах и на скриншотах.
 */
@Composable
internal fun PeerProfileContent(
    profile: Person, about: String, since: String?, online: Boolean,
    onBack: () -> Unit, onMessage: () -> Unit, onCall: ((video: Boolean) -> Unit)?,
    onShare: (() -> Unit)?, onPhoto: (() -> Unit)?, channel: (@Composable () -> Unit)? = null, email: String = "",
) {
    val palette = MaterialTheme.colorScheme
    val dark = SalomTheme.isDark
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(palette.background).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(236.dp)) {
            ProfileCover(peerCoverTheme(profile.id), dark, Modifier.fillMaxWidth().height(170.dp))
            Box(Modifier.fillMaxWidth().height(170.dp).background(Brush.verticalGradient(
                0f to palette.background.copy(alpha = .15f), 1f to palette.background)))
            Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                CircleIconButton("back", "Назад", onClick = onBack)
                Text("Профиль", Modifier.weight(1f), style = SalomTheme.type.subtitle, textAlign = TextAlign.Center)
                if (onShare != null) Box {
                    CircleIconButton("menu", "Меню профиля") { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Поделиться профилем") },
                            onClick = { menu = false; onShare() })
                    }
                } else Spacer(Modifier.size(42.dp))
            }
            Box(Modifier.align(Alignment.BottomCenter).size(124.dp).clip(CircleShape)
                .background(palette.background).padding(4.dp).clip(CircleShape)
                .clickable(enabled = onPhoto != null, role = Role.Button, onClick = { onPhoto?.invoke() })
                .semantics { if (onPhoto != null) contentDescription = "Посмотреть фото профиля" },
                contentAlignment = Alignment.Center) {
                Avatar(profile, 116)
            }
        }
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .padding(horizontal = SalomSpace.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(profile.name, Modifier.padding(top = SalomSpace.md), style = SalomTheme.type.title,
                textAlign = TextAlign.Center)
            Text(if (online) "в сети" else "не в сети", Modifier.padding(top = SalomSpace.xs),
                style = SalomTheme.type.bodySmall, textAlign = TextAlign.Center,
                color = if (online) SalomTheme.colors.accent else palette.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = SalomSpace.lg), horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                PillButton("Написать", Modifier.weight(1.15f), icon = "chat", filled = true, onClick = onMessage)
                if (onCall != null) {
                    PillButton("Звонок", Modifier.weight(1f), icon = "phone") { onCall(false) }
                    PillButton("Видео", Modifier.weight(1f), icon = "video") { onCall(true) }
                }
            }
            val username = profile.username.trimStart('@').takeIf(String::isNotBlank)
            if (about.isNotBlank() || username != null || email.isNotBlank() || since != null) {
                Spacer(Modifier.height(SalomSpace.lg))
                SalomCard {
                    var first = true
                    if (about.isNotBlank()) { AboutRow(about); first = false }
                    if (username != null) { if (!first) ProfileDivider(); InfoRow("Имя пользователя", "@$username"); first = false }
                    if (email.isNotBlank()) { if (!first) ProfileDivider(); InfoRow("Email", email); first = false }
                    if (since != null) { if (!first) ProfileDivider(); InfoRow("В Саломе с", since) }
                }
            }
            channel?.invoke()
            Spacer(Modifier.height(SalomSpace.xl))
        }
    }
}

/** «О себе» — подпись сверху, текст ниже: длинный текст читается лучше, чем справа в строку. */
@Composable
private fun AboutRow(about: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        Text("О себе", style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(about, style = SalomTheme.type.body, color = MaterialTheme.colorScheme.onSurface)
    }
}
