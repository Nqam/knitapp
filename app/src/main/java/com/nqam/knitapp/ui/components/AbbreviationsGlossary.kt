package com.nqam.knitapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class AbbreviationEntry(
    val code: String,
    val meaning: String,
)

object AbbreviationsGlossary {
    val items = listOf(
        AbbreviationEntry("Пп", "Плотность по горизонтали — количество петель в 1 см (после ВТО образца)."),
        AbbreviationEntry("Пр", "Плотность по вертикали — количество рядов в 1 см (после ВТО образца)."),
        AbbreviationEntry("Ог", "Обхват груди (см)."),
        AbbreviationEntry("Пр_об", "Прибавка на свободу облегания по корпусу (на весь обхват груди)."),
        AbbreviationEntry("Свобода рукава", "Прибавка к обхвату бицепса вверху рукава для комфортной посадки."),
        AbbreviationEntry("Ш_дет", "Ширина одной детали (спинки или переда) = (Ог + Пр_об) / 2."),
        AbbreviationEntry("Гл_пр", "Глубина проймы (от верхней точки плеча до подреза)."),
        AbbreviationEntry("п. / р.", "Петли / ряды."),
        AbbreviationEntry("Л — 0 — П", "Разметка игл на игольнице вязальной машины от центрального нуля."),
        AbbreviationEntry("ЧВ", "Частичное вязание (укороченные ряды на машине или спицами)."),
        AbbreviationEntry("ПНП", "Переднее нерабочее положение игл на вязальной машине."),
        AbbreviationEntry("ВТО", "Влажно-тепловая обработка (стирка/отпаривание образца перед замером)."),
        AbbreviationEntry("Росток", "Углубление выреза горловины спинки для правильной посадки по шее."),
    )
}

@Composable
fun AbbreviationsFootnoteCard(modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Сноска: сокращения и обозначения",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            AbbreviationsGlossary.items.forEach { entry ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = entry.code,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(116.dp),
                    )
                    Text(
                        text = "— ${entry.meaning}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun AbbreviationsGlossaryDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Справочник сокращений") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AbbreviationsGlossary.items.forEachIndexed { idx, entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = entry.code,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(entry.meaning, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (idx < AbbreviationsGlossary.items.lastIndex) {
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Понятно")
            }
        },
    )
}
