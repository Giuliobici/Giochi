package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** right request, wrong moment: the round has started, the lobby is full, somebody is not ready */
internal class LobbyConflict(
    message: String,
) : DomainError("lobby.conflict", message)
