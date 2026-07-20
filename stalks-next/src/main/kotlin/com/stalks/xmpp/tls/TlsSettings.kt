package com.stalks.xmpp.tls

/**
 * Preferências de validação de certificado. Porte fiel dos toggles de `LocalPreferences` da stack antiga
 * (mesmos defaults do `default.properties`), agora como dado puro e injetável em vez de settings globais.
 *
 * Origem (Spark clássico): `isCheckCRL`/`isCheckOCSP`/`isAcceptExpired`/`isAcceptNotValidYet`/
 * `isAcceptRevoked`/`isAcceptSelfSigned`/`isAllowSoftFail`/`isAllowClientSideAuthentication`.
 */
data class TlsSettings(
    val checkCRL: Boolean = true,
    val checkOCSP: Boolean = false,
    val acceptExpired: Boolean = false,
    val acceptNotValidYet: Boolean = false,
    val acceptRevoked: Boolean = false,
    val acceptSelfSigned: Boolean = false,
    val allowSoftFail: Boolean = true,
    /** Habilita autenticação mútua (client-cert) — usa a identidade do usuário no handshake. */
    val allowClientSideAuthentication: Boolean = false,
)
