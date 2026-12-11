package com.mukimov.salom.conversation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.components.ReactionSticker
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.delay

/** Реакции чата (список совпадает с сервером: REACTION_EMOJI в backend/app.py). */
internal val chatReactions = linkedMapOf(
    "👍" to "Нравится", "❤️" to "Сердце", "😂" to "Смех", "😮" to "Удивление",
    "😢" to "Грусть", "🔥" to "Огонь"
)

/** Появление «с пружинкой»: от маленького к нормальному, с задержкой [delayMs]. */
@Composable
private fun rememberPop(key: Any, delayMs: Long = 0): Float {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        if (delayMs > 0) delay(delayMs)
        progress.animateTo(1f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessMediumLow))
    }
    return progress.value
}

/** Ряд реакций в меню сообщения: крупные смайлики, появляются по очереди. */
@Composable
internal fun ReactionPickerRow(current: String?, onReact: (String) -> Unit) {
    val accent = SalomTheme.colors.accent
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xs),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        chatReactions.entries.forEachIndexed { index, (emoji, label) ->
            val selected = emoji == current
            val pop = rememberPop(emoji, delayMs = 35L * index)
            val press = remember { MutableInteractionSource() }
            val pressed by press.collectIsPressedAsState()
            val scale by animateFloatAsState(if (pressed) 1.25f else 1f, spring(dampingRatio = .5f), label = "reaction-press")
            Box(Modifier.size(44.dp)
                .graphicsLayer { scaleX = pop * scale; scaleY = pop * scale; alpha = pop.coerceIn(0f, 1f) }
                .clip(CircleShape)
                .background(if (selected) accent.copy(alpha = .18f) else Color.Transparent)
                .then(if (selected) Modifier.border(1.5.dp, accent, CircleShape) else Modifier)
                .selectable(selected, interactionSource = press, indication = null, role = Role.Button) { onReact(emoji) }
                .semantics { contentDescription = if (selected) "Убрать реакцию «$label»" else label },
                contentAlignment = Alignment.Center) {
                ReactionSticker(emoji, 30.dp)
            }
        }
    }
}

/**
 * Реакции под сообщением — аккуратные капсулы: смайлик и число (если больше одной).
 * Моя реакция выделена. Новая реакция появляется «с пружинкой».
 */
@Composable
internal fun ReactionChips(
    counts: Map<String, Int>, mine: String?, contentColor: Color, modifier: Modifier = Modifier,
    addHint: Boolean = false, onClick: (() -> Unit)? = null,
) {
    if (counts.isEmpty() && !addHint) return
    val accent = SalomTheme.colors.accent
    Row(modifier.padding(top = SalomSpace.xs), horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        counts.entries.sortedByDescending { it.value }.forEach { (emoji, count) ->
            val pop = rememberPop(emoji to count)
            val own = emoji == mine
            Row(Modifier.graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) }
                .clip(CircleShape)
                .background(if (own) accent.copy(alpha = .22f) else contentColor.copy(alpha = .10f))
                .then(if (own) Modifier.border(1.dp, accent.copy(alpha = .7f), CircleShape) else Modifier)
                .then(if (onClick != null) Modifier.clickable(onClickLabel = "Поставить реакцию", onClick = onClick) else Modifier)
                .padding(horizontal = SalomSpace.sm, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
                ReactionSticker(emoji, 18.dp)
                if (count > 1) Text("$count", style = SalomTheme.type.label, color = contentColor)
            }
        }
        if (counts.isEmpty() && addHint && onClick != null) {
            Box(Modifier.clip(CircleShape).background(contentColor.copy(alpha = .10f))
                .clickable(onClickLabel = "Поставить реакцию", onClick = onClick)
                .padding(horizontal = SalomSpace.sm, vertical = 3.dp)) {
                Text("🙂 +", style = SalomTheme.type.label, color = contentColor)
            }
        }
    }
}
