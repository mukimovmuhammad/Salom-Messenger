package com.mukimov.salom.conversation

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.Message
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.DirectoryException
import com.mukimov.salom.data.MediaFiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import android.Manifest
import android.content.pm.PackageManager

@Composable
internal fun SelectedAttachmentPreview(attachment: Attachment, media: MediaFiles) {
    var bitmap by remember(attachment.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(attachment.id) { bitmap = runCatching { media.bitmap(attachment) }.getOrNull() }
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(SalomTheme.colors.accent.copy(alpha=.15f)),contentAlignment=Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) } ?: Text("▧",fontSize=20.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun fileSize(bytes: Long): String = if (bytes >= 1024 * 1024) String.format(java.util.Locale.getDefault(), "%.1f МБ", bytes / (1024.0 * 1024.0)) else "${(bytes + 1023) / 1024} КБ"

internal suspend fun currentDeviceLocation(context: android.content.Context): android.location.Location = kotlinx.coroutines.withTimeout(15_000) {
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        val fine=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        if(!fine && !coarse) throw DirectoryException("Разреши доступ к геопозиции")
        val manager=context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val providers=listOf(android.location.LocationManager.NETWORK_PROVIDER,android.location.LocationManager.GPS_PROVIDER).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val cached=providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if(cached!=null && System.currentTimeMillis()-cached.time<120_000) return@withContext cached
        val provider=providers.firstOrNull() ?: throw DirectoryException("Включи геолокацию на телефоне и попробуй снова")
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            val listener=object:android.location.LocationListener {
                override fun onLocationChanged(location:android.location.Location) { if(continuation.isActive) continuation.resumeWith(Result.success(location)) }
            }
            continuation.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
            try { manager.requestSingleUpdate(provider,listener,android.os.Looper.getMainLooper()) }
            catch (_:SecurityException) { continuation.resumeWith(Result.failure(DirectoryException("Нет разрешения на геопозицию"))) }
        }
    }
}

internal fun replyPreview(message: Message): String = message.text.ifBlank {
    when {
        message.attachment?.kind == "voice" -> "Голосовое сообщение"
        message.attachment?.mime?.startsWith("image/") == true -> "Фото"
        message.attachment?.mime?.startsWith("video/") == true -> "Видео"
        message.attachment != null -> message.attachment.name
        else -> "Сообщение"
    }
}

@Composable
internal fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing-dots")
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(.25f, 1f, infiniteRepeatable(tween(420, delayMillis = index * 140), RepeatMode.Reverse), label = "typing-dot-$index")
            Box(Modifier.padding(end = 3.dp).size(4.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary))
        }
    }
}
