package com.mukimov.salom.stories

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mukimov.salom.channels.ChannelIcon
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/** Отправить ссылку на историю через меню «Поделиться» Android. */
internal fun shareStory(context: Context, storyId: String, ownerName: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "История $ownerName в SALOM: ${StoryLinks.url(storyId)}")
    context.startActivity(Intent.createChooser(send, "Поделиться историей").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Низ экрана истории. Чужая история: поле «Ответить…» (ответ уходит автору в личку), лайк и «Поделиться».
 * Своя: только «Поделиться». Пока поле в фокусе, история на паузе.
 */
@Composable
internal fun StoryActions(
    own: Boolean, liked: Boolean, onSend: (String) -> Unit, onLike: () -> Unit, onShare: () -> Unit,
    onTyping: (Boolean) -> Unit, modifier: Modifier = Modifier, views: Int = 0, onViews: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    var text by remember { mutableStateOf("") }
    Row(modifier.fillMaxWidth().padding(horizontal = SalomSpace.md, vertical = SalomSpace.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        if (!own) {
            Box(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(50))
                .border(1.dp, Color.White.copy(alpha = .55f), RoundedCornerShape(50))
                .padding(horizontal = SalomSpace.lg), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text("Ответить…", style = SalomTheme.type.body, color = Color.White.copy(alpha = .7f))
                BasicTextField(text, { text = it.take(1000) }, Modifier.fillMaxWidth().onFocusChanged { onTyping(it.isFocused) },
                    textStyle = SalomTheme.type.body.copy(color = Color.White), cursorBrush = SolidColor(Color.White),
                    maxLines = 4, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) { onSend(text); text = "" } }))
            }
            if (text.isNotBlank()) RoundAction("Отправить ответ", { onSend(text); text = "" }) {
                SalomSvgIcon("send", Color.White, Modifier.size(24.dp))
            } else LikeAction(liked, onLike)
        } else {
            // Своя история: «глаз» с числом просмотров открывает список (то же, что свайп вверх).
            Row(Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Кто посмотрел", onClick = onViews)
                .padding(horizontal = SalomSpace.md, vertical = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                ChannelIcon("eye", Color.White, Modifier.size(22.dp))
                Text("$views", Modifier.padding(start = SalomSpace.xs), style = SalomTheme.type.subtitle, color = Color.White)
            }
            Spacer(Modifier.weight(1f))
            RoundAction("Удалить историю", onDelete) { ChannelIcon("trash", Color.White, Modifier.size(24.dp)) }
        }
        RoundAction("Поделиться ссылкой", onShare) { ChannelIcon("share", Color.White, Modifier.size(24.dp)) }
    }
}

@Composable
private fun RoundAction(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { icon() }
}

/** Сердце: красное, когда лайк стоит; при нажатии — «пружинка». */
@Composable
private fun LikeAction(liked: Boolean, onLike: () -> Unit) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(liked) {
        if (liked) { pop.snapTo(.6f); pop.animateTo(1f, spring(dampingRatio = .35f)) }
    }
    RoundAction(if (liked) "Убрать лайк" else "Нравится", onLike) {
        ChannelIcon("heart", if (liked) SalomTheme.colors.danger else Color.White,
            Modifier.size(28.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, filled = liked)
    }
}
