package com.mukimov.salom.channels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Канал, который нужно открыть из уведомления о новой публикации. */
internal object ChannelLinks {
    var pending by mutableStateOf<String?>(null)
}
