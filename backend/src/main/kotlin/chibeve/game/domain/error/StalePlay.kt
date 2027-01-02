package chibeve.game.domain.error

import chibeve.shared.domain.DomainError

/** a move for a turn that is over, or a round that is */
internal class StalePlay(
    message: String,
) : DomainError("game.stale-play", message)
