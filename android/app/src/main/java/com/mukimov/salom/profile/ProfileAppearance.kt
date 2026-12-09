package com.mukimov.salom.profile

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal data class AvatarCrop(val zoom: Float = 1f, val x: Float = .5f, val y: Float = .5f) {
    fun region(bitmap: Bitmap): Rect {
        val edge = (minOf(bitmap.width, bitmap.height) / zoom).roundToInt().coerceAtLeast(1)
        val left = ((bitmap.width - edge) * x).roundToInt()
        val top = ((bitmap.height - edge) * y).roundToInt()
        return Rect(left, top, left + edge, top + edge)
    }
}

@Composable
internal fun AvatarCropDialog(bitmap: Bitmap, onDismiss: () -> Unit, onApply: (AvatarCrop) -> Unit) {
    var crop by remember(bitmap) { mutableStateOf(AvatarCrop()) }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Настроить аватар") }, text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
                .pointerInput(bitmap) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        val region = crop.region(bitmap)
                        val scale = region.width().toFloat() / size.width.coerceAtLeast(1)
                        crop = crop.copy(
                            x = (crop.x - delta.x * scale / (bitmap.width - region.width()).coerceAtLeast(1)).coerceIn(0f, 1f),
                            y = (crop.y - delta.y * scale / (bitmap.height - region.height()).coerceAtLeast(1)).coerceIn(0f, 1f)
                        )
                    }
                }) {
                val region = crop.region(bitmap)
                drawImage(image, srcOffset = IntOffset(region.left, region.top), srcSize = IntSize(region.width(), region.height()),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            }
            Slider(value = crop.zoom, onValueChange = { crop = crop.copy(zoom = it) }, valueRange = 1f..3f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Дальше"); Text("Ближе") }
        }
    }, confirmButton = { TextButton(onClick = { onApply(crop) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}
