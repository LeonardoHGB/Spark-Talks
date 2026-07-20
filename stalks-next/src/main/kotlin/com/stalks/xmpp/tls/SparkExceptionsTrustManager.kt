package com.stalks.xmpp.tls

import java.security.GeneralSecurityException
import java.security.cert.CertPathValidator
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXBuilderParameters
import java.security.cert.PKIXCertPathValidatorResult
import java.security.cert.X509CertSelector
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/**
 * Trust manager das listas de exceção. Porte fiel do `SparkExceptionsTrustManager` clássico: aceita
 * certificados que o usuário exemptou manualmente. A única checagem é a de que o caminho de certificação
 * pode ser construído — sem verificação de validade temporal nem de revogação.
 */
class SparkExceptionsTrustManager(store: CertificateStore) : X509TrustManager {

    private val exceptionsStore = store.exceptionsKeyStore()
    private val allStore = store.exceptionAnchors()

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String): Unit =
        throw UnsupportedOperationException("This implementation cannot validate client-provided chains.")

    override fun getAcceptedIssuers(): Array<X509Certificate> = acceptedIssuers(allStore)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        try {
            // se o end-entity está na lista de exceções, passa; senão o certificado exemptado pode estar
            // mais acima na cadeia — nesse caso o caminho ainda precisa ser construído.
            if (!isFirstCertExempted(chain)) validatePath(chain)
        } catch (e: CertificateException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw CertificateException("Cannot build certificate chain", e)
        } catch (e: IllegalArgumentException) {
            throw CertificateException("Cannot build certificate chain", e)
        }
    }

    /**
     * Valida o caminho de certificação. Por ser exceção, não faz checagens de revogação nem de validade
     * temporal — mas o caminho ainda precisa ligar o certificado do servidor a um root CA no KeyStore.
     */
    private fun validatePath(chain: Array<X509Certificate>) {
        require(!isSelfSigned(chain)) { "Method cannot be used with self-signed certificate." }

        // O trust anchor (root CA) não deve entrar no certPath; senão validações (ex.: OCSP) podem falhar. SPARK-2188
        val certificates = chain.filterNot { isRootCaCertificate(it) }
        val certPath = CertificateFactory.getInstance("X.509").generateCertPath(certificates)

        // SPARK-2185: garantir que não é vazio.
        if (certPath.certificates.isEmpty()) {
            throw CertificateException("Unable to build a certificate path from the provided chain.")
        }

        val validator = CertPathValidator.getInstance("PKIX")
        val toBeValidated = X509CertSelector().apply {
            certificate = certPath.certificates[0] as X509Certificate
        }
        val parameters = PKIXBuilderParameters(allStore, toBeValidated).apply {
            isRevocationEnabled = false // é o trust manager de 'exceção': sem revogação.
        }

        try {
            val result = validator.validate(certPath, parameters) as PKIXCertPathValidatorResult
            result.trustAnchor.trustedCert
                ?: throw CertificateException("certificate path failed: Trusted CA is NULL")
        } catch (e: CertPathValidatorException) {
            // exceções ignoram datas de expiração / not-yet-valid.
            when (e.reason) {
                CertPathValidatorException.BasicReason.EXPIRED,
                CertPathValidatorException.BasicReason.NOT_YET_VALID -> Unit
                else -> throw e
            }
        }
    }

    /** Checa se o certificado relevante da cadeia está no store de exceções. */
    private fun isFirstCertExempted(chain: Array<X509Certificate>): Boolean =
        if (isOrderFromSubjectToIssuer(chain)) {
            exceptionsStore.getCertificateAlias(chain[0]) != null
        } else {
            exceptionsStore.getCertificateAlias(chain[chain.size - 1]) != null
        }
}
