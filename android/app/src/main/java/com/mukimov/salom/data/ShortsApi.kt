package com.mukimov.salom.data

import org.json.JSONObject

/** Канал автора Shorts. */
internal data class ShortChannel(val id: String, val title: String, val ownerId: String, val subscribed: Boolean,
                                 val avatarUrl: String)

/** Один Shorts из ленты сервера. */
internal data class ShortItem(
    val id: String, val description: String, val tags: List<String>, val durationMs: Long,
    val width: Int, val height: Int, val poster: Boolean, val created: Double,
    val views: Int, val likes: Int, val comments: Int, val liked: Boolean, val viewed: Boolean,
    val channel: ShortChannel,
)

internal data class ShortComment(val id: String, val body: String, val created: Double, val edited: Boolean,
                                 val author: String, val avatarUrl: String, val mine: Boolean)

internal class ShortsPage(val shorts: List<ShortItem>, val hasMore: Boolean)

internal const val SHORTS_API = "https://mukimov.site/salom/api/"

internal fun ShortItem.fileUrl() = "${SHORTS_API}shorts/$id/file"
internal fun ShortItem.posterUrl() = "${SHORTS_API}shorts/$id/poster"

internal fun shortFrom(item: JSONObject): ShortItem {
    val channel = item.getJSONObject("channel")
    val tags = item.optJSONArray("tags")
    return ShortItem(
        item.getString("id"), item.optString("description"),
        (0 until (tags?.length() ?: 0)).map { tags!!.getString(it) },
        item.optLong("duration_ms"), item.optInt("width"), item.optInt("height"), item.optBoolean("poster"),
        item.optDouble("created"), item.optInt("views"), item.optInt("likes"), item.optInt("comments"),
        item.optBoolean("liked"), item.optBoolean("viewed"),
        ShortChannel(channel.getString("id"), channel.optString("title"), channel.optString("owner_id"),
            channel.optBoolean("subscribed"), channel.optString("avatar_url")),
    )
}

private fun page(json: JSONObject): ShortsPage {
    val array = json.getJSONArray("shorts")
    return ShortsPage((0 until array.length()).map { shortFrom(array.getJSONObject(it)) }, json.optBoolean("has_more"))
}

/** Лента: новое из подписок → популярное за неделю → новое → просмотренное. Сетевые вызовы — не из главного потока. */
internal fun DirectoryClient.shortsFeed(offset: Int = 0) = page(request("shorts/feed?offset=$offset"))

internal fun DirectoryClient.channelShorts(channelId: String, offset: Int = 0) = page(request("channels/$channelId/shorts?offset=$offset"))

internal fun DirectoryClient.shortById(id: String) = shortFrom(request("shorts/$id"))

internal fun DirectoryClient.viewShort(id: String) = request("shorts/$id/view", JSONObject(), "POST").optInt("views")

/** Возвращает новое число лайков. */
internal fun DirectoryClient.likeShort(id: String, liked: Boolean) =
    request("shorts/$id/like", JSONObject().put("liked", liked), "PUT").optInt("likes")

internal fun DirectoryClient.subscribeChannel(channelId: String, enabled: Boolean) {
    request("channels/$channelId/subscription?enabled=$enabled", null, "PUT")
}

internal fun DirectoryClient.shortComments(id: String): List<ShortComment> {
    val array = request("shorts/$id/comments").getJSONArray("comments")
    return (0 until array.length()).map {
        val item = array.getJSONObject(it)
        ShortComment(item.getString("id"), item.optString("body"), item.optDouble("created"), !item.isNull("edited"),
            item.optString("author"), item.optString("avatar_url"), item.optBoolean("mine"))
    }
}

internal fun DirectoryClient.addShortComment(id: String, body: String) {
    request("shorts/$id/comments", JSONObject().put("body", body), "POST")
}

internal fun DirectoryClient.deleteShortComment(commentId: String) {
    request("short-comments/$commentId", null, "DELETE")
}

internal fun DirectoryClient.deleteShort(id: String) {
    request("shorts/$id", null, "DELETE")
}

/** Жалоба на видео: причина из [com.mukimov.salom.shorts.ShortReasons]. Повторная жалоба не создаёт вторую. */
internal fun DirectoryClient.reportShort(id: String, reason: String) {
    request("shorts/$id/report", JSONObject().put("reason", reason), "POST")
}

/** SmartSearch: тег, слово в описании или название канала. */
internal fun DirectoryClient.searchShorts(query: String, offset: Int = 0) =
    page(request("shorts/search?offset=$offset&q=" + android.net.Uri.encode(query.take(60))))

/** Канал в результатах SmartSearch. */
internal data class ChannelHit(val id: String, val title: String, val subscribers: Int, val avatarUrl: String)

internal fun DirectoryClient.searchChannels(query: String): List<ChannelHit> {
    val array = request("channels?q=" + android.net.Uri.encode(query.take(60))).getJSONArray("channels")
    return (0 until array.length()).map {
        val item = array.getJSONObject(it)
        ChannelHit(item.getString("id"), item.optString("title"), item.optInt("subscribers"), item.optString("avatar_url"))
    }
}
