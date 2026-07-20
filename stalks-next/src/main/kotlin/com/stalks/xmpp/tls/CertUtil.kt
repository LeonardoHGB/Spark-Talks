package com.stalks.xmpp.tls

import java.security.KeyStore
import java.security.cert.X509Certificate

/** Utilitários compartilhados entre os trust managers — porte de `SparkTrustManager`/`GeneralTrustManager`. */

/** True quando a cadeia é um único certificado auto-assinado (issuer == subject e length == 1). */
fun isSelfSigned(chain: Array<X509Certificate>): Boolean =
    chain.size == 1 &&
        chain[0].issuerX500Principal.name == chain[0].subjectX500Principal.name

/** True quando o certificado é um root CA: issuer == subject e é CA (BasicConstraints >= 0). */
fun isRootCaCertificate(cert: X509Certificate): Boolean =
    cert.issuerX500Principal.name == cert.subjectX500Principal.name && cert.basicConstraints > -1

/**
 * True quando a cadeia está ordenada do end-entity (índice 0) para o issuer/root (fim), isto é,
 * o issuer de cada cert é o subject do próximo. Porte de `GeneralTrustManager.isOrderFromSubjectToIssuer`.
 */
fun isOrderFromSubjectToIssuer(chain: Array<X509Certificate>): Boolean {
    for (i in 0 until chain.size - 1) {
        if (chain[i].issuerX500Principal.name != chain[i + 1].subjectX500Principal.name) return false
    }
    return true
}

/** Todos os certificados de um store como lista de emissores aceitos (porte de `getAcceptedIssuers`). */
fun acceptedIssuers(store: KeyStore): Array<X509Certificate> {
    val certs = ArrayList<X509Certificate>()
    val aliases = store.aliases()
    while (aliases.hasMoreElements()) {
        val cert = store.getCertificate(aliases.nextElement())
        if (cert is X509Certificate) certs.add(cert)
    }
    return certs.toTypedArray()
}
