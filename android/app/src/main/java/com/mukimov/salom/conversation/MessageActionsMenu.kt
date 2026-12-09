package com.mukimov.salom.conversation

import com.mukimov.salom.ui.components.OutlineGlyph
import com.mukimov.salom.ui.components.OutlineIcon

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class MessageMenuMode { REACTIONS, ACTIONS }

private val chatReactions = linkedMapOf(
    "👍" to "Нравится", "❤️" to "Сердце", "😂" to "Смех", "😮" to "Удивление",
    "😢" to "Грусть", "🔥" to "Огонь"
)

@Composable
internal fun MessageActionsMenu(
    mode: MessageMenuMode?,
    onDismiss: () -> Unit,
    currentReaction: String?,
    onReact: ((String) -> Unit)?,
    onReply: () -> Unit,
    onCopy: (() -> Unit)?,
    onSave: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    DropdownMenu(
        expanded = mode != null,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(if (onReact == null) 208.dp else 288.dp),
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        if (onReact != null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center) {
                chatReactions.forEach { (emoji, label) ->
                    val selected = emoji == currentReaction
                    Box(
                        Modifier.size(46.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .selectable(selected = selected, role = Role.Button, onClick = { onReact(emoji) })
                            .semantics { contentDescription = if (selected) "Убрать реакцию «$label»" else label },
                        contentAlignment = Alignment.Center,
                    ) { Text(emoji, fontSize = 21.sp) }
                }
            }
        }
        if (mode == MessageMenuMode.ACTIONS) {
            if (onReact != null) HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            MessageMenuItem("Ответить", OutlineIcon.REPLY, onReply)
            onCopy?.let { MessageMenuItem("Копировать", OutlineIcon.COPY, it) }
            onSave?.let { MessageMenuItem("Сохранить фото", OutlineIcon.SAVE, it) }
            onEdit?.let { MessageMenuItem("Редактировать", OutlineIcon.EDIT, it) }
            MessageMenuItem("Удалить", OutlineIcon.DELETE, onDelete, MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun MessageMenuItem(
    label: String, icon: OutlineIcon, onClick: () -> Unit, color: Color = MaterialTheme.colorScheme.onSurface
) {
    DropdownMenuItem(text = { Text(label, color = color) }, onClick = onClick,
        leadingIcon = { OutlineGlyph(icon, color, Modifier.size(19.dp)) })
}

@Composable
internal fun AnimatedReactionLabel(
    label: String, color: Color, modifier: Modifier = Modifier, textModifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = label,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(150)) + scaleIn(tween(190), initialScale = .78f)) togetherWith fadeOut(tween(90))
        },
        label = "message-reaction",
    ) { value ->
        if (value.isNotEmpty()) Text(value, color = color, fontSize = 12.sp, modifier = textModifier)
    }
}
