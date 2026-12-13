package com.mukimov.salom.groups

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Группа, которую нужно открыть из уведомления. */
internal object GroupLinks {
    var pending by mutableStateOf<String?>(null)
}
