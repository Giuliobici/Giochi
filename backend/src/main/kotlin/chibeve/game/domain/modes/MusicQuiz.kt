package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.rules.valid
import java.text.Normalizer
import java.util.UUID

internal object MusicQuiz : PartyMode {
    override val id = Mode.MUSICA
    override val hostLeads = true

    private fun key(title: String) = Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD).filter { it.isLetterOrDigit() }

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel =
        with(round) {
            when {
                finished -> Panel("Titolo svelato", "Soluzione nella riga del DJ · {$lead}", lines = mapOf(lead to card.last()) + answers)
                stage == "play" && player == lead ->
                    Panel("Sei il DJ", "Idea per il brano · " + card.first(), input = "Titolo segreto")
                stage == "play" -> Panel("Ascolta il brano", "DJ · {$lead}. Potrai rispondere dopo l’ascolto.")
                else ->
                    Panel(
                        "Come si intitola?",
                        "${answers.size}/${players.size - 1} risposte · DJ {$lead}",
                        input = if (player == lead || player in answers) null else "Il tuo titolo",
                    )
            }
        }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party =
        with(round) {
            valid(key(value).isNotBlank(), "Scrivi il titolo con almeno una lettera o un numero.")
            if (stage == "play") {
                valid(player == lead, "Aspetta che il DJ apra le risposte.")
                return next("guess").copy(card = card + value)
            }
            valid(player != lead && player !in answers, "Non puoi inviare un’altra risposta.")
            val updated = copy(answers = answers + (player to value))
            if (updated.answers.size == players.size - 1) timeout(updated) else updated
        }

    override fun timeout(round: Party): Party =
        with(round) {
            if (stage == "play" || answers.isEmpty()) return skipped()
            val solution = key(card.last())
            end(players.filter { it != lead && key(answers[it].orEmpty()) != solution })
        }

    override fun turn(round: Party) = round.lead.takeIf { round.stage == "play" }

    override fun winners(round: Party) = round.players.filter { it in round.answers && it !in round.loss }
}
