package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.util.UUID
import kotlin.math.abs

internal open class Numbers(
    override val id: Mode,
) : PartyMode {
    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            if (finished) {
                // the answer large, the question under it, the guesses from the nearest
                val near = answers.entries.sortedBy { distances(round)[it.key] }.associate { it.toPair() }
                Panel(card[1] + " " + card[2], card[0], lines = near, source = card[3])
            } else {
                Panel(card[0], "${answers.size}/${players.size} risposte · ${card[2]} · se è esatta, gli altri bevono doppio", input = if (player in answers)null else "number")
            }
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(player !in answers, "Hai già inviato la tua stima.")
            valid(value.matches(Regex("[0-9]{1,10}")), "Scrivi un numero intero positivo o zero, con al massimo 10 cifre.")
            val updated = copy(answers = answers + (player to value))
            if (updated.answers.size == players.size) timeout(updated) else updated
        }

    /** the nearest wins, more than one if they tie; everybody else pays, also who never answered */
    override fun timeout(round: Party): Party =
        with(round) {
            if (answers.size < 2) return skipped()
            val best = distances(this).values.min()
            end(players.filter { distances(this)[it] != best })
        }

    override fun winners(round: Party) = round.players - round.loss.toSet()

    /** the exact answer makes the others pay double */
    override fun doubled(round: Party) = distances(round).values.minOrNull() == 0L

    private fun distances(round: Party) = round.answers.mapValues { abs(it.value.toLong() - round.card[1].toLong()) }
}
