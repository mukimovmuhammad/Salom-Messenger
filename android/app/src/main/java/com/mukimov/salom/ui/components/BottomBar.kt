package com.mukimov.salom.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomTheme

/**
 * Нижнее меню. tabs — пары (индекс экрана, подпись); tab == 1 (контакты) подсвечивает «Чаты».
 */
@Composable
internal fun SalomBottomBar(tabs: List<Pair<Int, String>>, tab: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        val shell = RoundedCornerShape(SalomRadius.xxl)
        BoxWithConstraints(Modifier.widthIn(max = 460.dp).padding(horizontal = 10.dp, vertical = 5.dp)
            .fillMaxWidth().shadow(6.dp, shell).surfacePanel(shell)) {
            val slot = maxWidth / tabs.size
            val selected = tabs.indexOfFirst { it.first == tab || tab == 1 && it.first == 0 }
            val indicatorWidth = (slot - 8.dp).coerceAtLeast(0.dp)
            val indicatorOffset by animateDpAsState(
                slot * selected.coerceAtLeast(0) + (slot - indicatorWidth) / 2,
                animationSpec = spring(dampingRatio = .82f, stiffness = 420f),
                label = "tabIndicatorPosition")
            val indicatorColor by animateColorAsState(
                if (selected >= 0) scheme.primary.copy(alpha = .22f) else Color.Transparent,
                animationSpec = tween(180), label = "tabIndicatorColor")
            Box(Modifier.align(Alignment.CenterStart).offset(x = indicatorOffset).size(indicatorWidth, 54.dp)
                .background(indicatorColor, RoundedCornerShape(22.dp)))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEach { (index, title) ->
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val touchScale by animateFloatAsState(if (pressed) .86f else 1f, tween(150), label = "tabTouch")
                    val isSelected = tab == index || (tab == 1 && index == 0)
                    val selectedScale by animateFloatAsState(if (isSelected) 1.1f else 1f, tween(200), label = "tabSelectedScale")
                    Column(Modifier.weight(1f).heightIn(min = 64.dp)
                        .selectable(selected = isSelected, role = Role.Tab, interactionSource = interaction,
                            indication = LocalIndication.current, onClick = { onSelect(index) })
                        .padding(horizontal = 2.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        val tint by animateColorAsState(
                            if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                            animationSpec = tween(180), label = "tabTint")
                        Box(Modifier.height(29.dp), contentAlignment = Alignment.Center) {
                            NavIcon(if (index == 0) 5 else index, tint,
                                Modifier.size(25.dp).graphicsLayer { scaleX = touchScale * selectedScale; scaleY = touchScale * selectedScale })
                        }
                        Text(title, style = SalomTheme.type.label,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, color = tint)
                    }
                }
            }
        }
    }
}
