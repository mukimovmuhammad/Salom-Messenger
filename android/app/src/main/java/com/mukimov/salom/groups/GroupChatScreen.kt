package com.mukimov.salom.groups

import com.mukimov.salom.ui.theme.SalomRadius
import com.mukimov.salom.ui.components.surfacePanel
import com.mukimov.salom.conversation.ChatHeaderAction
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mukimov.salom.AvatarDefault
import com.mukimov.salom.Person
import com.mukimov.salom.conversation.*
import com.mukimov.salom.data.Attachment
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupMessage
import com.mukimov.salom.data.GroupSummary
import com.mukimov.salom.data.MediaFiles
import com.mukimov.salom.data.activeGroupCall
import com.mukimov.salom.data.visibleError
import com.mukimov.salom.media.ChatAudioPlayer
import com.mukimov.salom.media.VoicePolicy
import com.mukimov.salom.media.VoiceRecorder
import com.mukimov.salom.ui.components.Avatar
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Переписка группы как обычный чат: шапка (тап — участники), закреп, пузыри с автором,
 * ответы, реакции, вложения из галереи и файлов, голосовые и видеокружки.
 */
@Composable
internal fun GroupChatScreen(directory: DirectoryClient, initial: GroupSummary, onOpenPerson: (Person) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val media = remember(directory) { MediaFiles(context, directory) }
    val audio = remember(media) { ChatAudioPlayer(context, media) }
    val recorder = remember(media) { VoiceRecorder(context, media) }
    var group by remember(initial.id) { mutableStateOf(initial) }
    var rows by remember(group.id) { mutableStateOf<List<GroupMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var draft by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<GroupMessage?>(null) }
    var editing by remember { mutableStateOf<GroupMessage?>(null) }
    var pinned by remember { mutableStateOf<GroupMessage?>(null) }
    var showMembers by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Attachment?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordTime by remember { mutableLongStateOf(0L) }
    var levels by remember { mutableStateOf(emptyList<Int>()) }
    var videoCapture by remember { mutableStateOf<VideoNoteCapture?>(null) }

    suspend fun refresh() {
        // Все сообщения по страницам (сервер отдаёт по возрастанию id).
        var after = 0L; val all = mutableListOf<GroupMessage>()
        for (attempt in 0 until 30) {
            val (page, more) = directory.groupMessages(group.id, after, 200)
            all += page; after = page.lastOrNull()?.id ?: after
            if (!more || page.isEmpty()) break
        }
        rows = all.distinctBy { it.id }
        pinned = runCatching { directory.groupPin(group.id) }.getOrNull()
        rows.lastOrNull()?.let { runCatching { directory.markGroupRead(group.id, it.id) } }
    }
    fun reload() = scope.launch {
        try { refresh() } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.visibleError() } finally { loading = false }
    }
    // Идущий в группе звонок (для плашки «Войти»).
    var groupCall by remember { mutableStateOf<com.mukimov.salom.data.GroupCallInfo?>(null) }
    suspend fun refreshCall() { runCatching { directory.activeGroupCall(group.id) }.onSuccess { groupCall = it } }
    LaunchedEffect(group.id) { runCatching { group = directory.group(group.id) }; reload(); refreshCall() }
    LaunchedEffect(group.id) {
        runCatching { directory.realtime("*").collect { event ->
            if (event.type == "group_event" && event.groupId == group.id) {
                if (event.groupKind == "call") { refreshCall(); return@collect }
                if (event.groupKind == "members") runCatching { group = directory.group(group.id) }
                reload()
            }
        } }
    }
    fun act(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.visibleError() }
    }
    fun sendAttachment(attachment: Attachment, caption: String = "") {
        sending = true; error = null
        val quote = replyTo; replyTo = null
        scope.launch {
            try {
                // Запись (голосовое, кружок) лежит во временном кэше — переносим в постоянное место.
                val ready = if (attachment.local) attachment else media.persistForQueue(attachment)
                directory.sendGroupMedia(group.id, ready, caption, media.file(ready), quote?.id)
                media.removeLocal(ready); if (ready !== attachment) media.removeLocal(attachment); refresh()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.visibleError() }
            finally { sending = false }
        }
    }
    fun sendText() {
        val text = draft.trim(); if (text.isEmpty()) return
        val target = editing
        draft = ""; editing = null
        act {
            if (target != null) directory.editGroupMessage(group.id, target.id, text)
            else {
                val sent = directory.sendGroupMessage(group.id, text, java.util.UUID.randomUUID().toString(), replyTo?.id)
                replyTo = null; rows = rows + sent
            }
            refresh()
        }
    }
    fun prepareAndSend(uris: List<android.net.Uri>) {
        sending = true
        scope.launch {
            try { uris.take(12).forEach { uri -> sendAttachment(media.prepare(uri, durable = true, optimizePhoto = true)) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.visibleError(); sending = false }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { prepareAndSend(listOf(it)) } }
    var cameraShot by remember { mutableStateOf<android.net.Uri?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val shot = cameraShot; cameraShot = null; if (saved && shot != null) prepareAndSend(listOf(shot))
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { !it }) error = "Разреши доступ к микрофону и камере в настройках Android"
    }
    fun granted(vararg names: String) = names.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    fun startCall() {
        if (!granted(Manifest.permission.RECORD_AUDIO)) { permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return }
        audio.stop()
        GroupCalls.join(context, directory, group)
    }
    LaunchedEffect(GroupCalls.error) { GroupCalls.error?.let { error = it; GroupCalls.error = null } }
    fun startVoice() {
        if (!granted(Manifest.permission.RECORD_AUDIO)) { permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO)); return }
        audio.stop()
        act { recorder.start(); recording = true; recordTime = 0; levels = emptyList() }
    }
    fun finishVoice() {
        if (!recording) return
        recording = false
        act { sendAttachment(recorder.finish()) }
    }
    fun cancelVoice() { if (recording) { recording = false; recorder.cancelAsync() } }
    fun startVideoNote() {
        if (!granted(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) {
            permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)); return
        }
        audio.stop()
        val (attachment, file) = runCatching { media.newVideoNoteFile() }.getOrElse { error = "Не удалось подготовить запись"; return }
        videoCapture = VideoNoteCapture(context, file) { duration, failure ->
            videoCapture = null; error = failure
            if (duration != null) sendAttachment(attachment.copy(size = file.length(), durationMs = duration))
        }
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(120); recordTime = recorder.elapsed(); levels = levels.takeLast(31) + recorder.sample()
            if (recordTime >= VoicePolicy.MAX_MS || recorder.reachedLimit) { finishVoice(); break }
        }
    }
    DisposableEffect(Unit) { onDispose { cancelVoice(); videoCapture?.stop(send = false); audio.stop() } }
    BackHandler(recording || videoCapture != null) { cancelVoice(); videoCapture?.stop(send = false) }
    BackHandler(!recording && videoCapture == null, onBack = onBack)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            GroupHeader(group, onBack, onCall = ::startCall) { showMembers = true }
            val inCall = GroupCalls.active?.takeIf { it.groupId == group.id }
            when {
                inCall != null -> GroupCallBar("Вы в звонке · ${membersLabel(GroupCalls.members.size)}", "Вернуться") { GroupCalls.expanded = true }
                GroupCalls.joining -> GroupCallBar("Подключение к звонку…", "") {}
                groupCall != null -> GroupCallBar("Идёт звонок · ${membersLabel(groupCall!!.members.size)}", "Войти", ::startCall)
            }
            pinned?.let { message ->
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = SalomSpace.md, vertical = SalomSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(32.dp).background(SalomTheme.colors.accent))
                    Column(Modifier.weight(1f).padding(start = SalomSpace.sm)) {
                        Text("Закреплено · ${message.senderName}", style = SalomTheme.type.caption, color = SalomTheme.colors.accent,
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(message.text, style = SalomTheme.type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    ChatAction("close", "Открепить") { act { directory.unpinGroup(group.id); pinned = null } }
                }
            }
            Box(Modifier.weight(1f)) {
                if (loading && rows.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center).size(26.dp), strokeWidth = 2.dp)
                else if (rows.isEmpty()) Text("Напиши первое сообщение группе", style = SalomTheme.type.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                val ordered = rows.asReversed()
                LazyColumn(Modifier.fillMaxSize(), reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = SalomSpace.sm, vertical = SalomSpace.sm)) {
                    itemsIndexed(ordered, key = { _, message -> message.id }) { index, message ->
                        val newer = ordered.getOrNull(index - 1); val older = ordered.getOrNull(index + 1)
                        GroupBubble(message, firstInRun = older?.senderId != message.senderId,
                            lastInRun = newer?.senderId != message.senderId, media = media, audio = audio,
                            actions = GroupBubbleActions(
                                reply = { replyTo = message; editing = null },
                                react = { emoji -> act { directory.reactGroupMessage(group.id, message.id, emoji); refresh() } },
                                pin = { act { directory.pinGroup(group.id, message.id); pinned = message } },
                                edit = if (message.mine && message.attachment == null) ({ editing = message; replyTo = null; draft = message.text }) else null,
                                deleteForMe = { act { directory.deleteGroupMessage(group.id, message.id); refresh() } },
                                deleteForAll = if (message.mine || group.myRole != "member") ({
                                    act { directory.deleteGroupMessage(group.id, message.id, "everyone"); refresh() } }) else null,
                                openAuthor = { onOpenPerson(Person(message.senderId, message.senderName,
                                    message.senderName.take(1).uppercase(), AvatarDefault, "", message.senderUsername, message.senderAvatar)) },
                                preview = { preview = it }))
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = SalomTheme.type.bodySmall,
                modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs).clickable { error = null }) }
            if (sending) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = SalomSpace.lg))
            (editing ?: replyTo)?.let { quote ->
                ComposerQuoteBar(if (editing != null) "Редактирование" else "Ответ · ${quote.senderName}",
                    quote.text.ifBlank { "Вложение" }, MaterialTheme.colorScheme.surface) {
                    if (editing != null) draft = ""; editing = null; replyTo = null
                }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(SalomSpace.sm), verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(SalomSpace.sm)) {
                ComposerField(draft, { draft = it.take(4000) }, "Сообщение группе", enabled = !recording, focused = focused,
                    onFocusChanged = { focused = it }, recording = recording, blockInput = recording, onSend = ::sendText,
                    attachEnabled = !recording && !sending && editing == null, onAttach = { attachMenu = true },
                    modifier = Modifier.weight(1f)) {
                    if (recording) VoiceRecordingPanel(recordTime, levels, onCancel = ::cancelVoice)
                }
                if (draft.isBlank() && !recording) ChatAction("video", "Записать видеокружок", enabled = !sending) { startVideoNote() }
                val action = when { draft.isNotBlank() || recording -> "send"; sending -> "busy"; else -> "mic" }
                ComposerActionButton(action, sending, Modifier.clickable(enabled = action == "mic") { startVoice() }) {
                    if (recording) finishVoice() else sendText()
                }
            }
        }
        videoCapture?.let { capture ->
            Box(Modifier.fillMaxSize().background(SalomTheme.colors.mediaMetaBackground)) {
                VideoNotePreview(capture, LocalLifecycleOwner.current, Modifier.align(Alignment.Center))
                Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(SalomSpace.xl),
                    horizontalArrangement = Arrangement.spacedBy(SalomSpace.lg)) {
                    OutlinedButton(onClick = { capture.stop(send = false) }) { Text("Отмена") }
                    Button(onClick = { capture.stop(send = true) }) { Text("Отправить") }
                }
            }
        }
    }
    if (attachMenu) AttachmentSheet(onDismiss = { attachMenu = false },
        onPhotos = { attachMenu = false; prepareAndSend(it) }, onSingle = { attachMenu = false; prepareAndSend(listOf(it)) },
        onCamera = {
            attachMenu = false
            val dir = java.io.File(context.cacheDir, "media").apply { mkdirs() }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".updates",
                java.io.File(dir, "camera-${System.currentTimeMillis()}.jpg"))
            cameraShot = uri; runCatching { takePhoto.launch(uri) }.onFailure { cameraShot = null; error = "Камера недоступна" }
        },
        openFiles = { attachMenu = false; pickFile.launch(arrayOf("*/*")) },
        openLocation = { attachMenu = false; error = "Геопозиция в группах появится позже" })
    preview?.let { AttachmentViewer(it, media, onClose = { preview = null }) }
    if (showMembers) GroupMembersSheet(directory, group, onChanged = { scope.launch { runCatching { group = directory.group(group.id) } } },
        onLeft = { showMembers = false; onBack() },
        onOpenProfile = { member -> showMembers = false
            if (member.id != directory.ownId) onOpenPerson(Person(member.id, member.name, member.name.take(1).uppercase(),
                AvatarDefault, "", member.username, member.avatarUrl)) },
        onDismiss = { showMembers = false })
}

