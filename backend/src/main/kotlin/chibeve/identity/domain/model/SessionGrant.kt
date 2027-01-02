package chibeve.identity.domain.model

/**
 * What a call on the account answers: the session's CSRF token and username
 * (both absent when there is no session left), and the cookie to set — a new
 * secret, "" to clear it, null to leave it as it is. `created`: an account
 * was just made.
 */
internal data class SessionGrant(
    val csrf: String?,
    val username: String?,
    val cookie: String?,
    val created: Boolean = false,
) {
    companion object {
        /** the session is gone: an empty body, and the cookie cleared */
        val ENDED = SessionGrant(null, null, "")
    }
}
