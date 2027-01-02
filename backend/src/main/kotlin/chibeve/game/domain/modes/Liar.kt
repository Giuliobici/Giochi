package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.util.UUID

/**
 * Played aloud, in three stages: everybody reads their own question ("play"),
 * everybody answers at once ("speak"), and only then the common question is
 * shown and the vote opens ("vote"). Showing it any sooner would let the odd
 * one out change their answer.
 */
internal object Liar : PartyMode {
    override val id = Mode.BUGIARDO

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            val question = if (player == lead) card[1] else card[0]
            when {
                finished -> Panel("La domanda diversa era di {$lead}", card[1])
                stage == "play" ->
                    Panel(
                        "Leggi la tua domanda e pensa alla risposta",
                        "Non dirla ancora. Pronti: ${answers.size}/${players.size}",
                        question,
                        options = if (player in answers) emptyMap() else mapOf("read" to "Ho la mia risposta"),
                    )
                stage == "speak" ->
                    Panel(
                        "Al tre, rispondete tutti insieme ad alta voce",
                        "Poi uno qualsiasi scopre la domanda.",
                        question,
                        options = mapOf("open" to "Abbiamo risposto"),
                    )
                else ->
                    Panel(
                        card[0],
                        "Era la domanda di tutti, tranne uno. Avete due minuti per interrogarvi. Voti: ${votes.size}/${players.size}",
                        options =
                            if (player in votes) {
                                emptyMap()
                            } else {
                                // never in the round's order: its first is the liar
                                players.sorted().filter { it != player }.associate { it.toString() to "{$it}" }
                            },
                    )
            }
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(value in panel(this, player).options)
            when (stage) {
                "play" -> {
                    val r = copy(answers = answers + (player to value))
                    if (r.answers.size == players.size) r.next("speak") else r
                }
                "speak" -> next("vote")
                else -> {
                    val r = copy(votes = votes + (player to value))
                    if (r.votes.size == players.size) timeout(r) else r
                }
            }
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (stage == "play") return if (lead in answers) next("speak") else skipped()
            if (stage == "speak") return next("vote")
            if (votes.isEmpty()) return skipped()
            val counts = votes.values.groupingBy { it }.eachCount()
            val top = counts.filterValues { it == counts.values.max() }.keys.singleOrNull()
            end(if (top == lead.toString()) listOf(lead) else players - lead)
        }

    // no `turn`: the first of the round is the liar
    override fun winners(round: Party) = round.players - round.loss.toSet()
}
