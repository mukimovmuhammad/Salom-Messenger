package com.mukimov.salom.channels

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.R
import com.mukimov.salom.ui.components.OutlineGlyph
import com.mukimov.salom.ui.components.OutlineIcon
import com.mukimov.salom.ui.theme.SalomTheme

/*
 * Картинки категорий каналов (res/drawable-nodpi/category_*.webp, 1200×600).
 * Объект на картинке стоит справа, левый нижний угол тёмный — под заголовок.
 */

/** Категории каталога: id на сервере → подпись. "" — «Все». */
internal val categories = linkedMapOf("" to "Все", "news" to "Новости", "music" to "Музыка",
    "movies" to "Кино", "games" to "Игры", "other" to "Другое")

internal val categoryIcons = linkedMapOf(
    "" to OutlineIcon.ALL, "movies" to OutlineIcon.FILM, "music" to OutlineIcon.MUSIC,
    "games" to OutlineIcon.GAMES, "news" to OutlineIcon.NEWS, "other" to OutlineIcon.MORE
)

@DrawableRes
internal fun categoryImage(category: String): Int = when (category) {
    "" -> R.drawable.category_all
    "news" -> R.drawable.category_news
    "music" -> R.drawable.category_music
    "movies" -> R.drawable.category_movies
    "games" -> R.drawable.category_games
    else -> R.drawable.category_other
}

/** Объект на картинке — справа, поэтому в маленьком круге смещаем кадр вправо. */
private val ObjectFocus = BiasAlignment(.55f, 0f)

/** Обложка канала во всю ширину (шапка страницы канала). */
@Composable
internal fun CategoryCover(category: String, modifier: Modifier = Modifier) {
    Image(painterResource(categoryImage(category)), contentDescription = null,
        modifier = modifier, contentScale = ContentScale.Crop)
}

/** Круглая картинка категории (список каналов, лента категорий). */
@Composable
internal fun CategoryBadge(category: String, size: Int, modifier: Modifier = Modifier) {
    Image(painterResource(categoryImage(category)), contentDescription = null,
        modifier = modifier.size(size.dp).clip(CircleShape),
        contentScale = ContentScale.Crop, alignment = ObjectFocus)
}

/** Лента категорий в каталоге: круглые картинки с подписью + «Добавить». */
@Composable
internal fun ChannelCategoryRail(selected: String, accent: Color, onCreate: () -> Unit, select: (String) -> Unit) {
    LazyRow(Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        items(categories.keys.toList(), key = { it }) { id ->
            val isSelected = selected == id
            Column(Modifier.width(72.dp).selectable(isSelected, role = Role.Tab, onClick = { select(id) }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).border(2.dp, if (isSelected) accent else Color.Transparent, CircleShape).padding(3.dp)) {
                    CategoryBadge(id, 50)
                }
                Text(if (id.isEmpty()) "Все каналы" else categories.getValue(id), Modifier.padding(top = 5.dp),
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = SalomTheme.type.caption, textAlign = TextAlign.Center, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        item("create") {
            Column(Modifier.width(72.dp).clickable(role = Role.Button, onClick = onCreate),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).padding(3.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center) { OutlineGlyph(OutlineIcon.ADD, accent) }
                Text("Добавить", Modifier.padding(top = 5.dp), style = SalomTheme.type.caption)
            }
        }
    }
}
