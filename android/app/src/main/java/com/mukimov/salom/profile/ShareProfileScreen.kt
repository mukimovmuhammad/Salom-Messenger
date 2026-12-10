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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Поделиться профилем»: спокойная карточка с QR и три понятных действия. */
@Composable
internal fun ShareProfileScreen(name: String, url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val username = ProfileLinks.username(url)
    var qr by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        try { qr = withContext(Dispatchers.Default) { ProfileQr.bitmap(url) } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { destination ->
        if (destination != null) scope.launch {
            val status = try {
                withContext(Dispatchers.IO) {
                    val card = ProfileShareCard.render(url, name, username)
                    try {
                        check(context.contentResolver.openOutputStream(destination, "wt")?.use {
                            card.compress(Bitmap.CompressFormat.PNG, 100, it)
                        } == true)
                    } finally { card.recycle() }
                }
                "Картинка сохранена"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { "Не удалось сохранить картинку" }
            Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
        }
    }
    Dialog(onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)) {
            ShareProfileContent(name, username, url, qr, onClose,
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
}

/** Содержимое экрана без системных действий — для образцов и скриншотов. */
@Composable
internal fun ShareProfileContent(
    name: String, username: String?, url: String, qr: Bitmap?,
    onClose: () -> Unit, onShare: () -> Unit, onCopy: () -> Unit, onSave: () -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(palette.background)) {
        ScreenTopBar("Поделиться профилем", onClose)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = SalomSpace.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(SalomSpace.lg))
            SalomCard(Modifier.widthIn(max = 420.dp)) {
                Column(Modifier.fillMaxWidth().padding(SalomSpace.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(name, style = SalomTheme.type.title, textAlign = TextAlign.Center, maxLines = 2)
                    username?.let {
                        Text("@$it", Modifier.padding(top = SalomSpace.xxs), style = SalomTheme.type.bodySmall,
                            color = palette.onSurfaceVariant)
                    }
                    // QR всегда на белом, даже в тёмной теме: так его читает любая камера.
                    Box(Modifier.padding(top = SalomSpace.xl).widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(RoundedCornerShape(SalomRadius.xl)).background(Color.White).padding(SalomSpace.lg),
                        contentAlignment = Alignment.Center) {
                        if (qr != null) Image(qr.asImageBitmap(), "QR-код профиля", Modifier.fillMaxSize())
                        else CircularProgressIndicator(color = SalomTheme.colors.accent)
                    }
                    Text("Наведи камеру телефона, чтобы открыть профиль", Modifier.padding(top = SalomSpace.lg),
                        style = SalomTheme.type.caption, color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
                    Text(url.removePrefix("https://"), Modifier.padding(top = SalomSpace.xxs),
                        style = SalomTheme.type.caption, color = SalomTheme.colors.accent)
                }
            }
            Spacer(Modifier.height(SalomSpace.lg))
        }
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md),
            verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
            WideButton("Поделиться ссылкой", background = SalomTheme.colors.accent,
                content = SalomTheme.colors.onAccent, onClick = onShare)
            Row(horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                PillButton("Скопировать", Modifier.weight(1f).heightIn(min = 48.dp), onClick = onCopy)
                PillButton("Сохранить", Modifier.weight(1f).heightIn(min = 48.dp), enabled = qr != null, onClick = onSave)
            }
        }
    }
}
