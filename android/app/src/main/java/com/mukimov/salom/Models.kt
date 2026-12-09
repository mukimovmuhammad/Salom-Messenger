package com.mukimov.salom

import com.mukimov.salom.ui.theme.SalomTheme
import com.mukimov.salom.data.Attachment

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.mukimov.salom.ui.theme.SalomPalette

// Совместимость: старые имена ссылаются на токены темы (ui/theme/SalomTheme.kt).
/** Фон аватара без фото. */
internal val AvatarDefault = SalomPalette.AvatarDefault
internal val Ink = SalomPalette.Ink
internal data class Person(val id: String, val name: String, val initials: String, val color: Color, val preview: String, val username: String = "", val avatarUrl: String = "")
internal data class Message(val text: String, val mine: Boolean, val time: String = "", val remoteId: Long = 0, val attachment: Attachment? = null, val receipt: String = "sent", val replyToId: Long? = null, val replyAuthor: String? = null, val replyPreview: String? = null, val edited: Boolean = false, val locationId: String? = null, val clientId: String? = null, val myReaction: String? = null, val peerReaction: String? = null, val peerId: String? = null, val savedAt: Long = 0)
internal data class IncomingCallIntent(val callId: String, val peerId: String, val peerName: String, val action: String? = null, val video: Boolean = false)
internal val savedPerson = Person("saved", "Избранное", "★", AvatarDefault, "Сообщения и заметки для себя")
