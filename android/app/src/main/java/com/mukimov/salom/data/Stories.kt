package com.mukimov.salom.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

/** Одна история (фото — 3 с, видео — до 120 с). views/likes приходят только автору. */
internal data class StoryItem(
    val id: String, val kind: String, val mime: String, val durationMs: Long,
    val created: Double, val expires: Double, val viewed: Boolean, val liked: Boolean,
    val views: Int = 0, val likes: Int = 0,
)

internal data class StoryOwner(val id: String, val name: String, val username: String, val avatarUrl: String)

/** Истории одного человека, по порядку публикации. */
internal data class StoryPerson(val owner: StoryOwner, val stories: List<StoryItem>, val allViewed: Boolean)

/** Кольцо вокруг аватарки: нет историй, есть непросмотренные (синее), всё просмотрено (серое). */
internal enum class StoryRing { None, Unseen, Seen }

private fun storyItem(json: JSONObject) = StoryItem(
    json.getString("id"), json.getString("kind"), json.getString("mime"), json.optLong("duration_ms", 3000),
    json.optDouble("created"), json.optDouble("expires"), json.optBoolean("viewed"), json.optBoolean("liked"),
    json.optInt("views"), json.optInt("likes"))

private fun storyPerson(json: JSONObject): StoryPerson? {
    val owner = json.optJSONObject("owner") ?: return null
    val array = json.getJSONArray("stories")
    val items = (0 until array.length()).map { storyItem(array.getJSONObject(it)) }
    if (items.isEmpty()) return null
    return StoryPerson(StoryOwner(owner.getString("id"), owner.optString("name"), owner.optString("username"),
        owner.optString("avatar_url")), items, items.all { it.viewed })
}

/** Лента историй «Чатов»: свои и тех, с кем есть переписка. */
internal suspend fun DirectoryClient.stories(): List<StoryPerson> = withContext(Dispatchers.IO) {
    val array = request("stories").getJSONArray("people")
    (0 until array.length()).mapNotNull { storyPerson(array.getJSONObject(it)) }
}

/** Отметить историю просмотренной (сервер не считает просмотры автора). */
internal suspend fun DirectoryClient.markStoryViewed(storyId: String) = withContext(Dispatchers.IO) {
    request("stories/$storyId/view", JSONObject(), "POST"); Unit
}

/** Одна история по ссылке: владелец и сама история. null — истекла или удалена. */
internal suspend fun DirectoryClient.story(storyId: String): StoryPerson? = withContext(Dispatchers.IO) {
    val result = try { request("stories/$storyId") } catch (failure: DirectoryException) {
        if (failure.status == 404) return@withContext null else throw failure
    }
    val owner = result.getJSONObject("owner")
    val item = storyItem(result.getJSONObject("story"))
    StoryPerson(StoryOwner(owner.getString("id"), owner.optString("name"), owner.optString("username"),
        owner.optString("avatar_url")), listOf(item), item.viewed)
}

/** Кто посмотрел историю (только для автора). */
internal data class StoryView(val id: String, val name: String, val username: String, val avatarUrl: String,
    val viewed: Double, val liked: Boolean)
internal data class StoryViews(val views: Int, val likes: Int, val viewers: List<StoryView>)

internal suspend fun DirectoryClient.storyViewers(storyId: String): StoryViews = withContext(Dispatchers.IO) {
    val result = request("stories/$storyId/viewers")
    val array = result.optJSONArray("viewers") ?: org.json.JSONArray()
    StoryViews(result.optInt("views"), result.optInt("likes"), (0 until array.length()).map {
        val item = array.getJSONObject(it)
        StoryView(item.getString("id"), item.optString("name"), item.optString("username"), item.optString("avatar_url"),
            item.optDouble("viewed"), item.optBoolean("liked"))
    })
}

/** Удалить свою историю. */
internal suspend fun DirectoryClient.deleteStory(storyId: String) = withContext(Dispatchers.IO) {
    request("stories/$storyId", null, "DELETE"); Unit
}

/** Лайк истории (повторный вызов с false — убрать). */
internal suspend fun DirectoryClient.likeStory(storyId: String, liked: Boolean) = withContext(Dispatchers.IO) {
    request("stories/$storyId/like", JSONObject().put("liked", liked), "PUT"); Unit
}

