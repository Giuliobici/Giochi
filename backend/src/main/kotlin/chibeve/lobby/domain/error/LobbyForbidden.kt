package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** somebody who may not do this here: not a member, not the host, not the phone's holder */
internal class LobbyForbidden(
    message: String,
) : DomainError("lobby.forbidden", message)
