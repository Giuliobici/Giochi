package chibeve.lobby.web

import chibeve.shared.domain.DomainError

/** a lobby command whose body is not JSON (415) or is too large (413): refused before it is read */
internal open class BodyRefusal(
    code: String,
    message: String,
) : DomainError(code, message)
