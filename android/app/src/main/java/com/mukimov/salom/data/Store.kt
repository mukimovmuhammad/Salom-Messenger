package com.mukimov.salom.data

import com.mukimov.salom.Message

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject

internal class Store(context: Context) {
    val prefs = context.getSharedPreferences("salom_local", Context.MODE_PRIVATE)
    private val identity = context.getSharedPreferences("salom_directory", Context.MODE_PRIVATE)
    init {
        val owner = identity.getString("device_id", "").orEmpty()
        if (owner.isNotEmpty() && !prefs.getBoolean("notes_scoped", false)) {
            val legacy = prefs.getString("messages_saved", null)
            prefs.edit().apply { if (legacy != null) putString("messages_saved_$owner", legacy); remove("messages_saved"); putBoolean("notes_scoped", true) }.commit()
        }
    }
    fun text(key: String, fallback: String = "") = prefs.getString(key, fallback) ?: fallback
    fun save(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    fun messages(id: String): List<Message> {
        val raw = text("messages_${id}_${identity.getString("device_id", "")}")
        if (raw.isEmpty()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { val item = array.getJSONObject(it); Message(item.getString("text"), item.getBoolean("mine"), item.optString("time", ""), attachment = item.optJSONObject("attachment")?.let { Attachment.from(it) }, savedAt = item.optLong("savedAt")) }.filter { it.mine }
        }.getOrDefault(emptyList())
    }
    fun clearMessages(id: String) {
        check(prefs.edit().remove("messages_${id}_${identity.getString("device_id", "")}").commit()) { "Не удалось очистить сообщения" }
    }
    fun saveMessages(id: String, messages: List<Message>) {
        val array = JSONArray()
        messages.forEach { array.put(JSONObject().put("text", it.text).put("mine", it.mine).put("time", it.time).put("savedAt", it.savedAt).apply { it.attachment?.let { attachment -> put("attachment", attachment.json()) } }) }
        save("messages_${id}_${identity.getString("device_id", "")}", array.toString())
    }
}
