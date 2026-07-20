package com.stalks.xmpp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jivesoftware.smack.SmackConfiguration
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smackx.carbons.CarbonManager
import org.jivesoftware.smackx.chatstates.ChatStateManager
import org.jivesoftware.smack.ReconnectionManager
import org.jxmpp.jid.parts.Resourcepart

/**
 * Dono do ciclo de vida da conexão XMPP (o papel do antigo `SessionManager`), agora orientado a
 * coroutines e expondo o estado via {@link StateFlow} para a UI reativa (Compose).
 *
 * Substitui o `SwingWorker`/`TaskEngine` caseiros: o IO de rede roda em Dispatchers.IO, e a UI apenas
 * observa `state`. Sem threads cruas, sem casts destipados.
 */
class XmppSession(
    private val factory: XmppConnectionFactory,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    @Volatile
    private var connection: XMPPTCPConnection? = null

    /** Conecta e autentica em background; atualiza `state` em cada etapa. */
    fun login(config: XmppConfig) {
        scope.launch {
            try {
                _state.value = ConnectionState.Connecting
                SmackConfiguration.setDefaultReplyTimeout(config.replyTimeoutSeconds * 1000)
                val conn = withContext(Dispatchers.IO) {
                    factory.create(config).apply { connect() }
                }
                connection = conn

                _state.value = ConnectionState.Authenticating
                withContext(Dispatchers.IO) {
                    if (config.anonymous) {
                        conn.login()
                    } else {
                        val resource = config.resource?.trim()?.takeIf { it.isNotEmpty() }
                        if (resource != null) {
                            conn.login(config.username, config.password, Resourcepart.from(resource))
                        } else {
                            conn.login(config.username, config.password)
                        }
                    }
                    enablePostLogin(conn, config)
                }
                _state.value = ConnectionState.Connected(conn.user)
            } catch (e: Exception) {
                _state.value = ConnectionState.Failed(translate(e), e)
            }
        }
    }

    fun logout() {
        val conn = connection ?: return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { conn.disconnect() } }
            connection = null
            _state.value = ConnectionState.Disconnected
        }
    }

    fun connectionOrNull(): XMPPTCPConnection? = connection

    private fun enablePostLogin(conn: XMPPTCPConnection, config: XmppConfig) {
        ReconnectionManager.getInstanceFor(conn).apply {
            setFixedDelay(config.reconnectDelaySeconds)
            setReconnectionPolicy(ReconnectionManager.ReconnectionPolicy.FIXED_DELAY)
            enableAutomaticReconnection()
        }
        CarbonManager.getInstanceFor(conn).let { if (it.isSupportedByServer) it.enableCarbons() }
        ChatStateManager.getInstance(conn)
    }

    /** Mapeia exceções do Smack para mensagens amigáveis (equivalente ao bloco catch do login antigo). */
    private fun translate(e: Exception): String {
        val msg = e.message ?: return "Falha ao conectar."
        return when {
            msg.contains("not-authorized") -> "Usuário ou senha inválidos."
            msg.contains("UnknownHostException") || msg.contains("Connection refused") ||
                msg.contains("Network is unreachable") -> "Servidor indisponível."
            msg.contains("Hostname verification") -> "Falha na verificação do certificado (hostname)."
            msg.contains("valid certification path") -> "Falha na verificação do certificado."
            msg.contains("conflict") -> "Já existe uma sessão com esse recurso."
            else -> e.localizedMessage ?: "Falha ao conectar."
        }
    }
}
