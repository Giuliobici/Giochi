package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** a username or password out of shape (the page is told which field) */
internal class InvalidInput(
    message: String = "",
) : DomainError("identity.invalid-input", message)
