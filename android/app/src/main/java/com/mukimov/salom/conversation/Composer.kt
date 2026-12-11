package com.mukimov.salom.conversation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.components.surfacePanel
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/*
 * Поле ввода сообщения. Здесь только внешний вид.
 * Логика отправки, записи голосовых и жесты кнопки живут в ConversationScreen.kt
 * и передаются сюда параметрами.
 */

/** Высота поля и диаметр кнопки отправки — одинаковые, чтобы строка выглядела ровно. */
internal val ComposerHeight = 46.dp

/** Полоска над полем: «Ответ …» или «Редактирование» с текстом цитаты и крестиком. */
@Composable
internal fun ComposerQuoteBar(title: String, preview: String, background: Color, onCancel: () -> Unit) {
    val colors = SalomTheme.colors
    Row(Modifier.padding(horizontal = SalomSpace.sm, vertical = SalomSpace.xxs).fillMaxWidth()
        .clip(RoundedCornerShape(SalomRadius.md)).background(background)
        .padding(start = SalomSpace.bubbleH, top = SalomSpace.bubbleV, bottom = SalomSpace.bubbleV),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).heightIn(min = 30.dp).clip(RoundedCornerShape(2.dp)).background(colors.accent))
        Column(Modifier.weight(1f).padding(start = SalomSpace.sm)) {
            Text(title, style = SalomTheme.type.caption, color = colors.accent, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(preview, style = SalomTheme.type.label, fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ChatAction("close", "Отменить", onClick = onCancel)
    }
}

/**
 * Само поле: текст, плейсхолдер, скрепка справа.
 * [recording] прячет текст (сессия ввода остаётся живой), [blockInput] глушит касания,
 * [overlay] рисуется поверх поля (панель записи голосового).
 */
@Composable
internal fun ComposerField(
    draft: String, onDraftChange: (String) -> Unit, placeholder: String, enabled: Boolean,
    focused: Boolean, onFocusChanged: (Boolean) -> Unit,
    recording: Boolean, blockInput: Boolean,
    onSend: () -> Unit, attachEnabled: Boolean, onAttach: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
) {
    val colors = SalomTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(ComposerHeight / 2)
    val border by animateColorAsState(
        if (focused && !recording) colors.accent.copy(alpha = .62f)
        else if (colors.isDark) Color.White.copy(alpha = .09f) else Color.Black.copy(alpha = .07f),
        animationSpec = tween(180), label = "composer-focus")
    Box(modifier.animateContentSize(tween(170)).heightIn(min = ComposerHeight).surfacePanel(shape)
        .border(.7.dp, border, shape), contentAlignment = Alignment.CenterStart) {
        // Сессия ввода остаётся живой, пока панель записи закрывает поле.
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = SalomSpace.xxs)
                .graphicsLayer { alpha = if (recording) 0f else 1f }
                .then(if (recording) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(draft, onDraftChange, enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                modifier = Modifier.weight(1f).onFocusChanged { onFocusChanged(it.isFocused) }
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.Enter && event.key != Key.NumPadEnter || event.isShiftPressed) false
                        else {
                            if (event.type == KeyEventType.KeyUp) onSend()
                            true
                        }
                    }.padding(vertical = 9.dp),
                textStyle = SalomTheme.type.body.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(colors.accent), maxLines = 5, decorationBox = { inner ->
                    Box {
                        val placeholderOpacity by animateFloatAsState(
                            if (draft.isEmpty()) 1f else 0f, tween(120), label = "composer-placeholder")
                        if (placeholderOpacity > .01f) {
                            Text(placeholder, modifier = Modifier.graphicsLayer { alpha = placeholderOpacity },
                                color = scheme.onSurfaceVariant, style = SalomTheme.type.body,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                })
            ChatAction("attach", "Прикрепить файл", enabled = attachEnabled, onClick = onAttach)
        }
        if (blockInput) {
            // Касания не доходят до поля и не открывают клавиатуру.
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
        overlay()
    }
}

/**
 * Круглая кнопка справа от поля. [action]: "send", "mic", "video", "holding" или "busy".
 * [gesture] — обработчик удержания/свайпа из ConversationScreen (голосовые и кружки).
 */
@Composable
internal fun ComposerActionButton(action: String, waiting: Boolean, gesture: Modifier, onSend: () -> Unit) {
    val colors = SalomTheme.colors
    Box(Modifier.size(ComposerHeight)
        // Цель касания не меняется, когда появляется панель записи.
        .then(gesture)
        .clip(CircleShape).background(colors.accent.copy(alpha = if (waiting) .65f else 1f))
        .then(if (action == "send") Modifier.clickable(role = Role.Button, onClick = onSend) else Modifier)
        .semantics { contentDescription = when (action) {
            "mic" -> "Нажми для смены режима, удерживай для голосового"
            "video" -> "Нажми для микрофона, удерживай для видеокружка"
            "holding" -> "Отпусти для отправки голосового"
            "busy" -> "Обработка сообщения"
            else -> "Отправить"
        } }, contentAlignment = Alignment.Center) {
        AnimatedContent(action, transitionSpec = {
            (fadeIn(tween(140)) + scaleIn(initialScale = .6f, animationSpec = tween(160))) togetherWith
                (fadeOut(tween(90)) + scaleOut(targetScale = .65f, animationSpec = tween(100)))
        }, label = "microphone-send") { mode ->
            if (mode == "busy") CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.onAccent)
            else if (mode == "video") com.mukimov.salom.ui.components.SalomSvgIcon("video-note", colors.onAccent, Modifier.size(22.dp))
            else ChatGlyph(if (mode == "holding") "mic" else mode, colors.onAccent)
        }
    }
}
