package chibeve.identity.domain.error

import chibeve.shared.domain.DomainError

/** no session, or a CSRF token that is not the session's */
internal class SessionRefused(
    message: String = "",
) : DomainError("identity.session-refused", message)
