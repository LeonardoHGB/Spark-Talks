package com.stalks.xmpp.tls

import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * Cria e inicializa um [SSLContext] com o [SparkTrustManager] e, opcionalmente, a identidade do cliente.
 * Porte de `SparkSSLContextCreator.setUpContext`.
 */
object SparkSslContext {

    /** Lado da autenticação (client-side é a autenticação mútua/client-cert). */
    enum class Options { BOTH, ONLY_SERVER_SIDE, ONLY_CLIENT_SIDE }

    fun create(options: Options, store: CertificateStore, settings: TlsSettings): SSLContext {
        val context = SSLContext.getInstance("TLS")
        val trust = arrayOf<X509TrustManager>(SparkTrustManager(store, settings))
        when (options) {
            Options.ONLY_SERVER_SIDE ->
                context.init(null, trust, SecureRandom())
            Options.BOTH ->
                context.init(store.identityKeyManagers(), trust, SecureRandom())
            Options.ONLY_CLIENT_SIDE ->
                context.init(store.identityKeyManagers(), null, SecureRandom())
        }
        return context
    }

    /** Opções derivadas das preferências: BOTH quando client-cert está habilitado, senão só servidor. */
    fun optionsFor(settings: TlsSettings): Options =
        if (settings.allowClientSideAuthentication) Options.BOTH else Options.ONLY_SERVER_SIDE
}
