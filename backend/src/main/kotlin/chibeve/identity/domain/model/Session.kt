package chibeve.identity.domain.model

import java.util.UUID

/**
 * A browser's session: every visitor has one (a guest too: it carries the
 * CSRF token), and a signed-in one names its account.
 */
internal data class Session(
    val account: UUID?,
    val csrf: String,
    val username: String?,
)
