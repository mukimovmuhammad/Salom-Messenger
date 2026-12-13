package com.mukimov.salom.conversation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Есть ли доступ ко всем файлам (Android 11+: «Управление всеми файлами»). */
internal fun hasAllFilesAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else hasGalleryAccess(context)

/** Экран Android, где пользователь включает «Доступ ко всем файлам» для SALOM. */
internal fun allFilesAccessIntent(context: Context): Intent? = if (Build.VERSION.SDK_INT >= 30)
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName)) else null

private data class Shortcut(val title: String, val dir: File)

/**
 * Проводник внутри SALOM: папки сверху, затем файлы; «назад» — на уровень выше.
 * Без доступа ко всем файлам показывает объяснение, кнопку разрешения и системный выбор как запасной путь.
 */
@Composable
internal fun FileBrowser(granted: Boolean, onGrant: () -> Unit, onSystemPicker: () -> Unit,
    onFile: (Uri) -> Unit, modifier: Modifier = Modifier) {
    if (!granted) { FilesAccessCard(onGrant, onSystemPicker, modifier); return }
    val root = remember { Environment.getExternalStorageDirectory() }
    val shortcuts = remember {
        listOf(Shortcut("Все файлы", root),
            Shortcut("Загрузки", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)),
            Shortcut("Документы", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)),
            Shortcut("Музыка", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)),
            Shortcut("Фильмы", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)))
            .filter { it.dir.isDirectory }
    }
    var dir by remember { mutableStateOf(shortcuts.getOrNull(1)?.dir ?: root) }
    val entries by produceState(emptyList<File>(), dir) {
        value = withContext(Dispatchers.IO) {
            dir.listFiles().orEmpty().filterNot { it.name.startsWith(".") }
                .sortedWith(compareBy<File> { !it.isDirectory }.thenByDescending { if (it.isDirectory) 0 else it.lastModified() }
                    .thenBy { it.name.lowercase() })
        }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = SalomSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
            shortcuts.forEach { shortcut ->
                FilterChip(selected = dir == shortcut.dir, onClick = { dir = shortcut.dir }, label = { Text(shortcut.title) })
            }
        }
        if (dir != root) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.md))
            .clickable(role = Role.Button, onClickLabel = "Назад") { dir.parentFile?.let { dir = it } }
            .padding(vertical = SalomSpace.sm, horizontal = SalomSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Text("‹  ", style = SalomTheme.type.title, color = SalomTheme.colors.accent)
            Text(dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" }, style = SalomTheme.type.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        if (entries.isEmpty()) Text("Папка пуста", style = SalomTheme.type.bodySmall, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(SalomSpace.xl))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(entries, key = { it.absolutePath }) { file ->
                FileRow(file) { if (file.isDirectory) dir = file else onFile(Uri.fromFile(file)) }
            }
        }
    }
}

@Composable
private fun FileRow(file: File, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val detail = remember(file) {
        if (file.isDirectory) "Папка" else Formatter.formatShortFileSize(context, file.length()) + " · " +
            SimpleDateFormat("d MMM yyyy", Locale("ru")).format(Date(file.lastModified()))
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(SalomRadius.md)).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = SalomSpace.sm, horizontal = SalomSpace.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
        Box(Modifier.size(40.dp).clip(CircleShape)
            .background(if (file.isDirectory) SalomTheme.colors.accent.copy(alpha = .15f) else colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center) {
            AttachmentIcon(if (file.isDirectory) 5 else 2, if (file.isDirectory) SalomTheme.colors.accent else colors.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(file.name, style = SalomTheme.type.body, fontWeight = if (file.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(detail, style = SalomTheme.type.caption, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun FilesAccessCard(onGrant: () -> Unit, onSystemPicker: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = SalomSpace.lg).clip(RoundedCornerShape(SalomRadius.lg))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(SalomSpace.lg),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
        AttachmentIcon(5)
        Text("Доступ к файлам", style = SalomTheme.type.subtitle)
        Text("Разреши SALOM доступ ко всем файлам, чтобы выбирать документы, музыку и архивы прямо здесь.",
            style = SalomTheme.type.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onGrant) { Text("Разрешить доступ") }
        TextButton(onClick = onSystemPicker) { Text("Выбрать через Android") }
    }
}
