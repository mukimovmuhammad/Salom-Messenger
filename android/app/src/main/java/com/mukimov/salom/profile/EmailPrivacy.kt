package com.mukimov.salom.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Переключатель «Показывать email»: загружает настройку с сервера и сохраняет её. */
@Composable
internal fun EmailPrivacyRow(directory: DirectoryClient) {
    var visible by remember { mutableStateOf<Boolean?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(directory) {
        visible = try { directory.emailVisible() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
    }
    EmailPrivacyToggle(visible == true, enabled = visible != null, failed = failed) { wanted ->
        visible = wanted
        failed = false
        scope.launch {
            visible = try { directory.setEmailVisible(wanted) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { failed = true; !wanted }
        }
    }
}

@Composable
internal fun EmailPrivacyToggle(checked: Boolean, enabled: Boolean, failed: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp)
        .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SalomSpace.md)) {
        Column(Modifier.weight(1f)) {
            Text("Показывать email в профиле", style = SalomTheme.type.body)
            Text(if (failed) "Не удалось сохранить. Проверь интернет" else "Его увидят те, кто откроет ваш профиль",
                style = SalomTheme.type.caption,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled, colors = SwitchDefaults.colors(
            checkedTrackColor = SalomTheme.colors.accent, checkedThumbColor = SalomTheme.colors.onAccent))
    }
}
