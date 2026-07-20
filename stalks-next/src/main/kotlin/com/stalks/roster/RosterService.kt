package com.stalks.roster

import com.stalks.domain.Contact
import com.stalks.domain.PresenceLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smack.packet.Presence
import org.jivesoftware.smack.roster.Roster
import org.jivesoftware.smack.roster.RosterEntry
import org.jivesoftware.smack.roster.RosterListener
import org.jxmpp.jid.Jid

/**
 * Fonte reativa da lista de contatos. Onde a stack antiga (`STalksWorkspace.reload()`) relia o roster
 * inteiro e recriava TODOS os componentes Swing a cada evento de presença, aqui só publicamos uma nova
 * lista imutável no {@link StateFlow}; o Compose faz o diff e recompõe apenas as linhas que mudaram.
 */
class RosterService {

    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()

    private var roster: Roster? = null
    private val listener = object : RosterListener {
        override fun entriesAdded(addresses: Collection<Jid>) = refresh()
        override fun entriesUpdated(addresses: Collection<Jid>) = refresh()
        override fun entriesDeleted(addresses: Collection<Jid>) = refresh()
        override fun presenceChanged(presence: Presence) = refresh()
    }

    /** Liga ao roster da conexão autenticada (chamar após o login). */
    fun bind(connection: XMPPConnection) {
        val r = Roster.getInstanceFor(connection)
        roster = r
        r.addRosterListener(listener)
        refresh()
    }

    fun unbind() {
        roster?.removeRosterListener(listener)
        roster = null
        _contacts.value = emptyList()
    }

    private fun refresh() {
        val r = roster ?: return
        val list = r.entries
            .map { toContact(r, it) }
            .sortedWith(compareBy({ !it.online }, { it.name.lowercase() }))
        _contacts.value = list
    }

    private fun toContact(roster: Roster, entry: RosterEntry): Contact {
        val presence = roster.getPresence(entry.jid)
        val level = level(presence)
        val name = entry.name?.takeIf { it.isNotBlank() } ?: entry.jid.toString()
        val status = presence.status?.takeIf { it.isNotBlank() } ?: defaultStatus(level)
        return Contact(entry.jid, name, level, status)
    }

    private fun level(p: Presence): PresenceLevel {
        if (!p.isAvailable) return PresenceLevel.OFFLINE
        return when (p.mode) {
            Presence.Mode.away, Presence.Mode.xa -> PresenceLevel.AWAY
            Presence.Mode.dnd -> PresenceLevel.DND
            else -> PresenceLevel.AVAILABLE
        }
    }

    private fun defaultStatus(level: PresenceLevel) = when (level) {
        PresenceLevel.AVAILABLE -> "Disponível"
        PresenceLevel.AWAY -> "Ausente"
        PresenceLevel.DND -> "Não perturbar"
        PresenceLevel.OFFLINE -> "Offline"
    }
}
