package com.mukimov.salom.stories

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.URI

/**
 * Ссылки на истории: https://mukimov.site/s/<id> (и salom://story/<id>).
 * Ответ на историю — обычное сообщение, первая строка которого — ссылка на историю;
 * приложение рисует её карточкой «Ответ на историю», старые версии покажут просто ссылку.
 */
internal object StoryLinks {
    private const val BASE = "https://mukimov.site/s/"
    private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private val replyPrefix = Regex("^https://mukimov\\.site/s/(${uuid.pattern})(?:\\n|$)")

    /** История, открытая по ссылке извне (MainActivity → SalomApp). */
    var pending by mutableStateOf<String?>(null)

    fun url(storyId: String) = BASE + storyId

    fun id(url: String): String? {
        val uri = try { URI(url) } catch (_: java.net.URISyntaxException) { return null }
        if (uri.rawUserInfo != null || uri.port != -1) return null
        val path = uri.rawPath.orEmpty()
        val candidate = when {
            uri.scheme.equals("https", true) && uri.host.equals("mukimov.site", true) && path.startsWith("/s/") ->
                path.removePrefix("/s/").trimEnd('/')
            uri.scheme == "salom" && uri.host == "story" -> path.removePrefix("/")
            else -> return null
        }
        return candidate.lowercase().takeIf { uuid.matches(it) }
    }

    fun reply(storyId: String, text: String) = url(storyId) + "\n" + text.trim()

    /** (id истории, текст ответа) или null, если это не ответ на историю. */
    fun splitReply(text: String): Pair<String, String>? =
        replyPrefix.find(text)?.let { it.groupValues[1] to text.substring(it.range.last + 1).trim() }

    /** Превью в списке чатов: вместо ссылки — «Ответ на историю». */
    fun preview(text: String): String = splitReply(text)?.let { (_, reply) ->
        if (reply.isBlank()) "Ответ на историю" else "Ответ на историю: $reply"
    } ?: text
}
