package com.mukimov.salom

import com.mukimov.salom.ui.theme.SalomTheme
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.UUID
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build

private data class CallPresentation(val callId: String, val peerId: String, val peerName: String, val incoming: Boolean, val state: String, val video: Boolean = false)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun Conversation(person: Person, store: Store, directory: DirectoryClient, wallpaperId: String, incomingCall: IncomingCallIntent?, onCallIntentHandled: () -> Unit, onWallpaperChange: (String) -> Unit, onBack: () -> Unit) {
    val saved = person.id == "saved"
    val context = LocalContext.current
    val localCache = remember(context, directory.ownId) { LocalChatCache(context, directory.ownId) }
    val media = remember(directory) { MediaFiles(context, directory) }
    val audio = remember(media) { ChatAudioPlayer(context, media) }
    val recorder = remember(media) { VoiceRecorder(context, media) }
    var recording by remember { mutableStateOf(false) }
    var startingVoice by remember { mutableStateOf(false) }
    var voiceGeneration by remember { mutableIntStateOf(0) }
    var recordTime by remember { mutableLongStateOf(0) }
    var liveLevels by remember { mutableStateOf<List<Int>>(emptyList()) }
    var micDenied by remember { mutableStateOf(false) }
    var messages by remember(person.id) { mutableStateOf(if (saved) store.messages(person.id) else emptyList()) }
    var cacheReady by remember(person.id) { mutableStateOf(saved) }
    var draft by remember(person.id) { mutableStateOf("") }
    var draftRevision by remember(person.id) { mutableLongStateOf(0L) }
    var composerEditedAt by remember(person.id) { mutableLongStateOf(0L) }
    var composerTyping by remember(person.id) { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Attachment?>(null) }
    var uploaded by remember { mutableStateOf<Attachment?>(null) }
    var sending by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showPeerProfile by remember(person.id) { mutableStateOf(false) }
    var previewAttachment by remember(person.id) { mutableStateOf<Attachment?>(null) }
    var reactionsPending by remember(person.id) { mutableStateOf(emptySet<Long>()) }
    var pendingReactions by remember(person.id) { mutableStateOf(mapOf<Long, String?>()) }
    var composerFocused by remember(person.id) { mutableStateOf(false) }
    var attachmentsMenu by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }
    var transferJob by remember { mutableStateOf<Job?>(null) }
    var uploadingId by remember { mutableStateOf<String?>(null) }
    var pausedUploadId by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var showLocationOptions by remember { mutableStateOf(false) }
    var locationDuration by remember { mutableStateOf("60") }
    var requestedLocationAction by remember { mutableStateOf("") }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var peerOnline by remember(person.id) { mutableStateOf(false) }
    var peerTyping by remember(person.id) { mutableStateOf(false) }
    var typingDeadline by remember(person.id) { mutableLongStateOf(0L) }
    fun updatePeerTyping(typing: Boolean) {
        peerTyping = typing
        typingDeadline = if (typing) android.os.SystemClock.elapsedRealtime() + 6_000 else 0L
    }
    LaunchedEffect(typingDeadline) {
        if (typingDeadline > 0) {
            delay((typingDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            peerTyping = false
        }
    }
    var cameraMode by rememberSaveable { mutableStateOf(false) }
    var videoCapture by remember { mutableStateOf<VideoNoteCapture?>(null) }
    var missedCalls by remember(person.id) { mutableIntStateOf(store.text("missed_" + person.id, "0").toIntOrNull() ?: 0) }
    var missedSeen by remember(person.id) { mutableStateOf(false) }
    var realtimeConnected by remember(person.id) { mutableStateOf(false) }
    var replyingTo by remember(person.id) { mutableStateOf<Message?>(null) }
    var confirmDeleteMessage by remember { mutableStateOf<Message?>(null) }
    var editingMessage by remember(person.id) { mutableStateOf<Message?>(null) }
    var sendingId by remember(person.id) { mutableStateOf<String?>(null) }
    var failedIds by remember(person.id) { mutableStateOf(emptySet<String>()) }
    var blockedIds by remember(person.id) { mutableStateOf(emptySet<String>()) }
    var queuedOutgoing by remember(person.id) { mutableStateOf<List<CachedOutgoing>>(emptyList()) }
    var showWallpapers by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(!saved) }
    val syncRequests = remember(person.id) { Channel<Unit>(Channel.CONFLATED) }
    var clearedThrough by remember(person.id) { mutableLongStateOf(0) }
    var eventCursor by remember(person.id) { mutableLongStateOf(0L) }
    var messageCursor by remember(person.id) { mutableLongStateOf(0L) }
    val latestMessages by rememberUpdatedState(messages)
    val latestOutgoing by rememberUpdatedState(queuedOutgoing)
    val latestSending by rememberUpdatedState(sending)
    val scope = rememberCoroutineScope()
    fun reactToMessage(message: Message, emoji: String) {
        val id = message.remoteId
        if (id in reactionsPending) return
        val reaction = emoji.takeUnless { it == message.myReaction }
        reactionsPending = reactionsPending + id
        pendingReactions = pendingReactions + (id to reaction)
        scope.launch {
            try {
                directory.setReaction(id, reaction)
                messages = messages.map { if (it.remoteId == id) it.copy(myReaction = reaction) else it }
                syncRequests.trySend(Unit)
                pendingReactions = pendingReactions - id
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: DirectoryException) {
                if (failure.status == 404 && failure.message == "Not Found") {
                    pendingReactions = pendingReactions - id
                    sendError = "Реакции появятся после обновления сервера."
                } else sendError = failure.message
            } catch (_: Exception) {
                // Оставляем в очереди повтора; повторим, когда связь восстановится.
                sendError = "Не удалось изменить реакцию. Повторим при восстановлении связи."
            } finally { reactionsPending = reactionsPending - id }
        }
    }
    var activeCall by remember(person.id) { mutableStateOf<CallPresentation?>(null) }
    var callEngine by remember(person.id) { mutableStateOf<CallEngine?>(null) }
    var pendingCallSignals by remember(person.id) { mutableStateOf<List<Pair<String, org.json.JSONObject>>>(emptyList()) }
    var callMuted by remember { mutableStateOf(false) }
    var callSpeaker by remember { mutableStateOf(false) }
    var callVideoEnabled by remember { mutableStateOf(true) }
    var callError by remember { mutableStateOf<String?>(null) }
    var pendingOutgoing by remember(person.id) { mutableStateOf<Boolean?>(null) }
    var pendingAnswer by remember(person.id) { mutableStateOf<Pair<CallPresentation, Boolean>?>(null) }
    var engineReady by remember(person.id) { mutableStateOf(false) }
    val callLifecycle = LocalLifecycleOwner.current.lifecycle

    fun hasCallPermission(permission: String) =
        androidx.core.content.ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun prepareCall(call: CallPresentation, video: Boolean) {
        scope.launch {
            if (activeCall?.callId != call.callId) return@launch
            try {
                val engine = CallEngine(context, call.callId, call.peerId, call.peerName, directory, scope, video, caller = !call.incoming) { state ->
                    if (activeCall?.callId == call.callId) {
                        if (state == "video_unavailable") {
                            callVideoEnabled = false
                            callError = "Камера недоступна. Можно продолжить со звуком."
                        } else if (state == "failed" || state == "ended") {
                            engineReady = false
                            callEngine?.close()
                            callEngine = null
                            pendingCallSignals = emptyList()
                            CallSessionManager.end(call.callId)
                            activeCall = activeCall?.copy(state = "failed")
                            callError = "Связь прервалась. Попробуй позвонить снова."
                            directory.finishCall(call.callId)
                        } else activeCall = activeCall?.copy(state = state)
                    }
                }
                callEngine = engine
                callMuted = false
                callSpeaker = false
                callVideoEnabled = video
                kotlinx.coroutines.withTimeout(20_000) {
                    callLifecycle.withResumed { Unit }
                    engine.prepare()
                    snapshotFlow { realtimeConnected }.first { it }
                }
                if (activeCall?.callId != call.callId) return@launch
                engineReady = true
                if (call.incoming) {
                    android.util.Log.i("SalomCall", "Media and signaling ready, accepting incoming call")
                    val result = directory.updateCall(call.callId, "accept_leased")
                    check(result.optString("state") == "accepted") { "Вызов уже завершён" }
                } else if (CallSessionManager.current(call.callId) == CallSessionManager.State.CONNECTING) {
                    engine.createOffer()
                }
                if (activeCall?.callId != call.callId) return@launch
                val queued = pendingCallSignals
                pendingCallSignals = emptyList()
                queued.forEach { (kind, payload) -> engine.receive(kind, payload) }
            } catch (failure: Throwable) {
                if (failure is CancellationException && failure !is kotlinx.coroutines.TimeoutCancellationException) throw failure
                if (failure !is Exception && failure !is LinkageError) throw failure
                android.util.Log.e("SalomCall", "Call setup failed, incoming=" + call.incoming, failure)
                if (activeCall?.callId != call.callId) return@launch
                callEngine?.close()
                callEngine = null
                engineReady = false
                pendingCallSignals = emptyList()
                CallSessionManager.end(call.callId)
                PushNotifications.cancelCall(context, call.callId)
                activeCall = activeCall?.copy(state = "failed")
                callError = if (failure is kotlinx.coroutines.TimeoutCancellationException)
                    "Не удалось подключиться вовремя. Попробуй ещё раз."
                else failure.message?.takeIf { failure is DirectoryException } ?: "Не удалось подключить звонок. Проверь доступ к микрофону и сети."
                runCatching { directory.updateCall(call.callId, "end") }
            }
        }
    }

    fun createOutgoing(video: Boolean) {
        scope.launch {
            try {
                val id = directory.createCall(person.id, video).getString("call_id")
                if (!CallSessionManager.incoming(id)) {
                    runCatching { directory.updateCall(id, "cancel") }
                    error("Другой звонок уже открыт")
                }
                val call = CallPresentation(id, person.id, person.name, false, "ringing", video)
                activeCall = call
                callError = null
                prepareCall(call, video)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                sendError = failure.message ?: "Не удалось начать звонок"
            } finally {
                pendingOutgoing = null
            }
        }
    }

    val callMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val call = pendingAnswer?.first
        val wantsVideo = pendingAnswer?.second == true
        pendingAnswer = null
        val outgoing = pendingOutgoing
        if (call != null && activeCall?.callId != call.callId) return@rememberLauncherForActivityResult
        if (!hasCallPermission(Manifest.permission.RECORD_AUDIO)) {
            pendingOutgoing = null
            val message = "Разреши доступ к микрофону в настройках Android, чтобы звонить."
            if (call != null) {
                CallSessionManager.end(call.callId)
                activeCall = call.copy(state = "failed")
                callError = message
                scope.launch { runCatching { directory.updateCall(call.callId, "decline") } }
            } else sendError = message
        } else if (call != null) {
            val video = wantsVideo && hasCallPermission(Manifest.permission.CAMERA)
            if (wantsVideo && !video) callError = "Камера не разрешена. Звонок продолжится со звуком."
            prepareCall(call, video)
        } else if (outgoing != null) {
            val video = outgoing && hasCallPermission(Manifest.permission.CAMERA)
            if (outgoing && !video) sendError = "Камера не разрешена. Начинаем аудиозвонок."
            createOutgoing(video)
        }
    }

    fun startOutgoingCall(video: Boolean) {
        if (saved || activeCall != null || pendingOutgoing != null) return
        pendingOutgoing = video
        val permissions = if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
        if (permissions.all(::hasCallPermission)) createOutgoing(video)
        else callMicPermission.launch(permissions)
    }

    fun acceptIncomingCall(call: CallPresentation, withVideo: Boolean = false) {
        if (!CallSessionManager.accept(call.callId)) return
        PushNotifications.cancelCall(context, call.callId)
        activeCall = call.copy(state = "connecting")
        callError = null
        android.util.Log.i("SalomCall", "Incoming call accepted locally")
        val video = withVideo && call.video
        val permissions = if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
        if (permissions.all(::hasCallPermission)) prepareCall(call, video)
        else {
            pendingAnswer = call to video
            callMicPermission.launch(permissions)
        }
    }
    fun endCall(action: String) {
        val call = activeCall ?: return
        CallSessionManager.end(call.callId)
        engineReady = false
        activeCall = null; callEngine?.close(); callEngine = null; pendingCallSignals = emptyList()
        PushNotifications.cancelCall(context, call.callId)
        scope.launch {
            runCatching { directory.updateCall(call.callId, action) }
            if (action == "missed") runCatching { directory.missedCalls() }.getOrNull()?.takeIf { it > 0 }?.let { count ->
                android.widget.Toast.makeText(context, if (count == 1) "Пропущенный звонок" else "Пропущенные звонки ($count)", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        onCallIntentHandled()
    }
    DisposableEffect(person.id) {
        onDispose {
            activeCall?.let {
                CallSessionManager.end(it.callId)
                PushNotifications.cancelCall(context, it.callId)
                directory.finishCall(it.callId)
            }
            callEngine?.close()
        }
    }
    LaunchedEffect(incomingCall, person.id) {
        incomingCall?.takeIf { it.peerId == person.id }?.let { call ->
            if (activeCall != null && activeCall?.callId != call.callId) return@let
            if (!CallSessionManager.incoming(call.callId) && CallSessionManager.current(call.callId) == null) {
                onCallIntentHandled()
                return@let
            }
            val existing = CallSessionManager.current(call.callId)
            if (call.action == "end" && activeCall?.callId == call.callId) {
                endCall("end")
                return@let
            }
            if (existing == CallSessionManager.State.CONNECTING || existing == CallSessionManager.State.CONNECTED) {
                activeCall = activeCall ?: CallPresentation(call.callId, call.peerId, call.peerName, true,
                    if (existing == CallSessionManager.State.CONNECTED) "connected" else "connecting", call.video)
                onCallIntentHandled()
                return@let
            }
            activeCall = CallPresentation(call.callId, call.peerId, call.peerName, true, "incoming", call.video)
            onCallIntentHandled()
            if (call.action == "accept") activeCall?.let { acceptIncomingCall(it) }
            if (call.action == "decline") endCall("decline")
            if (call.action == "end") endCall("end")
        }
    }
    val renewingCall = activeCall?.state in setOf("connected", "reconnecting")
    LaunchedEffect(activeCall?.callId, renewingCall) {
        val call = activeCall ?: return@LaunchedEffect
        if (renewingCall) {
            while (isActive) {
                val state = try {
                    directory.updateCall(call.callId, "heartbeat").optString("state")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (state != null && state != "accepted" && activeCall?.callId == call.callId) {
                    endCall("end")
                    return@LaunchedEffect
                }
                delay(15_000)
            }
        }
    }
    LaunchedEffect(activeCall?.callId, activeCall?.state) {
        val call = activeCall ?: return@LaunchedEffect
        val ringingTimeout = if (call.incoming) call.state == "incoming" else call.state == "ringing"
        val connectingTimeout = call.state in setOf("connecting", "reconnecting")
        if (ringingTimeout || connectingTimeout) {
            delay(if (connectingTimeout) 30_000 else 45_000)
            if (activeCall?.callId == call.callId && activeCall?.state == call.state) {
                if (call.incoming && call.state == "incoming") endCall("missed")
                else {
                    endCall(if (call.state == "ringing") "cancel" else "end")
                    sendError = if (connectingTimeout) "Не удалось установить связь. Проверь интернет и попробуй снова." else "Собеседник не ответил."
                }
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val listState = rememberLazyListState()
    val busy = sending || preparing || clearing || recording || startingVoice || videoCapture != null
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun cancelVoice() {
        if (!recording && !startingVoice) return
        voiceGeneration++
        recorder.cancelAsync()
        recording = false
        recordTime = 0
        liveLevels = emptyList()
    }

    suspend fun attemptQueued(item: CachedOutgoing, sendingClaimed: Boolean = false): Boolean {
        if (saved || (!sendingClaimed && sending)) return false
        if (!sendingClaimed) sending = true
        try {
            if (!localCache.hasQueued(person.id, item.clientId)) return true
            val started = android.os.SystemClock.elapsedRealtime()
            sendingId = item.clientId
            val attachment = item.attachment()
            val remoteAttachment = if (attachment != null) {
                uploadProgress = 0f
                uploadingId = item.clientId
                try {
                    coroutineScope {
                        val upload = async {
                            val photos = attachment.photos
                            val uploadedPhotos = photos.mapIndexed { index, photo ->
                                media.upload(person.id, photo) { uploadProgress = (index + it) / photos.size }
                            }
                            uploadedPhotos.first().copy(extraPhotos = uploadedPhotos.drop(1))
                        }
                        transferJob = upload
                        upload.await()
                    }
                } finally { transferJob = null; uploadingId = null }
            } else null
            val sent = directory.sendMessage(person.id, item.text, item.clientId, remoteAttachment, item.replyToId)
            android.util.Log.d("SalomMessage", "id=${item.clientId} stage=http_ack elapsed_ms=${android.os.SystemClock.elapsedRealtime() - started}")
            localCache.confirmOutgoing(person.id, sent, item.clientId)
            failedIds = failedIds - item.clientId
            blockedIds = blockedIds - item.clientId
            queuedOutgoing = queuedOutgoing.filterNot { it.clientId == item.clientId }
            messages = (messages + sent).filter { it.remoteId > clearedThrough }.distinctBy { it.remoteId }.sortedBy { it.remoteId }
            attachment?.let { media.removeLocal(it) }
            sendError = null
            sent.attachment?.photos.orEmpty().forEach { photo ->
                try { media.autoSaveOwnPhoto(photo) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { android.util.Log.w("SalomPhotos", "Could not save outgoing photo", failure) }
            }
            return true
        } catch (cancelled: CancellationException) {
            if (pausedUploadId != item.clientId || !kotlinx.coroutines.currentCoroutineContext().isActive) throw cancelled
            failedIds = failedIds + item.clientId
            sendError = "Передача отменена. Файл сохранён для повторной отправки."
            return false
        } catch (failure: Exception) {
            if (queuedOutgoing.none { it.clientId == item.clientId }) return true
            failedIds = failedIds + item.clientId
            if ((failure as? DirectoryException)?.status in setOf(400, 403, 404, 409, 413, 422)) {
                blockedIds = blockedIds + item.clientId
                sendError = failure.message
                return true
            }
            sendError = (failure as? DirectoryException)?.message ?: "Сообщение сохранено и отправится, когда связь восстановится"
            return false
        } finally {
            sending = false
            sendingId = null
        }
    }
    fun startVoice() {
        if (busy || startingVoice || recording || draft.isNotBlank() || selected != null || editingMessage != null) return
        audio.stop(); sendError = null; micDenied = false
        startingVoice = true; voiceGeneration++; val ticket = voiceGeneration
        scope.launch {
            try {
                recorder.start()
                if (ticket == voiceGeneration && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) { recording = true; recordTime = 0; liveLevels = emptyList() }
                else recorder.cancelAsync()
            } catch (cancelled: CancellationException) { recorder.cancelAsync(); throw cancelled }
            catch (failure: Exception) {
                android.util.Log.w("SalomVoice", "Recorder start failed", failure)
                sendError = failure.message ?: "Не удалось начать запись"
            }
            finally { startingVoice = false }
        }
    }
    fun enqueueRecording(failureLabel: String, source: suspend () -> Attachment) {
        preparing = true
        val quote = replyingTo
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            try {
                val queued = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    val captured = source()
                    if (saved) {
                        val local = media.saveLocal(captured)
                        val now = System.currentTimeMillis()
                        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now))
                        messages = messages + Message("", true, time, attachment = local, savedAt = now / 1000)
                        store.saveMessages(person.id, messages)
                        media.removeLocal(captured)
                        null
                    } else {
                        val persistent = media.persistForQueue(captured)
                        val outgoing = CachedOutgoing.create(captured.id, person.id, "", System.currentTimeMillis(), persistent,
                            quote?.remoteId, if (quote?.mine == true) "Вы" else person.name, quote?.let(::replyPreview))
                        localCache.enqueue(outgoing)
                        try { media.removeLocal(captured) }
                        catch (failure: java.io.IOException) { android.util.Log.w("SalomVoice", "Could not clean recording cache", failure) }
                        outgoing
                    }
                }
                replyingTo = null
                sendError = null
                if (queued != null) {
                    queuedOutgoing = queuedOutgoing + queued
                    preparing = false
                    attemptQueued(queued)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                android.util.Log.w("SalomMedia", "Could not enqueue recording", failure)
                sendError = failure.message ?: failureLabel
            } finally { preparing = false; liveLevels = emptyList() }
        }
    }
    fun finishVoice() {
        if (!recording) return
        recording = false
        enqueueRecording("Не удалось сохранить голосовое") { recorder.finish() }
    }
    val videoPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        sendError = if (grants.isNotEmpty() && grants.values.all { it }) "Удерживай камеру, чтобы записать видеокружок"
            else "Для видеокружка разреши доступ к камере и микрофону"
    }
    fun startVideoNote() {
        if (busy || activeCall != null) return
        val permissions = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filterNot { hasCallPermission(it) }
        if (permissions.isNotEmpty()) {
            videoPermissions.launch(permissions.toTypedArray())
            return
        }
        audio.stop()
        focusManager.clearFocus()
        keyboard?.hide()
        sendError = null
        val (attachment, file) = try {
            media.newVideoNoteFile()
        } catch (_: Exception) {
            sendError = "Не удалось подготовить файл для записи"
            return
        }
        videoCapture = VideoNoteCapture(context, file) { duration, error ->
            videoCapture = null
            sendError = error
            if (duration != null) {
                enqueueRecording("Не удалось сохранить видеокружок") { attachment.copy(size = file.length()) }
            }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            micDenied = false
            sendError = "Удерживай микрофон, чтобы начать запись"
        } else {
            android.util.Log.i("SalomVoice", "Microphone permission was denied")
            micDenied = true
            sendError = "Для голосовых сообщений разреши доступ к микрофону"
        }
    }
    val microphoneAvailable by rememberUpdatedState(!busy && activeCall == null && draft.isBlank() && selected == null && editingMessage == null)
    val beginHold by rememberUpdatedState<() -> Boolean>({
        if (hasCallPermission(Manifest.permission.RECORD_AUDIO)) {
            startVoice()
            true
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            false
        }
    })
    val releaseHold by rememberUpdatedState<() -> Unit>({
        if (recording) finishVoice()
        else if (startingVoice) {
            cancelVoice()
            sendError = "Запиши хотя бы одну секунду"
        }
    })
    val startHold by rememberUpdatedState<() -> Unit>({ if (cameraMode) startVideoNote() else beginHold() })
    val finishHold by rememberUpdatedState<() -> Unit>({
        val capture = videoCapture
        if (capture != null) capture.stop(send = true) else releaseHold()
    })
    fun cancelRecording() {
        videoCapture?.stop(send = false)
        cancelVoice()
    }
    val abortHold by rememberUpdatedState<() -> Unit>({ cancelRecording() })
    DisposableEffect(lifecycle, recorder, audio) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) { cancelRecording(); audio.stop() } }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); cancelRecording(); audio.stop() }
    }
    androidx.activity.compose.BackHandler(recording || startingVoice || videoCapture != null) { cancelRecording() }
    LaunchedEffect(recording) {
        while (recording) {
            delay(120); recordTime = recorder.elapsed(); liveLevels = (liveLevels.takeLast(31) + recorder.sample())
            if (recordTime >= VoicePolicy.MAX_MS || recorder.reachedLimit) { finishVoice(); break }
        }
    }
    val choose: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            preparing = true; sendError = null; micDenied = false
            scope.launch {
                try { val prepared = media.prepare(uri); selected?.let { media.removeLocal(it) }; selected = prepared; uploaded = null }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { sendError = (failure as? DirectoryException)?.message ?: "Не удалось открыть файл" }
                finally { preparing = false }
            }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), choose)
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), choose)
    val choosePhotos: (List<android.net.Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            val previous = selected?.takeIf { it.isAlbumPhoto }?.photos.orEmpty()
            val remaining = 12 - previous.size
            sendError = if (uris.size > remaining) "В альбоме может быть до 12 фото" else null
            if (remaining > 0) {
                preparing = true
                scope.launch {
                    val prepared = mutableListOf<Attachment>()
                    var attached = false
                    try {
                        for (uri in uris.take(remaining)) {
                            val photo = media.prepare(uri, durable = true, optimizePhoto = true)
                            prepared += photo
                            if (!photo.isAlbumPhoto) throw DirectoryException("Для альбома выбери фото JPG, PNG, WebP или GIF")
                        }
                        if (previous.isEmpty()) selected?.let { media.removeLocal(it) }
                        val photos = previous + prepared
                        selected = photos.first().copy(extraPhotos = photos.drop(1))
                        uploaded = null
                        attached = true
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) {
                        sendError = (failure as? DirectoryException)?.message ?: "Не удалось открыть фотографии"
                    } finally {
                        if (!attached) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            prepared.forEach { media.removeLocal(it) }
                        }
                        preparing = false
                    }
                }
            }
        }
    }

    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12), choosePhotos)

    fun openLocationMap(id:String) {
        scope.launch {
            try {
                val point=directory.liveLocation(id)
                if(point.isNull("latitude") || point.isNull("longitude")) throw DirectoryException("Собеседник ещё не поделился первой точкой")
                val lat=point.getDouble("latitude"); val lon=point.getDouble("longitude")
                val uri=android.net.Uri.parse("geo:$lat,$lon?q=$lat,$lon")
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,uri))
            } catch(failure:Exception) { sendError=(failure as? DirectoryException)?.message ?: "Не удалось открыть карту" }
        }
    }

    var locationPermissionResult by remember { mutableStateOf<Boolean?>(null) }
    val locationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants -> locationPermissionResult=grants.values.any { it } }
    fun runLocationAction(action: String) {
        if (saved) { sendError="Для геопозиции открой чат с собеседником"; return }
        requestedLocationAction=action
        val fine=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        if(fine || coarse) {
            scope.launch {
                try {
                    sendError=null
                    val location=currentDeviceLocation(context)
                    if(action=="once") {
                        val sent=directory.sendLocationOnce(person.id,location.latitude,location.longitude)
                        runCatching { localCache.upsertMessages(person.id, listOf(sent)) }
                        messages=(messages+sent).distinctBy { it.remoteId }.sortedBy { it.remoteId }
                    } else {
                        val minutes=locationDuration.toIntOrNull()?.takeIf { it in 15..1440 } ?: throw DirectoryException("Укажи время от 15 до 1440 минут")
                        val (id,message)=directory.startLiveLocation(person.id,minutes)
                        runCatching { localCache.upsertMessages(person.id, listOf(message)) }
                        messages=(messages+message).distinctBy { it.remoteId }.sortedBy { it.remoteId }
                        val service=android.content.Intent(context,LiveLocationService::class.java).putExtra(LiveLocationService.EXTRA_ID,id).putExtra(LiveLocationService.EXTRA_PEER,person.name).putExtra(LiveLocationService.EXTRA_EXPIRES,System.currentTimeMillis()+minutes*60_000L)
                        androidx.core.content.ContextCompat.startForegroundService(context,service)
                    }
                    showLocationOptions=false
                } catch(failure:Exception) { sendError=(failure as? DirectoryException)?.message ?: "Не удалось получить геопозицию. Проверь GPS и повтори" }
            }
        } else locationPermission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION))
    }
    LaunchedEffect(locationPermissionResult) {
        when(locationPermissionResult) {
            true -> { locationPermissionResult=null; runLocationAction(requestedLocationAction) }
            false -> { locationPermissionResult=null; sendError="Разреши доступ к геопозиции, чтобы отправить её собеседнику" }
            null -> Unit
        }
    }

    LaunchedEffect(person.id) { if (!saved) PushNotifications.cancelChat(context, person.id) }

    LaunchedEffect(person.id) {
        if (!saved) {
            val (cachedMessages, state, queued) = localCache.snapshot(person.id)
            messages = cachedMessages
            queuedOutgoing = queued
            messageCursor = state?.messageCursor ?: cachedMessages.maxOfOrNull { it.remoteId } ?: 0L
            eventCursor = state?.eventCursor ?: 0L
            clearedThrough = state?.clearedThrough ?: 0L
            cacheReady = true
        }
    }

    LaunchedEffect(person.id, cacheReady) {
        if (!saved && cacheReady) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var backoff = 1_000L
            while (isActive) {
                val queued = latestOutgoing.firstOrNull { it.clientId !in blockedIds && it.clientId != pausedUploadId }
                if (queued != null && !latestSending) {
                    if (attemptQueued(queued)) backoff = 1_000L else backoff = (backoff * 2).coerceAtMost(30_000L)
                }
                delay(backoff)
            }
        }
    }

    LaunchedEffect(person.id, cacheReady) {
        if (!saved && cacheReady) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    var synchronized = false
                    try {
                        do {
                            val ownMessages = latestMessages.filter { it.mine && it.remoteId > 0 }
                            val firstPendingReceipt = ownMessages.firstOrNull { it.receipt != "read" }?.remoteId
                            val receiptCursor = firstPendingReceipt?.minus(1) ?: ownMessages.lastOrNull()?.remoteId ?: messageCursor
                            val batch = directory.messages(person.id, maxOf(messageCursor, clearedThrough), receiptCursor, eventCursor)
                            val nextCleared = maxOf(clearedThrough, batch.clearedThrough)
                            val refreshed = latestMessages.map { message -> if (message.mine) batch.receipts[message.remoteId]?.let { message.copy(receipt = it) } ?: message else message }
                            val merged = (refreshed.associateBy { it.remoteId } + batch.messages.associateBy { it.remoteId }).toMutableMap()
                            val changed = batch.messages.toMutableList()
                            val deletedIds = mutableListOf<Long>()
                            batch.events.forEach { event ->
                                when(event.kind) {
                                    "edit", "reaction" -> event.message?.let { merged[it.remoteId] = it; changed += it }
                                    "delete", "hide" -> { merged.remove(event.messageId); deletedIds += event.messageId }
                                }
                            }
                            val receiptUpdates = latestMessages.mapNotNull { old ->
                                batch.receipts[old.remoteId]?.takeIf { it != old.receipt }?.let { old.copy(receipt = it) }
                            }
                            changed += receiptUpdates
                            val nextEvent = maxOf(eventCursor, batch.events.lastOrNull()?.id ?: eventCursor)
                            val nextMessage = maxOf(messageCursor, nextCleared, batch.messages.lastOrNull()?.remoteId ?: 0)
                            val acknowledged = batch.messages.filter { it.mine }.mapNotNull { it.clientId }.distinct()
                            val removed = localCache.applySync(person.id, changed.filter { it.remoteId !in deletedIds }, deletedIds, nextMessage, nextEvent, nextCleared, acknowledged)
                            messageCursor = nextMessage
                            eventCursor = nextEvent
                            clearedThrough = maxOf(clearedThrough, nextCleared)
                            queuedOutgoing = queuedOutgoing.filterNot { it.clientId in acknowledged }
                            failedIds = failedIds - acknowledged.toSet()
                            blockedIds = blockedIds - acknowledged.toSet()
                            // Recheck the live list after Room yields so an HTTP acknowledgement cannot be lost.
                            val live = messages.filter { it.remoteId !in deletedIds && it.remoteId > clearedThrough }
                            messages = (live.associateBy { it.remoteId } + merged)
                                .values.filter { it.remoteId > clearedThrough }.sortedBy { it.remoteId }
                            removed.forEach { outgoing -> outgoing.attachment()?.let { runCatching { media.removeLocal(it) } } }
                        } while (batch.hasMore)
                        connectionError = null
                        synchronized = true
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: DirectoryException) { connectionError = failure.message }
                    catch (failure: Exception) {
                        android.util.Log.w("SalomMessage", "Chat sync failed", failure)
                        connectionError = "Не удалось обновить историю. Повторяем…"
                    }
                    finally { loading = false }
                    if (synchronized && realtimeConnected) syncRequests.receive()
                    else withTimeoutOrNull(1_500L) { syncRequests.receive() }
                }
            }
        }
    }
    LaunchedEffect(person.id) {
        if (!saved) lifecycle.repeatOnLifecycle(Lifecycle.State.CREATED) {
            var backoff = 1_000L
            while (isActive) {
                try {
                    directory.realtime(person.id).collect { event ->
                        if (event.connected) {
                            realtimeConnected = true
                            backoff = 1_000L
                            syncRequests.trySend(Unit) // Fetch anything missed before the socket became ready.
                        } else when (event.type) {
                            "message" -> {
                                val incoming = event.message
                                if (event.peerId == person.id && incoming != null && !incoming.mine &&
                                    incoming.remoteId > clearedThrough && messages.none { it.remoteId == incoming.remoteId }) {
                                    updatePeerTyping(false)
                                    messages = (messages + incoming).sortedBy { it.remoteId }
                                    android.util.Log.d("SalomMessage", "id=${incoming.clientId} stage=websocket_visible")
                                }
                                syncRequests.trySend(Unit)
                            }
                            "sync" -> syncRequests.trySend(Unit)
                            "typing" -> if (event.peerId == person.id) updatePeerTyping(event.typing == true)
                            "presence" -> peerOnline = event.online ?: false
                            "call_invite" -> if (event.callId != null && event.peerId == person.id && activeCall == null) {
                                if (CallSessionManager.incoming(event.callId) || CallSessionManager.current(event.callId) == CallSessionManager.State.RINGING)
                                    activeCall = CallPresentation(event.callId, person.id, event.callerName ?: person.name, true, "incoming", event.video)
                            }
                            "call_state" -> {
                                if (event.state == "missed" && event.peerId == person.id && !saved) {
                                    val n = missedCalls + 1
                                    missedCalls = n
                                    store.save("missed_" + person.id, n.toString())
                                }
                                if (event.callId == activeCall?.callId && event.state != null) {
                                if (event.state == "accepted" && activeCall?.incoming == false && CallSessionManager.accept(event.callId.orEmpty())) {
                                    activeCall = activeCall?.copy(state = "connecting")
                                    scope.launch { runCatching { directory.updateCall(event.callId.orEmpty(), "heartbeat") } }
                                    if (engineReady) callEngine?.createOffer()
                                } else if (event.state in setOf("declined", "cancelled", "ended", "missed")) {
                                    PushNotifications.cancelCall(context, event.callId.orEmpty())
                                    CallSessionManager.end(event.callId.orEmpty())
                                    callEngine?.close(); callEngine = null; activeCall = null
                                    engineReady = false
                                    pendingCallSignals = emptyList()
                                    onCallIntentHandled()
                                }
                                }
                            }
                            "call_signal" -> if (event.callId == activeCall?.callId && event.signalKind != null && event.signalPayload != null) {
                                val engine = callEngine
                                if (engine == null || !engineReady) {
                                    if (pendingCallSignals.size < 128) pendingCallSignals = pendingCallSignals + (event.signalKind to event.signalPayload)
                                }
                                else engine.receive(event.signalKind, event.signalPayload)
                            }
                            "closed", "disconnected" -> { realtimeConnected = false; syncRequests.trySend(Unit) }
                        }
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { }
                realtimeConnected = false
                updatePeerTyping(false)
                syncRequests.trySend(Unit)
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000L)
            }
        }
    }
    LaunchedEffect(person.id, realtimeConnected) {
        if (!saved) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (realtimeConnected) awaitCancellation()
            while (isActive) {
                try { peerOnline = directory.peerOnline(person.id) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { peerOnline = false }
                delay(5_000)
            }
        }
    }
    LaunchedEffect(person.id, realtimeConnected, pendingReactions) {
        if (!saved && realtimeConnected && pendingReactions.isNotEmpty()) {
            delay(600)
            pendingReactions.toList().forEach { (id, reaction) ->
                runCatching { directory.setReaction(id, reaction) }
                    .onSuccess {
                        messages = messages.map { if (it.remoteId == id) it.copy(myReaction = reaction) else it }
                        pendingReactions = pendingReactions - id
                        syncRequests.trySend(Unit)
                    }
            }
        }
    }
    LaunchedEffect(person.id, realtimeConnected) {
        if (!saved) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (realtimeConnected) awaitCancellation()
            while (isActive) {
                try { updatePeerTyping(directory.peerTyping(person.id)) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { updatePeerTyping(false) }
                delay(1_000)
            }
        }
    }
    LaunchedEffect(person.id) {
        if (!saved) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { (composerTyping && draft.isNotBlank()) to realtimeConnected }.distinctUntilChanged().collectLatest { (typing, connected) ->
                do {
                    if (connected) directory.sendRealtimeTyping(person.id, typing)
                    else try { directory.setTyping(person.id, typing) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { }
                    if (typing) delay(2_000)
                } while (typing)
            }
        }
    }
    LaunchedEffect(composerEditedAt) {
        if (composerEditedAt > 0) {
            delay(3_500)
            composerTyping = false
        }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }
    val send: () -> Unit = {
        val text = draft.trim()
        val attachment = selected
        val editing = editingMessage
        if ((text.isNotEmpty() || attachment != null) && !busy) {
            val sentRevision = draftRevision
            composerTyping = false
            if (attachment != null && audio.activeId == attachment.id) audio.stop()
            sending = true; sendError = null; micDenied = false
            val quote = replyingTo
            val clientId = UUID.randomUUID().toString()
            val queuedStarted = android.os.SystemClock.elapsedRealtime()
            scope.launch {
                try {
                    if (editing != null && !saved) {
                        val changed = directory.editMessage(editing.remoteId, text)
                        runCatching { localCache.upsertMessages(person.id, listOf(changed)) }
                        messages = messages.map { if (it.remoteId == changed.remoteId) changed else it }
                    } else if (saved) {
                        val local = attachment?.let { media.saveLocal(it) }
                        val now = System.currentTimeMillis()
                        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now))
                        val sent = Message(text, true, time, attachment = local, savedAt = now / 1000)
                        messages = messages + sent
                        store.saveMessages(person.id, messages)
                    } else {
                        val queued = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            val queuedAttachment = attachment?.let { media.persistForQueue(it) }
                            CachedOutgoing.create(clientId, person.id, text, System.currentTimeMillis(), queuedAttachment,
                                quote?.remoteId, if (quote?.mine == true) "Вы" else person.name, quote?.let(::replyPreview))
                                .also { localCache.enqueue(it) }
                        }
                        queuedOutgoing = queuedOutgoing + queued
                        android.util.Log.d("SalomMessage", "id=$clientId stage=outbox_visible elapsed_ms=${android.os.SystemClock.elapsedRealtime() - queuedStarted}")
                        if (draftRevision == sentRevision) draft = ""
                        selected = null; uploaded = null; replyingTo = null
                        attemptQueued(queued, sendingClaimed = true)
                    }
                    if (saved || editing != null) {
                        editingMessage = null
                        if (draftRevision == sentRevision) draft = ""
                        selected = null; uploaded = null; replyingTo = null
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { sendError = (failure as? DirectoryException)?.message ?: "Не удалось отправить. Попробуй снова" }
                finally { sending = false }
            }
        }
    }
    val dark = SalomTheme.isDark
    val chatAccent = MaterialTheme.colorScheme.primary
    val chatSurface = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) .94f else .96f)
    val call = activeCall
    val dismissComposerFocus = Modifier.pointerInput(focusManager, keyboard) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var wasTap = true
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (event.changes.size > 1 || (change.position - down.position).getDistance() > viewConfiguration.touchSlop)
                    wasTap = false
                if (!change.pressed && wasTap && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                    focusManager.clearFocus()
                    keyboard?.hide()
                }
            } while (change.pressed)
        }
    }
    LaunchedEffect(call?.callId) { if (call != null) cancelRecording() }
    var minimizedCall by remember(call?.callId) { mutableStateOf(false) }
    var connectedAt by remember(call?.callId) { mutableLongStateOf(0L) }
    var callDuration by remember(call?.callId) { mutableStateOf<String?>(null) }
    LaunchedEffect(call?.callId, call?.state) {
        if (call?.state == "connected" && connectedAt == 0L) connectedAt = android.os.SystemClock.elapsedRealtime()
        if (call?.state == "incoming" || call?.state == "failed") minimizedCall = false
        while (connectedAt != 0L && (call?.state == "connected" || call?.state == "reconnecting")) {
            callDuration = audioTime(android.os.SystemClock.elapsedRealtime() - connectedAt)
            delay(1_000)
        }
    }
    androidx.activity.compose.BackHandler(call != null && minimizedCall) { minimizedCall = false }
    Box(Modifier.fillMaxSize().salomWallpaper(wallpaperId, dark)) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 2.dp)
                .surfacePanel(RoundedCornerShape(20.dp)).heightIn(min = 52.dp).padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChatHeaderAction("back", "Назад") { if (recording || startingVoice || videoCapture != null) cancelRecording() else onBack() }
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !saved && !busy, role = Role.Button, onClickLabel = "Открыть профиль") {
                    showPeerProfile = true
                }, verticalAlignment = Alignment.CenterVertically) {
            Avatar(person, size = 30)
            Column(Modifier.weight(1f).padding(start = 7.dp, end = 3.dp)) {
                Text(person.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.5.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = when {
                    saved -> "Только для тебя"
                    peerOnline -> "в сети"
                    else -> "не в сети"
                }
                Text(status, color = if (!saved && peerOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            }
            if (!saved) {
                ChatHeaderAction("video", "Видеозвонок", enabled = !busy) { startOutgoingCall(true) }
                ChatHeaderAction("phone", "Аудиозвонок", enabled = !busy) { startOutgoingCall(false) }
            }
            Box {
                ChatHeaderAction("menu", "Меню диалога", enabled = !busy) { menu = true }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Фон чата") }, onClick = { menu = false; showWallpapers = true })
                    DropdownMenuItem(text = { Text("Очистить диалог") }, onClick = { menu = false; confirmClear = true })
                }
            }
        }
        if (call != null && minimizedCall) {
            FilledTonalButton(onClick = { minimizedCall = false },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                Text(callDuration?.let { "Вернуться к звонку · $it" } ?: "Вернуться к звонку")
            }
        }
        val error = sendError ?: connectionError
        if (error != null) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                if (micDenied) context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)))
                else {
                    val queued = queuedOutgoing.firstOrNull()
                    if (queued != null && !sending) {
                        pausedUploadId = null
                        scope.launch { attemptQueued(queued) }
                    }
                    else if (queued == null && (draft.isNotBlank() || selected != null)) send()
                    else { sendError = null; syncRequests.trySend(Unit) }
                }
            }) { Text(if (micDenied) "Настройки" else "Повторить", fontSize = 11.sp) }
        }
        if (uploadingId != null) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Загрузка ${(uploadProgress * 100).toInt()}%", fontSize = 12.sp)
                LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth(), color = SalomAccent)
            }
            TextButton(onClick = {
                pausedUploadId = uploadingId
                transferJob?.cancel()
            }) { Text("Отмена") }
        }
        AnimatedVisibility(visible = missedCalls > 0 && !missedSeen,
            enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { -it },
            exit = fadeOut(tween(180))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp)).background(chatSurface.copy(alpha = .9f))
                .clickable { missedSeen = true; store.save("missed_" + person.id, "0"); missedCalls = 0 }
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChatGlyph("phone", MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(if (missedCalls == 1) "Пропущенный звонок" else "Пропущенные звонки ($missedCalls)",
                    modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                Text("Скрыть", color = SalomAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (messages.isEmpty() && queuedOutgoing.isEmpty() && !peerTyping) Box(
            Modifier.weight(1f).fillMaxWidth().then(dismissComposerFocus), contentAlignment = Alignment.Center
        ) {
            if (loading) {
                val shimmer by rememberInfiniteTransition(label = "chat-skeleton").animateFloat(
                    initialValue = 0.4f, targetValue = 0.85f,
                    animationSpec = infiniteRepeatable<Float>(tween(700), RepeatMode.Reverse), label = "chat-skeleton-alpha")
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(6) { index ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (index % 2 == 0) Arrangement.End else Arrangement.Start) {
                            Box(Modifier.width(if (index % 2 == 0) 220.dp else 180.dp).height(54.dp)
                                .clip(RoundedCornerShape(17.dp)).background(chatSurface.copy(alpha = shimmer)))
                        }
                    }
                }
            }
            else Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (saved) "Избранное" else "Начни с «Салом»", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(if (saved) "Сообщения и файлы для себя" else "Напиши сообщение или отправь фото", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        } else LazyColumn(state = listState, reverseLayout = true,
            modifier = Modifier.weight(1f).fillMaxWidth().then(dismissComposerFocus),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)) {
            item(key = "peer-typing") {
                AnimatedVisibility(visible = peerTyping && !saved,
                    enter = fadeIn(tween(150)) + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom)) {
                    Row(Modifier.clip(RoundedCornerShape(17.dp, 17.dp, 17.dp, 5.dp))
                        .background(chatSurface).padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        TypingDots()
                        Spacer(Modifier.width(6.dp))
                        Text("Печатает…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
            items(queuedOutgoing.asReversed(), key = { "queued-${it.clientId}" }) { queued ->
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val bubbleWidth = maxWidth * .82f
                    val status = when (queued.clientId) {
                        sendingId -> "pending"
                        in failedIds -> "failed"
                        else -> "queued"
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        ChatMessage(queued.toMessage(status), bubbleWidth, media, audio, false, peerName = person.name,
                            onPreview = { previewAttachment = it })
                        if (status == "failed") TextButton(enabled = !sending, onClick = {
                            if (pausedUploadId == queued.clientId) pausedUploadId = null
                            blockedIds = blockedIds - queued.clientId
                            scope.launch { attemptQueued(queued) }
                        }) { Text("Повторить отправку") }
                    }
                }
            }
            itemsIndexed(messages.asReversed(), key = { index, message ->
                if (message.remoteId > 0) "remote-${message.remoteId}" else "local-${messages.lastIndex - index}"
            }) { index, message ->
                val newer = if (index > 0) messages[messages.lastIndex - index + 1] else null
                var actionMenu by remember { mutableStateOf<MessageMenuMode?>(null) }
                val canReact = !saved && message.remoteId > 0
                BoxWithConstraints(Modifier.animateItem(fadeOutSpec = null).fillMaxWidth()) {
                    ChatMessage(message, maxWidth * .82f, media, audio, newer != null && newer.mine == message.mine && newer.time == message.time,
                        onLongPress = { actionMenu = MessageMenuMode.ACTIONS },
                        onReact = if (canReact) ({ actionMenu = MessageMenuMode.REACTIONS }) else null,
                        onPreview = { previewAttachment = it },
                        onLocation = { openLocationMap(it) }, peerName = person.name, onQuote = { quoteId ->
                            val index = messages.asReversed().indexOfFirst { it.remoteId == quoteId }
                            if (index < 0) sendError = "Исходное сообщение недоступно в загруженной истории."
                            else scope.launch { listState.animateScrollToItem(index + queuedOutgoing.size + 1) }
                        }, actionsMenu = {
                            val photo = message.attachment?.takeIf { Build.VERSION.SDK_INT >= 29 && SalomPhotos.galleryMime(it.mime) }
                            MessageActionsMenu(
                                mode = actionMenu,
                                onDismiss = { actionMenu = null },
                                currentReaction = message.myReaction,
                                onReact = if (canReact) ({ emoji ->
                                    actionMenu = null
                                    reactToMessage(message, emoji)
                                }) else null,
                                onReply = { replyingTo = message; editingMessage = null; actionMenu = null },
                                onCopy = if (message.text.isNotBlank()) ({
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Сообщение", message.text))
                                    actionMenu = null
                                }) else null,
                                onSave = if (photo != null) ({
                                    actionMenu = null
                                    scope.launch {
                                        try {
                                            media.savePhoto(photo)
                                            android.widget.Toast.makeText(context, "Фото сохранено в галерею SALOM", android.widget.Toast.LENGTH_SHORT).show()
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (_: Exception) { sendError = "Не удалось сохранить фото" }
                                    }
                                }) else null,
                                onEdit = if (message.mine && message.attachment == null) ({
                                    editingMessage = message
                                    replyingTo = null
                                    draft = message.text
                                    selected = null
                                    uploaded = null
                                    actionMenu = null
                                }) else null,
                                onDelete = { confirmDeleteMessage = message; actionMenu = null },
                            )
                        })
                }
            }
        }

        selected?.let { attachment ->
            if (attachment.extraPhotos.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
                    .horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    attachment.photos.forEach { photo ->
                        key(photo.id) {
                            Box {
                                SelectedAttachmentPreview(photo, media)
                                Box(Modifier.align(Alignment.TopEnd).background(chatSurface.copy(alpha = .9f), CircleShape)) {
                                    ChatAction("close", "Убрать фото", enabled = !busy) {
                                        val kept = attachment.photos.filterNot { it.id == photo.id }
                                        selected = kept.first().copy(extraPhotos = kept.drop(1))
                                        scope.launch { media.removeLocal(photo) }
                                    }
                                }
                            }
                        }
                    }
                }
            } else Row(Modifier.padding(horizontal=8.dp,vertical=3.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chatSurface).padding(start=7.dp,top=5.dp,bottom=5.dp), verticalAlignment=Alignment.CenterVertically) {
                if (attachment.kind == "voice") Box(Modifier.weight(1f)) { AudioBubble(attachment,audio,if (dark) Color(0xFFE7E7E7) else Ink) }
                else {
                    if (attachment.mime.startsWith("image/")) SelectedAttachmentPreview(attachment, media)
                    Column(Modifier.weight(1f).padding(start=if (attachment.mime.startsWith("image/")) 8.dp else 2.dp)) {
                        Text(attachment.name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=12.sp,lineHeight=16.sp)
                        Text(if(sending) "Загрузка ${(uploadProgress * 100).toInt().coerceIn(0,100)}%" else fileSize(attachment.size),fontSize=10.sp,lineHeight=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if (sending) LinearProgressIndicator(progress={uploadProgress},modifier=Modifier.fillMaxWidth().padding(top=3.dp),color=SalomAccent,trackColor=SalomAccent.copy(alpha=.18f))
                    }
                }
                ChatAction("close","Убрать вложение",enabled=!busy) { audio.stop(); scope.launch { media.removeLocal(attachment); selected=null; uploaded=null } }
            }
        }
        (editingMessage ?: replyingTo)?.let { quote ->
            Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chatSurface).padding(start = 10.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(2.dp).heightIn(min = 28.dp).background(SalomAccent))
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(if (editingMessage != null) "Редактирование" else if (quote.mine) "Ответ себе" else "Ответ ${person.name}", fontSize = 11.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(replyPreview(quote), fontSize = 12.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ChatAction("close", "Отменить") { if(editingMessage!=null) { editingMessage=null; draft="" } else replyingTo = null }
            }
        }
        if (preparing || clearing) LinearProgressIndicator(Modifier.fillMaxWidth(),color=SalomAccent)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.Bottom) {
            val inputShape = RoundedCornerShape(23.dp)
            val composerBorder by animateColorAsState(
                if (composerFocused && !recording) chatAccent.copy(alpha = .62f) else
                    if (dark) Color.White.copy(alpha = .09f) else Color.Black.copy(alpha = .07f),
                animationSpec = tween(180), label = "composer-focus")
            Box(Modifier.weight(1f).animateContentSize(tween(170)).heightIn(min = 46.dp).surfacePanel(inputShape)
                .border(.7.dp, composerBorder, inputShape), contentAlignment = Alignment.CenterStart) {
                // Keep the editor's input session alive while the recording controls cover it.
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp)
                        .graphicsLayer { alpha = if (recording) 0f else 1f }
                        .then(if (recording) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(draft, {
                        if (!startingVoice && !recording) {
                            draft = it.take(4000)
                            draftRevision++
                            composerTyping = draft.isNotBlank()
                            composerEditedAt = android.os.SystemClock.elapsedRealtime()
                        }
                    }, enabled = !clearing && videoCapture == null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier.weight(1f).onFocusChanged { composerFocused = it.isFocused }
                            .onPreviewKeyEvent { event ->
                                if (event.key != Key.Enter && event.key != Key.NumPadEnter || event.isShiftPressed) false
                                else {
                                    if (event.type == KeyEventType.KeyUp) send()
                                    true
                                }
                            }.padding(vertical = 8.dp),
                        textStyle = TextStyle(color = if (dark) Color(0xFFF1F1F1) else Ink, fontSize = 15.sp, lineHeight = 20.sp),
                        cursorBrush = SolidColor(chatAccent), maxLines = 4, decorationBox = { inner ->
                            Box {
                                val placeholderOpacity by animateFloatAsState(
                                    if (draft.isEmpty()) 1f else 0f, tween(120), label = "composer-placeholder")
                                if (placeholderOpacity > .01f) {
                                    Text(if (selected == null) "Сообщение" else "Подпись",
                                        modifier = Modifier.graphicsLayer { alpha = placeholderOpacity },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp,
                                        lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                inner()
                            }
                        })
                    Box {
                        ChatAction("attach","Прикрепить файл",enabled=!busy) { attachmentsMenu=true }
                    }
                }
                if (startingVoice || recording) {
                    // Block taps from reaching the editor without requesting focus or opening the keyboard.
                    Box(Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    })
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = recording, enter = fadeIn(tween(120)), exit = ExitTransition.None,
                ) {
                    VoiceRecordingPanel(recordTime, liveLevels, onCancel = { cancelVoice() })
                }
            }
                    val hasContent=draft.isNotBlank() || selected!=null
                    val waiting=sending || preparing || clearing || startingVoice
                    val action = when {
                        waiting || videoCapture?.finalizing == true -> "busy"
                        recording -> "holding"
                        hasContent -> "send"
                        cameraMode -> "video"
                        else -> "mic"
                    }
                    Box(Modifier.padding(end = 3.dp).size(42.dp)
                        // Keep the same pointer target when the recording controls appear.
                        .pointerInput(person.id) {
                            val swipeDistance = 64.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!microphoneAvailable || down.isConsumed) return@awaitEachGesture
                                down.consume()
                                val tapped = withTimeoutOrNull(320L) {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                            ?: return@withTimeoutOrNull false
                                        if (change.isConsumed || down.position.x - change.position.x >= swipeDistance) {
                                            return@withTimeoutOrNull false
                                        }
                                        change.consume()
                                        if (!change.pressed) return@withTimeoutOrNull true
                                    }
                                    @Suppress("UNREACHABLE_CODE")
                                    false
                                }
                                if (tapped != null) {
                                    if (tapped) cameraMode = !cameraMode
                                    return@awaitEachGesture
                                }
                                var released = false
                                try {
                                    startHold()
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        val gesture = VoicePolicy.holdAction(
                                            down.position.x - change.position.x, swipeDistance, change.pressed, change.isConsumed
                                        )
                                        change.consume()
                                        when (gesture) {
                                            VoiceHoldAction.RELEASE -> { released = true; finishHold(); break }
                                            VoiceHoldAction.CANCEL -> break
                                            VoiceHoldAction.CONTINUE -> Unit
                                        }
                                    }
                                } finally {
                                    if (!released) abortHold()
                                }
                            }
                        }
                        .clip(CircleShape).background(SalomAccent.copy(alpha=if(waiting) .65f else 1f))
                        .then(if (action == "send") Modifier.clickable(role = Role.Button, onClick = send) else Modifier)
                        .semantics { contentDescription=when(action){
                            "mic" -> "Нажми для смены режима, удерживай для голосового"
                            "video" -> "Нажми для микрофона, удерживай для видеокружка"
                            "holding" -> "Отпусти для отправки голосового"
                            "busy" -> "Обработка сообщения"
                            else -> "Отправить"
                        } },contentAlignment=Alignment.Center) {
                        AnimatedContent(action,transitionSpec={ (fadeIn(tween(140))+scaleIn(initialScale=.6f,animationSpec=tween(160))) togetherWith (fadeOut(tween(90))+scaleOut(targetScale=.65f,animationSpec=tween(100))) },label="microphone-send") { mode ->
                            if(mode=="busy") CircularProgressIndicator(Modifier.size(17.dp),strokeWidth=2.dp,color=Ink)
                            else ChatGlyph(if (mode == "holding") "mic" else mode, Ink)
                        }
                    }
        }
    }

        videoCapture?.let { capture ->
            VideoNotePreview(capture, LocalLifecycleOwner.current, Modifier.align(Alignment.Center))
        }
    }

    if (confirmClear) AlertDialog(onDismissRequest = { if (!clearing) confirmClear = false }, title = { Text("Очистить диалог?") }, text = { Text(if (saved) "Все сообщения и файлы из Избранного будут удалены с этого телефона." else "Все сообщения этого диалога будут скрыты у тебя на всех устройствах. У собеседника история останется.") }, confirmButton = {
        TextButton(enabled = !clearing, onClick = {
            audio.stop(); clearing = true; sendError = null
            scope.launch {
                try {
                    if (saved) { val removed = messages; kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.clearMessages(person.id) }; messages = emptyList(); removed.forEach { it.attachment?.let { attachment -> media.removeLocal(attachment) } } }
                    else {
                        clearedThrough = maxOf(clearedThrough, directory.clearConversation(person.id))
                        runCatching { localCache.deleteThrough(person.id, clearedThrough) }
                        val queued = localCache.queuedMessages(person.id)
                        localCache.clearQueued(person.id)
                        queuedOutgoing = emptyList()
                        queued.mapNotNull { it.attachment() }.forEach { media.removeLocal(it) }
                        val old = messages.filter { it.remoteId <= clearedThrough }
                        messages = messages.filter { it.remoteId > clearedThrough }
                        old.forEach { it.attachment?.let { attachment -> media.removeLocal(attachment) } }
                        syncRequests.trySend(Unit)
                    }
                    confirmClear = false
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { sendError = (failure as? DirectoryException)?.message ?: "Не удалось очистить диалог"; confirmClear = false }
                finally { clearing = false }
            }
        }) { Text("Очистить", color = MaterialTheme.colorScheme.error) }
    }, dismissButton = { TextButton(enabled = !clearing, onClick = { confirmClear = false }) { Text("Отмена") } })

    if (showWallpapers) AlertDialog(
        onDismissRequest = { showWallpapers = false },
        title = { Text("Фон чата") },
        text = {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                chatWallpaperChoices.forEach { (id, name) ->
                    Column(Modifier.width(88.dp).clip(RoundedCornerShape(13.dp)).clickable {
                        onWallpaperChange(id); showWallpapers = false
                    }.padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val shape = RoundedCornerShape(11.dp)
                        Box(Modifier.fillMaxWidth().height(132.dp).clip(shape).salomWallpaper(id, dark)
                            .then(if (wallpaperId == id) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier))
                        Text(if (wallpaperId == id) "$name ✓" else name, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp), color = if (wallpaperId == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showWallpapers = false }) { Text("Готово") } }
    )

    if (attachmentsMenu) AttachmentSheet(
        onDismiss = { attachmentsMenu = false },
        onPhoto = { attachmentsMenu = false; choosePhotos(listOf(it)) },
        openPicker = {
            attachmentsMenu = false
            pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        openVideos = { attachmentsMenu = false; pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
        openFiles = { attachmentsMenu = false; pickFile.launch(arrayOf("*/*")) },
        openLocation = { attachmentsMenu = false; showLocationOptions = true }
    )

    if(showLocationOptions) AlertDialog(onDismissRequest={showLocationOptions=false},title={Text("Геопозиция")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Отправь точку или показывай, где ты находишься. Живую передачу можно остановить в уведомлении.",fontSize=13.sp,lineHeight=18.sp)
            OutlinedTextField(locationDuration,{locationDuration=it.filter(Char::isDigit).take(4)},label={Text("Время, минут")},supportingText={Text("От 15 минут до 1440 минут (24 часа)")},singleLine=true,keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
        }
    },confirmButton={Column(horizontalAlignment=Alignment.End) {
        TextButton(onClick={runLocationAction("once")}) { Text("Отправить место сейчас") }
        TextButton(onClick={runLocationAction("live")}) { Text("Начать передачу") }
    }},dismissButton={TextButton(onClick={showLocationOptions=false}) { Text("Отмена") }})

    if (showPeerProfile && activeCall == null) {
        PeerProfileDialog(person, directory, peerOnline, onDismiss = { showPeerProfile = false })
    }
    if (activeCall == null) previewAttachment?.let { attachment ->
        AttachmentViewer(attachment, media, onClose = { previewAttachment = null })
    }

    confirmDeleteMessage?.let { target ->
        AlertDialog(onDismissRequest={confirmDeleteMessage=null},title={Text("Удалить сообщение?")},text={Text(if(target.mine) "Можно удалить только у себя или у обоих участников." else "Сообщение будет скрыто только у тебя.")},
            confirmButton={Row { TextButton(onClick={
                val snapshot=target; confirmDeleteMessage=null
                scope.launch { try { if(!saved && snapshot.remoteId>0) directory.deleteMessage(snapshot.remoteId,false); messages=messages.filterNot { it.remoteId==snapshot.remoteId }; if(saved) store.saveMessages(person.id,messages) }
                    catch(failure:Exception){sendError=(failure as? DirectoryException)?.message ?: "Не удалось удалить сообщение"} }
            }) { Text("У себя") }; if(target.mine && !saved) TextButton(onClick={
                val snapshot=target; confirmDeleteMessage=null
                scope.launch { try { directory.deleteMessage(snapshot.remoteId,true); messages=messages.filterNot { it.remoteId==snapshot.remoteId } }
                    catch(failure:Exception){sendError=(failure as? DirectoryException)?.message ?: "Не удалось удалить сообщение"} }
            }) { Text("У всех") } } },dismissButton={TextButton(onClick={confirmDeleteMessage=null}) { Text("Отмена") }})
    }

    if (call != null && (!minimizedCall || call.state == "incoming" || call.state == "failed")) key(call.callId) {
        val status = if (call.state == "reconnecting") "Восстанавливаем соединение…" else callError ?: when (call.state) {
            "incoming" -> if (call.video) "Входящий видеозвонок" else "Входящий аудиозвонок"
            "ringing" -> "Вызов…"
            "connecting" -> "Подключение…"
            "connected" -> if (call.video) "Видеозвонок" else "Аудиозвонок"
            "failed" -> "Связь не установлена"
            else -> "Звонок"
        }
        val engine = callEngine
        val incoming = call.state == "incoming"
        val endAction = when (call.state) {
            "incoming" -> "decline"
            "ringing" -> "cancel"
            else -> "end"
        }
        CallScreen(
            person.copy(name = call.peerName), status, callDuration, engine,
            showVideo = engineReady && call.video && engine != null,
            muted = callMuted, speaker = callSpeaker, camera = callVideoEnabled,
            actions = CallScreenActions(
                minimize = if (incoming || call.state == "failed") null else ({ minimizedCall = true }),
                end = { endCall(endAction) },
                answer = if (incoming) ({ acceptIncomingCall(call) }) else null,
                answerVideo = if (incoming && call.video) ({ acceptIncomingCall(call, true) }) else null,
                mic = engine?.let { { callMuted = !callMuted; it.setMuted(callMuted) } },
                speaker = engine?.let { { callSpeaker = !callSpeaker; it.setSpeaker(callSpeaker) } },
                camera = engine?.takeIf { it.hasLocalVideo }?.let {
                    { callVideoEnabled = !callVideoEnabled; it.setVideoEnabled(callVideoEnabled) }
                },
                switchCamera = engine?.takeIf { it.canSwitchCamera }?.let {
                    { it.switchCamera { callError = "Не удалось переключить камеру" } }
                }
            )
        )
    }
}

@Composable
private fun SelectedAttachmentPreview(attachment: Attachment, media: MediaFiles) {
    var bitmap by remember(attachment.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(attachment.id) { bitmap = runCatching { media.bitmap(attachment) }.getOrNull() }
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(SalomAccent.copy(alpha=.15f)),contentAlignment=Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) } ?: Text("▧",fontSize=20.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun fileSize(bytes: Long): String = if (bytes >= 1024 * 1024) String.format(java.util.Locale.getDefault(), "%.1f МБ", bytes / (1024.0 * 1024.0)) else "${(bytes + 1023) / 1024} КБ"

private suspend fun currentDeviceLocation(context: android.content.Context): android.location.Location = kotlinx.coroutines.withTimeout(15_000) {
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        val fine=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarse=androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
        if(!fine && !coarse) throw DirectoryException("Разреши доступ к геопозиции")
        val manager=context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val providers=listOf(android.location.LocationManager.NETWORK_PROVIDER,android.location.LocationManager.GPS_PROVIDER).filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val cached=providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if(cached!=null && System.currentTimeMillis()-cached.time<120_000) return@withContext cached
        val provider=providers.firstOrNull() ?: throw DirectoryException("Включи геолокацию на телефоне и попробуй снова")
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            val listener=object:android.location.LocationListener {
                override fun onLocationChanged(location:android.location.Location) { if(continuation.isActive) continuation.resumeWith(Result.success(location)) }
            }
            continuation.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
            try { manager.requestSingleUpdate(provider,listener,android.os.Looper.getMainLooper()) }
            catch (_:SecurityException) { continuation.resumeWith(Result.failure(DirectoryException("Нет разрешения на геопозицию"))) }
        }
    }
}

private fun replyPreview(message: Message): String = message.text.ifBlank {
    when {
        message.attachment?.kind == "voice" -> "Голосовое сообщение"
        message.attachment?.mime?.startsWith("image/") == true -> "Фото"
        message.attachment?.mime?.startsWith("video/") == true -> "Видео"
        message.attachment != null -> message.attachment.name
        else -> "Сообщение"
    }
}

@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing-dots")
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(.25f, 1f, infiniteRepeatable(tween(420, delayMillis = index * 140), RepeatMode.Reverse), label = "typing-dot-$index")
            Box(Modifier.padding(end = 3.dp).size(4.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
internal fun AttachmentBubble(
    attachment: Attachment, media: MediaFiles, contentColor: Color, maxWidth: androidx.compose.ui.unit.Dp,
    onLongPress: (() -> Unit)?, onPreview: ((Attachment) -> Unit)?, photoMeta: (@Composable () -> Unit)?
) {
    val scope = rememberCoroutineScope()
    var bitmap by remember(attachment.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(attachment.id) { mutableStateOf(false) }
    var error by remember(attachment.id) { mutableStateOf<String?>(null) }
    var openJob by remember(attachment.id) { mutableStateOf<Job?>(null) }
    var downloadProgress by remember(attachment.id) { mutableFloatStateOf(0f) }
    var attempt by remember { mutableIntStateOf(0) }
    val preview = attachment.previewKind()
    val photo = preview == PreviewKind.PHOTO
    LaunchedEffect(attachment.id, attempt) {
        if (photo) {
            loading = true
            downloadProgress = 0f
            try {
                bitmap = media.preview(attachment, 640) { downloadProgress = it } ?: throw DirectoryException("Не удалось открыть фото")
                error = null
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = "Нажми, чтобы повторить" }
            finally { loading = false }
        }
    }
    val color = contentColor
    val open: () -> Unit = open@{
        if (photo && error != null && bitmap == null) {
            attempt++
            return@open
        }
        if (preview != null && onPreview != null) {
            onPreview(attachment)
            return@open
        }
        if (loading) return@open
        openJob = scope.launch {
            loading = true; error = null; downloadProgress = 0f
            try { media.open(attachment) { downloadProgress = it } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = (failure as? DirectoryException)?.message ?: "Не удалось открыть файл" }
            finally { loading = false; openJob = null }
        }
    }
    Column(Modifier.widthIn(max = minOf(maxWidth, 248.dp))
        .combinedClickable(role = Role.Button, onLongClick = onLongPress, onClick = open)
        .padding(bottom = if (photo) 0.dp else 3.dp)) {
        val image = bitmap
        if (image != null) {
            val ratio = image.width.toFloat() / image.height
            val width = minOf(maxWidth, 248.dp, 300.dp * ratio)
            Box(Modifier.size(width = width, height = width / ratio).clip(RoundedCornerShape(13.dp))) {
                Image(image.asImageBitmap(), contentDescription = attachment.name, modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit)
                photoMeta?.let { Box(Modifier.align(Alignment.BottomEnd)) { it() } }
            }
        }
        else Row(Modifier.padding(horizontal = if (photo) 10.dp else 0.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = color)
            else Text(if (attachment.mime.startsWith("video/")) "▶" else "↓", fontSize = 24.sp, lineHeight = 28.sp, color = color)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(max = 185.dp)) { Text(attachment.name, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = color); Text(fileSize(attachment.size), fontSize = 10.sp, lineHeight = 13.sp, color = color.copy(alpha = .65f)) }
        }
        if (loading) {
            MediaDownloadProgress(downloadProgress, color, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp))
            if (openJob != null) TextButton(onClick = { openJob?.cancel() }) { Text("Отмена", fontSize = 11.sp) }
        }
        if (photo && image == null) photoMeta?.let { Box(Modifier.align(Alignment.End)) { it() } }
        error?.let { Text(it, fontSize = 10.sp, color = color, modifier = Modifier.padding(horizontal = if (photo) 10.dp else 0.dp)) }
    }
}

@Composable
private fun ChatHeaderAction(kind: String, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp, 48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .065f), CircleShape),
            contentAlignment = Alignment.Center) {
            ChatGlyph(kind, MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .4f))
        }
    }
}

