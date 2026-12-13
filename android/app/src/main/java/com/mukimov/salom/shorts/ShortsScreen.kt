package com.mukimov.salom.shorts

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mukimov.salom.channels.rememberMainChannelInfo
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.ui.components.Header
import com.mukimov.salom.ui.components.NavIcon
import com.mukimov.salom.ui.components.SalomSvgIcon
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import java.io.File

/** Системная камера с ограничением 2 минуты (если камера его поддерживает; лишнее всё равно обрежем). */
private class CaptureShort : ActivityResultContracts.CaptureVideo() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).putExtra(MediaStore.EXTRA_DURATION_LIMIT, (ShortMedia.MAX_MS / 1000).toInt())
}

/**
 * Вкладка Shorts. Лента — группа 12; здесь публикация: «+» → галерея или камера → редактор.
 * Shorts выходят от имени канала, поэтому без канала сначала предлагаем его создать.
 */
@Composable
internal fun ShortsScreen(directory: DirectoryClient, onCreateChannel: () -> Unit) {
    val context = LocalContext.current
    val info = rememberMainChannelInfo(directory, directory.ownId)
    val channelId = info?.channel?.optString("id").orEmpty()
    var choosing by remember { mutableStateOf(false) }
    var needChannel by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf<Uri?>(null) }
    var published by remember { mutableStateOf(false) }
    var captured by remember { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) composing = uri
    }
    val capture = rememberLauncherForActivityResult(CaptureShort()) { done ->
        if (done) composing = captured
    }
    fun openCamera() {
        val folder = File(context.cacheDir, "shorts").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", File(folder, "capture-${System.currentTimeMillis()}.mp4"))
        captured = uri
        capture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera()
    }
    fun add() {
        when {
            info == null -> Unit
            channelId.isBlank() -> needChannel = true
            else -> choosing = true
        }
    }

    ShortsPlaceholder(published, onAdd = ::add)

    if (needChannel) AlertDialog(onDismissRequest = { needChannel = false },
        title = { Text("Нужен канал") },
        text = { Text("Shorts публикуются от имени канала. Создайте свой канал, а потом добавьте видео.") },
        confirmButton = { TextButton({ needChannel = false; onCreateChannel() }) { Text("Создать канал") } },
        dismissButton = { TextButton({ needChannel = false }) { Text("Не сейчас") } })

    if (choosing) ShortSourceSheet(onDismiss = { choosing = false },
        onGallery = {
            choosing = false
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        },
        onCamera = {
            choosing = false
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
            else cameraPermission.launch(Manifest.permission.CAMERA)
        })

    composing?.let { uri ->
        ShortComposer(directory, channelId, uri, onClose = { composing = null },
            onPublished = { composing = null; published = true })
    }
}

/** Экран вкладки без ленты: заголовок с «+» и спокойная подсказка. */
@Composable
internal fun ShortsPlaceholder(published: Boolean, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header("Shorts") {
            Box(Modifier.size(40.dp).clip(CircleShape).background(SalomTheme.colors.accent)
                .clickable(role = Role.Button, onClickLabel = "Добавить видео", onClick = onAdd),
                contentAlignment = Alignment.Center) {
                SalomSvgIcon("plus", SalomTheme.colors.onAccent, Modifier.size(22.dp))
            }
        }
        Column(Modifier.fillMaxSize().padding(SalomSpace.xl), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            NavIcon(6, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(48.dp))
            Spacer(Modifier.height(SalomSpace.lg))
            Text(if (published) "Видео опубликовано" else "Скоро здесь будут Shorts",
                style = SalomTheme.type.subtitle, textAlign = TextAlign.Center)
            Spacer(Modifier.height(SalomSpace.xs))
            Text(if (published) "Оно появится в вашем канале и в ленте Shorts" else "Короткие вертикальные видео от каналов",
                style = SalomTheme.type.body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(SalomSpace.lg))
            OutlinedButton(onAdd) { Text("Добавить видео") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortSourceSheet(onDismiss: () -> Unit, onGallery: () -> Unit, onCamera: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        ShortSourceList(onGallery, onCamera)
    }
}

/** Два источника видео: галерея и камера. До 2 минут, длинное видео можно обрезать. */
@Composable
internal fun ShortSourceList(onGallery: () -> Unit, onCamera: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = SalomSpace.xl)) {
        Text("Новый Shorts", style = SalomTheme.type.subtitle, modifier = Modifier.padding(horizontal = SalomSpace.lg))
        Text("Вертикальное видео до 2 минут", style = SalomTheme.type.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs))
        SourceRow("gallery", "Выбрать из галереи", onGallery)
        SourceRow("camera", "Снять на камеру", onCamera)
    }
}

@Composable
private fun SourceRow(icon: String, title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = SalomSpace.lg, vertical = SalomSpace.md), verticalAlignment = Alignment.CenterVertically) {
        SalomSvgIcon(icon, MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(SalomSpace.md))
        Text(title, style = SalomTheme.type.body)
    }
}
