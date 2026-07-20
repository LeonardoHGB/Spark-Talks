package com.stalks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stalks.domain.Contact
import com.stalks.domain.PresenceLevel
import com.stalks.muc.RoomRef

private val AvatarColors = listOf(
    Color(0xFF7A4FD0), Color(0xFF2F7D6B), Color(0xFFB0603A), Color(0xFF3A6EA5),
    Color(0xFF9C3B57), Color(0xFF556070), Color(0xFF8A6D3B), Color(0xFF4F7A50),
)

/**
 * Lista de contatos reativa (estilo Discord). Recebe a lista imutável do StateFlow; a `key = it.jid`
 * faz o Compose recompor só as linhas alteradas quando uma presença muda — sem `removeAll()`/recriação.
 *
 * [activities] mapeia JID bare → rich-presence (STalks), sobrepondo o status quando presente; [ownActivity]
 * é a atividade do próprio usuário, mostrada no topo.
 */
@Composable
fun WorkspaceScreen(
    contacts: List<Contact>,
    rooms: List<RoomRef> = emptyList(),
    activities: Map<String, String> = emptyMap(),
    ownActivity: String? = null,
    onOpen: (Contact) -> Unit,
    onOpenRoom: (RoomRef) -> Unit = {},
    onJoinRoom: (String) -> Unit = {},
) {
    val online = contacts.count { it.online }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "CONTATOS — $online ONLINE / ${contacts.size}",
            color = Color(0xFF8A9099), fontWeight = FontWeight.Bold, fontSize = 12.sp,
        )
        if (ownActivity != null) {
            Text(ownActivity, color = Color(0xFF009BDB), fontSize = 12.sp)
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(contacts, key = { it.jid.toString() }) { contact ->
                ContactRow(contact, activities[contact.jid.toString()], onOpen)
            }
        }
        RoomsSection(rooms, onOpenRoom, onJoinRoom)
    }
}

@Composable
private fun RoomsSection(rooms: List<RoomRef>, onOpenRoom: (RoomRef) -> Unit, onJoinRoom: (String) -> Unit) {
    Text(
        "SALAS — ${rooms.size}",
        color = Color(0xFF8A9099), fontWeight = FontWeight.Bold, fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp),
    )
    rooms.forEach { room ->
        Text(
            "# ${room.name}",
            color = Color(0xFFF2F3F5), fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().clickable { onOpenRoom(room) }.padding(vertical = 6.dp, horizontal = 4.dp),
        )
    }
    var roomJid by remember { mutableStateOf("") }
    fun submit() {
        if (roomJid.isNotBlank()) { onJoinRoom(roomJid.trim()); roomJid = "" }
    }
    OutlinedTextField(
        value = roomJid,
        onValueChange = { roomJid = it },
        placeholder = { Text("sala@conference.servidor", fontSize = 12.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) { submit(); true } else false
        },
    )
}

@Composable
private fun ContactRow(contact: Contact, activity: String?, onOpen: (Contact) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(contact) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(contact.name, contact.presence)
        Column {
            Text(
                contact.name,
                color = if (contact.online) Color(0xFFF2F3F5) else Color(0xFF8A9099),
                fontWeight = FontWeight.Bold, fontSize = 15.sp,
            )
            // Rich-presence do STalks tem prioridade sobre o texto de status padrão.
            Text(
                activity ?: contact.statusText,
                color = if (activity != null) Color(0xFF009BDB) else Color(0xFF8A9099),
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun Avatar(name: String, presence: PresenceLevel) {
    val color = AvatarColors[Math.floorMod(name.hashCode(), AvatarColors.size)]
    Box(Modifier.size(40.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Box(
            Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(dotColor(presence)),
        )
    }
}

private fun dotColor(p: PresenceLevel) = when (p) {
    PresenceLevel.AVAILABLE -> Color(0xFF23A55A)
    PresenceLevel.AWAY -> Color(0xFFF0B232)
    PresenceLevel.DND -> Color(0xFFF23F43)
    PresenceLevel.OFFLINE -> Color(0xFF80848E)
}

private fun initials(name: String): String {
    val parts = name.trim().split(Regex("[\\s@._-]+")).filter { it.isNotEmpty() }
    return parts.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}
