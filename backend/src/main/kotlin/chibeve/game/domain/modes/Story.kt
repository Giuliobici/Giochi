package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.dice
import chibeve.game.domain.rules.valid
import java.util.UUID

internal object Story : PartyMode {
    override val id = Mode.STORIA
    private val choices = mapOf("true" to "Vera", "false" to "Balla")

    override fun start(round: Party) = round.copy(card = round.card + dice.nextBoolean().toString())

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val subject = "{$lead} racconta: " + card.first()
            when {
                finished ->
                    Panel(
                        subject,
                        "La storia era: " + Story.choices.getValue(card.last()),
                        lines =
                            votes.mapValues {
                                Story.choices.getValue(it.value)
                            },
                    )
                stage == "play" && player == lead ->
                    Panel(
                        subject,
                        "Scopri la consegna, racconta e poi apri il voto.",
                        if (card.last() ==
                            "true"
                        ) {
                            "Racconta la verità"
                        } else {
                            "Inventa tutto"
                        },
                        options = mapOf("open" to "Apri il voto"),
                    )
                stage == "play" -> Panel(subject, "Ascoltate e fate al massimo due domande in tutto.")
                else ->
                    Panel(
                        subject,
                        "Voti: ${votes.size}/${players.size - 1}",
                        options = if (player == lead || player in votes) emptyMap() else Story.choices,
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
                valid(player == lead && value == "open")
                return next("vote")
            }
            valid(player != lead && player !in votes && value in Story.choices)
            val r = copy(votes = votes + (player to value))
            if (r.votes.size == players.size - 1) timeout(r) else r
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (votes.isEmpty()) return skipped()
            val wrong = votes.filterValues { it != card.last() }.keys.toList()
            end(if (wrong.size * 2 < votes.size)wrong + lead else wrong)
        }

    override fun turn(round: Party) = round.lead.takeIf { round.stage == "play" }

    override fun winners(round: Party) = round.players.filter { (it == round.lead || it in round.votes) && it !in round.loss }
}
