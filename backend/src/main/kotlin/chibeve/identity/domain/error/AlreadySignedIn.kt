package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** registering or logging in from a session that already has an account */
internal class AlreadySignedIn(
    message: String = "",
) : DomainError("identity.already-signed-in", message)
