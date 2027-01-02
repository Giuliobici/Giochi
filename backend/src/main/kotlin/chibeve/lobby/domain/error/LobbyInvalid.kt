package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** a request the lobby cannot make sense of: a name, a card, a setting out of shape */
internal class LobbyInvalid(
    message: String,
) : DomainError("lobby.invalid", message)
