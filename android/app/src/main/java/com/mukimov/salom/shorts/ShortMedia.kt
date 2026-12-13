package com.mukimov.salom.shorts

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecInfo
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Подготовка Shorts на телефоне: выбранный кусок до 120 с перекодируется в MP4 (H.264 + AAC),
 * короткая сторона — не больше 720 px, размер — до 30 МБ. Оригинал никуда не отправляется.
 */
internal object ShortMedia {
    const val MAX_MS = 120_000L
    const val MAX_BYTES = 30L * 1024 * 1024
    private const val SHORT_SIDE = 720
    private const val AUDIO_BITS = 128_000
    private const val MAX_VIDEO_BITS = 3_500_000

    class ShortMediaException(message: String) : Exception(message)

    /** Что известно о видео до сжатия: длительность и размер кадра с учётом поворота. */
    class Info(val durationMs: Long, val width: Int, val height: Int)

    /** Готовое видео: длительность и размер кадра результата. */
    class Result(val durationMs: Long, val width: Int, val height: Int)

    fun info(context: Context, uri: Uri): Info {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            read(retriever).let { Info(it.durationMs, it.width, it.height) }
        } catch (_: Exception) { Info(0, 0, 0) } finally { retriever.release() }
    }

    private fun read(retriever: MediaMetadataRetriever): Result {
        fun key(code: Int) = retriever.extractMetadata(code)?.toIntOrNull() ?: 0
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val w = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val h = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        val turned = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
        return Result(duration, if (turned) h else w, if (turned) w else h)
    }

    /** Битрейт видео так, чтобы весь файл уложился в 30 МБ с запасом. */
    internal fun videoBitrate(durationMs: Long): Int {
        val seconds = durationMs.coerceAtLeast(1000) / 1000.0
        val budget = MAX_BYTES * 0.92 * 8 / seconds - AUDIO_BITS
        return budget.toInt().coerceIn(600_000, MAX_VIDEO_BITS)
    }

    /**
     * Сжимает [startMs, startMs + длина] из [uri] в [out]. [progress] — от 0 до 1.
     * Transformer работает в главном потоке (ему нужен Looper); отмена корутины отменяет сжатие.
     */
    @OptIn(UnstableApi::class)
    suspend fun compress(context: Context, uri: Uri, source: Info, startMs: Long, out: File,
                         progress: (Float) -> Unit): Result {
        val lengthMs = minOf(MAX_MS, source.durationMs - startMs).coerceAtLeast(1000)
        out.delete()
        var bitrate = videoBitrate(lengthMs)
        // Если кодировщик не стартует (так бывает на Unisoc/MediaTek) — простые настройки: Baseline 3.1
        // без «максимальной скорости». Если файл вышел больше 30 МБ (кодировщик не удержал битрейт) —
        // пересжимаем с битрейтом ниже на величину перебора и в строгом режиме CBR.
        var simple = false
        var strict = false
        var tries = 0
        while (true) {
            tries++
            val settings = VideoEncoderSettings.Builder().setBitrate(bitrate).apply {
                if (strict) setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
                if (simple) setEncodingProfileLevel(MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline,
                    MediaCodecInfo.CodecProfileLevel.AVCLevel31)
                    .setEncoderPerformanceParameters(VideoEncoderSettings.RATE_UNSET, VideoEncoderSettings.RATE_UNSET)
            }.build()
            try {
                export(context, uri, source, startMs, lengthMs, settings, out, progress)
            } catch (failure: ShortMediaException) {
                out.delete()
                if (simple || tries >= 4) throw failure
                simple = true
                progress(0f)
                continue
            }
            val size = out.length()
            android.util.Log.i("ShortMedia", "try $tries: bitrate=$bitrate size=$size")
            if (size in 1..MAX_BYTES || tries >= 4) break
            bitrate = (bitrate * (MAX_BYTES * 0.85 / size)).toInt().coerceAtLeast(300_000)
            strict = true
            out.delete()
            progress(0f)
        }
        progress(1f)
        if (!out.isFile || out.length() == 0L) throw ShortMediaException("Не удалось сжать видео")
        if (out.length() > MAX_BYTES) { out.delete(); throw ShortMediaException("Видео больше 30 МБ. Выбери кусок покороче") }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(out.path)
            read(retriever).let { Result(it.durationMs.coerceIn(1000, MAX_MS), it.width, it.height) }
        } finally { retriever.release() }
    }

    @OptIn(UnstableApi::class)
    private suspend fun export(context: Context, uri: Uri, source: Info, startMs: Long, lengthMs: Long,
                               settings: VideoEncoderSettings, out: File, progress: (Float) -> Unit) =
        withContext(Dispatchers.Main) {
            val clip = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs).setEndPositionMs(startMs + lengthMs).build()
            val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build()
            val shortSide = minOf(source.width, source.height)
            val effects = if (shortSide > SHORT_SIDE) listOf(Presentation.createForShortSide(SHORT_SIDE)) else emptyList()
            val edited = EditedMediaItem.Builder(item).setEffects(Effects(emptyList(), effects)).build()
            val encoder = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(settings)
                .setEnableFallback(true).build()
            suspendCancellableCoroutine { continuation ->
                var ticker: kotlinx.coroutines.Job? = null
                val transformer = Transformer.Builder(context.applicationContext)
                    .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoder)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            ticker?.cancel()
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            ticker?.cancel()
                            android.util.Log.w("ShortMedia", "export failed", exportException)
                            if (continuation.isActive) continuation.resumeWithException(
                                ShortMediaException("Не удалось сжать видео. Попробуй другое видео"))
                        }
                    }).build()
                val holder = ProgressHolder()
                ticker = kotlinx.coroutines.MainScope().launch {
                    while (true) {
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress / 100f)
                        delay(300)
                    }
                }
                continuation.invokeOnCancellation { ticker?.cancel(); runCatching { transformer.cancel() }; out.delete() }
                transformer.start(edited, out.path)
            }
        }

    /** Кадр-обложка JPEG (ширина до 480 px) — для сетки канала и push. */
    fun poster(video: File, out: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(video.path)
            val frame = retriever.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return false
            val scale = minOf(1f, 480f / frame.width)
            val small = if (scale < 1f) Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(),
                (frame.height * scale).toInt(), true) else frame
            out.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (small !== frame) small.recycle()
            frame.recycle()
            out.length() in 1..(512 * 1024)
        } catch (_: Exception) { false } finally { retriever.release() }
    }
}
