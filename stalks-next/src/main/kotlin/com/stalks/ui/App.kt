package com.stalks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.stalks.chat.ChatService
import com.stalks.muc.MucService
import com.stalks.presence.ActivityService
import com.stalks.roster.RosterService
import com.stalks.settings.LoginPreferences
import com.stalks.settings.PreferencesStore
import com.stalks.xmpp.ConnectionState
import com.stalks.xmpp.XmppConfig
import com.stalks.xmpp.XmppSession

/** Dados de uma tentativa de login, retidos para persistir as preferências quando a conexão dá certo. */
private data class LoginAttempt(
    val username: String,
    val server: String,
    val password: String,
    val savePassword: Boolean,
    val autoLogin: Boolean,
)

/**
 * Raiz da UI. Exercita a fatia vertical: Compose (estado) → XmppSession (coroutines) → factory → Smack,
 * e, ao conectar, mostra o workspace (contatos ao vivo | conversa) alimentado por RosterService/ChatService.
 *
 * Preferências: o formulário é pré-preenchido a partir do [PreferencesStore] (usuário/servidor/senha salva);
 * ao conectar com sucesso, a conta é persistida (senha cifrada via `Encryptor` só se "salvar senha" estiver
 * marcado). Com auto-login habilitado e senha salva, a conexão é disparada na abertura.
 */
@Composable
fun App(
    session: XmppSession,
    roster: RosterService,
    chat: ChatService,
    muc: MucService,
    prefs: PreferencesStore,
    activity: ActivityService,
) {
    val state by session.state.collectAsState()

    val saved = remember { prefs.loadLogin() }
    val savedPassword = remember {
        if (saved.savePassword && saved.username.isNotBlank()) prefs.loadPassword(saved.bareJid()) else null
    }
    var attempt by remember { mutableStateOf<LoginAttempt?>(null) }

    // Liga/desliga os serviços de sessão conforme a conexão e persiste a conta ao conectar.
    LaunchedEffect(state) {
        when (state) {
            is ConnectionState.Connected -> {
                session.connectionOrNull()?.let {
                    roster.bind(it)
                    chat.bind(it)
                    muc.bind(it)
                    activity.bind(it)
                }
                attempt?.let { a ->
                    prefs.saveLogin(
                        LoginPreferences(a.username, a.server, a.savePassword, a.autoLogin),
                        if (a.savePassword) a.password else null,
                    )
                }
            }
            ConnectionState.Disconnected -> {
                roster.unbind()
                chat.unbind()
                muc.unbind()
                activity.unbind()
            }
            else -> {}
        }
    }

    // Auto-login (uma vez): dispara a conexão se habilitado e há senha salva.
    LaunchedEffect(Unit) {
        if (saved.autoLogin && !savedPassword.isNullOrEmpty() && saved.server.isNotBlank()) {
            attempt = LoginAttempt(saved.username, saved.server, savedPassword, savePassword = true, autoLogin = true)
            session.login(XmppConfig(username = saved.username, password = savedPassword, domain = saved.server))
        }
    }

    MaterialTheme(colorScheme = stalksDarkColors()) {
        when (val s = state) {
            is ConnectionState.Connected -> WorkspaceLayout(roster, chat, muc, activity)
            else -> LoginGate(s, saved, savedPassword) { a ->
                attempt = a
                session.login(XmppConfig(username = a.username, password = a.password, domain = a.server))
            }
        }
    }
}

/** Qual serviço alimenta o painel de conversa: chat 1:1 ou sala (MUC). */
private enum class Pane { DIRECT, ROOM }

@Composable
private fun WorkspaceLayout(
    roster: RosterService,
    chat: ChatService,
    muc: MucService,
    activity: ActivityService,
) {
    val contacts by roster.contacts.collectAsState()
    val directActive by chat.active.collectAsState()
    val roomActive by muc.active.collectAsState()
    val rooms by muc.joinedRooms.collectAsState()
    val activities by activity.contactActivities.collectAsState()
    val ownActivity by activity.ownActivity.collectAsState()
    var pane by remember { mutableStateOf(Pane.DIRECT) }

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(300.dp).fillMaxHeight()) {
            WorkspaceScreen(
                contacts = contacts,
                rooms = rooms,
                activities = activities,
                ownActivity = ownActivity,
                onOpen = { chat.open(it.jid, it.name); pane = Pane.DIRECT },
                onOpenRoom = { muc.open(it.jid); pane = Pane.ROOM },
                onJoinRoom = { muc.join(it) },
            )
        }
        VerticalDivider(Modifier.fillMaxHeight(), color = Color(0xFF232428))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (pane == Pane.ROOM) {
                ChatScreen(roomActive, onSend = { muc.send(it) }, onAttach = { muc.sendFile(it) })
            } else {
                ChatScreen(directActive, onSend = { chat.send(it) }, onAttach = { chat.sendFile(it) })
            }
        }
    }
}

@Composable
private fun LoginGate(
    state: ConnectionState,
    saved: LoginPreferences,
    savedPassword: String?,
    onLogin: (LoginAttempt) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("STalks", style = MaterialTheme.typography.headlineMedium)
        when (state) {
            ConnectionState.Connecting, ConnectionState.Authenticating -> {
                CircularProgressIndicator()
                Text(if (state == ConnectionState.Connecting) "Conectando…" else "Autenticando…")
            }
            else -> LoginForm(
                saved = saved,
                savedPassword = savedPassword,
                error = (state as? ConnectionState.Failed)?.reason,
                onLogin = onLogin,
            )
        }
    }
}

@Composable
private fun LoginForm(
    saved: LoginPreferences,
    savedPassword: String?,
    error: String?,
    onLogin: (LoginAttempt) -> Unit,
) {
    var user by remember { mutableStateOf(saved.username) }
    var server by remember { mutableStateOf(saved.server) }
    var pass by remember { mutableStateOf(savedPassword ?: "") }
    var savePassword by remember { mutableStateOf(saved.savePassword) }
    var autoLogin by remember { mutableStateOf(saved.autoLogin) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OutlinedTextField(user, { user = it }, label = { Text("Usuário") }, modifier = Modifier.width(300.dp))
        OutlinedTextField(server, { server = it }, label = { Text("Servidor") }, modifier = Modifier.width(300.dp))
        OutlinedTextField(
            pass, { pass = it }, label = { Text("Senha") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.width(300.dp),
        )
        CheckRow("Salvar senha", savePassword) {
            savePassword = it
            if (!it) autoLogin = false // auto-login exige senha salva
        }
        CheckRow("Entrar automaticamente", autoLogin) {
            autoLogin = it
            if (it) savePassword = true
        }
        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = { onLogin(LoginAttempt(user.trim(), server.trim(), pass, savePassword, autoLogin)) },
            enabled = user.isNotBlank() && server.isNotBlank() && pass.isNotBlank(),
        ) { Text("Entrar") }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.width(300.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
