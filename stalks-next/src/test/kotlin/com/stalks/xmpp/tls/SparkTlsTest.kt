package com.stalks.xmpp.tls

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.security.cert.CertificateException
import java.security.cert.X509Certificate

/**
 * Smoke tests do TLS custom portado. Não dependem de rede nem de fixtures externas: usam os próprios
 * roots CA do `cacerts` do JRE (que são certificados auto-assinados reais) para exercitar o caminho de
 * validação self-signed do [SparkTrustManager] em runtime — pega falhas de carregamento de KeyStore e da
 * lógica de agregação que o compilador não veria.
 */
class SparkTlsTest {

    // Diretório de segurança inexistente de propósito: força o fallback a stores vazios + cacerts do JRE,
    // exatamente o cenário de "instalação nova" do STalks.
    private val store = SparkCertificateStore(securityDir = File("build/tmp/nonexistent-security"))

    private fun aValidRootFromCacerts(): X509Certificate {
        val anchors = store.trustAnchors()
        val aliases = anchors.aliases()
        while (aliases.hasMoreElements()) {
            val cert = anchors.getCertificate(aliases.nextElement())
            if (cert is X509Certificate && isSelfSigned(arrayOf(cert))) {
                runCatching { cert.checkValidity() }.onSuccess { return cert }
            }
        }
        throw IllegalStateException("Nenhum root CA válido encontrado no cacerts do JRE")
    }

    @Test
    fun `trust anchors incluem os cacerts do JRE mesmo sem stores do usuario`() {
        assertTrue(store.trustAnchors().size() > 0, "cacerts do JRE deveriam popular as âncoras")
        assertNull(store.identityKeyManagers(), "sem identitystore não deveria haver client-cert")
    }

    @Test
    fun `getAcceptedIssuers reflete as ancoras carregadas`() {
        val tm = SparkTrustManager(store, TlsSettings())
        assertTrue(tm.acceptedIssuers.isNotEmpty())
    }

    @Test
    fun `checkClientTrusted nao e suportado (so validamos servidor)`() {
        val tm = SparkTrustManager(store, TlsSettings())
        assertThrows(UnsupportedOperationException::class.java) {
            tm.checkClientTrusted(arrayOf(aValidRootFromCacerts()), "RSA")
        }
    }

    @Test
    fun `cert self-signed e rejeitado quando acceptSelfSigned=false`() {
        val tm = SparkTrustManager(store, TlsSettings(acceptSelfSigned = false))
        assertThrows(CertificateException::class.java) {
            tm.checkServerTrusted(arrayOf(aValidRootFromCacerts()), "RSA")
        }
    }

    @Test
    fun `cert self-signed presente no truststore e aceito quando acceptSelfSigned=true`() {
        val tm = SparkTrustManager(store, TlsSettings(acceptSelfSigned = true))
        // O root veio do cacerts (que compõe as trustAnchors), então está no store e deve passar.
        tm.checkServerTrusted(arrayOf(aValidRootFromCacerts()), "RSA")
    }

    @Test
    fun `securityMode Direct TLS e ifpossible`() {
        val cfg = com.stalks.xmpp.XmppConfig(
            username = "u", password = "p", domain = "example.com", directTls = true,
        )
        assertEquals(
            org.jivesoftware.smack.ConnectionConfiguration.SecurityMode.ifpossible,
            securityModeFor(cfg),
        )
        assertFalse(cfg.hostAndPortConfigured)
    }
}
