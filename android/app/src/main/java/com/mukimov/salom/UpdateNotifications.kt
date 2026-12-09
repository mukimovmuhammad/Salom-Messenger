package com.mukimov.salom

import com.mukimov.salom.update.AppRelease
import com.mukimov.salom.update.shouldAnnounceUpdate

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object UpdateNotifications {
    private const val CHANNEL = "salom_updates_v1"
    private const val AVAILABLE_CHANNEL = "salom_update_available"
    private const val AVAILABLE_ID = 4
    const val OPEN_UPDATES = "salom-open-updates"

    @Synchronized
    fun checkAvailability(context: Context, localCode: Long, localVersion: String, release: AppRelease) {
        val preferences = context.getSharedPreferences("salom_updates", Context.MODE_PRIVATE)
        if (!shouldAnnounceUpdate(localCode, localVersion, Build.VERSION.SDK_INT, release,
                preferences.getLong("announced_release", 0))) return
        if (show(context, AVAILABLE_ID, "Доступна версия ${release.displayVersion}",
                "Нажми, чтобы открыть обновления Салома.", channel = AVAILABLE_CHANNEL)) {
            preferences.edit().putLong("announced_release", release.code).apply()
        }
    }

    fun clearAvailability(context: Context) =
        NotificationManagerCompat.from(context).cancel("salom-updates", AVAILABLE_ID)

    fun progress(context: Context, version: String, percent: Int) =
        show(context, 1, "Обновление Салома $version", "Загружено $percent%", percent)

    fun ready(context: Context, version: String) =
        show(context, 1, "Обновление Салома $version", "Скачано и проверено. Нажми, чтобы установить.")

    fun clear(context: Context) = NotificationManagerCompat.from(context).cancel("salom-updates", 1)

    fun failed(context: Context, version: String) =
        show(context, 1, "Обновление Салома $version", "Загрузка прервана. Нажми, чтобы продолжить.")

    fun installed(context: Context, version: String) {
        clear(context)
        clearAvailability(context)
        show(context, 2, "Салом обновлён", "Установлена версия $version")
    }

    fun showActionError(context: Context, peer: String) =
        show(context, 3, "Действие не выполнено", "Открой чат, чтобы попробовать снова.", peer = peer)

    private fun show(context: Context, id: Int, title: String, text: String, percent: Int? = null,
                     peer: String = OPEN_UPDATES, channel: String = CHANNEL): Boolean {
        if (!PushNotifications.allowed(context)) return false
        return try {
            val availability = channel == AVAILABLE_CHANNEL
            if (Build.VERSION.SDK_INT >= 26) {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(
                    channel,
                    if (availability) "Новые версии Салома" else "Обновления Салома",
                    if (availability) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
                ))
                if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("peer_id", peer)
            val open = PendingIntent.getActivity(context, 7810 + id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = NotificationCompat.Builder(context, channel)
                .setPriority(if (availability) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_LOW)
                .setSmallIcon(R.drawable.ic_notification).setOnlyAlertOnce(true)
                .setContentTitle(title).setContentText(text).setContentIntent(open)
                .setOngoing(percent != null).setAutoCancel(percent == null)
            if (percent != null) notification.setProgress(100, percent, false)
            NotificationManagerCompat.from(context).notify("salom-updates", id, notification.build())
            true
        } catch (_: SecurityException) { false }
    }
}

class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!PushNotifications.allowed(applicationContext)) return@withContext Result.success()
        try {
            val current = applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
            UpdateNotifications.checkAvailability(applicationContext, PackageInfoCompat.getLongVersionCode(current),
                current.versionName.orEmpty(), fetchRelease())
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        } catch (_: JSONException) {
            Result.success()
        } catch (_: IllegalArgumentException) {
            Result.success()
        }
    }

    companion object {
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.HOURS)
                .setInitialDelay(1, TimeUnit.HOURS)
                .setConstraints(online)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("salom-update-check", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        internal fun checkAfterPermissionGranted(context: Context) {
            val request = OneTimeWorkRequestBuilder<UpdateCheckWorker>().setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork("salom-update-after-permission", ExistingWorkPolicy.KEEP, request)
        }
    }
}

class UpdateInstalledReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            UpdateNotifications.installed(context, context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty())
        }
    }
}
