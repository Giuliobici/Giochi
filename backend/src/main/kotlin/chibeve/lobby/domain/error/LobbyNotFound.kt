package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** a code that names no lobby (any more), or a player who is not in it */
internal class LobbyNotFound(
    message: String,
) : DomainError("lobby.not-found", message)
