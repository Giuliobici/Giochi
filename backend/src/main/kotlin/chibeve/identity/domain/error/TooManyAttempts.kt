package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** too many tries from one address or on one account: wait a quarter of an hour */
internal class TooManyAttempts(
    message: String = "",
) : DomainError("identity.too-many-attempts", message)
