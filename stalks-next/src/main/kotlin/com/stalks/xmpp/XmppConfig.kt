package com.stalks.xmpp

/**
 * Parâmetros de conexão XMPP, desacoplados da UI e do LocalPreferences da stack antiga.
 * É o que o antigo `LoginUIPanel.retrieveConnectionConfiguration()` extraía do Swing —
 * aqui vira um dado puro, testável e injetável.
 */
data class XmppConfig(
    val username: String,
    val password: String,
    /** Domínio XMPP (parte depois do @). Ex.: "empresa.com". */
    val domain: String,
    /** Host/porta explícitos (quando o servidor não é resolvido por DNS SRV a partir do domínio). */
    val host: String? = null,
    val port: Int = 5222,
    val hostAndPortConfigured: Boolean = false,
    val security: Security = Security.REQUIRED,
    /** Direct TLS (XEP-0368) na porta 5223, em vez de STARTTLS. */
    val directTls: Boolean = false,
    val compressionEnabled: Boolean = false,
    val anonymous: Boolean = false,
    val debuggerEnabled: Boolean = false,
    val disableHostnameVerification: Boolean = false,
    /** Recurso XMPP (o "/resource" do full JID). Nulo → o servidor decide. */
    val resource: String? = null,
    val replyTimeoutSeconds: Int = 30,
    val reconnectDelaySeconds: Int = 5,
    val proxy: ProxyConfig? = null,
) {
    enum class Security { DISABLED, IF_POSSIBLE, REQUIRED }

    data class ProxyConfig(
        val type: Type,
        val host: String,
        val port: Int,
        val user: String? = null,
        val password: String? = null,
    ) {
        enum class Type { HTTP, SOCKS5 }
    }
}
