package com.mukimov.salom.profile

import com.mukimov.salom.auth.AuthClient
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal enum class AccountSection { ALL, SIGN_IN, DEVICES, LINKED }

@Composable
internal fun ProfileAccountDialog(directory: DirectoryClient, onClose: () -> Unit, onVerify: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text("Аккаунт") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 450.dp).verticalScroll(rememberScrollState())) {
            AccountSecurityContent(directory, AccountSection.ALL, onVerify)
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Готово") } })
}

@Composable
internal fun AccountSecurityContent(directory: DirectoryClient, section: AccountSection, onVerify: () -> Unit) {
    val context = LocalContext.current
    val auth = remember(directory) { AuthClient(context, directory) }
    var linked by remember { mutableStateOf<Boolean?>(null) }
    var email by remember { mutableStateOf("") }
    var devices by remember { mutableStateOf<JSONArray?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var devicesError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val showSignIn = section != AccountSection.DEVICES
    val showDevices = section == AccountSection.ALL || section == AccountSection.DEVICES
    LaunchedEffect(directory, section, retry) {
        if (!showSignIn) return@LaunchedEffect
        error = null
        try {
            val status = auth.status()
            linked = status.optBoolean("google_linked")
            email = status.optString("email")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = "Не удалось загрузить аккаунт." }
    }
    LaunchedEffect(directory, section, retry) {
        if (!showDevices) return@LaunchedEffect
        devicesError = null
        try {
            devices = withContext(Dispatchers.IO) { directory.request("auth/devices").getJSONArray("devices") }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: DirectoryException) {
            devicesError = if (failure.status == 404) "Список появится после обновления сервера." else "Не удалось загрузить устройства."
        } catch (_: Exception) { devicesError = "Не удалось загрузить устройства." }
    }
    Column(Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (showSignIn) {
            if (section != AccountSection.LINKED) Text("Способы входа", fontWeight = FontWeight.SemiBold)
            when {
                error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                linked == null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                linked == true -> Text("✓ Google подключён")
                else -> TextButton(onClick = onVerify) { Text("Подключить Google") }
            }
            if (section != AccountSection.LINKED && email.isNotBlank()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(email, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Email", email))
                        android.widget.Toast.makeText(context, "Email скопирован", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("Копировать", fontSize = 12.sp) }
                }
            }
        }
        if (section == AccountSection.ALL) {
            HorizontalDivider(Modifier.padding(vertical = 5.dp))
            Text("Устройства", fontWeight = FontWeight.SemiBold)
        }
        val activeDevices = devices
        if (showDevices) when {
            devicesError != null -> Text(devicesError.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            activeDevices == null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            activeDevices.length() == 0 -> Text("Активных сеансов пока нет.")
            else -> {
                val date = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT) }
                for (index in 0 until activeDevices.length()) {
                    val device = activeDevices.getJSONObject(index)
                    val current = device.optBoolean("current")
                    Text(device.optString("label", "").takeUnless { it.isBlank() || it == "null" } ?: "Неизвестное устройство",
                        fontWeight = FontWeight.Medium)
                    val signedInAt = date.format(java.util.Date((device.optDouble("created", 0.0) * 1000).toLong()))
                    Text(if (current) "Этот сеанс · вход $signedInAt" else "Вход $signedInAt",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
        if (error != null || devicesError != null) TextButton(onClick = { retry++ }) { Text("Повторить") }
    }
}
