package com.mukimov.salom.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.conversation.chatWallpaperChoices
import com.mukimov.salom.profile.ProfileDivider
import com.mukimov.salom.ui.theme.SalomFonts
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomShapes
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTextSize
import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.ui.theme.SalomThemeMode

/** Что выбрано в «Оформлении» и как это поменять. */
internal class AppearanceChoice(
    val themeMode: String, val onThemeMode: (String) -> Unit,
    val fontId: String, val onFont: (String) -> Unit,
    val textStep: Int, val onTextStep: (Int) -> Unit,
)

/** «Оформление»: тема, шрифт, размер текста с живым примером, обои чата. */
@Composable
internal fun AppearanceSettings(
    choice: AppearanceChoice, lightWallpaper: String, darkWallpaper: String,
    onLightWallpaperChange: (String) -> Unit, onDarkWallpaperChange: (String) -> Unit,
) {
    SectionLabel("Тема")
    Segmented(listOf(SalomThemeMode.LIGHT to "Светлая", SalomThemeMode.DARK to "Тёмная", SalomThemeMode.SYSTEM to "Как в системе"),
        choice.themeMode, choice.onThemeMode)
    ProfileDivider()
    SectionLabel("Размер текста")
    TextPreview()
    Segmented(SalomTextSize.steps.map { it to SalomTextSize.title(it) }, choice.textStep, choice.onTextStep)
    Text(SalomTextSize.label(choice.textStep), style = SalomTheme.type.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = SalomSpace.sm))
    ProfileDivider()
    SectionLabel("Шрифт")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SalomSpace.md, vertical = SalomSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        SalomFonts.all.forEach { font -> FontChoice(font.name, font.family, font.id == choice.fontId) { choice.onFont(font.id) } }
    }
    ProfileDivider()
    SectionLabel("Обои · светлая тема")
    WallpaperRow(false, lightWallpaper, onLightWallpaperChange)
    SectionLabel("Обои · тёмная тема")
    WallpaperRow(true, darkWallpaper, onDarkWallpaperChange)
    Spacer(Modifier.height(SalomSpace.sm))
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = SalomTheme.type.label, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = SalomSpace.lg, top = SalomSpace.md, end = SalomSpace.lg, bottom = SalomSpace.xs))
}

/** Переключатель-сегменты: выбранный плавно подсвечивается акцентом. */
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.md, vertical = SalomSpace.xs)
        .clip(RoundedCornerShape(SalomRadius.md)).background(colors.surfaceContainerHigh).padding(SalomSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.xs)) {
        options.forEach { (value, title) ->
            val active = value == selected
            val background by animateColorAsState(if (active) SalomTheme.colors.accent else colors.surfaceContainerHigh,
                tween(220), label = "segment")
            val content by animateColorAsState(if (active) SalomTheme.colors.onAccent else colors.onSurface,
                tween(220), label = "segmentText")
            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(SalomRadius.sm)).background(background)
                .semantics { this.selected = active }
                .clickable(role = Role.RadioButton) { onSelect(value) }.padding(horizontal = SalomSpace.xs),
                contentAlignment = Alignment.Center) {
                // Длинная подпись («Как в системе») переносится, а не обрезается.
                Text(title, style = SalomTheme.type.bodySmall, fontWeight = FontWeight.SemiBold, color = content,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = SalomSpace.xs))
            }
        }
    }
}

/** Живой пример: два сообщения текущим шрифтом и размером. */
@Composable
private fun TextPreview() {
    val colors = SalomTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.md, vertical = SalomSpace.xs)
        .clip(RoundedCornerShape(SalomRadius.lg)).background(MaterialTheme.colorScheme.surfaceContainer).padding(SalomSpace.md),
        verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        Text("Салом! Как тебе новый шрифт?", style = SalomTheme.type.body, color = colors.onBubbleIn,
            modifier = Modifier.clip(SalomShapes.bubble(false)).background(colors.bubbleIn)
                .padding(horizontal = SalomSpace.bubbleH, vertical = SalomSpace.sm))
        Text("Читается отлично, оставлю так.", style = SalomTheme.type.body, color = colors.onBubbleOut,
            modifier = Modifier.align(Alignment.End).clip(SalomShapes.bubble(true)).background(colors.bubbleOut)
                .padding(horizontal = SalomSpace.bubbleH, vertical = SalomSpace.sm))
    }
}

@Composable
private fun FontChoice(name: String, family: androidx.compose.ui.text.font.FontFamily, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(SalomRadius.md)
    val border by animateColorAsState(if (selected) SalomTheme.colors.accent else colors.outlineVariant, tween(220), label = "font")
    Column(Modifier.width(92.dp).clip(shape).background(colors.surfaceContainer).border(if (selected) 2.dp else 1.dp, border, shape)
        .semantics { this.selected = selected }.clickable(role = Role.RadioButton, onClick = onClick)
        .padding(vertical = SalomSpace.md, horizontal = SalomSpace.sm),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Аа", style = SalomTheme.type.title.copy(fontFamily = family), color = colors.onSurface)
        Text(name, style = SalomTheme.type.caption.copy(fontFamily = family), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) SalomTheme.colors.accent else colors.onSurfaceVariant,
            modifier = Modifier.padding(top = SalomSpace.xs))
    }
}

@Composable
private fun WallpaperRow(dark: Boolean, selected: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SalomSpace.md),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        chatWallpaperChoices.forEach { (id, name) -> WallpaperChoice(id, name, darkTheme = dark, selected = selected == id) { onChange(id) } }
    }
}
