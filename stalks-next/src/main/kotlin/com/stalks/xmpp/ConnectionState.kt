package com.stalks.xmpp

import org.jxmpp.jid.EntityFullJid

/** Estado observável da conexão/sessão XMPP, consumido pela UI reativa via StateFlow. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Authenticating : ConnectionState
    data class Connected(val user: EntityFullJid) : ConnectionState
    data class Failed(val reason: String, val cause: Throwable? = null) : ConnectionState
}
