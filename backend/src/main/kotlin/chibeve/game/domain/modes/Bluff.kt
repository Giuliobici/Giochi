package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.dice
import chibeve.game.domain.rules.valid
import java.util.UUID

internal object Bluff : PartyMode {
    override val id = Mode.BLUFF

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val offered = choices.indices.filter { choices[it] == card.last() || !choices[it].equals(answers[player], true) }
            val options = offered.associate { it.toString() to choices[it] }
            val input = if (player in answers) null else "Inventa una risposta credibile"
            when {
                finished -> Panel(card.first(), "Risposta vera: " + card.last(), lines = answers)
                stage == "play" -> Panel(card.first(), "${answers.size}/${players.size} proposte", input = input)
                else ->
                    Panel(
                        card.first(),
                        "Trova la risposta vera · ${votes.size}/${players.size} voti",
                        options = if (player in votes) emptyMap() else options,
                    )
            }
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            if (stage == "play") {
                valid(player !in answers)
                val r = copy(answers = answers + (player to value))
                return if (r.answers.size == players.size) timeout(r) else r
            }
            valid(player !in votes && value in panel(this, player).options)
            val r = copy(votes = votes + (player to value))
            if (r.votes.size == players.size) timeout(r) else r
        }

    override fun timeout(round: Party): Party =
        with(round) {
            val truth = card.last()
            if (stage == "play") {
                val pool = (listOf(truth) + answers.values).distinctBy { it.lowercase() }.shuffled(dice)
                if (pool.size < 2) return skipped()
                return next("vote").copy(choices = pool)
            }
            if (votes.isEmpty()) return skipped()
            end(votes.filter { (p, i) -> choices[i.toInt()] != truth && !truth.equals(answers[p], true) }.keys.toList())
        }

    override fun winners(round: Party) = round.players.filter { it in round.votes && it !in round.loss }
}
