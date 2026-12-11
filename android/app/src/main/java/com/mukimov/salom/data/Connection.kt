package com.mukimov.salom.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/*
 * Состояние связи для всего приложения.
 * - Интернет телефона — по ConnectivityManager (start() вызывается один раз из SalomApp).
 * - Связь с сервером — DirectoryClient.request() сообщает об успехе/сетевой ошибке.
 * UI показывает компактное «Соединение…» (ui/components/ConnectingIndicator.kt), а не красный текст.
 */
internal object Connection {
    /** Есть ли у телефона сеть с интернетом. */
    var networkOnline by mutableStateOf(true)
        private set

    /** Последний запрос к серверу упал из-за сети/недоступности сервера. */
    var serverUnreachable by mutableStateOf(false)
        private set

    /** Когда началась текущая проблема со связью (elapsedRealtime), 0 — проблем нет. */
    var problemSince by mutableLongStateOf(0L)
        private set

    val hasProblem: Boolean get() = !networkOnline || serverUnreachable

    private var registered = false

    fun start(context: Context) {
        if (registered) return
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        registered = true
        networkOnline = manager.activeNetwork?.let(manager::getNetworkCapabilities)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false
        update()
        runCatching {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    setNetwork(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                }
                override fun onLost(network: Network) = setNetwork(false)
            })
        }
    }

    fun reportSuccess() {
        if (serverUnreachable) { serverUnreachable = false; update() }
    }

    fun reportUnreachable() {
        if (!serverUnreachable) { serverUnreachable = true; update() }
    }

    private fun setNetwork(online: Boolean) {
        if (networkOnline != online) {
            networkOnline = online
            // Сеть вернулась — даём серверу шанс ответить, не держим старую ошибку.
            if (online) serverUnreachable = false
            update()
        }
    }

    private fun update() {
        problemSince = if (hasProblem) (problemSince.takeIf { it != 0L } ?: SystemClock.elapsedRealtime()) else 0L
    }
}

/** Ошибка из-за сети или недоступного сервера (а не из-за данных запроса). */
internal val DirectoryException.isConnection: Boolean get() = network || status >= 500

/** Текст ошибки для экрана. Ошибки связи не показываем красным — для них есть «Соединение…». */
internal fun Throwable.visibleError(fallback: String? = null): String? =
    if (this is DirectoryException && isConnection) null else message ?: fallback
