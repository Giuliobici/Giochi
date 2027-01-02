package chibeve.lobby.web.dto

import chibeve.game.domain.model.RoundView
import kotlinx.serialization.Serializable

/** `game`: a round of Impostore as one player may see it (no `word` for the impostor until the end) */
@Serializable
internal class ImpostorView(
    val phase: String,
    val role: String,
    val word: String? = null,
    val starterId: String? = null,
    val talkedCount: Int,
    val hasTalked: Boolean,
    val votesCast: Int,
    val hasVoted: Boolean,
    val outcome: String? = null,
    val impostorId: String? = null,
    val penalties: List<String>,
    val winners: List<String>,
) {
    companion object {
        fun of(view: RoundView) =
            ImpostorView(
                phase = view.phase.name.lowercase(),
                role = view.role.name.lowercase(),
                word = view.word,
                starterId = view.starterId?.toString(),
                talkedCount = view.talkedCount,
                hasTalked = view.hasTalked,
                votesCast = view.votesCast,
                hasVoted = view.hasVoted,
                outcome = view.outcome?.name?.lowercase(),
                impostorId = view.impostorId?.toString(),
                penalties = view.penalties.map { it.toString() },
                winners = view.winners.map { it.toString() },
            )
    }
}
