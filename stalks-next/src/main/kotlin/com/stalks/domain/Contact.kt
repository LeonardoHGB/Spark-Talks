package com.stalks.domain

import org.jxmpp.jid.BareJid

/** Contato do roster projetado para a UI. Imutável — a UI reage a substituições da lista, não a mutações. */
data class Contact(
    val jid: BareJid,
    val name: String,
    val presence: PresenceLevel,
    val statusText: String,
) {
    val online: Boolean get() = presence != PresenceLevel.OFFLINE
}

enum class PresenceLevel { AVAILABLE, AWAY, DND, OFFLINE }
