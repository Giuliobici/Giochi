package chibeve.game.domain.model

import java.util.UUID

internal data class RoundView(
    val phase: RoundPhase,
    val role: Role,
    val word: String?,
    val starterId: UUID?,
    val talkedCount: Int,
    val hasTalked: Boolean,
    val votesCast: Int,
    val hasVoted: Boolean,
    val outcome: RoundOutcome?,
    val impostorId: UUID?,
    val penalties: List<UUID>,
    val winners: List<UUID>,
) : Projection
