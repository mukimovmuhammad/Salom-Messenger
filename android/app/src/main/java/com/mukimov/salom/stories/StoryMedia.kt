package com.mukimov.salom.stories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/** Подготовка файла истории на телефоне: фото — сжать, видео — вырезать до 120 с без перекодирования. */
internal object StoryMedia {
    const val MAX_VIDEO_MS = 120_000L
    const val MAX_BYTES = 40L * 1024 * 1024
    private const val LONG_SIDE = 1920

    class StoryMediaException(message: String) : Exception(message)

    /** Фото → JPEG не больше 1920 px по длинной стороне, с учётом поворота из EXIF. */
    fun photo(context: Context, uri: Uri, out: File) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) throw StoryMediaException("Не удалось открыть фото")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= LONG_SIDE) sample *= 2
        var bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw StoryMediaException("Не удалось открыть фото")
        val degrees = runCatching {
            resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        val scale = minOf(1f, LONG_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        if (degrees != 0f || scale < 1f) {
            val matrix = Matrix().apply { postScale(scale, scale); postRotate(degrees) }
            val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (turned !== bitmap) bitmap.recycle()
            bitmap = turned
        }
        try { out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 86, it) } }
        finally { bitmap.recycle() }
    }

    /** Длительность видео в мс (0 — не удалось прочитать). */
    fun videoDuration(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) { 0L } finally { retriever.release() }
    }

    /**
     * Вырезает кусок [startMs, startMs + 120 с] в MP4 без перекодирования (быстро, без потери качества).
     * Начало сдвигается к ближайшему ключевому кадру. Возвращает длительность результата в мс.
     */
    fun trimVideo(context: Context, uri: Uri, startMs: Long, out: File): Long {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, uri, null)
            out.delete()
            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val retriever = MediaMetadataRetriever()
            val rotation = try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            } catch (_: Exception) { 0 } finally { retriever.release() }
            muxer.setOrientationHint(rotation)
            val tracks = HashMap<Int, Int>()
            var bufferSize = 1 shl 20
            var videoTrack = -1
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue
                if (mime.startsWith("video/")) { if (videoTrack >= 0) continue; videoTrack = index }
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    bufferSize = maxOf(bufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                extractor.selectTrack(index)
                tracks[index] = try { muxer.addTrack(format) } catch (_: Exception) {
                    throw StoryMediaException("Этот формат видео не подходит. Сними видео камерой телефона")
                }
            }
            if (videoTrack < 0) throw StoryMediaException("В файле нет видео")
            val startUs = startMs * 1000
            val endUs = startUs + MAX_VIDEO_MS * 1000
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            muxer.start()
            val buffer = ByteBuffer.allocate(bufferSize)
            val info = MediaCodec.BufferInfo()
            var firstUs = -1L
            var lastUs = 0L
            while (true) {
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val time = extractor.sampleTime
                if (time > endUs) break
                if (firstUs < 0) firstUs = time
                info.offset = 0
                info.presentationTimeUs = (time - firstUs).coerceAtLeast(0)
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(tracks.getValue(extractor.sampleTrackIndex), buffer, info)
                lastUs = maxOf(lastUs, info.presentationTimeUs)
                if (out.length() > MAX_BYTES) throw StoryMediaException("Видео больше 40 МБ. Выбери кусок покороче")
                extractor.advance()
            }
            muxer.stop()
            return (lastUs / 1000).coerceIn(1000, MAX_VIDEO_MS)
        } catch (failure: StoryMediaException) { out.delete(); throw failure }
        catch (_: Exception) { out.delete(); throw StoryMediaException("Не удалось подготовить видео") }
        finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }
}
