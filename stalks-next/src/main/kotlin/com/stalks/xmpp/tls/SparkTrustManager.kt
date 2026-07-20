package com.stalks.xmpp.tls

import java.security.GeneralSecurityException
import java.security.cert.CertPath
import java.security.cert.CertPathBuilder
import java.security.cert.CertPathValidator
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateFactory
import java.security.cert.CertificateNotYetValidException
import java.security.cert.CertificateRevokedException
import java.security.cert.PKIXBuilderParameters
import java.security.cert.PKIXCertPathValidatorResult
import java.security.cert.PKIXRevocationChecker
import java.security.cert.X509CertSelector
import java.security.cert.X509Certificate
import java.util.EnumSet
import javax.net.ssl.X509TrustManager

/**
 * Porte fiel do `SparkTrustManager` clássico. Envolve o [SparkExceptionsTrustManager]: se o certificado
 * estiver na lista de exceções do usuário, passa; caso contrário valida validade temporal, tratamento de
 * self-signed e o caminho PKIX (com CRL/OCSP conforme [TlsSettings]) mais os BasicConstraints.
 *
 * Diferenças conscientes em relação ao original (para não arrastar BouncyCastle nem a UI/persistência):
 *  - o download manual de CRL (`loadCRL`/`downloadCRL`) e a blacklist de revogados foram omitidos; a
 *    revogação no caminho CA-assinado é feita pelo `PKIXRevocationChecker` padrão do JCA (CRL/OCSP).
 *    Um cert self-signed aceito não passa por checagem manual de CRL (TODO se necessário).
 */
