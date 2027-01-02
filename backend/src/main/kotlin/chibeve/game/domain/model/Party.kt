package chibeve.game.domain.model

import chibeve.game.domain.error.StalePlay
import chibeve.game.domain.rules.modules
import chibeve.game.domain.rules.valid
import java.util.UUID

internal data class Party(
    val mode: Mode,
    override val players: List<UUID>,
    val card: List<String>,
    val stage: String = "play",
    val answers: Map<UUID, String> = emptyMap(),
    val votes: Map<UUID, String> = emptyMap(),
    val choices: List<String> = emptyList(),
    val loss: List<UUID> = emptyList(),
    val deadline: Long = System.currentTimeMillis() + 120000,
    val token: String = UUID.randomUUID().toString(),
    val intensity: Int = 1,
) : Round {
    val lead get() = players.first()
    private val module get() = modules.getValue(mode)
    override val finished get() = stage == "done" || stage == "skip"

    override fun skipped() = copy(stage = "skip", loss = emptyList())

    override fun losers() = loss

    fun end(penalties: List<UUID>) = copy(stage = "done", loss = penalties)

    fun next(phase: String) = copy(stage = phase, deadline = System.currentTimeMillis() + 120000, token = UUID.randomUUID().toString())

    override fun view(viewer: UUID): Panel {
        valid(viewer in players)
        val panel = if (stage == "skip") Panel("Manche saltata") else module.panel(this, viewer)
        val done = stage == "done"
        return panel.copy(
            finished = finished,
            penalties = loss,
            winners = if (done) module.winners(this) else emptyList(),
            doubled = done && module.doubled(this),
            turn = if (finished) null else module.turn(this),
            token = token,
        )
    }

    override fun tick(now: Long): Party = if (!finished && now >= deadline) module.timeout(this) else this

    override fun act(
        player: UUID,
        command: GameCommand,
    ): Party {
        valid(!finished && player in players)
        if (command !is GameCommand.Play ||
            token != command.token
        ) {
            throw StalePlay( "Questa mossa era per il turno precedente. Controlla la nuova carta.")
        }
        val value = command.value.trim()
        valid(value.isNotEmpty(), "Scrivi una risposta prima di confermare.")
        valid(value.length <= 120 && value.none { it.isISOControl() }, "Usa una sola riga di massimo 120 caratteri.")
        return module.play(this, player, value)
    }
}
