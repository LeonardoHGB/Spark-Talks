package com.stalks.muc

import com.stalks.chat.ActiveChat
import com.stalks.domain.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smackx.httpfileupload.HttpFileUploadManager
import org.jivesoftware.smackx.muc.MultiUserChat
import org.jivesoftware.smackx.muc.MultiUserChatManager
import org.jxmpp.jid.BareJid
import org.jxmpp.jid.EntityBareJid
import org.jxmpp.jid.impl.JidCreate
import org.jxmpp.jid.parts.Resourcepart
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

/** Uma sala em que o usuário entrou (para a sidebar). */
data class RoomRef(val jid: EntityBareJid, val name: String)

/**
 * MUC (XEP-0045) reativo sobre o `MultiUserChatManager` do Smack — papel do `GroupChatRoom`/`ConferenceUtils`
 * da stack antiga, mas com as mensagens como estado observável ([StateFlow]) e reusando o [ActiveChat] do
 * chat 1:1 para renderizar no mesmo painel.
 *
 * MVP: entrar por JID, ver mensagens e enviar. Não há eco otimista — a mensagem enviada volta refletida
 * pelo servidor e o listener a exibe (marcando `own` pela comparação de apelido), evitando duplicatas.
 */
class MucService(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _active = MutableStateFlow<ActiveChat?>(null)
    val active: StateFlow<ActiveChat?> = _active.asStateFlow()

    private val _rooms = MutableStateFlow<List<RoomRef>>(emptyList())
    val joinedRooms: StateFlow<List<RoomRef>> = _rooms.asStateFlow()

    private val store = LinkedHashMap<BareJid, MutableList<ChatMessage>>()
    private val chats = HashMap<BareJid, MultiUserChat>()
    private val nicks = HashMap<BareJid, String>()
    private val ids = AtomicLong()
    private var mucManager: MultiUserChatManager? = null

    @Volatile
    private var defaultNick: String = "stalks"

    @Volatile
    private var xmppConnection: XMPPConnection? = null

    fun bind(connection: XMPPConnection) {
        mucManager = MultiUserChatManager.getInstanceFor(connection)
        xmppConnection = connection
        defaultNick = connection.user?.localpartOrNull?.toString() ?: "stalks"
    }

    fun unbind() {
        mucManager = null
        xmppConnection = null
        synchronized(store) { store.clear() }
        chats.clear()
        nicks.clear()
        _rooms.value = emptyList()
        _active.value = null
    }

    /** Entra numa sala pelo JID (ex.: "sala@conference.servidor.com"), opcionalmente com apelido. */
    fun join(roomJidString: String, nickname: String? = null) {
        val mgr = mucManager ?: return
        val roomJid: EntityBareJid = JidCreate.entityBareFromOrNull(roomJidString) ?: return
        val nick = nickname?.trim()?.takeIf { it.isNotEmpty() } ?: defaultNick

        scope.launch {
            val muc = mgr.getMultiUserChat(roomJid)
            muc.addMessageListener { message ->
                val body = message.body ?: return@addMessageListener
                if (body.isBlank()) return@addMessageListener
                val res = message.from?.resourceOrNull?.toString()
                    ?: roomJid.localpartOrNull?.toString() ?: "?"
                append(roomJid, ChatMessage(nextId(), res, body, Instant.now(), own = res == nick))
            }
            val joined = withContext(Dispatchers.IO) {
                runCatching {
                    val config = muc.getEnterConfigurationBuilder(Resourcepart.from(nick))
                        .requestNoHistory()
                        .build()
                    muc.join(config)
                }.isSuccess
            }
            if (!joined) return@launch
            chats[roomJid] = muc
            nicks[roomJid] = nick
            addRoom(RoomRef(roomJid, roomJid.localpartOrNull?.toString() ?: roomJid.toString()))
            open(roomJid)
        }
    }

    /** Torna a sala a conversa ativa (renderizada no painel de chat). */
    fun open(roomJid: BareJid) {
        val title = (roomJid as? EntityBareJid)?.localpartOrNull?.toString() ?: roomJid.toString()
        val messages = synchronized(store) { store.getOrPut(roomJid) { mutableListOf() }.toList() }
        _active.value = ActiveChat(roomJid, title, messages)
    }

    fun send(text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        val active = _active.value ?: return
        val muc = chats[active.jid] ?: return
        scope.launch { withContext(Dispatchers.IO) { runCatching { muc.sendMessage(body) } } }
    }

    /** Envia um arquivo para a sala ativa via HTTP File Upload (XEP-0363): sobe e manda a URL. */
    fun sendFile(file: File) {
        val active = _active.value ?: return
        val muc = chats[active.jid] ?: return
        val conn = xmppConnection ?: return
        scope.launch {
            val url = withContext(Dispatchers.IO) {
                runCatching { HttpFileUploadManager.getInstanceFor(conn).uploadFile(file) }.getOrNull()
            } ?: return@launch
            withContext(Dispatchers.IO) { runCatching { muc.sendMessage(url.toString()) } }
        }
    }

    fun leave(roomJid: BareJid) {
        val muc = chats.remove(roomJid) ?: return
        nicks.remove(roomJid)
        synchronized(store) { store.remove(roomJid) }
        _rooms.value = _rooms.value.filterNot { it.jid == roomJid }
        if (_active.value?.jid == roomJid) _active.value = null
        scope.launch { withContext(Dispatchers.IO) { runCatching { muc.leave() } } }
    }

    private fun addRoom(room: RoomRef) {
        if (_rooms.value.none { it.jid == room.jid }) {
            _rooms.value = _rooms.value + room
        }
    }

    private fun append(jid: BareJid, message: ChatMessage) {
        val snapshot = synchronized(store) {
            store.getOrPut(jid) { mutableListOf() }.add(message)
            store[jid]!!.toList()
        }
        val active = _active.value
        if (active != null && active.jid == jid) {
            _active.value = active.copy(messages = snapshot)
        }
    }

    private fun nextId() = "muc-" + ids.incrementAndGet()
}
