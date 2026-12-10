package com.mukimov.salom.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mukimov.salom.ui.theme.SalomTheme

@Composable
internal fun Header(title: String, subtitle: String? = null, connecting: Boolean = false, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SalomTheme.type.title)
            ConnectingIndicator(connecting)
            if (subtitle != null && !connecting) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = SalomTheme.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}
