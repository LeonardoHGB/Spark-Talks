package com.stalks

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.stalks.chat.ChatService
import com.stalks.di.appModule
import com.stalks.muc.MucService
import com.stalks.presence.ActivityService
import com.stalks.roster.RosterService
import com.stalks.settings.PreferencesStore
import com.stalks.ui.App
import com.stalks.xmpp.XmppSession
import org.koin.core.context.startKoin

/** Entrypoint do STalks (stack nova). Inicia o DI (Koin) e abre a janela Compose. */
fun main() = application {
    val koin = startKoin { modules(appModule) }.koin
    Window(onCloseRequest = ::exitApplication, title = "STalks") {
        App(
            koin.get<XmppSession>(),
            koin.get<RosterService>(),
            koin.get<ChatService>(),
            koin.get<MucService>(),
            koin.get<PreferencesStore>(),
            koin.get<ActivityService>(),
        )
    }
}
