package com.mukimov.salom.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.data.StoryFeed
import com.mukimov.salom.data.StoryPerson
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

private const val STORY_AVATAR = 62

/**
 * Полоска историй сверху в «Чатах»: первой — своя аватарка с «+»,
 * дальше люди, с кем есть переписка (непросмотренные — первыми, это сортирует сервер).
 */
@Composable
internal fun StoriesRow(
    me: Person, myId: String, people: List<StoryPerson>,
    onAdd: () -> Unit, onOpen: (ownerId: String) -> Unit, modifier: Modifier = Modifier, grow: Float = 1f,
) {
    val others = people.filter { it.owner.id != myId }
    val mine = people.any { it.owner.id == myId }
    LazyRow(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = SalomSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
        item(key = "me") {
            StoryBubble(me, "Моя история", if (mine) "Открыть мою историю" else "Добавить историю",
                onClick = { if (mine) onOpen(myId) else onAdd() }, grow = grow) {
                AddBadge(onAdd, Modifier.align(Alignment.BottomEnd))
            }
        }
        items(others, key = { it.owner.id }) { person ->
            val owner = person.owner
            StoryBubble(Person(owner.id, owner.name, owner.name.take(1).uppercase(), AvatarDefault, "",
                owner.username, owner.avatarUrl), owner.name.substringBefore(' ').ifBlank { owner.username },
                "Истории: ${owner.name}", onClick = { onOpen(owner.id) }, grow = grow)
        }
    }
}

@Composable
private fun StoryBubble(person: Person, label: String, description: String, onClick: () -> Unit,
                        grow: Float = 1f, badge: @Composable BoxScope.() -> Unit = {}) {
    Column(Modifier.width(68.dp).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        // grow: при раскрытии аватарки «вырастают» из маленькой стопки в шапке (справа сверху).
        Box(Modifier.size(STORY_AVATAR.dp).graphicsLayer {
            scaleX = grow; scaleY = grow; transformOrigin = TransformOrigin(1f, 0f)
        }) {
            Avatar(person, STORY_AVATAR, StoryFeed.ring(person.id))
            badge()
        }
        Text(label, style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Синий кружок с «+» на своей аватарке. */
@Composable
private fun AddBadge(onAdd: () -> Unit, modifier: Modifier) {
    val accent = SalomTheme.colors.accent
    val onAccent = SalomTheme.colors.onAccent
    Box(modifier.size(22.dp).border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
        .background(accent, CircleShape).clickable(role = Role.Button, onClickLabel = "Добавить историю", onClick = onAdd)
        .drawBehind {
            val arm = size.minDimension * .22f
            val c = center
            drawLine(onAccent, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), 2.dp.toPx(), StrokeCap.Round)
            drawLine(onAccent, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), 2.dp.toPx(), StrokeCap.Round)
        })
}

/**
 * Свёрнутые истории: маленькие аватарки стопкой в шапке «Чатов» (до 3, внахлёст).
 * Нажатие или свайп вниз по списку раскрывает полную полоску.
 */
@Composable
internal fun StoriesPile(me: Person, myId: String, people: List<StoryPerson>, onExpand: () -> Unit) {
    val shown = people.take(3).map { person ->
        val owner = person.owner
        if (owner.id == myId) me else Person(owner.id, owner.name, owner.name.take(1).uppercase(), AvatarDefault, "",
            owner.username, owner.avatarUrl)
    }
    if (shown.isEmpty()) return
    Row(Modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Показать истории", onClick = onExpand)
        .padding(horizontal = SalomSpace.xs).semantics { contentDescription = "Истории: ${people.size}" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
        shown.forEachIndexed { index, person ->
            Box(Modifier.zIndex((shown.size - index).toFloat()).size(30.dp)
                .background(MaterialTheme.colorScheme.background, CircleShape).padding(1.dp)) {
                Avatar(person, 28, StoryFeed.ring(person.id))
            }
        }
    }
}