/** Шапка группы — как у личного чата: плавающая панель, назад, аватар, название и участники, меню. */
@Composable
private fun GroupHeader(group: GroupSummary, onBack: () -> Unit, onCall: () -> Unit, onMembers: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().statusBarsPadding()
        .padding(start = SalomSpace.sm, end = SalomSpace.sm, top = SalomSpace.xs, bottom = SalomSpace.xxs)
        .surfacePanel(RoundedCornerShape(SalomRadius.xl)).heightIn(min = 52.dp).padding(horizontal = SalomSpace.xxs),
        verticalAlignment = Alignment.CenterVertically) {
        ChatHeaderAction("back", "Назад", onClick = onBack)
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(SalomRadius.md))
            .clickable(onClickLabel = "Участники", onClick = onMembers),
            verticalAlignment = Alignment.CenterVertically) {
            Avatar(Person(group.id, group.title, group.title.take(1).uppercase(), AvatarDefault, ""), size = 30)
            Column(Modifier.weight(1f).padding(start = SalomSpace.sm, end = SalomSpace.xs)) {
                Text(group.title, style = SalomTheme.type.subtitle, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(membersLabel(group.members), style = SalomTheme.type.label.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        ChatHeaderAction("phone", "Групповой звонок", onClick = onCall)
        Box {
            ChatHeaderAction("menu", "Меню группы") { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Участники") }, onClick = { menu = false; onMembers() })
            }
        }
    }
}

/** «1 участник», «3 участника», «5 участников». */
internal fun membersLabel(count: Int): String {
    val tail = count % 100; val last = count % 10
    val word = when { tail in 11..14 -> "участников"; last == 1 -> "участник"; last in 2..4 -> "участника"; else -> "участников" }
    return "$count $word"
}
