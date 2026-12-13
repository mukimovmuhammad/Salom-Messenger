package com.mukimov.salom.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.channels.ChannelAvatar
import com.mukimov.salom.data.ShortItem
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/** Текст поверх видео: белый с мягкой тенью, чтобы читался на любом кадре. */
private fun TextStyle.onVideo() = copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = .6f), blurRadius = 6f))

/** 1234 → «1,2 тыс.», 2500000 → «2,5 млн». */
internal fun compactCount(value: Int): String {
    fun one(number: Float) = "%.1f".format(java.util.Locale.US, number).removeSuffix(".0").replace('.', ',')
    return when {
        value >= 1_000_000 -> one(value / 1_000_000f) + " млн"
        value >= 10_000 -> "${value / 1000} тыс."
        value >= 1_000 -> one(value / 1000f) + " тыс."
        else -> value.toString()
    }
}

/**
 * Всё, что поверх видео: справа лайк, комментарии, «поделиться» и ⋮; внизу канал, «Подписаться»
 * и описание в 2 строки (нажатие раскрывает полностью). Без состояния — для скриншотов.
 */
@Composable
internal fun ShortOverlay(item: ShortItem, mine: Boolean, paused: Boolean, onLike: () -> Unit, onComments: () -> Unit,
                          onShare: () -> Unit, onMenu: () -> Unit, onSubscribe: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        if (paused) Box(Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = .4f)),
            contentAlignment = Alignment.Center) { SalomSvgIcon("play", Color.White, Modifier.size(34.dp)) }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = SalomSpace.lg, end = SalomSpace.sm,
            bottom = SalomSpace.lg), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelAvatar(item.channel.avatarUrl, item.channel.title, 36)
                    Spacer(Modifier.width(SalomSpace.sm))
                    Text(item.channel.title, style = SalomTheme.type.subtitle.onVideo(), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!mine && !item.channel.subscribed) {
                        Spacer(Modifier.width(SalomSpace.sm))
                        Text("Подписаться", style = SalomTheme.type.bodySmall, color = Color.Black,
                            modifier = Modifier.clip(RoundedCornerShape(SalomRadius.lg)).background(Color.White)
                                .clickable(role = Role.Button, onClick = onSubscribe)
                                .padding(horizontal = SalomSpace.md, vertical = SalomSpace.xs))
                    }
                }
                if (item.description.isNotBlank()) {
                    val style = SalomTheme.type.body.onVideo()
                    val click = Modifier.clickable(role = Role.Button, onClickLabel = if (expanded) "Свернуть" else "Описание полностью") {
                        expanded = !expanded
                    }
                    if (expanded) Text(item.description, style = style,
                        modifier = click.heightIn(max = 260.dp).verticalScroll(rememberScrollState()))
                    else Text(item.description, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = click)
                }
            }
            Spacer(Modifier.width(SalomSpace.sm))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
                ShortAction(if (item.liked) "heart-filled" else "heart", compactCount(item.likes),
                    if (item.liked) SalomTheme.colors.danger else Color.White, if (item.liked) "Убрать лайк" else "Нравится", onLike)
                ShortAction("comment", compactCount(item.comments), Color.White, "Комментарии", onComments)
                ShortAction("share", null, Color.White, "Поделиться", onShare)
                ShortAction("more", null, Color.White, "Ещё", onMenu)
            }
        }
    }
}

@Composable
private fun ShortAction(icon: String, count: String?, tint: Color, label: String, onClick: () -> Unit) {
    Column(Modifier.widthIn(min = 52.dp).clip(RoundedCornerShape(SalomRadius.md))
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(vertical = SalomSpace.xs),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .28f)), contentAlignment = Alignment.Center) {
            SalomSvgIcon(icon, tint, Modifier.size(26.dp))
        }
        if (count != null) Text(count, style = SalomTheme.type.bodySmall.onVideo(), modifier = Modifier.padding(top = 2.dp))
    }
}
