package it.chibeve.game.domain

import it.chibeve.lobby.domain.Mode
import it.chibeve.shared.domain.Failure
import it.chibeve.shared.domain.RuleViolation
import java.security.SecureRandom
import java.util.UUID

internal sealed interface Projection

internal interface Round {
    val players: List<UUID>
    val finished: Boolean

    fun act(
        player: UUID,
        command: GameCommand,
    ): Round

    fun skipped(): Round

    fun losers(): List<UUID>

    fun view(viewer: UUID): Projection

    fun tick(now: Long): Round = this
}

// Public fields only. An option is an opaque key and a human-readable label.
internal data class Panel(
    val prompt: String,
    val hint: String = "",
    val secret: String? = null,
    val input: String? = null,
    val options: Map<String, String> = emptyMap(),
    val lines: Map<UUID, String> = emptyMap(),
    val source: String? = null,
    val finished: Boolean = false,
    val penalties: List<UUID> = emptyList(),
    val token: String = "",
) : Projection

internal interface PartyMode {
    val id: Mode
    val hostLeads: Boolean get() = false

    fun start(round: Party): Party = round

    fun panel(
        round: Party,
        player: UUID,
    ): Panel

    fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party

    fun timeout(round: Party): Party = round.skipped()
}

internal val modules: Map<Mode, PartyMode> =
    listOf<PartyMode>(MusicQuiz, MostLikely, Classic, OffScript, Bluff, Liar, Story, Bomb, Birthdays, Estimates).associateBy {
        it.id
    }
internal val dice = SecureRandom()

internal fun valid(
    ok: Boolean,
    message: String = "Questa scelta non è più disponibile. Controlla il turno.",
) {
    if (!ok) throw RuleViolation(Failure.INVALID, message)
}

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
        return panel.copy(finished = finished, penalties = loss, token = token)
    }

    override fun tick(now: Long): Party = if (!finished && now >= deadline) module.timeout(this) else this

    override fun act(
        player: UUID,
        command: GameCommand,
    ): Party {
        valid(!finished && player in players)
        if (command == GameCommand.Skip) return skipped()
        if (command !is GameCommand.Play ||
            token != command.token
        ) {
            throw RuleViolation(Failure.CONFLICT, "Questa mossa era per il turno precedente. Controlla la nuova carta.")
        }
        val value = command.value.trim()
        valid(value.isNotEmpty(), "Scrivi una risposta prima di confermare.")
        valid(value.length <= 120 && value.none { it.isISOControl() }, "Usa una sola riga di massimo 120 caratteri.")
        return module.play(this, player, value)
    }
}
