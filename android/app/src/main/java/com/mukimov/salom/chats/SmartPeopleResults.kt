package com.mukimov.salom.chats

import com.mukimov.salom.data.visibleError
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.DirectoryException

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import com.mukimov.salom.ui.theme.SalomTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

/** Люди в SmartSearch: только аккаунты SALOM (свои чаты + поиск по @username). Контакты телефона — в разделе «Контакты». */
@Composable
internal fun SmartPeopleResults(query: String, accounts: List<SalomAccount>, directory: DirectoryClient, onOpenAccount: (SalomAccount) -> Unit, onSelf: () -> Unit) {
    var remote by remember { mutableStateOf<List<SalomAccount>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query, accounts) {
        remote = emptyList()
        remoteError = null
        searching = true
        try {
            delay(200)
            remote = directory.search(query)
        } catch (exception: CancellationException) { throw exception }
        catch (exception: DirectoryException) { remoteError = exception.visibleError() }
        finally { searching = false }
    }
    val people = remember(query, accounts, remote) { (accounts + remote).distinctBy { if (it.username.isNotBlank()) it.username.lowercase() else it.id }.filter { it.is_active }.mapNotNull { account -> smartSearchScore(query, account.name, account.username, account.phone)?.let { account to it } }.sortedBy { it.second }.map { it.first } }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 88.dp)) {
        if (searching) item { SmartLabel("Поиск в Салом…") }
        remoteError?.let { message -> item { SmartLabel(message) } }
        items(people, key = { "account:${it.id}" }, contentType = { "account" }) { account ->
            SmartRow(account.name, if (account.username.isNotBlank()) "@${account.username}" else "Мой профиль", { Initial(account.name) }) {
                if (account.id == "self" || account.id == directory.ownId) onSelf() else onOpenAccount(account)
            }
        }
        if (people.isEmpty() && !searching && remoteError == null) item { SmartEmpty("Ничего не найдено", "Попробуй начало имени или @username") }
    }
}

@Composable
private fun Initial(name: String) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = SalomTheme.type.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
