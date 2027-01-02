package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.util.UUID

internal object OffScript : PartyMode {
    override val id = Mode.COPIONE

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(player == lead && value in panel(this, player).options)
            when (value) {
                "dare" -> next("dare")
                "point" -> end(listOf(lead))
                else -> end(emptyList())
            }
        }

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val dare = stage == "dare"
            val moves =
                if (dare) {
                    mapOf(
                        "done" to "Fatto!",
                        "point" to "Passo · +1",
                    )
                } else {
                    mapOf("done" to "Ho risposto", "dare" to "Penitenza a sorpresa")
                }
            if (finished) {
                Panel("Turno di {$lead} concluso", if (loss.isEmpty()) "Sfida superata!" else "Passo")
            } else {
                Panel(
                    if (dare) card[1] else card[0],
                    "{$lead} · " + if (dare) "Penitenza" else "Rispondi a voce o pesca una penitenza",
                    options =
                        if (player ==
                            lead
                        ) {
                            moves
                        } else {
                            emptyMap()
                        },
                )
            }
        }

    override fun turn(round: Party) = round.lead
}
