package com.mukimov.salom.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/*
 * Детали экранов профиля и настроек в одном стиле:
 * чёрный фон, тёмно-серые карточки-группы, круглые кнопки и кнопки-пилюли.
 */

private val CardShape = RoundedCornerShape(SalomRadius.lg + 2.dp)
private val PillShape = RoundedCornerShape(50)

/** Карточка-группа: строки внутри разделяются [ProfileDivider]. */
@Composable
internal fun SalomCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(SalomTheme.colors.card), content = content)
}

/** Круглая кнопка с иконкой (назад, меню, настройки). */
@Composable
internal fun CircleIconButton(icon: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(42.dp).clip(CircleShape).background(SalomTheme.colors.card)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        if (icon == "menu") com.mukimov.salom.conversation.ChatGlyph("menu", MaterialTheme.colorScheme.onSurface)
        else ProfileIcon(icon, MaterialTheme.colorScheme.onSurface)
    }
}

/** Шапка экрана: круглая «назад» слева, заголовок по центру. */
@Composable
internal fun ScreenTopBar(title: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = SalomSpace.lg)) {
        CircleIconButton("back", "Назад", Modifier.align(Alignment.CenterStart), onBack)
        Text(title, Modifier.align(Alignment.Center).padding(horizontal = 56.dp), style = SalomTheme.type.subtitle,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Кнопка-пилюля. [filled] — синяя (главное действие), иначе — с обводкой.
 * [icon] — имя иконки ProfileIcon или null.
 */
@Composable
internal fun PillButton(text: String, modifier: Modifier = Modifier, icon: String? = null, filled: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit) {
    val colors = SalomTheme.colors
    val fg = when {
        filled -> colors.onAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(modifier.heightIn(min = 40.dp).clip(PillShape)
        .then(if (filled) Modifier.background(colors.accent.copy(alpha = if (enabled) 1f else .5f))
            else Modifier.background(colors.card).border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f), PillShape))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = SalomSpace.md, vertical = SalomSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(24.dp).scale(.75f)) {
                when (icon) {
                    "phone", "video" -> com.mukimov.salom.conversation.ChatGlyph(icon, fg)
                    "chat" -> com.mukimov.salom.ui.components.NavIcon(0, fg)
                    else -> ProfileIcon(icon, fg)
                }
            }
        }
        Text(text, style = SalomTheme.type.label, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Большая кнопка на всю ширину (как «Сохранить» / «Выйти» в образце). */
@Composable
internal fun WideButton(text: String, modifier: Modifier = Modifier, background: Color, content: Color,
    icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).clip(PillShape)
        .background(background.copy(alpha = if (enabled) 1f else .5f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { ProfileIcon(icon, content); Spacer(Modifier.width(SalomSpace.sm)) }
        Text(text, style = SalomTheme.type.body, color = content, fontWeight = FontWeight.SemiBold)
    }
}

/** «Выйти из профиля»: красная рамка, иконка в кружке и красный текст. Есть только в профиле. */
@Composable
internal fun LogoutButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val red = SalomTheme.colors.danger
    val shape = RoundedCornerShape(SalomRadius.xl)
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
        .background(red.copy(alpha = if (SalomTheme.isDark) .10f else .06f))
        .border(1.5.dp, red, shape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).border(1.5.dp, red, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.requiredSize(24.dp).scale(.7f)) { ProfileIcon("exit", red) }
        }
        Spacer(Modifier.width(SalomSpace.md))
        Text("Выйти из профиля", style = SalomTheme.type.body, color = red, fontWeight = FontWeight.SemiBold)
    }
}

/** Строка «название слева — значение справа». */
@Composable
internal fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = SalomSpace.lg, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = SalomTheme.type.bodySmall, textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface)
    }
}
