package com.mukimov.salom.shorts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mukimov.salom.ui.theme.SalomSpace
import com.mukimov.salom.ui.theme.SalomTheme

/** Причины жалобы: id совпадают с сервером (`backend/short_notify.py`). */
internal val ShortReasons = listOf(
    "spam" to "Спам или реклама",
    "violence" to "Насилие или опасные действия",
    "adult" to "Откровенный контент",
    "hate" to "Оскорбления или травля",
    "copyright" to "Нарушение авторских прав",
    "fraud" to "Обман или мошенничество",
    "other" to "Другое",
)

/** Второй шаг меню ⋮: выбор причины. Жалоба приходит модератору SALOM в личный чат. */
@Composable
internal fun ShortReportContent(onReason: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = SalomSpace.xl)) {
        Text("Пожаловаться на видео", style = SalomTheme.type.subtitle, modifier = Modifier.padding(horizontal = SalomSpace.lg))
        Text("Модератор SALOM проверит видео. Автор не узнает, кто пожаловался.", style = SalomTheme.type.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SalomSpace.lg, vertical = SalomSpace.xs))
        HorizontalDivider(Modifier.padding(vertical = SalomSpace.sm))
        ShortReasons.forEach { (id, title) -> MenuRow(null, title, { onReason(id) }) }
    }
}
