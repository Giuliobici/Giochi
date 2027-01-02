package chibeve.identity.application

import chibeve.identity.domain.error.TooManyAttempts
import chibeve.identity.domain.model.SessionGrant

/**
 * GET /api/v1/session: the session the cookie names, or a new guest session
 * (at most 120 new ones per address in a quarter of an hour). Every page asks
 * it first: it is where the CSRF token comes from.
 */
internal class OpenSession(
    private val attempts: Attempts,
) {
    fun execute(
        raw: String,
        ip: String,
    ): SessionGrant =
        with(attempts) {
            inTransaction {
                val current = session(tokens.digest(raw))
                when {
                    current != null -> SessionGrant(current.csrf, current.username.orEmpty(), null)
                    !allowed("session:$ip", 120) -> throw TooManyAttempts()
                    else -> issue(null, null)
                }
            }
        }
}
