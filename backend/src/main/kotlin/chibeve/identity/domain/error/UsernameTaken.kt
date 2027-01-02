package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** a username somebody already has */
internal class UsernameTaken(
    message: String = "",
) : DomainError("identity.username-taken", message)
