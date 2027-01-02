package chibeve.game.domain.modes

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.util.UUID

internal object MostLikely : PartyMode {
    override val id = Mode.PROPENSO

    override fun start(round: Party): Party =
        round.copy(
            stage = if (round.intensity == Intensity.INTENSE.ordinal) "consent" else "play",
            choices = round.players.map(UUID::toString),
        )

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val waiting = player in votes
            val progress = "${votes.size}/${players.size}"
            if (stage == "consent") {
                return Panel(
                    "Quale mazzo preferisci?",
                    "Le domande sul sesso escono solo se tutti scelgono 18+. Scelta privata · $progress",
                    options =
                        if (waiting) {
                            emptyMap()
                        } else {
                            mapOf(
                                "soft" to "Solo assurdità",
                                "adult" to "Ho 18 anni o più e scelgo il mazzo piccante",
                            )
                        },
                )
            }
            val question = "Chi è più propenso a " + card.first()
            val candidates = choices.associateWith { "{$it}" }
            val hint =
                when (stage) {
                    "runoff" -> "Ballottaggio · Solo tra i pari merito"
                    "final" -> "Ultimo spareggio · Immaginate la scena"
                    else -> "Voto segreto · Puoi scegliere anche te"
                }
            if (finished) {
                val counts = votes.values.groupingBy { it }.eachCount()
                val results =
                    choices.sortedByDescending { counts[it] ?: 0 }.associate {
                        val n = counts[it] ?: 0
                        UUID.fromString(it) to if (n == 1) "1 voto" else "$n voti"
                    }
                val title = if (loss.size > 1) "Pari merito" else "Il gruppo ha scelto"
                return Panel(question, "$title · " + loss.joinToString(", ") { "{$it}" }, lines = results)
            }
            Panel(question, "$hint · $progress voti", options = if (waiting) emptyMap() else candidates)
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(player !in votes, "Hai già votato in questo turno.")
            valid(value in panel(round, player).options, "Scegli una delle opzioni disponibili.")
            val updated = copy(votes = votes + (player to value))
            if (updated.votes.size == players.size) timeout(updated) else updated
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (stage == "consent") {
                val adult = players.all { votes[it] == "adult" }
                return next("play").copy(card = listOf(card[if (adult) 1 else 0], card.last()), votes = emptyMap())
            }
            val counts = votes.values.groupingBy { it }.eachCount()
            val max = counts.values.maxOrNull() ?: return skipped()
            val tied = choices.filter { counts[it] == max }
            if (tied.size == 1 || stage == "final") return end(tied.map(UUID::fromString))
            val runoff = stage == "play"
            next(if (runoff) "runoff" else "final").copy(
                choices = tied,
                votes = emptyMap(),
                card = if (runoff) card else listOf(card.last()),
            )
        }
}
