package com.mukimov.salom.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.launch

private val UsernamePattern = Regex("[a-zA-Z][a-zA-Z0-9_]{3,23}")

/**
 * Редактирование профиля на весь экран: аватар с камерой, поля строками в карточке,
 * синяя кнопка «Сохранить». [save] бросает DirectoryException с понятным текстом.
 */
@Composable
internal fun EditProfileScreen(
    name: String, username: String, about: String, email: String, phone: String, avatarUrl: String,
    avatarBusy: Boolean, onPhoto: () -> Unit, onBack: () -> Unit,
    save: suspend (name: String, username: String, about: String) -> Unit,
) {
    var newName by rememberSaveable { mutableStateOf(name) }
    var newUsername by rememberSaveable { mutableStateOf(username) }
    var newAbout by rememberSaveable { mutableStateOf(about) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val usernameValid = newUsername.isEmpty() || newUsername.matches(UsernamePattern)
    val canSave = !saving && newName.isNotBlank() && usernameValid
    val colors = SalomTheme.colors

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenTopBar("Редактировать профиль", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SalomSpace.lg),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(SalomSpace.md))
            Box(Modifier.size(104.dp).clickable(enabled = !avatarBusy, role = Role.Button, onClick = onPhoto)
                .semantics { contentDescription = "Сменить фото профиля" }) {
                Avatar(Person("me", newName.ifBlank { name }, newName.trim().take(1).uppercase().ifEmpty { "С" },
                    AvatarDefault, "", avatarUrl = avatarUrl), 104)
                if (avatarBusy) CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp),
                    color = colors.accent, strokeWidth = 3.dp)
                Box(Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(colors.accent)
                    .border(3.dp, MaterialTheme.colorScheme.background, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.requiredSize(24.dp).scale(.7f)) { ProfileIcon("camera", colors.onAccent) }
                }
            }
            Spacer(Modifier.height(SalomSpace.xl))
            SalomCard {
                EditRow("Имя", newName, "Как тебя зовут") { newName = it.take(40) }
                ProfileDivider()
                EditRow("Username", newUsername, "@username", prefix = "@", error = !usernameValid) {
                    newUsername = it.removePrefix("@").trim().take(24)
                }
                ProfileDivider()
                EditRow("О себе", newAbout, "Пара слов о себе", singleLine = false) { newAbout = it.take(160) }
                if (email.isNotBlank()) { ProfileDivider(); InfoRow("Email", email) }
                if (phone.isNotBlank()) { ProfileDivider(); InfoRow("Телефон", phone) }
            }
            Text(if (!usernameValid) "Username: 4–24 символа, латинские буквы, цифры и _, начинается с буквы."
                else "Имя, username и «О себе» видят все. Email и телефон видишь только ты.",
                Modifier.fillMaxWidth().padding(horizontal = SalomSpace.xs, vertical = SalomSpace.sm),
                style = SalomTheme.type.caption,
                color = if (!usernameValid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            error?.let {
                Text(it, Modifier.fillMaxWidth().padding(horizontal = SalomSpace.xs), style = SalomTheme.type.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(SalomSpace.lg))
            WideButton(if (saving) "Сохраняем…" else "Сохранить", background = colors.accent, content = colors.onAccent,
                enabled = canSave) {
                saving = true; error = null
                scope.launch {
                    try { save(newName.trim(), newUsername, newAbout.trim()) }
                    catch (exception: DirectoryException) { error = exception.message }
                    finally { saving = false }
                }
            }
            Spacer(Modifier.height(SalomSpace.xl))
        }
    }
}

@Composable
private fun EditRow(label: String, value: String, placeholder: String, prefix: String = "",
    singleLine: Boolean = true, error: Boolean = false, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = SalomSpace.lg, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(SalomSpace.md),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top) {
        Text(label, style = SalomTheme.type.bodySmall, color = if (error) scheme.error else scheme.onSurfaceVariant)
        BasicTextField(if (prefix.isNotEmpty() && value.isNotEmpty()) prefix + value else value,
            { onChange(it.removePrefix(prefix)) }, Modifier.weight(1f), singleLine = singleLine, maxLines = if (singleLine) 1 else 4,
            textStyle = SalomTheme.type.bodySmall.copy(color = scheme.onSurface, textAlign = TextAlign.End),
            cursorBrush = SolidColor(SalomTheme.colors.accent), decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(placeholder, Modifier.fillMaxWidth(), style = SalomTheme.type.bodySmall,
                        color = scheme.onSurfaceVariant.copy(alpha = .6f), textAlign = TextAlign.End)
                    inner()
                }
            })
    }
}
