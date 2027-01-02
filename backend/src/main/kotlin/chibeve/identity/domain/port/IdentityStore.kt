package chibeve.identity.domain.port

import chibeve.identity.domain.model.Credentials
import chibeve.identity.domain.model.Session
import java.util.UUID

/**
 * Accounts, sessions and attempt counters, inside ONE transaction (see
 * IdentityUnitOfWork). A session is looked up by the digest of its cookie;
 * `lock` takes its row, so two calls on one session queue up.
 */
internal interface IdentityStore {
    fun session(
        key: String,
        lock: Boolean = false,
    ): Session?

    fun createSession(
        key: String,
        csrf: String,
        account: UUID?,
    )

    fun deleteSession(key: String)

    /**
     * One more attempt in the bucket named by [scope], which lasts a quarter
     * of an hour from its first attempt: false once there have been more than
     * [limit]. The attempt counts whether or not the call goes on.
     */
    fun allowed(
        scope: String,
        limit: Int,
    ): Boolean

    /** the account by username, its row locked (FOR NO KEY UPDATE: sessions may still point at it) */
    fun account(username: String): Credentials?

    fun account(id: UUID): Credentials?

    /** the new account's id, or null when the username is taken */
    fun insertAccount(
        username: String,
        passwordHash: String,
    ): UUID?

    fun updatePassword(
        id: UUID,
        passwordHash: String,
    )

    fun deleteSessionsOf(account: UUID)

    fun deleteAccount(id: UUID)

    fun cleanup()
}