/** Истории любого человека (для профиля). */
internal suspend fun DirectoryClient.personStories(profileId: String): StoryPerson? = withContext(Dispatchers.IO) {
    storyPerson(request("profiles/" + URLEncoder.encode(profileId, "UTF-8") + "/stories"))
}

/**
 * Общее состояние историй для всего приложения: по нему любая аватарка знает,
 * рисовать ли кольцо. Обновляется из «Чатов» и из профиля человека.
 */
internal object StoryFeed {
    var people by mutableStateOf<List<StoryPerson>>(emptyList())
        private set
    private var extra by mutableStateOf<Map<String, StoryPerson?>>(emptyMap())
    /** Истории, которые я уже открыл на этом телефоне (свои сервер не отмечает — себя не считаем). */
    private var seen: Set<String> = emptySet()
    private var prefs: android.content.SharedPreferences? = null

    fun attach(context: android.content.Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("salom_stories", android.content.Context.MODE_PRIVATE)
        seen = prefs?.getStringSet("seen", emptySet()).orEmpty().toSet()
    }

    private fun withSeen(person: StoryPerson): StoryPerson {
        if (person.stories.none { it.id in seen && !it.viewed }) return person
        val items = person.stories.map { if (it.id in seen) it.copy(viewed = true) else it }
        return person.copy(stories = items, allViewed = items.all { it.viewed })
    }

    fun update(latest: List<StoryPerson>) {
        val merged = latest.map(::withSeen)
        if (merged != people) people = merged
        // Забываем отметки об историях, которых уже нет в ленте (истекли или удалены).
        val alive = latest.flatMap { person -> person.stories.map { it.id } }.toSet()
        if (seen.any { it !in alive }) { seen = seen.filter { it in alive }.toSet(); prefs?.edit()?.putStringSet("seen", seen)?.apply() }
    }

    /** История удалена: убираем сразу, не дожидаясь сервера. */
    fun remove(storyId: String) {
        fun drop(person: StoryPerson): StoryPerson? = person.stories.filter { it.id != storyId }
            .takeIf { it.isNotEmpty() }?.let { person.copy(stories = it, allViewed = it.all { item -> item.viewed }) }
        people = people.mapNotNull(::drop)
        extra = extra.mapValues { (_, person) -> person?.let(::drop) }
    }

    fun remember(profileId: String, person: StoryPerson?) { extra = extra + (profileId to person?.let(::withSeen)) }

    fun person(profileId: String): StoryPerson? =
        people.firstOrNull { it.owner.id == profileId } ?: extra[profileId]

    fun ring(profileId: String): StoryRing {
        val person = person(profileId) ?: return StoryRing.None
        val now = System.currentTimeMillis() / 1000.0
        val live = person.stories.filter { it.expires > now }
        return when { live.isEmpty() -> StoryRing.None; live.all { it.viewed } -> StoryRing.Seen; else -> StoryRing.Unseen }
    }

    /** История просмотрена: кольцо сразу становится серым, не дожидаясь сервера. */
    fun markViewed(storyId: String) {
        if (storyId !in seen) { seen = seen + storyId; prefs?.edit()?.putStringSet("seen", seen)?.apply() }
        fun mark(person: StoryPerson): StoryPerson {
            if (person.stories.none { it.id == storyId && !it.viewed }) return person
            val items = person.stories.map { if (it.id == storyId) it.copy(viewed = true) else it }
            return person.copy(stories = items, allViewed = items.all { it.viewed })
        }
        people = people.map(::mark)
        extra = extra.mapValues { (_, person) -> person?.let(::mark) }
    }

    fun setLiked(storyId: String, liked: Boolean) {
        fun mark(person: StoryPerson) = person.copy(stories = person.stories.map { if (it.id == storyId) it.copy(liked = liked) else it })
        people = people.map(::mark)
        extra = extra.mapValues { (_, person) -> person?.let(::mark) }
    }

    /** Для превью и тестов скриншотов. */
    internal fun preview(latest: List<StoryPerson>) { people = latest }
}