@Composable
internal fun ChatAction(kind: String, label: String, enabled: Boolean = true, compact: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(if (compact) 36.dp else 40.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        ChatGlyph(kind, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .4f))
    }
}

/** SVG-дуга (A) с rx==ry и rotation=0, аппроксимированная кубическими кривыми Безье. */
private fun Path.svgArc(
    x0: Float, y0: Float, rx: Float, ry: Float,
    x: Float, y: Float, largeArc: Boolean, sweep: Boolean
) {
    val dx = x - x0
    val dy = y - y0
    val d = kotlin.math.sqrt(dx * dx + dy * dy)
    if (d < 1e-4f || rx <= 0f || ry <= 0f) { lineTo(x, y); return }
    val r = (rx + ry) / 2f
    val l = d / 2f
    val h = kotlin.math.sqrt(kotlin.math.max(0f, r * r - l * l))
    val ux = dx / d
    val uy = dy / d
    val nx = -uy
    val ny = ux
    val sign = if (sweep != largeArc) 1f else -1f
    val cx = (x0 + x) / 2f + sign * h * nx
    val cy = (y0 + y) / 2f + sign * h * ny
    var theta1 = kotlin.math.atan2(y0 - cy, x0 - cx)
    var theta2 = kotlin.math.atan2(y - cy, x - cx)
    var delta = theta2 - theta1
    val twoPi = 2f * kotlin.math.PI.toFloat()
    if (sweep && delta < 0f) delta += twoPi
    if (!sweep && delta > 0f) delta -= twoPi
    val segments = kotlin.math.ceil(kotlin.math.abs(delta) / (kotlin.math.PI.toFloat() / 2f)).toInt().coerceAtLeast(1)
    val step = delta / segments
    var s = theta1
    var sx = x0
    var sy = y0
    repeat(segments) {
        val e = s + step
        val alpha = (4f / 3f) * kotlin.math.tan(step / 4f)
        val cosS = kotlin.math.cos(s); val sinS = kotlin.math.sin(s)
        val cosE = kotlin.math.cos(e); val sinE = kotlin.math.sin(e)
        val c1x = sx + alpha * r * (-sinS)
        val c1y = sy + alpha * r * cosS
        val ex = cx + r * cosE
        val ey = cy + r * sinE
        val c2x = ex - alpha * r * (-sinE)
        val c2y = ey - alpha * r * cosE
        cubicTo(c1x, c1y, c2x, c2y, ex, ey)
        s = e
        sx = ex
        sy = ey
    }
}
@Composable
internal fun ChatGlyph(kind: String, color: Color) {
    Canvas(Modifier.size(21.dp)) {
        val w = size.width; val h = size.height; val line = w * .075f
        when (kind) {
            "switch_camera" -> {
                drawRoundRect(color, Offset(w * .10f, h * .28f), Size(w * .80f, h * .52f),
                    androidx.compose.ui.geometry.CornerRadius(w * .10f), style = Stroke(line))
                drawPath(Path().apply {
                    moveTo(w*.31f,h*.27f); lineTo(w*.40f,h*.15f); lineTo(w*.60f,h*.15f); lineTo(w*.69f,h*.27f)
                    moveTo(w*.67f,h*.47f); lineTo(w*.70f,h*.61f); lineTo(w*.55f,h*.59f)
                    moveTo(w*.33f,h*.64f); lineTo(w*.30f,h*.50f); lineTo(w*.45f,h*.52f)
                }, color, style = Stroke(line))
                drawArc(color, 195f, 130f, false, Offset(w*.33f,h*.39f), Size(w*.34f,h*.32f), style = Stroke(line))
                drawArc(color, 15f, 130f, false, Offset(w*.33f,h*.39f), Size(w*.34f,h*.32f), style = Stroke(line))
            }
            "video" -> {
                drawRoundRect(color, Offset(w * .104f, h * .104f), Size(w * .792f, h * .792f),
                    androidx.compose.ui.geometry.CornerRadius(w * .25f), style = Stroke(line))
                drawCircle(color, w * .1875f, center, style = Stroke(line))
            }
            "phone" -> drawPath(Path().apply {
                moveTo(w * .19f, h * .10f)
                quadraticTo(w * .10f, h * .11f, w * .12f, h * .25f)
                cubicTo(w * .19f, h * .59f, w * .49f, h * .87f, w * .82f, h * .89f)
                quadraticTo(w * .91f, h * .90f, w * .91f, h * .80f)
                lineTo(w * .90f, h * .69f); lineTo(w * .68f, h * .60f)
                lineTo(w * .56f, h * .71f)
                quadraticTo(w * .40f, h * .64f, w * .29f, h * .44f)
                lineTo(w * .40f, h * .33f); lineTo(w * .32f, h * .11f); close()
            }, color)
            "mic" -> {
                drawRoundRect(color, Offset(w * .354f, h * .083f), Size(w * .292f, h * .542f),
                    androidx.compose.ui.geometry.CornerRadius(w * .146f), style = Stroke(line))
                val cup = Path().apply {
                    moveTo(w * .208f, h * .458f)
                    lineTo(w * .208f, h * .5f)
                    svgArc(w * .208f, h * .5f, w * (7f / 24f), h * (7f / 24f),
                        w * .792f, h * .5f, largeArc = false, sweep = false)
                    lineTo(w * .792f, h * .458f)
                }
                drawPath(cup, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawLine(color, Offset(w * .5f, h * .792f), Offset(w * .5f, h * .917f), line)
            }
            "speaker" -> {
                drawPath(Path().apply {
                    moveTo(w * .09f, h * .38f); lineTo(w * .29f, h * .38f); lineTo(w * .52f, h * .19f)
                    lineTo(w * .52f, h * .81f); lineTo(w * .29f, h * .62f); lineTo(w * .09f, h * .62f); close()
                }, color)
                drawArc(color, -52f, 104f, false, Offset(w * .37f, h * .29f), Size(w * .36f, h * .42f), style = Stroke(line))
                drawArc(color, -52f, 104f, false, Offset(w * .31f, h * .12f), Size(w * .60f, h * .76f), style = Stroke(line))
            }
            "play" -> drawPath(Path().apply { moveTo(w*.3f,h*.16f); lineTo(w*.8f,h*.5f); lineTo(w*.3f,h*.84f); close() },color)
            "pause" -> { drawRoundRect(color,Offset(w*.28f,h*.18f),Size(w*.15f,h*.64f),androidx.compose.ui.geometry.CornerRadius(w*.03f)); drawRoundRect(color,Offset(w*.57f,h*.18f),Size(w*.15f,h*.64f),androidx.compose.ui.geometry.CornerRadius(w*.03f)) }
            "stop" -> drawRoundRect(color,Offset(w*.23f,h*.23f),Size(w*.54f,h*.54f),androidx.compose.ui.geometry.CornerRadius(w*.08f))
            "menu" -> for (y in listOf(.22f, .5f, .78f)) drawCircle(color, w*.065f, Offset(w*.5f, h*y))
            "back" -> { drawLine(color, Offset(w*.65f,h*.2f), Offset(w*.35f,h*.5f), line); drawLine(color, Offset(w*.35f,h*.5f), Offset(w*.65f,h*.8f), line) }
            "close" -> { drawLine(color, Offset(w*.28f,h*.28f), Offset(w*.72f,h*.72f), line); drawLine(color, Offset(w*.72f,h*.28f), Offset(w*.28f,h*.72f), line) }
            "send" -> { drawPath(Path().apply { moveTo(w*.22f,h*.24f); lineTo(w*.83f,h*.5f); lineTo(w*.22f,h*.76f); lineTo(w*.34f,h*.5f); close() }, color); drawLine(Color.White.copy(alpha=.6f), Offset(w*.34f,h*.5f), Offset(w*.66f,h*.5f), w*.035f) }
            "attach" -> {
                val cx = w / 2f
                val cy = h / 2f
                val k = w / 24f * 1.15f
                fun tx(v: Float) = (v - 12f) * k + cx
                fun ty(v: Float) = (v - 12f) * k + cy
                drawPath(Path().apply {
                    moveTo(tx(8f), ty(13.5f))
                    lineTo(tx(14.5f), ty(7f))
                    svgArc(tx(14.5f), ty(7f), k * 2.5f, k * 2.5f, tx(18f), ty(10.5f), largeArc = false, sweep = true)
                    lineTo(tx(9.5f), ty(19f))
                    svgArc(tx(9.5f), ty(19f), k * 4f, k * 4f, tx(3.8f), ty(13.3f), largeArc = false, sweep = true)
                    lineTo(tx(13f), ty(4.1f))
                    svgArc(tx(13f), ty(4.1f), k * 5.5f, k * 5.5f, tx(20.8f), ty(11.9f), largeArc = false, sweep = true)
                    lineTo(tx(11.5f), ty(21.2f))
                }, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            else -> drawPath(Path().apply { moveTo(w*.37f,h*.61f); lineTo(w*.66f,h*.32f); cubicTo(w*.78f,h*.2f,w*.93f,h*.36f,w*.79f,h*.51f); lineTo(w*.43f,h*.86f); cubicTo(w*.18f,h*1.08f,-w*.03f,h*.76f,w*.17f,h*.55f); lineTo(w*.57f,h*.15f); cubicTo(w*.82f,-h*.1f,w*1.14f,h*.23f,w*.92f,h*.46f); lineTo(w*.53f,h*.85f) }, color, style = Stroke(line))
        }
    }
}
