package com.mukimov.salom.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Участник группового звонка. */
internal data class GroupCallMember(val id: String, val name: String, val username: String, val avatarUrl: String, val muted: Boolean)

/** Идущий групповой звонок: id и кто в нём сейчас. */
internal data class GroupCallInfo(val id: String, val groupId: String, val members: List<GroupCallMember>, val me: String = "")

private fun groupCall(json: JSONObject): GroupCallInfo {
    val array = json.getJSONArray("participants")
    return GroupCallInfo(json.getString("id"), json.optString("group_id"), (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        GroupCallMember(item.getString("id"), item.optString("name"), item.optString("username"),
            item.optString("avatar_url"), item.optBoolean("muted"))
    }, json.optString("me"))
}

/** Идущий звонок в группе или null. */
internal suspend fun DirectoryClient.activeGroupCall(groupId: String): GroupCallInfo? = withContext(Dispatchers.IO) {
    request("groups/$groupId/call").optJSONObject("call")?.let(::groupCall)
}

/** Начать звонок в группе или войти в идущий. */
internal suspend fun DirectoryClient.joinGroupCall(groupId: String): GroupCallInfo = withContext(Dispatchers.IO) {
    groupCall(request("groups/$groupId/call", JSONObject(), "POST"))
}

internal suspend fun DirectoryClient.groupCallHeartbeat(callId: String, muted: Boolean): GroupCallInfo = withContext(Dispatchers.IO) {
    groupCall(request("group-calls/$callId/heartbeat", JSONObject().put("muted", muted), "POST"))
}

internal suspend fun DirectoryClient.leaveGroupCall(callId: String) = withContext(Dispatchers.IO) {
    request("group-calls/$callId/leave", JSONObject(), "POST")
}

internal suspend fun DirectoryClient.groupCallSignal(callId: String, to: String, kind: String, payload: JSONObject) = withContext(Dispatchers.IO) {
    request("group-calls/$callId/signal", JSONObject().put("to", to).put("kind", kind).put("payload", payload), "POST")
}
