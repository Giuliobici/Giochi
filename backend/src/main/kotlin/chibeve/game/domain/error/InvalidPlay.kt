package chibeve.game.domain.error

import chibeve.shared.domain.DomainError

/** a move that does not fit the round as it stands */
internal class InvalidPlay(
    message: String,
) : DomainError("game.invalid-play", message)
