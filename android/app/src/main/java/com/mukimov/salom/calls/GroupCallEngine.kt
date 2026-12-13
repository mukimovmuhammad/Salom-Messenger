package com.mukimov.salom.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.groupCallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/**
 * Групповой голосовой звонок: один микрофон, отдельное соединение с каждым участником (mesh).
 * Кто вошёл позже — тот и отправляет offer всем, кто уже в звонке, поэтому встречных offer не бывает.
 */
internal class GroupCallEngine(
    context: Context,
    private val callId: String,
    private val directory: DirectoryClient,
    private val scope: CoroutineScope,
    private val onPeerState: (peerId: String, connected: Boolean) -> Unit,
) {
    private val app = context.applicationContext
    private val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val previousMode = audioManager.mode
    private var iceServers: List<PeerConnection.IceServer> = emptyList()
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private val links = HashMap<String, Link>()
    @Volatile private var closed = false

    private inner class Link(val peerId: String, val connection: PeerConnection) {
        val pendingIce = ArrayList<IceCandidate>()
        var remoteReady = false
    }

    suspend fun prepare() {
        iceServers = directory.callConfig().let { array ->
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val urlsJson = item.optJSONArray("urls") ?: return@mapNotNull null
                val urls = (0 until urlsJson.length()).mapNotNull { urlsJson.optString(it).takeIf(String::isNotBlank) }
                if (urls.isEmpty()) return@mapNotNull null
                PeerConnection.IceServer.builder(urls).apply {
                    item.optString("username").takeIf(String::isNotBlank)?.let { setUsername(it) }
                    item.optString("credential").takeIf(String::isNotBlank)?.let { setPassword(it) }
                }.createIceServer()
            }
        }
        val factory = CallWebRtc.factory(app)
        source = factory.createAudioSource(MediaConstraints())
        track = factory.createAudioTrack("salom-group-audio", source).also { it.setEnabled(true) }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeaker(true)
    }

    private fun link(peerId: String): Link? {
        links[peerId]?.let { return it }
        if (closed) return null
        val configuration = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val connection = CallWebRtc.factory(app).createPeerConnection(configuration, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                val data = JSONObject().put("sdp_mid", candidate.sdpMid ?: JSONObject.NULL)
                    .put("sdp_mline_index", candidate.sdpMLineIndex).put("candidate", candidate.sdp)
                send(peerId, "ice", data)
            }
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                val connected = state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED
                scope.launch(Dispatchers.Main) { if (!closed) onPeerState(peerId, connected) }
            }
            override fun onAddTrack(receiver: org.webrtc.RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                (receiver.track() as? AudioTrack)?.setEnabled(true)
            }
            override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
            override fun onAddStream(stream: org.webrtc.MediaStream) = Unit
            override fun onRemoveStream(stream: org.webrtc.MediaStream) = Unit
            override fun onDataChannel(channel: org.webrtc.DataChannel) = Unit
            override fun onRenegotiationNeeded() = Unit
        }) ?: return null
        track?.let { connection.addTrack(it, listOf("salom-group")) }
        return Link(peerId, connection).also { links[peerId] = it }
    }

    /** Я вошёл позже — звоню участнику сам. */
    fun call(peerId: String) {
        if (links.containsKey(peerId)) return
        val item = link(peerId) ?: return
        item.connection.createOffer(object : Sdp() {
            override fun onCreateSuccess(description: SessionDescription) = setLocal(item, description)
        }, MediaConstraints())
    }

    fun receive(peerId: String, kind: String, payload: JSONObject) {
        if (closed) return
        when (kind) {
            "offer", "answer" -> {
                val sdp = payload.optString("sdp").takeIf(String::isNotBlank) ?: return
                // Повторный вход участника: старое соединение больше не нужно.
                if (kind == "offer") links[peerId]?.takeIf { it.remoteReady }?.let { drop(peerId) }
                val item = if (kind == "offer") link(peerId) ?: return else links[peerId] ?: return
                if (kind == "answer" && item.connection.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
                val type = if (kind == "offer") SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                item.connection.setRemoteDescription(object : Sdp() {
                    override fun onSetSuccess() {
                        scope.launch(Dispatchers.Main) {
                            if (closed || links[peerId] !== item) return@launch
                            item.remoteReady = true
                            item.pendingIce.forEach(item.connection::addIceCandidate); item.pendingIce.clear()
                            if (kind == "offer") item.connection.createAnswer(object : Sdp() {
                                override fun onCreateSuccess(description: SessionDescription) = setLocal(item, description)
                            }, MediaConstraints())
                        }
                    }
                }, SessionDescription(type, sdp))
            }
            "ice" -> {
                val item = links[peerId] ?: return
                val mid = if (payload.isNull("sdp_mid")) null else payload.optString("sdp_mid").takeIf(String::isNotBlank)
                val candidate = IceCandidate(mid, payload.optInt("sdp_mline_index"), payload.optString("candidate"))
                if (!item.remoteReady) { if (item.pendingIce.size < 128) item.pendingIce.add(candidate) }
                else item.connection.addIceCandidate(candidate)
            }
        }
    }

    private fun setLocal(item: Link, description: SessionDescription) {
        scope.launch(Dispatchers.Main) {
            if (closed || links[item.peerId] !== item) return@launch
            item.connection.setLocalDescription(object : Sdp() {
                override fun onSetSuccess() {
                    val kind = description.type.canonicalForm()
                    send(item.peerId, kind, JSONObject().put("type", kind).put("sdp", description.description))
                }
            }, description)
        }
    }

    private fun send(peerId: String, kind: String, payload: JSONObject) {
        scope.launch {
            if (closed) return@launch
            try { directory.groupCallSignal(callId, peerId, kind, payload) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (failure: Exception) { android.util.Log.w("SalomGroupCall", "signal $kind failed", failure) }
        }
    }

    /** Участник вышел. */
    fun drop(peerId: String) {
        val item = links.remove(peerId) ?: return
        runCatching { item.connection.close() }
        runCatching { item.connection.dispose() }
    }

    val peers: Set<String> get() = links.keys.toSet()

    fun setMuted(muted: Boolean) { track?.setEnabled(!muted) }

    fun setSpeaker(enabled: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                if (enabled) audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let(audioManager::setCommunicationDevice)
                else audioManager.clearCommunicationDevice()
            } else @Suppress("DEPRECATION") { audioManager.isSpeakerphoneOn = enabled }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        links.keys.toList().forEach(::drop)
        runCatching { track?.dispose() }
        runCatching { source?.dispose() }
        track = null; source = null
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) audioManager.clearCommunicationDevice()
            audioManager.mode = previousMode
        }
    }

    private open class Sdp : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String) { android.util.Log.w("SalomGroupCall", "sdp create: $error") }
        override fun onSetFailure(error: String) { android.util.Log.w("SalomGroupCall", "sdp set: $error") }
    }
}
