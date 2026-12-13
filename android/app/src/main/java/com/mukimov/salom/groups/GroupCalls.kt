package com.mukimov.salom.groups

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mukimov.salom.CallForegroundService
import com.mukimov.salom.calls.GroupCallEngine
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupCallInfo
import com.mukimov.salom.data.GroupCallMember
import com.mukimov.salom.data.GroupSummary
import com.mukimov.salom.data.RealtimeEvent
import com.mukimov.salom.data.groupCallHeartbeat
import com.mukimov.salom.data.joinGroupCall
import com.mukimov.salom.data.leaveGroupCall
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Текущий групповой звонок. Живёт на уровне приложения: звонок не обрывается,
 * если выйти из чата группы, — вернуться можно по плашке «Идёт звонок».
 */
internal object GroupCalls {
    data class Active(val groupId: String, val title: String, val callId: String, val startedAt: Long)

    var active by mutableStateOf<Active?>(null); private set
    var members by mutableStateOf<List<GroupCallMember>>(emptyList()); private set
    var connected by mutableStateOf<Set<String>>(emptySet()); private set
    var muted by mutableStateOf(false); private set
    var speaker by mutableStateOf(true); private set
    var joining by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    /** Экран звонка развёрнут (иначе — свёрнут в плашку над чатом). */
    var expanded by mutableStateOf(true)

    var me = ""; private set
    private var scope: CoroutineScope? = null
    private var engine: GroupCallEngine? = null
    private var directory: DirectoryClient? = null
    private var appContext: Context? = null

    fun join(context: Context, client: DirectoryClient, group: GroupSummary) {
        active?.let { if (it.groupId == group.id) expanded = true; return }
        if (joining) return
        joining = true; error = null; expanded = true; connected = emptySet()
        val app = context.applicationContext
        appContext = app; directory = client
        val callScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = callScope
        callScope.launch {
            try {
                val info = client.joinGroupCall(group.id)
                me = info.me
                active = Active(group.id, group.title, info.id, System.currentTimeMillis())
                members = info.members
                CallForegroundService.start(app, "group:" + info.id, group.id, group.title, false)
                val callEngine = GroupCallEngine(app, info.id, client, callScope) { peer, ok ->
                    connected = if (ok) connected + peer else connected - peer
                }
                engine = callEngine
                callEngine.prepare()
                callEngine.setMuted(muted)
                // Сначала подписываемся на сигналы, потом звоним тем, кто уже в звонке.
                val ready = CompletableDeferred<Unit>()
                launch { client.realtime("*").collect { event -> if (event.type == "subscribed") ready.complete(Unit); handle(event) } }
                withTimeoutOrNull(6_000) { ready.await() }
                info.members.filter { it.id != me }.forEach { callEngine.call(it.id) }
                joining = false
                launch { heartbeat(info.id) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Не удалось войти в звонок"
                joining = false
                finish(notifyServer = active != null)
            }
        }
    }

    private fun handle(event: RealtimeEvent) {
        val call = active ?: return
        val raw = event.raw ?: return
        if (raw.optString("call_id") != call.callId) return
        when (event.type) {
            "group_call_signal" -> {
                val peer = event.peerId ?: return
                val payload = event.signalPayload ?: return
                engine?.receive(peer, event.signalKind ?: return, payload)
            }
            "group_event" -> if (event.groupKind == "call") {
                val who = raw.optString("profile")
                when (raw.optString("change")) {
                    "left", "ended" -> if (who != me) { engine?.drop(who); members = members.filter { it.id != who }; connected = connected - who }
                    "joined" -> scope?.launch { refresh(call.callId) }
                }
            }
        }
    }

    private suspend fun refresh(callId: String) {
        val client = directory ?: return
        val info: GroupCallInfo = runCatching { client.groupCallHeartbeat(callId, muted) }.getOrNull() ?: return
        if (active?.callId != callId) return
        members = info.members
        val present = info.members.map { it.id }.toSet()
        engine?.peers?.filter { it !in present }?.forEach { engine?.drop(it); connected = connected - it }
        if (me.isNotBlank() && me !in present) { error = "Связь со звонком потеряна"; finish(notifyServer = false) }
    }

    private suspend fun heartbeat(callId: String) {
        while (scope?.isActive == true && active?.callId == callId) {
            delay(10_000)
            refresh(callId)
        }
    }

    fun toggleMute() { muted = !muted; engine?.setMuted(muted); active?.let { call -> scope?.launch { refresh(call.callId) } } }

    fun toggleSpeaker() { speaker = !speaker; engine?.setSpeaker(speaker) }

    fun leave() { finish(notifyServer = true) }

    private fun finish(notifyServer: Boolean) {
        val call = active
        val client = directory
        engine?.close(); engine = null
        appContext?.let { runCatching { CallForegroundService.stop(it) } }
        active = null; members = emptyList(); connected = emptySet(); joining = false; muted = false; speaker = true
        val old = scope; scope = null
        if (notifyServer && call != null && client != null) {
            CoroutineScope(Dispatchers.IO).launch {
                withContext(NonCancellable) { runCatching { client.leaveGroupCall(call.callId) } }
            }
        }
        old?.cancel()
    }
}
