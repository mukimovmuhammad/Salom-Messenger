package com.mukimov.salom.settings

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.Ink
import com.mukimov.salom.conversation.salomWallpaper
import com.mukimov.salom.profile.ProfileAction
import com.mukimov.salom.profile.ProfileDivider
import com.mukimov.salom.profile.ProfileIcon
import com.mukimov.salom.ui.components.surfacePanel

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().surfacePanel(RoundedCornerShape(18.dp)).padding(vertical = 3.dp),
        content = content)
}

@Composable
internal fun SettingsLinks(vararg pages: SettingsPage, updateAvailable: Boolean = false, onPage: (SettingsPage) -> Unit) {
    SettingsGroup {
        pages.forEachIndexed { index, page ->
            if (index > 0) ProfileDivider()
            ProfileAction(page.title, page.icon, minHeight = 49, onClick = { onPage(page) },
                trailing = if (page == SettingsPage.UPDATES && updateAvailable) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Доступно", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            ProfileIcon("chevron", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else null)
        }
    }
}

@Composable
internal fun SettingsSwitch(title: String, icon: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ProfileAction(title, icon, checked = checked, minHeight = 50, onClick = { onCheckedChange(!checked) }, trailing = {
        Switch(checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = SalomTheme.colors.accent, checkedThumbColor = SalomTheme.colors.onAccent))
    })
}

@Composable
internal fun RowScope.ThemePreviewCard(title: String, darkTheme: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val bg = if (darkTheme) Color(0xFF151515) else Color(0xFFF2F2F2)
    val fg = if (darkTheme) Color(0xFFF2F2F2) else Ink
    Column(
        Modifier.weight(1f).clip(shape).background(bg).clickable(onClick = onClick)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).surfacePanel(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("Aa", color = fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text("$title ${if (selected) "✓" else ""}", color = if (selected) colors.primary else fg,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun WallpaperChoice(id: String, name: String, darkTheme: Boolean, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(11.dp)
    Column(Modifier.width(92.dp).clip(shape).clickable(onClick = onClick).padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(80.dp).clip(shape).salomWallpaper(id, darkTheme)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier))
        Text(if (selected) "$name ✓" else name, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
            textAlign = TextAlign.Center, color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
