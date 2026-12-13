package com.mukimov.salom.conversation

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.saveable.rememberSaveable
import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/**
 * Вложения: вкладка «Галерея» (камера + все фото и видео телефона) и «Файлы» (свой проводник).
 * Фото можно отметить несколько (альбом до 12), видео и файлы прикрепляются одним нажатием.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttachmentSheet(onDismiss: () -> Unit, onPhotos: (List<Uri>) -> Unit, onSingle: (Uri) -> Unit,
    onCamera: () -> Unit, openFiles: () -> Unit, openLocation: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    // Вернулись из настроек Android (доступ к файлам) — перепроверяем.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
    }
    val mediaAccess = remember(refresh) { hasGalleryAccess(context) }
    val filesAccess = remember(refresh) { hasAllFilesAccess(context) }
    LaunchedEffect(Unit) { if (!mediaAccess) permission.launch(galleryPermissions()) }
    val gallery by produceState(emptyList<GalleryItem>(), mediaAccess, refresh) {
        value = if (mediaAccess) loadGallery(context) else emptyList()
    }
    var picked by remember { mutableStateOf(emptyList<Uri>()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = SalomSpace.md)) {
            Row(Modifier.fillMaxWidth().padding(bottom = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                SheetTab("Галерея", tab == 0) { tab = 0 }
                SheetTab("Файлы", tab == 1) { tab = 1 }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = openLocation) { Text("Геопозиция") }
            }
            Box(Modifier.weight(1f)) {
                androidx.compose.animation.Crossfade(tab, label = "attachTab") { current ->
                    if (current == 0) {
                        if (mediaAccess) GalleryGrid(gallery, picked, onCamera,
                            onToggle = { uri ->
                                picked = if (uri in picked) picked - uri else if (picked.size < 12) picked + uri else picked
                            },
                            onVideo = onSingle, modifier = Modifier.fillMaxSize())
                        else Column(Modifier.fillMaxWidth().padding(SalomSpace.xl), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                            AttachmentIcon(0)
                            Text("Разреши доступ к фото и видео, чтобы видеть их здесь.", textAlign = TextAlign.Center,
                                style = SalomTheme.type.bodySmall, color = colors.onSurfaceVariant)
                            Button(onClick = { permission.launch(galleryPermissions()) }) { Text("Разрешить") }
                            TextButton(onClick = onCamera) { Text("Открыть камеру") }
                        }
                    } else FileBrowser(filesAccess,
                        onGrant = {
                            val intent = allFilesAccessIntent(context)
                            if (intent != null) runCatching { context.startActivity(intent) }
                                .onFailure { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                            else permission.launch(galleryPermissions())
                        },
                        onSystemPicker = openFiles, onFile = onSingle, modifier = Modifier.fillMaxSize())
                }
            }
            androidx.compose.animation.AnimatedVisibility(tab == 0 && picked.isNotEmpty()) {
                Button(onClick = { onPhotos(picked) }, Modifier.fillMaxWidth().padding(vertical = SalomSpace.sm).heightIn(min = 48.dp)) {
                    Text(if (picked.size == 1) "Прикрепить фото" else "Прикрепить ${picked.size} фото")
                }
            }
        }
    }
}

@Composable
private fun SheetTab(title: String, active: Boolean, onClick: () -> Unit) {
    val color by androidx.compose.animation.animateColorAsState(
        if (active) SalomTheme.colors.accent else MaterialTheme.colorScheme.onSurfaceVariant, label = "tab")
    Column(Modifier.clip(RoundedCornerShape(SalomRadius.sm)).clickable(role = Role.Tab, onClick = onClick)
        .padding(horizontal = SalomSpace.md, vertical = SalomSpace.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = SalomTheme.type.subtitle, color = color)
        Box(Modifier.padding(top = SalomSpace.xs).width(24.dp).height(3.dp).clip(CircleShape)
            .background(if (active) SalomTheme.colors.accent else Color.Transparent))
    }
}

/** Значки вложений: 0 фото, 1 видео, 2 файл, 3 геопозиция, 4 камера, 5 папка. */
@Composable
internal fun AttachmentIcon(kind: Int, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(Modifier.size(22.dp)) {
        val unit = size.width / 24
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x: Float, y: Float, a: Float, b: Float) = drawLine(color, point(x, y), point(a, b), 1.7f * unit)
        when (kind) {
            0 -> {
                drawRect(color, point(3f, 4f), Size(18 * unit, 16 * unit), style = Stroke(1.7f * unit))
                drawCircle(color, 1.7f * unit, point(8f, 9f))
                line(4f, 18f, 12f, 12f); line(12f, 12f, 20f, 17f)
            }
            1 -> {
                drawRoundRect(color, point(3f, 5f), Size(18 * unit, 14 * unit),
                    androidx.compose.ui.geometry.CornerRadius(2.5f * unit), style = Stroke(1.7f * unit))
                drawPath(Path().apply {
                    moveTo(10f * unit, 9f * unit); lineTo(15f * unit, 12f * unit); lineTo(10f * unit, 15f * unit); close()
                }, color)
            }
            2 -> {
                val doc = Path().apply {
                    moveTo(6f * unit, 4f * unit)
                    lineTo(14f * unit, 4f * unit)
                    lineTo(18f * unit, 8f * unit)
                    lineTo(18f * unit, 20f * unit)
                    lineTo(6f * unit, 20f * unit)
                    close()
                }
                drawPath(doc, color, style = Stroke(1.7f * unit))
                drawLine(color, point(14f, 4f), point(14f, 8f), 1.7f * unit)
                drawLine(color, point(14f, 8f), point(18f, 8f), 1.7f * unit)
            }
            4 -> {
                drawRoundRect(color, point(3f, 7f), Size(18 * unit, 13 * unit),
                    androidx.compose.ui.geometry.CornerRadius(2.5f * unit), style = Stroke(1.7f * unit))
                line(8f, 7f, 10f, 4f); line(10f, 4f, 14f, 4f); line(14f, 4f, 16f, 7f)
                drawCircle(color, 3.4f * unit, point(12f, 13.5f), style = Stroke(1.7f * unit))
            }
            5 -> {
                val folder = Path().apply {
                    moveTo(3f * unit, 6f * unit); lineTo(9f * unit, 6f * unit); lineTo(11f * unit, 8f * unit)
                    lineTo(21f * unit, 8f * unit); lineTo(21f * unit, 19f * unit); lineTo(3f * unit, 19f * unit); close()
                }
                drawPath(folder, color, style = Stroke(1.7f * unit))
            }
            else -> {
                val pin = Path().apply {
                    moveTo(12f * unit, 3f * unit)
                    cubicTo(7f * unit, 3f * unit, 4f * unit, 7f * unit, 4f * unit, 11f * unit)
                    cubicTo(4f * unit, 17f * unit, 12f * unit, 21f * unit, 12f * unit, 21f * unit)
                    cubicTo(12f * unit, 21f * unit, 20f * unit, 17f * unit, 20f * unit, 11f * unit)
                    cubicTo(20f * unit, 7f * unit, 17f * unit, 3f * unit, 12f * unit, 3f * unit)
                    close()
                }
                drawPath(pin, color, style = Stroke(1.7f * unit))
                drawCircle(color, 1.8f * unit, point(12f, 11f), style = Stroke(1.7f * unit))
            }
        }
    }
}
