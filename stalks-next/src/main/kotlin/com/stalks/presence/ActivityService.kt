package com.stalks.presence

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jivesoftware.smack.XMPPConnection

/**
 * Orquestra a rich-presence do STalks: registra o provider, roda os detectores (processos + Spotify),
 * publica a atividade própria via PEP e assina as dos contatos, expondo tudo como [StateFlow] para a UI.
 *
 * Prioridade da atividade própria: reunião > jogo > música. Uma mudança só publica se o resultado mudou.
 */
class ActivityService(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    /** Atividade (texto de exibição) por JID bare dos contatos. */
    private val _contactActivities = MutableStateFlow<Map<String, String>>(emptyMap())
    val contactActivities: StateFlow<Map<String, String>> = _contactActivities.asStateFlow()

    /** Texto de exibição da atividade própria (ou null). */
    private val _ownActivity = MutableStateFlow<String?>(null)
    val ownActivity: StateFlow<String?> = _ownActivity.asStateFlow()

    private val processDetector = ProcessActivityDetector(::onProcess)
    private val spotify = SpotifyNowPlaying(::onTrack)

    @Volatile private var connection: XMPPConnection? = null
    @Volatile private var lastProcess: StalksActivity = StalksActivity.EMPTY
    @Volatile private var lastTrack: SpotifyNowPlaying.Track? = null
    @Volatile private var published: StalksActivity? = null

    fun bind(connection: XMPPConnection) {
        StalksActivity.registerProvider()
        this.connection = connection
        StalksActivity.addListener(connection) { from, event, _, _ ->
            update(from.asBareJid().toString(), event.display())
        }
        processDetector.start()
        spotify.start()
    }

    fun unbind() {
        processDetector.stop()
        spotify.stop()
        connection = null
        lastProcess = StalksActivity.EMPTY
        lastTrack = null
        published = null
        _contactActivities.value = emptyMap()
        _ownActivity.value = null
    }

    private fun onProcess(activity: StalksActivity) {
        lastProcess = activity
        recompute()
    }

    private fun onTrack(track: SpotifyNowPlaying.Track?) {
        lastTrack = track
        recompute()
    }

    /** Combina os detectores (reunião > jogo > música) e publica se mudou. */
    private fun recompute() {
        val track = lastTrack
        val activity = when {
            !lastProcess.isEmpty -> lastProcess
            track != null -> StalksActivity(StalksActivity.Kind.LISTENING, "${track.artist} - ${track.title}")
            else -> StalksActivity.EMPTY
        }
        if (activity == published) return
        published = activity
        _ownActivity.value = activity.display()
        val conn = connection ?: return
        scope.launch { withContext(Dispatchers.IO) { runCatching { StalksActivity.publish(conn, activity) } } }
    }

    private fun update(bareJid: String, display: String?) {
        _contactActivities.value = _contactActivities.value.toMutableMap().apply {
            if (display == null) remove(bareJid) else put(bareJid, display)
        }
    }
}
