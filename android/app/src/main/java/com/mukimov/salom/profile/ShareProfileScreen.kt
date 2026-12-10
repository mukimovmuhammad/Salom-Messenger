package com.mukimov.salom.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.conversation.ChatGlyph
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Поделиться профилем» на весь экран: карточка 9:16 с QR, выбор цвета и эмодзи. */
@Composable
internal fun ShareProfileScreen(name: String, url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var styleName by rememberSaveable { mutableStateOf(ProfileQrStyle.BLUE.name) }
    var emoji by rememberSaveable { mutableStateOf(profileShareEmojis.first()) }
    val style = ProfileQrStyle.valueOf(styleName)
    val username = ProfileLinks.username(url)
    var card by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(url, name, style, emoji) {
        failed = false
        try { card = withContext(Dispatchers.Default) { ProfileShareCard.render(url, name, username, style, emoji) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { destination ->
        val image = card
        if (destination != null && image != null) scope.launch {
            val status = try {
                withContext(Dispatchers.IO) {
                    check(context.contentResolver.openOutputStream(destination, "wt")?.use {
                        image.compress(Bitmap.CompressFormat.PNG, 100, it)
                    } == true)
                }
                "Картинка сохранена"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { "Не удалось сохранить картинку" }
            Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
        }
    }
    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ShareProfileContent(card, failed, style, emoji, onStyle = { styleName = it.name }, onEmoji = { emoji = it },
            onClose = onClose,
            onShare = {
                val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }
                context.startActivity(Intent.createChooser(share, "Поделиться профилем"))
            },
            onCopy = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Ссылка на профиль Салома", url))
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
            },
            onSave = { save.launch("SALOM-${username ?: "profile"}.png") })
    }
}

/** Содержимое экрана без загрузки и системных действий — для образцов и скриншотов. */
@Composable
internal fun ShareProfileContent(
    card: Bitmap?, failed: Boolean, style: ProfileQrStyle, emoji: String,
    onStyle: (ProfileQrStyle) -> Unit, onEmoji: (String) -> Unit, onClose: () -> Unit,
    onShare: () -> Unit, onCopy: () -> Unit, onSave: () -> Unit,
) {
    val white = Color.White
    Column(Modifier.fillMaxSize()
        .background(Brush.linearGradient(listOf(Color(style.top), Color(style.bottom))))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(bottom = SalomSpace.md)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg, vertical = SalomSpace.sm),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(white.copy(alpha = .2f))
                .clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = "Назад" },
                contentAlignment = Alignment.Center) { ChatGlyph("back", white) }
            Text("Поделиться профилем", Modifier.weight(1f).padding(start = SalomSpace.md),
                style = SalomTheme.type.subtitle, color = white)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = SalomSpace.xl, vertical = SalomSpace.sm),
            contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(28.dp)
            Box(Modifier.fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                .shadow(18.dp, shape).clip(shape).background(white.copy(alpha = .12f)),
                contentAlignment = Alignment.Center) {
                when {
                    card != null -> Image(card.asImageBitmap(), "Карточка профиля с QR-кодом", Modifier.fillMaxSize())
                    failed -> Text("Не удалось создать QR-код", color = white)
                    else -> CircularProgressIndicator(color = white)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = SalomSpace.sm), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
            ProfileQrStyle.entries.forEach { option ->
                val selected = option == style
                Box(Modifier.size(38.dp).clip(CircleShape)
                    .border(if (selected) 3.dp else 1.5.dp, white.copy(alpha = if (selected) 1f else .5f), CircleShape)
                    .padding(if (selected) 5.dp else 2.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(option.top), Color(option.bottom))))
                    .clickable(role = Role.RadioButton, onClick = { onStyle(option) })
                    .semantics { contentDescription = "Цвет: " + option.title; this.selected = selected })
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = SalomSpace.md, start = SalomSpace.md, end = SalomSpace.md),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            profileShareEmojis.forEach { option ->
                val selected = option == emoji
                Box(Modifier.size(40.dp).clip(CircleShape).background(white.copy(alpha = if (selected) .35f else 0f))
                    .clickable(role = Role.RadioButton, onClick = { onEmoji(option) })
                    .semantics { contentDescription = "Эмодзи $option"; this.selected = selected },
                    contentAlignment = Alignment.Center) { Text(option, style = SalomTheme.type.subtitle) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = SalomSpace.md, start = SalomSpace.lg, end = SalomSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
            GlassButton("Поделиться", Modifier.weight(1.2f), primary = true, ink = Color(style.ink), onClick = onShare)
            GlassButton("Ссылка", Modifier.weight(1f), onClick = onCopy)
            GlassButton("Сохранить", Modifier.weight(1f), enabled = card != null, onClick = onSave)
        }
    }
}

@Composable
private fun GlassButton(text: String, modifier: Modifier, primary: Boolean = false, ink: Color = Color.White,
    enabled: Boolean = true, onClick: () -> Unit) {
    val white = Color.White
    Box(modifier.heightIn(min = 48.dp).clip(CircleShape)
        .background(if (primary) white else white.copy(alpha = .2f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, style = SalomTheme.type.label, fontWeight = FontWeight.SemiBold,
            color = (if (primary) ink else white).copy(alpha = if (enabled) 1f else .5f), maxLines = 1)
    }
}
