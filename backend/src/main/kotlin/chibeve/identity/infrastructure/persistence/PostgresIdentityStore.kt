package chibeve.identity.infrastructure.persistence

import chibeve.identity.domain.model.Credentials
import chibeve.identity.domain.model.Session
import chibeve.identity.domain.port.IdentityStore
import chibeve.platform.db.execute
import chibeve.platform.db.one
import chibeve.platform.security.Tokens
import java.sql.Connection
import java.util.UUID

/** accounts, sessions and auth_limits, on the connection of the unit of work */
internal class PostgresIdentityStore(
    private val c: Connection,
) : IdentityStore {
    override fun session(
        key: String,
        lock: Boolean,
    ): Session? =
        c.one(
            """SELECT s.account_id, s.csrf, a.username FROM sessions s
                LEFT JOIN accounts a ON a.id=s.account_id
                WHERE s.token_hash=? AND s.expires_at>now()""" +
                if (lock) " FOR UPDATE OF s" else "",
            key,
        ) { Session(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3)) }

    override fun createSession(
        key: String,
        csrf: String,
        account: UUID?,
    ) {
        c.execute("INSERT INTO sessions VALUES (?, ?, ?, now() + interval '7 days')", key, csrf, account)
    }

    override fun deleteSession(key: String) {
        c.execute("DELETE FROM sessions WHERE token_hash=?", key)
    }

    // The bucket is stored as a digest: an address or a username never sits in the table in clear.
    override fun allowed(
        scope: String,
        limit: Int,
    ): Boolean =
        c.one(
            """INSERT INTO auth_limits AS a VALUES (?, 1, now() + interval '15 minutes')
                ON CONFLICT (bucket) DO UPDATE SET
                    attempts = CASE WHEN a.expires_at <= now() THEN 1 ELSE a.attempts + 1 END,
                    expires_at = CASE WHEN a.expires_at <= now() THEN excluded.expires_at ELSE a.expires_at END
                RETURNING attempts""",
            Tokens.digest(scope),
        ) { it.getInt(1) <= limit } == true

    override fun account(username: String): Credentials? =
        c.one("SELECT id, username, password_hash FROM accounts WHERE username=? FOR NO KEY UPDATE", username) {
            Credentials(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3))
        }

    override fun account(id: UUID): Credentials? =
        c.one("SELECT id, username, password_hash FROM accounts WHERE id=? FOR NO KEY UPDATE", id) {
            Credentials(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3))
        }

    override fun insertAccount(
        username: String,
        passwordHash: String,
    ): UUID? =
        c.one(
            "INSERT INTO accounts(username, password_hash) VALUES (?, ?) ON CONFLICT(username) DO NOTHING RETURNING id",
            username,
            passwordHash,
        ) { it.getObject(1, UUID::class.java) }

    override fun updatePassword(
        id: UUID,
        passwordHash: String,
    ) {
        c.execute("UPDATE accounts SET password_hash=? WHERE id=?", passwordHash, id)
    }

    override fun deleteSessionsOf(account: UUID) {
        c.execute("DELETE FROM sessions WHERE account_id=?", account)
    }

    override fun deleteAccount(id: UUID) {
        c.execute("DELETE FROM accounts WHERE id=?", id)
    }

    override fun cleanup() {
        c.execute("DELETE FROM sessions WHERE expires_at <= now()")
        c.execute("DELETE FROM auth_limits WHERE expires_at <= now()")
    }
}
