package com.mukimov.salom.shorts

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.URI

/** Ссылки на Shorts: https://mukimov.site/r/<id> (и salom://short/<id>) открывают видео в приложении. */
internal object ShortLinks {
    private const val BASE = "https://mukimov.site/r/"
    private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    /** Shorts, открытый по ссылке извне (MainActivity → SalomApp → вкладка Shorts). */
    var pending by mutableStateOf<String?>(null)

    fun url(shortId: String) = BASE + shortId

    fun id(url: String): String? {
        val uri = try { URI(url) } catch (_: java.net.URISyntaxException) { return null }
        if (uri.rawUserInfo != null || uri.port != -1) return null
        val path = uri.rawPath.orEmpty()
        val candidate = when {
            uri.scheme.equals("https", true) && uri.host.equals("mukimov.site", true) && path.startsWith("/r/") ->
                path.removePrefix("/r/").trimEnd('/')
            uri.scheme == "salom" && uri.host == "short" -> path.removePrefix("/")
            else -> return null
        }
        return candidate.lowercase().takeIf { uuid.matches(it) }
    }

    fun share(context: Context, shortId: String, channelTitle: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Shorts канала «$channelTitle» в SALOM: ${url(shortId)}")
        context.startActivity(Intent.createChooser(send, "Поделиться"))
    }
}
