package com.stalks.xmpp

import org.jivesoftware.smack.ConnectionConfiguration.SecurityMode
import org.jivesoftware.smack.proxy.ProxyInfo
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jxmpp.jid.impl.JidCreate

/**
 * Constrói uma {@link XMPPTCPConnection} configurada a partir de um {@link XmppConfig}.
 *
 * Porte fiel de `LoginUIPanel.retrieveConnectionConfiguration()` + `configureConnectionTls()` da stack
 * antiga, mas SEM dependência de Swing/LocalPreferences — recebe um dado puro e devolve a conexão.
 *
 * Diferença deliberada da stack antiga: o Stream Management (XEP-0198) é RELIGADO por padrão
 * (a stack antiga o desligava — TODO SPARK-2140), melhorando resiliência a quedas de rede.
 *
 * O TLS é delegado a um {@link TlsProvider} injetável: o `com.stalks.xmpp.tls.SparkTlsProvider` porta o
 * TLS custom do Spark (trust store + exceções + client-cert + Direct TLS) sem tocar esta classe.
 */
class XmppConnectionFactory(
    private val tls: TlsProvider = DefaultTlsProvider(),
) {

    fun create(config: XmppConfig): XMPPTCPConnection {
        // Religa o Stream Management por padrão (ver KDoc).
        XMPPTCPConnection.setUseStreamManagementDefault(true)
        return XMPPTCPConnection(buildConfiguration(config))
    }

    fun buildConfiguration(config: XmppConfig): XMPPTCPConnectionConfiguration {
        val builder = XMPPTCPConnectionConfiguration.builder()
            .setUsernameAndPassword(config.username, config.password)
            .setXmppDomain(JidCreate.domainBareFromOrThrowUnchecked(config.domain))
            .setPort(config.port)
            .setSendPresence(false)
            .setCompressionEnabled(config.compressionEnabled)

        if (config.debuggerEnabled) {
            builder.enableDefaultDebugger()
        }
        if (config.hostAndPortConfigured && config.host != null) {
            builder.setHost(config.host)
        }
        config.proxy?.let { builder.setProxyInfo(toProxyInfo(it)) }

        // TLS habilitado a menos que explicitamente desligado (Direct TLS sempre implica TLS). O provider é o
        // dono de todo o wiring de segurança: SecurityMode, host/porta do Direct TLS e socket/SSL factory.
        val tlsEnabled = config.directTls || config.security != XmppConfig.Security.DISABLED
        if (tlsEnabled) {
            tls.configure(builder, config)
        } else {
            builder.setSecurityMode(SecurityMode.disabled)
        }

        if (config.anonymous && !config.username.isBlank()) {
            builder.performSaslAnonymousAuthentication()
        }
        return builder.build()
    }

    private fun toProxyInfo(p: XmppConfig.ProxyConfig): ProxyInfo {
        val type = when (p.type) {
            XmppConfig.ProxyConfig.Type.HTTP -> ProxyInfo.ProxyType.HTTP
            XmppConfig.ProxyConfig.Type.SOCKS5 -> ProxyInfo.ProxyType.SOCKS5
        }
        return ProxyInfo(type, p.host, p.port, p.user, p.password)
    }
}