class SparkTrustManager(
    private val store: CertificateStore,
    private val settings: TlsSettings,
) : X509TrustManager {

    private val exceptions = SparkExceptionsTrustManager(store)
    private val allStore = store.trustAnchors()

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String): Unit =
        throw UnsupportedOperationException("This implementation cannot validate client-provided chains.")

    override fun getAcceptedIssuers(): Array<X509Certificate> = acceptedIssuers(allStore)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        try {
            doTheChecks(chain, authType)
        } catch (e: CertPathValidatorException) {
            throw CertificateException(e)
        }
    }

    private fun doTheChecks(chain: Array<X509Certificate>, authType: String) {
        try {
            // primeiro: o certificado é aceito por estar na lista de exceções?
            exceptions.checkServerTrusted(chain, authType)
        } catch (ignored: CertificateException) {
            // não está nas exceções → aplica este trust manager.
            checkDateValidity(chain)

            if (!isSelfSigned(chain)) {
                try {
                    validatePath(chain)
                } catch (e: CertificateException) {
                    throw e
                } catch (e: GeneralSecurityException) {
                    throw CertPathValidatorException("Certificate path validation failed", e)
                }
            } else if (!settings.acceptSelfSigned) {
                throw CertificateException("Self Signed certificate")
            } else {
                // self-signed aceito: ainda precisa estar no TrustStore (hostname verification deve estar off).
                if (getAcceptedIssuers().none { it == chain[0] }) {
                    throw CertPathValidatorException("Certificate not in the TrustStore")
                }
            }
        }
    }

    /** Validade temporal de cada certificado (expirado / ainda-não-válido), respeitando os toggles. */
    private fun checkDateValidity(chain: Array<X509Certificate>) {
        for (cert in chain) {
            try {
                cert.checkValidity()
            } catch (e: CertificateExpiredException) {
                if (!settings.acceptExpired) throw CertificateException("Certificate is expired", e)
            } catch (e: CertificateNotYetValidException) {
                if (!settings.acceptNotValidYet) throw CertificateException("Certificate is not valid yet", e)
            }
        }
    }

    /**
     * Valida o caminho de certificação contra o [allStore] como fonte de trust anchors. A cadeia NÃO pode
     * ser self-signed (assume cadeia CA-assinada). Porte de `SparkTrustManager.validatePath`.
     */
    private fun validatePath(chain: Array<X509Certificate>) {
        require(!isSelfSigned(chain)) { "Method cannot be used with self-signed certificate." }

        // O trust anchor não deve entrar no certPath; senão OCSP/validação podem falhar. SPARK-2188
        val certificates = chain.filterNot { isRootCaCertificate(it) }
        val certPath = CertificateFactory.getInstance("X.509").generateCertPath(certificates)

        // SPARK-2185: garantir que não é vazio.
        if (certPath.certificates.isEmpty()) {
            throw CertificateException("Unable to build a certificate path from the provided chain.")
        }

        val certPathValidator = CertPathValidator.getInstance("PKIX")
        val certPathBuilder = CertPathBuilder.getInstance("PKIX")

        val toBeValidated = X509CertSelector().apply {
            certificate = certPath.certificates[0] as X509Certificate
        }
        val parameters = PKIXBuilderParameters(allStore, toBeValidated).apply {
            // usaremos PKIXRevocationChecker (ou nada, se revogação desligada) no lugar do checker padrão.
            isRevocationEnabled = false
        }

        if (!settings.acceptRevoked) {
            val checker = certPathBuilder.revocationChecker as PKIXRevocationChecker
            val checkerOptions = EnumSet.noneOf(PKIXRevocationChecker.Option::class.java)
            // soft-fail: em caso de problema de rede, a checagem de revogação é omitida em vez de falhar.
            if (settings.allowSoftFail) checkerOptions.add(PKIXRevocationChecker.Option.SOFT_FAIL)

            if (settings.checkOCSP && settings.checkCRL) {
                checker.options = checkerOptions
                parameters.addCertPathChecker(checker)
            } else if (!settings.checkOCSP && settings.checkCRL) {
                // só CRL, sem fallback para OCSP.
                checkerOptions.add(PKIXRevocationChecker.Option.PREFER_CRLS)
                checkerOptions.add(PKIXRevocationChecker.Option.NO_FALLBACK)
                checker.options = checkerOptions
                parameters.addCertPathChecker(checker)
            }
        }

        try {
            val validationResult = certPathValidator.validate(certPath, parameters) as PKIXCertPathValidatorResult
            val trustAnchor = validationResult.trustAnchor.trustedCert
                ?: throw CertificateException("certificate path failed: Trusted CA is NULL")
            checkBasicConstraints(certPath, trustAnchor)
        } catch (e: CertificateRevokedException) {
            throw CertificateException("Certificate was revoked", e)
        } catch (e: CertPathValidatorException) {
            val noOcspResponder = "Certificate does not specify OCSP responder"
            when {
                e.reason == CertPathValidatorException.BasicReason.EXPIRED && settings.acceptExpired -> Unit
                e.reason == CertPathValidatorException.BasicReason.NOT_YET_VALID && settings.acceptNotValidYet -> Unit
                e.reason == CertPathValidatorException.BasicReason.UNSPECIFIED && e.message == noOcspResponder -> Unit
                else -> throw e
            }
        }
    }

    /**
     * Valida os BasicConstraints de cada certificado da cadeia. Porte de `checkBasicConstraints`: todos os
     * certificados não-folha devem ser CA e respeitar o pathLenConstraint; o trust anchor é checado à parte.
     */
    private fun checkBasicConstraints(chain: CertPath, trustAnchor: X509Certificate) {
        // O primeiro (end-entity) é intencionalmente pulado.
        for (i in 1 until chain.certificates.size) {
            val cert = chain.certificates[i] as X509Certificate
            val pathLenConstraint = cert.basicConstraints
            val certsSeparating = i - 1
            if (certsSeparating > pathLenConstraint) {
                throw CertificateException(
                    "Certificate number $i in the chain failed the BasicConstraints check: " +
                        if (pathLenConstraint == -1) "CA flag not set"
                        else "pathLenConstraint to small (was: $pathLenConstraint needed:$certsSeparating)"
                )
            }
        }

        val pathLenConstraint = trustAnchor.basicConstraints
        val certsSeparating = chain.certificates.size - 1
        if (certsSeparating > pathLenConstraint) {
            throw CertificateException(
                "Trust anchor of the chain failed the BasicConstraints check: " +
                    if (pathLenConstraint == -1) "CA flag not set"
                    else "pathLenConstraint to small (was: $pathLenConstraint needed:$certsSeparating)"
            )
        }
    }
}
