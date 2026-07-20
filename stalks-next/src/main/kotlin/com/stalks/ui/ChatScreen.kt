package com.stalks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stalks.chat.ActiveChat
import com.stalks.domain.ChatMessage
import com.stalks.domain.ChatTimes
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.Instant

/** Painel de conversa estilo Discord: mensagens planas, agrupadas por autor, com separadores de dia. */
@Composable
fun ChatScreen(chat: ActiveChat?, onSend: (String) -> Unit, onAttach: (File) -> Unit = {}) {
    if (chat == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Selecione uma conversa", color = Color(0xFF8A9099))
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            chat.title,
            color = Color(0xFFF2F3F5), fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp),
        )
        HorizontalDivider(color = Color(0xFF232428))
        MessageList(chat.messages, Modifier.weight(1f))
        InputBar(onSend, onAttach)
    }
}

@Composable
private fun MessageList(messages: List<ChatMessage>, modifier: Modifier) {
    val rows = remember(messages) { buildRows(messages) }
    val listState = rememberLazyListState()
    LaunchedEffect(rows.size) {
        if (rows.isNotEmpty()) listState.animateScrollToItem(rows.size - 1)
    }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), state = listState) {
        items(rows.size) { i ->
            when (val row = rows[i]) {
                is Row2.Day -> DaySeparator(row.label)
                is Row2.Full -> FullMessage(row.message, row.timeLabel)
                is Row2.Continuation -> ContinuationMessage(row.message.body)
            }
        }
    }
}

@Composable
private fun DaySeparator(label: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Color(0xFF232428))
        Text(label, color = Color(0xFF8A9099), fontWeight = FontWeight.Bold, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp))
        HorizontalDivider(Modifier.weight(1f), color = Color(0xFF232428))
    }
}

@Composable
private fun FullMessage(message: ChatMessage, timeLabel: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 1.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF3A6EA5)), contentAlignment = Alignment.Center) {
            Text(initialsOf(message.author), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Column {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message.author, color = if (message.own) Color(0xFF009BDB) else Color(0xFFF2F3F5),
                    fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(timeLabel, color = Color(0xFF8A9099), fontSize = 11.sp)
            }
            Text(message.body, color = Color(0xFFDBDEE1), fontSize = 14.sp)
        }
    }
}

@Composable
private fun ContinuationMessage(body: String) {
    Text(body, color = Color(0xFFDBDEE1), fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().padding(start = 50.dp, top = 1.dp, bottom = 1.dp))
}

@Composable
private fun InputBar(onSend: (String) -> Unit, onAttach: (File) -> Unit) {
    var text by remember { mutableStateOf("") }
    fun submit() {
        if (text.isNotBlank()) { onSend(text); text = "" }
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // Anexar arquivo (HTTP File Upload, XEP-0363): abre o seletor nativo do SO.
        TextButton(onClick = { pickFile()?.let(onAttach) }) { Text("📎", fontSize = 18.sp) }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f).onPreviewKeyEvent { e ->
                // Enter envia; Shift+Enter insere quebra de linha.
                if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && !e.isShiftPressed) {
                    submit(); true
                } else false
            },
            placeholder = { Text("Mensagem") },
        )
        Spacer(Modifier.width(8.dp))
    }
}

/** Abre o seletor de arquivo nativo (AWT) e devolve o arquivo escolhido, ou null se cancelado. */
private fun pickFile(): File? {
    val dialog = FileDialog(null as Frame?, "Enviar arquivo", FileDialog.LOAD)
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name)
}

// ---- agrupamento (porte da lógica do STalksChatPanel) ----

private sealed interface Row2 {
    data class Day(val label: String) : Row2
    data class Full(val message: ChatMessage, val timeLabel: String) : Row2
    data class Continuation(val message: ChatMessage) : Row2
}

private fun buildRows(messages: List<ChatMessage>): List<Row2> {
    val now = Instant.now()
    val rows = ArrayList<Row2>(messages.size + 4)
    var lastAuthor: String? = null
    var lastTime: Instant? = null
    var lastDay: Instant? = null
    for (m in messages) {
        if (lastDay == null || !ChatTimes.sameDay(lastDay, m.timestamp)) {
            rows.add(Row2.Day(ChatTimes.dayLabel(m.timestamp, now)))
            lastDay = m.timestamp
            lastAuthor = null
        }
        val grouped = m.author == lastAuthor && ChatTimes.groupable(lastTime, m.timestamp)
        rows.add(if (grouped) Row2.Continuation(m) else Row2.Full(m, ChatTimes.relative(m.timestamp, now)))
        lastAuthor = m.author
        lastTime = m.timestamp
    }
    return rows
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("[\\s@._-]+")).filter { it.isNotEmpty() }
    return parts.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}
