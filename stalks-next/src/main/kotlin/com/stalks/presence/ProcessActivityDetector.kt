package com.stalks.presence

/**
 * Detecta o que o usuário está fazendo observando os processos em execução (Java puro via
 * [ProcessHandle], funciona em Windows/macOS/Linux — sem JNA). Um mapa de executáveis conhecidos
 * traduz para [StalksActivity]: jogos viram "Jogando X" e apps de reunião "Em reunião — X" (reunião
 * ganha de jogo). Roda num thread daemon e notifica na mudança. Porte fiel do detector do Spark.
 */
class ProcessActivityDetector(private val onChange: (StalksActivity) -> Unit) {

    @Volatile
    private var running = false
    private var thread: Thread? = null
    private var last: StalksActivity? = null

    fun start() {
        running = true
        thread = Thread(::loop, "stalks-activity-detector").apply {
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
                val activity = detect()
                if (activity != last) {
                    last = activity
                    runCatching { onChange(activity) }
                }
            } catch (t: Throwable) {
                // Uma falha de scan nunca deve matar o loop.
            }
            try {
                Thread.sleep(POLL_MS)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    private fun detect(): StalksActivity {
        val commands = ArrayList<String>()
        ProcessHandle.allProcesses().forEach { p ->
            p.info().command().ifPresent { commands.add(it) }
        }
        return match(commands)
    }

    companion object {
        private const val POLL_MS = 10_000L

        /** Melhor atividade para um conjunto de caminhos de comando. Reunião ganha de jogo. */
        fun match(commands: Collection<String>): StalksActivity {
            var game: StalksActivity? = null
            for (command in commands) {
                val found = KNOWN[baseName(command)] ?: continue
                if (found.kind == StalksActivity.Kind.MEETING) return found
                if (game == null) game = found
            }
            return game ?: StalksActivity.EMPTY
        }

        /** "C:\Games\VALORANT-Win64-Shipping.exe" → "valorant-win64-shipping". */
        fun baseName(command: String?): String {
            if (command == null) return ""
            var name = command
            val slash = maxOf(name.lastIndexOf('/'), name.lastIndexOf('\\'))
            if (slash >= 0) name = name.substring(slash + 1)
            name = name.lowercase()
            if (name.endsWith(".exe")) name = name.substring(0, name.length - 4)
            return name
        }

        private val KNOWN: Map<String, StalksActivity> = buildMap {
            fun meeting(name: String, vararg exes: String) =
                exes.forEach { put(it, StalksActivity(StalksActivity.Kind.MEETING, name)) }
            fun game(name: String, vararg exes: String) =
                exes.forEach { put(it, StalksActivity(StalksActivity.Kind.PLAYING, name)) }

            // Reuniões (ganham de jogos)
            meeting("Zoom", "zoom")
            meeting("Microsoft Teams", "teams", "ms-teams")
            meeting("Webex", "webex", "atmgr", "ciscocollabhost")
            meeting("Google Meet", "googlemeet")
            // Jogos
            game("VALORANT", "valorant", "valorant-win64-shipping")
            game("League of Legends", "league of legends", "leagueclient")
            game("Counter-Strike 2", "cs2")
            game("Dota 2", "dota2")
            game("Fortnite", "fortniteclient-win64-shipping")
            game("Apex Legends", "r5apex", "r5apex_dx12")
            game("Rocket League", "rocketleague")
            game("GTA V", "gta5", "gtav")
            game("Minecraft", "minecraft.windows")
            game("Overwatch 2", "overwatch")
            game("World of Warcraft", "wow", "wowclassic")
            game("Elden Ring", "eldenring")
            game("The Sims 4", "ts4_x64")
            game("EA SPORTS FC 25", "fc25")
            game("Roblox", "robloxplayerbeta")
            game("Genshin Impact", "genshinimpact")
        }
    }
}
