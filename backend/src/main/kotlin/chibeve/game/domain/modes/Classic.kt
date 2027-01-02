package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.util.UUID

internal object Classic : PartyMode {
    override val id = Mode.CLASSICO

    override fun start(round: Party): Party =
        with(round) {
            var index = 0
            val text =
                if (card.first() == "Vostra") {
                    card[1].replace(Regex("@")) { "{${players[index++ % players.size]}}" }
                } else {
                    card[1].replace(Regex("\\bA\\b"), "{$lead}").replace(Regex("\\bB\\b"), "{${players[1]}}")
                }
            return copy(card = listOf(card.first(), text) + card.drop(2))
        }

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val kind = card.first()
            val names = players.associate { it.toString() to "{$it}" }
            val collective = kind == "Voto" || kind == "Non ho mai"
            val moves =
                when {
                    finished || player in votes -> emptyMap()
                    kind == "Voto" -> names
                    kind == "Non ho mai" -> mapOf("yes" to "L’ho fatto", "no" to "Mai")
                    player != lead -> emptyMap()
                    kind == "Regola" -> mapOf("ok" to "Attiva la regola")
                    else -> names + ("ok" to "Nessuna penalità")
                }
            val hint =
                when {
                    finished -> kind
                    collective -> "$kind · ${votes.size}/${players.size} voti"
                    kind == "Regola" -> "{$lead} attiva la regola per le prossime ${card[2]} manche."
                    else -> "$kind · {$lead} indica chi prende un punto."
                }
            Panel(card[1], hint, options = moves)
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(value in panel(round, player).options)
            if (card.first() !in setOf("Voto", "Non ho mai")) return end(players.filter { it.toString() == value })
            val updated = copy(votes = votes + (player to value))
            if (updated.votes.size == players.size) timeout(updated) else updated
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (votes.isEmpty()) return skipped()
            if (card.first() == "Non ho mai") return end(votes.filterValues { it == "yes" }.keys.toList())
            val counts = votes.values.groupingBy { it }.eachCount()
            end(players.filter { counts[it.toString()] == counts.values.max() })
        }

    override fun turn(round: Party) = round.lead.takeUnless { round.card.first() in setOf("Voto", "Non ho mai") }
}
