package com.mukimov.salom

import com.mukimov.salom.profile.ProfileLinks

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

class MainActivity : ComponentActivity() {
    internal companion object {
        @Volatile var visible = false
            private set
    }
    private val updater by lazy { androidx.lifecycle.ViewModelProvider(this)[AppUpdater::class.java] }
    private var notificationPeer by mutableStateOf<String?>(null)
    private var incomingCall by mutableStateOf<IncomingCallIntent?>(null)
    private var profileLink by mutableStateOf<ProfileLinkRequest?>(null)
    private var openChannels by mutableStateOf(false)
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationPeer = intent.getStringExtra("peer_id")
        incomingCall = readCallIntent(intent)
        openChannels = intent.getBooleanExtra("open_channels", false)
        intent.getStringExtra("channel_id")?.let { com.mukimov.salom.channels.ChannelLinks.pending = it }
        intent.getStringExtra("group_id")?.let { com.mukimov.salom.groups.GroupLinks.pending = it }
        readGroupCallIntent(intent)
        val linkedUsername = if (savedInstanceState == null) readProfileLink(intent)
            else savedInstanceState.getString("pending_profile_username")
        profileLink = linkedUsername?.let(::ProfileLinkRequest)
        if (savedInstanceState == null) readStoryLink(intent)?.let { com.mukimov.salom.stories.StoryLinks.pending = it }
        if (savedInstanceState == null) readShortLink(intent)?.let { com.mukimov.salom.shorts.ShortLinks.pending = it }
        enableEdgeToEdge()
        PushNotifications.createChannel(this)
        setContent {
            SalomApp(this, updater, notificationPeer, incomingCall, profileLink, openChannels,
                onNotificationHandled = { notificationPeer = null },
                onCallIntentHandled = { incomingCall = null },
                onProfileLinkHandled = { request -> if (profileLink === request) profileLink = null },
                onChannelsHandled = { openChannels = false })
        }
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readStoryLink(intent)?.let { com.mukimov.salom.stories.StoryLinks.pending = it; return }
        readShortLink(intent)?.let { com.mukimov.salom.shorts.ShortLinks.pending = it; return }
        readProfileLink(intent)?.let {
            profileLink = ProfileLinkRequest(it)
            return
        }
        notificationPeer = intent.getStringExtra("peer_id")
        incomingCall = readCallIntent(intent)
        intent.getStringExtra("channel_id")?.let { com.mukimov.salom.channels.ChannelLinks.pending = it }
        intent.getStringExtra("group_id")?.let { com.mukimov.salom.groups.GroupLinks.pending = it }
        readGroupCallIntent(intent)
        openChannels = intent.getBooleanExtra("open_channels", false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pending_profile_username", profileLink?.username)
    }

    /** Уведомление группового звонка: «Завершить» или открыть звонок. */
    private fun readGroupCallIntent(intent: android.content.Intent) {
        if (intent.getBooleanExtra("group_call_end", false)) com.mukimov.salom.groups.GroupCalls.leave()
        if (intent.getBooleanExtra("group_call_open", false)) com.mukimov.salom.groups.GroupCalls.expanded = true
    }

    private fun readStoryLink(intent: android.content.Intent) =
        intent.dataString?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let(com.mukimov.salom.stories.StoryLinks::id)

    private fun readShortLink(intent: android.content.Intent) =
        intent.dataString?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let(com.mukimov.salom.shorts.ShortLinks::id)

    private fun readProfileLink(intent: android.content.Intent) =
        intent.dataString?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let(ProfileLinks::username)

    private fun readCallIntent(intent: android.content.Intent) = intent.getStringExtra("incoming_call_id")?.let { callId ->
        val peerId = intent.getStringExtra("incoming_call_peer") ?: return@let null
        IncomingCallIntent(callId, peerId, intent.getStringExtra("incoming_call_name") ?: "Входящий звонок", intent.getStringExtra("incoming_call_action"), intent.getBooleanExtra("incoming_call_video", false))
    }
    override fun onStart() {
        super.onStart()
        visible = true
    }
    override fun onResume() {
        super.onResume()
        PushNotifications.sync(this)
        updater.onResume()
    }
    override fun onStop() {
        visible = false
        super.onStop()
    }
}
