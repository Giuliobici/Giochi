package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** something only an account can do, asked by a guest */
internal class NotSignedIn(
    message: String = "",
) : DomainError("identity.not-signed-in", message)
