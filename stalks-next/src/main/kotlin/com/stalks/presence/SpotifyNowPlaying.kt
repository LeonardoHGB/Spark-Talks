package com.stalks.presence

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinNT.HANDLE
import com.sun.jna.ptr.IntByReference

/**
 * Detecta a faixa tocando no app desktop do Spotify no Windows lendo o título da janela (como muitas
 * ferramentas "now playing" estilo Discord). Usa JNA — sem conta, OAuth ou app de desenvolvedor.
 * Porte fiel do `SpotifyNowPlaying` do Spark.
 *
 * O Spotify põe o título da janela como `"Artista - Música"` tocando, e um `"Spotify"` puro quando
 * pausado/ocioso/anúncio. Limitações: só Windows; não distingue pausado de parado; sem capa; se
 * minimizado na bandeja (sem janela visível) a faixa não é vista.
 */
class SpotifyNowPlaying(private val onChange: (Track?) -> Unit) {

    /** Uma faixa detectada (artista + título). */
    data class Track(val artist: String, val title: String) {
        fun key(): String = "$artist $title"
    }

    @Volatile
    private var running = false
    private var thread: Thread? = null
    // Sentinela distinta de toda key real e do null (nada tocando), pra 1ª poll sempre disparar.
    private var lastKey: String? = ""

    fun start() {
        if (!isWindows()) return
        running = true
        thread = Thread(::loop, "spotify-now-playing").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        thread?.interrupt()
    }

    private fun loop() {
        while (running) {
            try {
                val track = parse(spotifyWindowTitle())
                val key = track?.key()
                if (key != lastKey) {
                    lastKey = key
                    runCatching { onChange(track) }
                }
            } catch (t: Throwable) {
                // Qualquer falha nativa/JNA nunca deve matar o loop nem vazar.
            }
            try {
                Thread.sleep(POLL_MS)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    /** Título da primeira janela top-level visível de um processo "Spotify.exe", ou null. */
    private fun spotifyWindowTitle(): String? {
        var result: String? = null
        val user32 = User32.INSTANCE
        user32.EnumWindows({ hWnd, _ ->
            if (!user32.IsWindowVisible(hWnd)) return@EnumWindows true
            val buffer = CharArray(512)
            val len = user32.GetWindowText(hWnd, buffer, buffer.size)
            if (len == 0) return@EnumWindows true
            val pidRef = IntByReference()
            user32.GetWindowThreadProcessId(hWnd, pidRef)
            if (isSpotifyProcess(pidRef.value)) {
                result = String(buffer, 0, len)
                return@EnumWindows false // achou; para de enumerar
            }
            true
        }, Pointer.NULL)
        return result
    }

    private fun isSpotifyProcess(pid: Int): Boolean {
        if (pid == 0) return false
        val process: HANDLE = Kernel32.INSTANCE.OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid) ?: return false
        try {
            val path = CharArray(1024)
            val size = IntByReference(path.size)
            if (!Kernel32.INSTANCE.QueryFullProcessImageName(process, 0, path, size)) return false
            val exe = String(path, 0, size.value)
            return exe.lowercase().endsWith("spotify.exe")
        } finally {
            Kernel32.INSTANCE.CloseHandle(process)
        }
    }

    companion object {
        private const val POLL_MS = 4000L
        private const val PROCESS_QUERY_LIMITED_INFORMATION = 0x1000

        fun isWindows(): Boolean =
            System.getProperty("os.name", "").lowercase().contains("win")

        /** Faz o parse do título ("Artista - Música") num [Track], ou null para estados ociosos/anúncio. */
        fun parse(windowTitle: String?): Track? {
            val title = windowTitle?.trim() ?: return null
            if (title.isEmpty()) return null
            val lower = title.lowercase()
            if (lower == "spotify" || lower == "spotify premium" || lower == "spotify free" || lower == "advertisement") {
                return null
            }
            val sep = title.indexOf(" - ")
            if (sep < 0) return null
            val artist = title.substring(0, sep).trim()
            val song = title.substring(sep + 3).trim()
            if (artist.isEmpty() || song.isEmpty()) return null
            return Track(artist, song)
        }
    }
}
