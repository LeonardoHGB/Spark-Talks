package com.stalks.xmpp.tls

import com.stalks.xmpp.XmppConfig
import org.jivesoftware.smack.ConnectionConfiguration.SecurityMode
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import java.net.InetAddress
import javax.net.ssl.SSLSocketFactory

/** Porta padrão do Direct TLS (XEP-0368). */
const val DIRECT_TLS_PORT = 5223

/** Mapeia a segurança do [XmppConfig] para o [SecurityMode] do Smack (Direct TLS ⇒ ifpossible). */
fun securityModeFor(config: XmppConfig): SecurityMode {
    if (config.directTls) return SecurityMode.ifpossible
    return when (config.security) {
        XmppConfig.Security.DISABLED -> SecurityMode.disabled
        XmppConfig.Security.IF_POSSIBLE -> SecurityMode.ifpossible
        XmppConfig.Security.REQUIRED -> SecurityMode.required
    }
}

/**
 * Configura o caminho Direct TLS (XEP-0368) no builder — porte do ramo `useDirectTls` de
 * `LoginUIPanel.configureConnectionTls`.
 *
 * O Smack não aplica a troca de porta do XEP-0368 se o host não mudar; por isso, quando host/porta não
 * foram configurados explicitamente, forçamos o host (para o IP resolvido — a verificação do certificado
 * no XMPP é feita contra o domínio, não contra o host TCP) e a porta 5223. Em seguida instalamos a
 * [SSLSocketFactory] endurecida e rebaixamos o SecurityMode para `ifpossible` (o Smack não reconhece o
 * socket Direct TLS como seguro sob `required`, embora ele já seja TLS).
 */
fun applyDirectTls(
    builder: XMPPTCPConnectionConfiguration.Builder,
    config: XmppConfig,
    socketFactory: SSLSocketFactory,
) {
    if (!config.hostAndPortConfigured) {
        val server = config.host ?: config.domain
        builder.setHost(InetAddress.getByName(server).hostAddress)
        builder.setPort(DIRECT_TLS_PORT)
    }
    builder.setSocketFactory(socketFactory)
    builder.setSecurityMode(SecurityMode.ifpossible)
}
