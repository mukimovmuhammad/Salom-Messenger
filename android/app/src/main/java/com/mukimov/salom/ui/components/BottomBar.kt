package com.mukimov.salom.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme

/**
 * Нижнее меню: плавающая капсула. Выбранная вкладка — синяя «таблетка» с иконкой и подписью,
 * остальные — только иконки. tabs — пары (индекс экрана, подпись); tab == 1 (контакты) подсвечивает «Чаты».
 */
@Composable
internal fun SalomBottomBar(tabs: List<Pair<Int, String>>, tab: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 460.dp).padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
            .shadow(10.dp, CircleShape).surfacePanel(CircleShape).padding(6.dp).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { (index, title) ->
                val selected = tab == index || (tab == 1 && index == 0) || (tab == 4 && index == 3)
                BottomTab(index, title, selected) { onSelect(index) }
            }
        }
    }
}

@Composable
private fun BottomTab(index: Int, title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = SalomTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .9f else 1f, tween(140), label = "tabPress")
    val fill by animateColorAsState(if (selected) colors.accent else Color.Transparent, tween(200), label = "tabFill")
    val tint by animateColorAsState(if (selected) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant, tween(200), label = "tabTint")
    Row(Modifier.scale(scale).heightIn(min = 52.dp).clip(CircleShape).background(fill)
        .selectable(selected = selected, role = Role.Tab, interactionSource = interaction,
            indication = null, onClick = onClick)
        .semantics { contentDescription = title }
        .padding(horizontal = if (selected) 18.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        NavIcon(if (index == 0) 0 else index, tint, Modifier.size(24.dp))
        AnimatedVisibility(selected,
            enter = expandHorizontally(spring(dampingRatio = .8f, stiffness = 500f)) + fadeIn(tween(160)),
            exit = shrinkHorizontally(tween(160)) + fadeOut(tween(100))) {
            Text(title, Modifier.padding(start = 8.dp), style = SalomTheme.type.label,
                fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
        }
    }
}
