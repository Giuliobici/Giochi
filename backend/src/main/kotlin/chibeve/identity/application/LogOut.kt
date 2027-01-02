package chibeve.identity.application

import chibeve.identity.domain.model.SessionGrant

/** The session ends here, and on this browser only. */
internal class LogOut(
    private val attempts: Attempts,
) {
    fun execute(
        raw: String,
        csrf: String,
    ): SessionGrant =
        with(attempts) {
            inTransaction {
                val key = tokens.digest(raw)
                caller(key, csrf)
                caller(key, csrf, lock = true)
                deleteSession(key)
                SessionGrant.ENDED
            }
        }
}
