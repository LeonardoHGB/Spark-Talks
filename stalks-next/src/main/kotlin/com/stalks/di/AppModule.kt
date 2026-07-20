package com.stalks.di

import com.stalks.chat.ChatService
import com.stalks.muc.MucService
import com.stalks.presence.ActivityService
import com.stalks.roster.RosterService
import com.stalks.settings.Encryptor
import com.stalks.settings.PreferencesStore
import com.stalks.settings.PropertiesPreferencesStore
import com.stalks.xmpp.TlsProvider
import com.stalks.xmpp.XmppConnectionFactory
import com.stalks.xmpp.XmppSession
import com.stalks.xmpp.tls.CertificateStore
import com.stalks.xmpp.tls.SparkCertificateStore
import com.stalks.xmpp.tls.SparkTlsProvider
import com.stalks.xmpp.tls.TlsSettings
import org.koin.dsl.module

/**
 * Container de DI (Koin) que substitui o service-locator estático `SparkManager` da stack antiga.
 * Cada manager vira um `single` injetável; nada de singletons globais amarrados a UI.
 */
val appModule = module {
    // Preferências persistidas + cifra de senhas (AES-256-GCM), portadas do Spark clássico.
    single { Encryptor() }
    single<PreferencesStore> { PropertiesPreferencesStore(encryptor = get()) }

    single { TlsSettings() }
    single<CertificateStore> { SparkCertificateStore() }
    // Binding padrão: TLS custom portado do Spark (trust store + exceções + client-cert + Direct TLS).
    // `DefaultTlsProvider` (PKIX padrão do JRE) fica como fallback.
    single<TlsProvider> { SparkTlsProvider(get(), get()) }
    single { XmppConnectionFactory(get()) }
    single { XmppSession(get()) }
    single { RosterService() }
    single { ChatService() }
    single { MucService() }
    single { ActivityService() }
}
