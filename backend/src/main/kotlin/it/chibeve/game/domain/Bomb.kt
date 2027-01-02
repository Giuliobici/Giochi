package it.chibeve.game.domain

import it.chibeve.lobby.domain.Mode
import java.util.UUID

internal object Bomb : PartyMode {
    override val id = Mode.BOMBA

    override fun start(round: Party) =
        round.copy(
            deadline =
                System.currentTimeMillis() + 25000 - 6500 * round.intensity + dice.nextInt(16000),
        )

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(player == lead && value == "pass", "La bomba è già passata a un altro giocatore.")
            copy(players = players.drop(1) + lead, token = UUID.randomUUID().toString())
        }

    override fun timeout(round: Party) = round.end(listOf(round.lead))

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            when {
                finished -> Panel("Boom!", "La bomba è esplosa in mano a {$lead}.")
                player == lead ->
                    Panel(
                        card.first(),
                        "Tocca a te! Di’ una parola nuova e passa subito.",
                        options = mapOf("pass" to "Passa a {${players[1]}}"),
                    )
                else -> Panel(card.first(), "La bomba è in mano a {$lead}. Preparati!")
            }
        }
}
