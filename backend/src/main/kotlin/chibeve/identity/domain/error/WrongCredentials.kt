package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** a username and password that do not match, or a wrong current password */
internal class WrongCredentials(
    message: String = "",
) : DomainError("identity.wrong-credentials", message)
