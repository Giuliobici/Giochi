package it.chibeve.auth

import it.chibeve.auth.domain.PasswordPolicy
import it.chibeve.auth.domain.Username
import it.chibeve.persistence.execute
import it.chibeve.persistence.one
import it.chibeve.persistence.transaction
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Connection
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

private val random = SecureRandom()
private val base64 = Base64.getUrlEncoder().withoutPadding()

private fun token() = base64.encodeToString(ByteArray(32).also(random::nextBytes))

private fun digest(value: String) = base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

internal class Reply(
    val status: Int = 200,
    val body: Map<String, String> = emptyMap(),
    val cookie: String? = null,
)

private class Identity(
    val account: UUID?,
    val csrf: String,
    val username: String?,
)

private class AccountCredentials(
    val id: UUID,
    val username: String,
    val passwordHash: String,
)

internal class Auth(
    private val db: DataSource,
) {
    private val encoder = Argon2PasswordEncoder(16, 32, 1, 19456, 2)
    private val dummyHash = encoder.encode(token())

    private fun Connection.identity(
        key: String,
        lock: Boolean = false,
    ) = one(
        """SELECT s.account_id, s.csrf, a.username FROM sessions s
                LEFT JOIN accounts a ON a.id=s.account_id
                WHERE s.token_hash=? AND s.expires_at>now()""" +
            if (lock) " FOR UPDATE OF s" else "",
        key,
    ) { Identity(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3)) }

    private fun Identity.valid(csrfToken: String) = MessageDigest.isEqual(csrf.toByteArray(), csrfToken.toByteArray())

    private fun Connection.createSession(
        account: UUID?,
        username: String?,
        status: Int = 200,
    ): Reply {
        val secret = token()
        val csrf = token()
        execute(
            "INSERT INTO sessions VALUES (?, ?, ?, now() + interval '7 days')",
            digest(secret),
            csrf,
            account,
        )
        return Reply(status, mapOf("csrf" to csrf, "username" to username.orEmpty()), cookie = secret)
    }

    private fun Connection.allowed(
        scope: String,
        limit: Int,
    ): Boolean =
        one(
            """INSERT INTO auth_limits AS a VALUES (?, 1, now() + interval '15 minutes')
                ON CONFLICT (bucket) DO UPDATE SET
                    attempts = CASE WHEN a.expires_at <= now() THEN 1 ELSE a.attempts + 1 END,
                    expires_at = CASE WHEN a.expires_at <= now() THEN excluded.expires_at ELSE a.expires_at END
                RETURNING attempts""",
            digest(scope),
        ) { it.getInt(1) <= limit } == true

    fun session(
        raw: String,
        ip: String,
    ): Reply =
        db.transaction {
            val current = identity(digest(raw))
            when {
                current != null -> Reply(body = mapOf("csrf" to current.csrf, "username" to current.username.orEmpty()))
                !allowed("session:$ip", 120) -> Reply(429)
                else -> createSession(null, null)
            }
        }

    fun cleanup() {
        db.transaction {
            execute("DELETE FROM sessions WHERE expires_at <= now()")
            execute("DELETE FROM auth_limits WHERE expires_at <= now()")
        }
    }

    fun action(
        action: String,
        raw: String,
        csrf: String,
        ip: String,
        fields: Map<String, String>,
    ): Reply =
        db.transaction {
            val key = digest(raw)
            val actor = identity(key)?.takeIf { it.valid(csrf) } ?: return@transaction Reply(403)
            if (action == "logout") {
                if (identity(key, lock = true)?.valid(csrf) != true) return@transaction Reply(403)
                execute("DELETE FROM sessions WHERE token_hash=?", key)
                return@transaction Reply(cookie = "")
            }
            if (!allowed("auth:$ip", 60)) return@transaction Reply(429)
            val password = fields["password"].orEmpty()
            when (action) {
                "register", "login" -> {
                    if (actor.account != null) return@transaction Reply(409)
                    val registering = action == "register"
                    val rawUsername = fields["username"].orEmpty()
                    val username =
                        (if (registering) Username.register(rawUsername) else Username.login(rawUsername))
                            ?: return@transaction Reply(400)
                    val validPassword = if (registering) PasswordPolicy.validNew(password) else PasswordPolicy.validAttempt(password)
                    if (!validPassword) return@transaction Reply(400)
                    if (!allowed("$action:${username.value}", if (action == "login") 8 else 4)) return@transaction Reply(429)
                    val current = identity(key, lock = true)?.takeIf { it.valid(csrf) } ?: return@transaction Reply(403)
                    if (current.account != null) return@transaction Reply(409)
                    if (registering) register(username, password, key) else login(username, password, key)
                }
                "change-password", "delete" -> {
                    val accountId = actor.account ?: return@transaction Reply(401)
                    if (!PasswordPolicy.validAttempt(password)) return@transaction Reply(400)
                    val newPassword = fields["newPassword"].orEmpty()
                    if (action == "change-password" && !PasswordPolicy.validNew(newPassword)) return@transaction Reply(400)
                    if (!allowed("$action:$accountId", 5)) return@transaction Reply(429)
                    // Account-first lock order: simultaneous password changes cannot hold each
                    // other's sessions while trying to revoke them. NO KEY UPDATE permits FK reads.
                    val account =
                        one(
                            "SELECT id, username, password_hash FROM accounts WHERE id=? FOR NO KEY UPDATE",
                            accountId,
                        ) { AccountCredentials(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3)) }
                            ?: return@transaction Reply(401)
                    if (identity(key, lock = true)?.let { it.valid(csrf) && it.account == account.id } != true) {
                        return@transaction Reply(403)
                    }
                    if (!encoder.matches(password, account.passwordHash)) return@transaction Reply(401)
                    if (action == "delete") {
                        execute("DELETE FROM sessions WHERE account_id=?", account.id)
                        execute("DELETE FROM accounts WHERE id=?", account.id)
                        Reply(cookie = "")
                    } else {
                        execute("UPDATE accounts SET password_hash=? WHERE id=?", encoder.encode(newPassword), account.id)
                        execute("DELETE FROM sessions WHERE account_id=?", account.id)
                        createSession(account.id, account.username)
                    }
                }
                else -> Reply(404)
            }
        }

    private fun Connection.register(
        username: Username,
        password: String,
        key: String,
    ): Reply {
        val id =
            one(
                "INSERT INTO accounts(username, password_hash) VALUES (?, ?) ON CONFLICT(username) DO NOTHING RETURNING id",
                username.value,
                encoder.encode(password),
            ) { it.getObject(1, UUID::class.java) } ?: return Reply(409)
        execute("DELETE FROM sessions WHERE token_hash=?", key)
        return createSession(id, username.value, 201)
    }

    private fun Connection.login(
        username: Username,
        password: String,
        key: String,
    ): Reply {
        val account =
            one(
                "SELECT id, username, password_hash FROM accounts WHERE username=? FOR NO KEY UPDATE",
                username.value,
            ) { AccountCredentials(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3)) }
        val matches = encoder.matches(password, account?.passwordHash ?: dummyHash)
        if (!matches || account == null) return Reply(401)
        execute("DELETE FROM sessions WHERE token_hash=?", key)
        return createSession(account.id, account.username)
    }
}
