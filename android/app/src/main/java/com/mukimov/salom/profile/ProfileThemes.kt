package com.mukimov.salom.profile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mukimov.salom.R
import com.mukimov.salom.data.Store
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomTheme

/*
 * Темы профиля: дудл-обои 9:16 (res/drawable-nodpi/profile_{dark|light}_N.webp).
 * У каждой темы два варианта — тёмный и светлый — выбирается по теме приложения.
 * Выбор хранится локально в Store под ключом "profile_theme" (1..3).
 */

internal const val ProfileThemeCount = 3
private const val ProfileThemeKey = "profile_theme"

internal fun Store.profileTheme(): Int = text(ProfileThemeKey, "1").toIntOrNull()?.coerceIn(1, ProfileThemeCount) ?: 1
internal fun Store.saveProfileTheme(theme: Int) = save(ProfileThemeKey, theme.coerceIn(1, ProfileThemeCount).toString())

internal fun profileThemeName(theme: Int, dark: Boolean): String = when (theme) {
    1 -> "Космос"
    2 -> "Общение"
    else -> if (dark) "Путешествия" else "Уют"
}

@DrawableRes
internal fun profileThemeImage(theme: Int, dark: Boolean): Int = when (theme) {
    1 -> if (dark) R.drawable.profile_dark_1 else R.drawable.profile_light_1
    2 -> if (dark) R.drawable.profile_dark_2 else R.drawable.profile_light_2
    else -> if (dark) R.drawable.profile_dark_3 else R.drawable.profile_light_3
}

/** Фон шапки профиля. Картинка вертикальная, показываем её верхнюю часть. */
@Composable
internal fun ProfileCover(theme: Int, dark: Boolean, modifier: Modifier = Modifier) {
    Image(painterResource(profileThemeImage(theme, dark)), contentDescription = null,
        modifier = modifier, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
}

/** Три превью тем в ряд, выбранная — с рамкой акцентного цвета. */
@Composable
internal fun ProfileThemePicker(selected: Int, dark: Boolean, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(SalomRadius.md)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (theme in 1..ProfileThemeCount) {
            val isSelected = theme == selected
            Column(Modifier.weight(1f).selectable(isSelected, role = Role.RadioButton, onClick = { onSelect(theme) }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileCover(theme, dark, Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(shape)
                    .border(if (isSelected) 3.dp else 1.dp,
                        if (isSelected) SalomTheme.colors.accent else MaterialTheme.colorScheme.outlineVariant, shape))
                Text(profileThemeName(theme, dark), Modifier.padding(top = 6.dp), style = SalomTheme.type.label,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) SalomTheme.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ProfileThemeDialog(selected: Int, dark: Boolean, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Тема профиля") },
        text = { ProfileThemePicker(selected, dark) { onSelect(it) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
        containerColor = MaterialTheme.colorScheme.surface, titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = Color.Unspecified)
}
