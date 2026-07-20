package com.stalks.xmpp.tls

import com.stalks.xmpp.TlsProvider
import com.stalks.xmpp.XmppConfig
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smack.util.TLSUtils

/**
 * [TlsProvider] que porta o TLS custom do Spark clássico: trust store do usuário + lista de exceções +
 * autenticação mútua (client-cert) + Direct TLS (XEP-0368). Porte fiel de
 * `LoginUIPanel.configureConnectionTls`, mas desacoplado do Swing/LocalPreferences.
 *
 * - **STARTTLS** (porta 5222): instala um [SparkSslContext] (com [SparkTrustManager]) via
 *   `setSslContextFactory` e também um `setCustomX509TrustManager` — igual ao original.
 * - **Direct TLS** (porta 5223): instala a [HardenedSslSocketFactory] sobre o mesmo contexto.
 */
class SparkTlsProvider(
    private val store: CertificateStore,
    private val settings: TlsSettings,
) : TlsProvider {

    override fun configure(builder: XMPPTCPConnectionConfiguration.Builder, config: XmppConfig) {
        if (config.disableHostnameVerification) {
            TLSUtils.disableHostnameVerificationForTlsCertificates(builder)
        }

        val options = SparkSslContext.optionsFor(settings)
        val context = SparkSslContext.create(options, store, settings)

        if (config.directTls) {
            applyDirectTls(builder, config, HardenedSslSocketFactory.of(context))
        } else {
            builder.setSslContextFactory { context }
            builder.setSecurityMode(securityModeFor(config))
            builder.setCustomX509TrustManager(SparkTrustManager(store, settings))
        }
    }
}
