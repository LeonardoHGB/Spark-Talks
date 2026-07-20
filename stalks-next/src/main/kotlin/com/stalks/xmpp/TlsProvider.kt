package com.stalks.xmpp

import com.stalks.xmpp.tls.HardenedSslSocketFactory
import com.stalks.xmpp.tls.applyDirectTls
import com.stalks.xmpp.tls.securityModeFor
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smack.util.TLSUtils

/**
 * Ponto de extensão para a configuração de TLS da conexão. Isola o miolo de segurança para que a
 * {@link XmppConnectionFactory} não dependa de detalhes de trust store / client-cert.
 *
 * Chamado apenas quando a conexão usa TLS (STARTTLS ou Direct TLS). A implementação é responsável por
 * definir o SecurityMode e, no caso Direct TLS (XEP-0368), o host/porta e a socket factory.
 */
interface TlsProvider {
    fun configure(builder: XMPPTCPConnectionConfiguration.Builder, config: XmppConfig)
}

/**
 * TLS padrão do Smack (validação PKIX do JRE). Sem trust store custom nem client-cert — cobre o caminho
 * comum. O `com.stalks.xmpp.tls.SparkTlsProvider` porta o TLS custom do Spark (trust store + exceções +
 * client-cert) e é o binding padrão no `AppModule`; este default fica como fallback.
 */
class DefaultTlsProvider : TlsProvider {
    override fun configure(builder: XMPPTCPConnectionConfiguration.Builder, config: XmppConfig) {
        if (config.disableHostnameVerification) {
            TLSUtils.disableHostnameVerificationForTlsCertificates(builder)
        }
        if (config.directTls) {
            // Direct TLS exige uma socket factory TLS já no primeiro byte — usamos o contexto padrão do JRE.
            applyDirectTls(builder, config, HardenedSslSocketFactory.standard())
        } else {
            builder.setSecurityMode(securityModeFor(config))
        }
    }
}
