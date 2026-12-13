package com.mukimov.salom.groups

import com.mukimov.salom.data.visibleError
import com.mukimov.salom.conversation.ReactionChips
import com.mukimov.salom.conversation.ReactionPickerRow
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.GroupMessage
import com.mukimov.salom.data.GroupSummary

import com.mukimov.salom.ui.theme.SalomTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun GroupCreateDialog(directory: DirectoryClient, onCreated: (GroupSummary) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новая группа") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(60) }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(700) }, label = { Text("Описание (необязательно)") }, minLines = 2)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && title.trim().length >= 2, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        val created = directory.createGroup(title.trim(), description.trim())
                        onCreated(created)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) { error = failure.message ?: "Не удалось создать группу" }
                    finally { busy = false }
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = { if (!busy) onDismiss() }) { Text("Отмена") } },
    )
}
