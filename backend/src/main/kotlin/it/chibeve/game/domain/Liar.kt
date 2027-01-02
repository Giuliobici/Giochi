package it.chibeve.game.domain

import it.chibeve.lobby.domain.Mode
import java.util.UUID

internal object Liar : PartyMode {
    override val id = Mode.BUGIARDO

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            when {
                finished -> Panel("La domanda diversa era di {$lead}", card[1], lines = answers)
                stage == "play" ->
                    Panel(
                        "Rispondi senza leggere ad alta voce",
                        "${answers.size}/${players.size} risposte",
                        if (player ==
                            lead
                        ) {
                            card[1]
                        } else {
                            card[0]
                        },
                        input = if (player in answers) null else "La tua risposta",
                    )
                else ->
                    Panel(
                        card[0],
                        "Avete due minuti per confrontarvi e votare. Voti: ${votes.size}/${players.size}",
                        lines = answers,
                        options =
                            if (player in
                                votes
                            ) {
                                emptyMap()
                            } else {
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
            if (stage == "play") {
                valid(player !in answers)
                val r = copy(answers = answers + (player to value))
                return if (r.answers.size == players.size) r.next("vote") else r
            }
            valid(player !in votes && players.any { it != player && it.toString() == value })
            val r = copy(votes = votes + (player to value))
            if (r.votes.size == players.size) timeout(r) else r
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (stage == "play") return if (lead in answers && answers.size >= 3)next("vote") else skipped()
            if (votes.isEmpty()) return skipped()
            val counts = votes.values.groupingBy { it }.eachCount()
            val top = counts.filterValues { it == counts.values.max() }.keys.singleOrNull()
            end(if (top == lead.toString())listOf(lead) else players - lead)
        }
}
