package chibeve.game.domain.error

import chibeve.shared.domain.DomainError

/** a move only somebody else may make */
internal class NotYourPlay(
    message: String,
) : DomainError("game.not-your-play", message)
