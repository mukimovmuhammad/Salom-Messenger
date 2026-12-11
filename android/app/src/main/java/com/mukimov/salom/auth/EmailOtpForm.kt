package com.mukimov.salom.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Вход по коду на почту: email → код → (для нового аккаунта) имя и username. */
@Composable
internal fun EmailOtpForm(directory: DirectoryClient, client: AuthClient, done: () -> Unit, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }; var ticket by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val field = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SalomSpace.md),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(when { ticket.isNotEmpty() -> "Как тебя найти?"; sent -> "Введи код"; else -> "Вход через почту" },
            style = SalomTheme.type.title)
        Text(when { ticket.isNotEmpty() -> "Имя и username увидят твои друзья"
            sent -> "Мы отправили 6 цифр на ${email.trim()}. Код действует 5 минут"
            else -> "Пришлём код подтверждения — пароль не нужен" },
            style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(email, { email = it.take(254) }, label = { Text("Email") }, enabled = !busy && !sent,
            singleLine = true, shape = field, modifier = Modifier.fillMaxWidth())
        if (sent && ticket.isEmpty()) OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) },
            label = { Text("Код из письма") }, singleLine = true, shape = field, modifier = Modifier.fillMaxWidth())
        if (ticket.isNotEmpty()) {
            OutlinedTextField(name, { name = it.take(80) }, label = { Text("Имя") }, singleLine = true, shape = field,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(username, { username = it.take(24) }, label = { Text("Username") }, prefix = { Text("@") },
                singleLine = true, shape = field, modifier = Modifier.fillMaxWidth())
        }
        Button(enabled = !busy, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SalomTheme.colors.accent, contentColor = SalomTheme.colors.onAccent),
            onClick = { busy = true; error = ""; scope.launch {
                try {
                    val body = JSONObject().put("email", email.trim())
                    val path = if (!sent) "code" else if (ticket.isEmpty()) "verify" else "register"
                    if (path == "verify") body.put("code", code)
                    if (path == "register") body.put("ticket", ticket).put("username", username).put("name", name)
                    val result = withContext(Dispatchers.IO) { directory.request("auth/email/$path", body, "POST") }
                    if (path == "code") sent = true
                    else if (result.optBoolean("needs_username")) ticket = result.getString("ticket")
                    else { client.accept(result); done() }
                } catch (e: Exception) { error = e.message ?: "Не удалось войти" } finally { busy = false }
            } }) {
            Text(if (!sent) "Получить код" else if (ticket.isEmpty()) "Подтвердить" else "Создать аккаунт",
                style = SalomTheme.type.subtitle)
        }
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = SalomTheme.colors.accent, strokeWidth = 2.dp)
        if (error.isNotEmpty()) Text(error, style = SalomTheme.type.bodySmall, color = MaterialTheme.colorScheme.error)
        if (sent) TextButton(enabled = !busy, onClick = { sent = false; ticket = ""; code = "" }) {
            Text("Другой email или отправить код ещё раз")
        }
        TextButton(enabled = !busy, onClick = onBack) { Text("Назад к способам входа") }
    }
}
