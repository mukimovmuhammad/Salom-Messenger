package com.mukimov.salom.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mukimov.salom.data.Connection
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.delay

/** Сколько показываем «Соединение…», если связь так и не вернулась. Потом тихо прячем. */
private const val ConnectingVisibleMs = 20_000L

/**
 * true, пока нужно показывать «Соединение…»: есть проблема со связью и она длится меньше 20 с.
 * Связь вернулась — сразу false. [extra] — своя проблема экрана (например, не удалась синхронизация чата).
 */
@Composable
internal fun rememberConnecting(extra: Boolean = false): Boolean {
    val problem = Connection.hasProblem || extra
    var expired by remember { mutableStateOf(false) }
    LaunchedEffect(problem, Connection.problemSince) {
        expired = false
        if (problem) { delay(ConnectingVisibleMs); expired = true }
    }
    return problem && !expired
}

/** Маленький круглый индикатор + «Соединение…». Без красного текста. */
@Composable
internal fun ConnectingLabel(modifier: Modifier = Modifier) {
    Row(modifier.semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(11.dp), color = SalomTheme.colors.accent, strokeWidth = 1.6.dp)
        Text("Соединение…", style = SalomTheme.type.label.copy(fontWeight = FontWeight.Normal),
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** [ConnectingLabel], который плавно появляется и исчезает. */
@Composable
internal fun ConnectingIndicator(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(160)) + expandVertically(tween(160)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(160))) {
        ConnectingLabel(Modifier.padding(vertical = SalomSpace.xxs))
    }
}
