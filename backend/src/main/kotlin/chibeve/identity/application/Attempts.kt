package chibeve.identity.application

import chibeve.identity.domain.error.SessionRefused
import chibeve.identity.domain.error.TooManyAttempts
import chibeve.identity.domain.model.Session
import chibeve.identity.domain.model.SessionGrant
import chibeve.identity.domain.port.IdentityStore
import chibeve.identity.domain.port.IdentityUnitOfWork
import chibeve.identity.domain.port.SessionTokens
import chibeve.shared.domain.DomainError
import java.util.UUID

/**
 * What every call on an account shares: its transaction, the session it is
 * made from, and the counters that slow a guesser down.
 *
 * A refusal still COMMITS: a wrong password is refused AND counted, or the
 * attempt limits would count nothing.
 */
internal class Attempts(
    private val unit: IdentityUnitOfWork,
    val tokens: SessionTokens,
) {
    fun <T> inTransaction(block: IdentityStore.() -> T): T {
        val result: Any? =
            unit.transaction {
                try {
                    block()
                } catch (refusal: DomainError) {
                    Refused(refusal)
                }
            }
        if (result is Refused) throw result.error
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private class Refused(
        val error: DomainError,
    )

    /** the caller's session, when its CSRF token is the one sent: the first check of every account call */
    fun IdentityStore.caller(
        key: String,
        csrf: String,
        lock: Boolean = false,
    ): Session = session(key, lock)?.takeIf { tokens.same(it.csrf, csrf) } ?: throw SessionRefused()

    fun IdentityStore.limit(
        scope: String,
        limit: Int,
    ) {
        if (!allowed(scope, limit)) throw TooManyAttempts()
    }

    /** a fresh session, signed in to [account] or not: a new cookie and a new CSRF token */
    fun IdentityStore.issue(
        account: UUID?,
        username: String?,
        created: Boolean = false,
    ): SessionGrant {
        val secret = tokens.secret()
        val csrf = tokens.secret()
        createSession(tokens.digest(secret), csrf, account)
        return SessionGrant(csrf, username.orEmpty(), secret, created)
    }
}
