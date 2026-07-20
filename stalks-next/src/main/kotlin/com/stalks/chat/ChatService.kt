package com.stalks.chat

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
import org.jivesoftware.smack.chat2.ChatManager
import org.jivesoftware.smack.packet.Message
import org.jivesoftware.smackx.httpfileupload.HttpFileUploadManager
import org.jxmpp.jid.BareJid
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

/** Conversa aberta no momento (jid + título + mensagens), consumida pela UI via StateFlow. */
data class ActiveChat(
    val jid: BareJid,
    val title: String,
    val messages: List<ChatMessage>,
)

/**
 * Chat 1:1 reativo sobre o `chat2.ChatManager` do Smack. Papel dos antigos `ChatManager`/`ChatRoomImpl`
 * + `STalksChatPanel`, mas as mensagens são estado observável (`StateFlow`) — a UI só recompõe.
 *
 * Persistência: as conversas são carregadas/gravadas via [TranscriptStore] (XML compatível com o Spark).
 * Transferência de arquivo: upload via HTTP File Upload (XEP-0363) e envio da URL como mensagem.
 */
class ChatService(
    private val transcriptStore: TranscriptStore = TranscriptStore(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _active = MutableStateFlow<ActiveChat?>(null)
    val active: StateFlow<ActiveChat?> = _active.asStateFlow()

    private val store = LinkedHashMap<BareJid, MutableList<ChatMessage>>()
    private val loaded = HashSet<BareJid>()
    private val ids = AtomicLong()
    private var chatManager: ChatManager? = null

    @Volatile
    private var ownBareJid: BareJid? = null

    @Volatile
    private var xmppConnection: XMPPConnection? = null

    fun bind(connection: XMPPConnection) {
        ownBareJid = connection.user?.asBareJid()
        xmppConnection = connection
        val cm = ChatManager.getInstanceFor(connection)
        cm.addIncomingListener { from, message, _ ->
            val body = message.body ?: return@addIncomingListener
            if (body.isBlank()) return@addIncomingListener
            val author = from.localpartOrNull?.toString() ?: from.toString()
            append(from.asBareJid(), ChatMessage(nextId(), author, body, Instant.now(), own = false))
        }
        chatManager = cm
    }

    fun unbind() {
        chatManager = null
        ownBareJid = null
        xmppConnection = null
        synchronized(store) {
            store.clear()
            loaded.clear()
        }
        _active.value = null
    }

    /** Abre (ou reabre) a conversa com um contato, tornando-a a ativa. */
    fun open(jid: BareJid, title: String) {
        ensureLoaded(jid)
        val messages = synchronized(store) { store.getOrPut(jid) { mutableListOf() }.toList() }
        _active.value = ActiveChat(jid, title, messages)
    }

    /** Carrega o histórico persistido do JID (uma vez), preservando mensagens de sessão já recebidas. */
    private fun ensureLoaded(jid: BareJid) {
        val own = ownBareJid ?: return
        synchronized(store) {
            if (jid in loaded) return
            val disk = transcriptStore.load(jid, own)
            val existing = store[jid]
            val merged = ArrayList<ChatMessage>(disk.size + (existing?.size ?: 0))
            merged.addAll(disk)
            existing?.let { merged.addAll(it) }
            store[jid] = merged
            loaded.add(jid)
        }
    }

    private fun persist(jid: BareJid) {
        val own = ownBareJid ?: return
        val snapshot = synchronized(store) { store[jid]?.toList() } ?: return
        scope.launch { withContext(Dispatchers.IO) { runCatching { transcriptStore.save(jid, own, snapshot) } } }
    }

    /** Envia uma mensagem na conversa ativa (IO em background) e a reflete localmente. */
    fun send(text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        val active = _active.value ?: return
        val cm = chatManager ?: return
        val entityJid = active.jid.asEntityBareJidIfPossible() ?: return
        append(active.jid, ChatMessage(nextId(), "Você", body, Instant.now(), own = true))
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { cm.chatWith(entityJid).send(body) } }
        }
    }

    /**
     * Envia um arquivo via HTTP File Upload (XEP-0363): faz upload para o serviço do servidor e manda a
     * URL resultante como mensagem. Substitui o P2P SI/SOCKS5 do `SparkTransferManager` antigo pelo caminho
     * moderno e mais confiável (o destinatário recebe um link HTTPS).
     */
    fun sendFile(file: File) {
        val active = _active.value ?: return
        val conn = xmppConnection ?: return
        val cm = chatManager ?: return
        val entityJid = active.jid.asEntityBareJidIfPossible() ?: return
        scope.launch {
            val url = withContext(Dispatchers.IO) {
                runCatching { HttpFileUploadManager.getInstanceFor(conn).uploadFile(file) }.getOrNull()
            } ?: return@launch
            val body = url.toString()
            append(active.jid, ChatMessage(nextId(), "Você", body, Instant.now(), own = true))
            withContext(Dispatchers.IO) { runCatching { cm.chatWith(entityJid).send(body) } }
        }
    }

    private fun append(jid: BareJid, message: ChatMessage) {
        ensureLoaded(jid)
        val snapshot = synchronized(store) {
            store.getOrPut(jid) { mutableListOf() }.add(message)
            store[jid]!!.toList()
        }
        val active = _active.value
        if (active != null && active.jid == jid) {
            _active.value = active.copy(messages = snapshot)
        }
        persist(jid)
    }

    private fun nextId() = ids.incrementAndGet().toString()
}
