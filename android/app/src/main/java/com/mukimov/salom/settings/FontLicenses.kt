package com.mukimov.salom.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mukimov.salom.profile.ProfileAction
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Строка «Лицензии шрифтов» в «О приложении»: открывает assets/licenses/fonts.txt. */
@Composable
internal fun FontLicensesRow() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    ProfileAction("Лицензии шрифтов", "info", minHeight = 50, onClick = { open = true })
    if (!open) return
    val text by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("licenses/fonts.txt").bufferedReader().use { it.readText() } }
                .getOrDefault("Не удалось открыть лицензии.")
        }
    }
    AlertDialog(onDismissRequest = { open = false },
        title = { Text("Лицензии шрифтов") },
        text = {
            Text(text ?: "…", style = SalomTheme.type.caption, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Закрыть") } })
}
