package com.mukimov.salom.shorts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mukimov.salom.MainActivity
import com.mukimov.salom.PushNotifications
import com.mukimov.salom.R
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.SHORTS_API
import java.net.HttpURLConnection
import java.net.URL

/** Push «новое видео в Shorts»: название канала, @автор, описание и кадр-обложка. Нажатие открывает видео. */
internal object ShortPush {
    private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    fun show(context: Context, data: Map<String, String>) {
        val shortId = data["short_id"]?.takeIf { uuid.matches(it) } ?: return
        PushNotifications.createChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            action = Intent.ACTION_VIEW
            this.data = Uri.parse("salom://short/$shortId")
        }
        val pending = PendingIntent.getActivity(context, ("short-$shortId").hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = data["title"] ?: "Shorts"
        val body = data["body"] ?: "Новое видео в Shorts"
        val created = data["created"]?.toDoubleOrNull()?.let { (it * 1000).toLong() } ?: System.currentTimeMillis()
        val frame = if (data["image"] == "1") runCatching { poster(context, shortId) }.getOrNull() else null
        val builder = NotificationCompat.Builder(context, PushNotifications.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setColor(ContextCompat.getColor(context, R.color.salom_accent))
            .setContentTitle(title).setContentText(body)
            .setSubText(data["username"]?.takeIf { it.isNotBlank() }?.let { "@$it · Shorts" } ?: "Shorts")
            .setWhen(created).setShowWhen(true)
            .setContentIntent(pending).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (frame != null) builder.setLargeIcon(frame)
            .setStyle(NotificationCompat.BigPictureStyle().bigPicture(frame).bigLargeIcon(null as Bitmap?).setSummaryText(body))
        else builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        try { NotificationManagerCompat.from(context).notify("salom-short-$shortId", 0, builder.build()) }
        catch (_: SecurityException) { /* Разрешение на уведомления могли отозвать. */ }
    }

    /** Обложка до 512 КБ (лимит сервера); уменьшаем до ширины ~720. */
    private fun poster(context: Context, shortId: String): Bitmap? {
        val connection = URL("${SHORTS_API}shorts/$shortId/poster").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 6000; connection.readTimeout = 8000
            connection.setRequestProperty("Authorization", DirectoryClient(context).authorization)
            if (connection.responseCode != 200 || connection.contentLengthLong > 1024 * 1024) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 720) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally { connection.disconnect() }
    }
}
