package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** eight random codes in a row already taken: try again */
internal class CodeUnavailable(
    message: String,
) : DomainError("lobby.code-unavailable", message)
