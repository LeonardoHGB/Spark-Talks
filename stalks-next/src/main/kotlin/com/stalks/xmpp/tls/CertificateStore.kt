package com.stalks.xmpp.tls

import com.stalks.settings.stalksHome
import java.io.File
import java.io.FileInputStream
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager
import javax.net.ssl.KeyManagerFactory

/**
 * Fonte dos KeyStores usados na validação TLS. Abstrai a persistência que, na stack antiga, ficava
 * espalhada por `CertificateController`/`CertManager`: aqui a UI/cadeia de validação só pede os stores.
 */
interface CertificateStore {
    /** Âncoras de confiança do [SparkTrustManager]: truststore do usuário + cacerts do JRE. */
    fun trustAnchors(): KeyStore

    /** Âncoras do caminho de exceções ([SparkExceptionsTrustManager]): exceptions + cacerts_exceptions. */
    fun exceptionAnchors(): KeyStore

    /** KeyStore cru de exceções — para checar se um certificado exato foi exemptado pelo usuário. */
    fun exceptionsKeyStore(): KeyStore

    /** KeyManagers da identidade do cliente (client-cert), ou `null` se não houver identitystore. */
    fun identityKeyManagers(): Array<KeyManager>?
}

/**
 * Impl padrão baseada em arquivos: lê os mesmos KeyStores JKS que o Spark clássico usava
 * (`security/{truststore,exceptions,cacerts_exceptions,identitystore}`, senha "changeit") mais o
 * `cacerts` do JRE. Porte de `CertManager.openKeyStore` + `SparkTrustManager.loadKeyStores`.
 *
 * O diretório padrão é o do STalks novo (`~/.stalks/security`). Apontá-lo para o diretório `security/`
 * do Spark antigo reaproveita todos os certificados já confiados pelo usuário (importador — ver
 * INVENTARIO_MIGRACAO.md §8). Se um store não existir, vira um JKS vazio (como na stack antiga).
 */
class SparkCertificateStore(
    private val securityDir: File = defaultSecurityDir(),
    private val password: CharArray = "changeit".toCharArray(),
) : CertificateStore {

    override fun trustAnchors(): KeyStore = aggregate(loadJks(file(TRUSTSTORE)), jreCacerts())

    override fun exceptionAnchors(): KeyStore =
        aggregate(loadJks(file(EXCEPTIONS)), loadJks(file(CACERTS_EXCEPTIONS)))

    override fun exceptionsKeyStore(): KeyStore = loadJks(file(EXCEPTIONS))

    override fun identityKeyManagers(): Array<KeyManager>? {
        val idFile = file(IDENTITYSTORE)
        if (!idFile.exists() || idFile.length() == 0L) return null
        val ks = loadJks(idFile)
        val kmf = KeyManagerFactory.getInstance("SunX509", "SunJSSE")
        kmf.init(ks, password)
        return kmf.keyManagers
    }

    private fun file(name: String) = File(securityDir, name)

    /** Carrega um JKS do disco; se ausente/vazio devolve um store vazio (evita EOFException). */
    private fun loadJks(f: File): KeyStore {
        val ks = KeyStore.getInstance("JKS")
        if (f.exists() && !f.isDirectory && f.length() > 0) {
            FileInputStream(f).use { ks.load(it, password) }
        } else {
            ks.load(null, password)
        }
        return ks
    }

    private fun jreCacerts(): KeyStore =
        loadJks(File(System.getProperty("java.home"), "lib/security/cacerts"))

    /** Junta os certificados de vários stores num único JKS de âncoras (papel do `allStore` antigo). */
    private fun aggregate(vararg sources: KeyStore): KeyStore {
        val out = KeyStore.getInstance("JKS")
        out.load(null, password)
        var i = 0
        for (src in sources) {
            val aliases = src.aliases()
            while (aliases.hasMoreElements()) {
                val cert = src.getCertificate(aliases.nextElement())
                if (cert is X509Certificate) out.setCertificateEntry("anchor-${i++}", cert)
            }
        }
        return out
    }

    companion object {
        const val TRUSTSTORE = "truststore"
        const val EXCEPTIONS = "exceptions"
        const val CACERTS_EXCEPTIONS = "cacerts_exceptions"
        const val IDENTITYSTORE = "identitystore"

        fun defaultSecurityDir(): File = File(stalksHome(), "security")
    }
}
