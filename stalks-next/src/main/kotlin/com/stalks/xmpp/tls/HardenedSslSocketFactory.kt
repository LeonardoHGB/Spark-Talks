package com.stalks.xmpp.tls

import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * [SSLSocketFactory] usado no caminho "Direct TLS" (XEP-0368, porta 5223). Delega a um contexto SSL
 * (o do [SparkSslContext] com o [SparkTrustManager], ou o padrão do JRE) e restringe cada socket que
 * produz a TLS moderno (1.2/1.3) e às cipher suites default do provider. Porte de `SparkSSLSocketFactory`.
 */
class HardenedSslSocketFactory private constructor(
    private val delegate: SSLSocketFactory,
) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        harden(delegate.createSocket(s, host, port, autoClose))

    override fun createSocket(host: String?, port: Int): Socket =
        harden(delegate.createSocket(host, port))

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        harden(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        harden(delegate.createSocket(host, port))

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        harden(delegate.createSocket(address, port, localAddress, localPort))

    override fun createSocket(): Socket = harden(delegate.createSocket())

    /** Restringe o socket a TLS 1.2/1.3 e às cipher suites default, em vez de deixar tudo habilitado. */
    private fun harden(socket: Socket): Socket {
        if (socket is SSLSocket) {
            val protocols = socket.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
            if (protocols.isNotEmpty()) socket.enabledProtocols = protocols.toTypedArray()
            socket.enabledCipherSuites = delegate.defaultCipherSuites
        }
        return socket
    }

    companion object {
        fun of(context: SSLContext) = HardenedSslSocketFactory(context.socketFactory)

        /** Factory endurecida sobre o contexto TLS padrão do JRE (validação PKIX do sistema). */
        fun standard() = HardenedSslSocketFactory(SSLContext.getDefault().socketFactory)
    }
}
