package it.chibeve.auth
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

private val emailPattern = Regex("""[a-z0-9._%+-]{1,64}@[a-z0-9-]+(?:\.[a-z0-9-]+)+""")

internal class Reply(
    val status: Int = 200,
    val body: Map<String, String> = emptyMap(),
    val cookie: String? = null,
    val message: Mail? = null,
)

private class Identity(
    val account: UUID?,
    val csrf: String,
    val email: String?,
)

internal class Auth(
    private val db: DataSource,
) {
    private val encoder = Argon2PasswordEncoder(16, 32, 1, 19456, 2)
    private val dummyHash = encoder.encode(token())

    private fun Connection.identity(key: String) =
        one(
            """SELECT s.account_id, s.csrf, a.email FROM sessions s
                LEFT JOIN accounts a ON a.id=s.account_id
                WHERE s.token_hash=? AND s.expires_at>now() FOR UPDATE OF s""",
            key,
        ) { Identity(it.getObject(1, UUID::class.java), it.getString(2), it.getString(3)) }

    private fun Connection.createSession(
        account: UUID?,
        email: String?,
    ): Reply {
        val secret = token()
        val csrf = token()
        execute(
            "INSERT INTO sessions VALUES (?, ?, ?, now() + interval '7 days')",
            digest(secret),
            csrf,
            account,
        )
        return Reply(body = mapOf("csrf" to csrf, "email" to email.orEmpty()), cookie = secret)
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
                current != null -> Reply(body = mapOf("csrf" to current.csrf, "email" to current.email.orEmpty()))
                !allowed("session:$ip", 120) -> Reply(429)
                else -> createSession(null, null)
            }
        }

    fun cleanup() {
        db.transaction {
            execute("DELETE FROM email_tokens WHERE expires_at <= now()")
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
            val actor = identity(key) ?: return@transaction Reply(403)
            if (!MessageDigest.isEqual(actor.csrf.toByteArray(), csrf.toByteArray())) return@transaction Reply(403)
            val email = fields["email"].orEmpty().trim().lowercase()
            val password = fields["password"].orEmpty()
            val code = fields["token"].orEmpty()
            if (action == "logout") {
                execute("DELETE FROM sessions WHERE token_hash=?", key)
                return@transaction Reply(cookie = "")
            }
            if (!allowed("auth:$ip", 60)) return@transaction Reply(429)
            if (action in setOf("login", "register", "resend", "forgot")) {
                if (email.length > 254 || !emailPattern.matches(email)) return@transaction Reply(400)
                val group = if (action == "resend") "register" else action
                if (!allowed("$group:$email", if (group == "login") 8 else 4)) return@transaction Reply(429)
            }
            if (action in setOf("register", "resend", "reset") && password.codePointCount(0, password.length) !in 15..128) {
                return@transaction Reply(400)
            }
            when (action) {
                "register", "resend" -> register(email, password)
                "verify" -> verify(code)
                "login" -> login(email, password, key)
                "forgot" -> forgot(email)
                "reset" -> reset(code, password)
                "delete" -> remove(actor.account, password)
                else -> Reply(404)
            }
        }

    private fun Connection.register(
        email: String,
        password: String,
    ): Reply {
        val pendingHash = encoder.encode(password)
        val code = token()
        val created =
            execute(
                """INSERT INTO email_tokens (token_hash, purpose, email, pending_hash, expires_at)
                SELECT ?, 'verify', ?, ?, now() + interval '1 hour'
                WHERE NOT EXISTS (SELECT 1 FROM accounts WHERE email=?)""",
                digest(code),
                email,
                pendingHash,
                email,
            )
        return Reply(202, message = if (created == 1) Mail(email, "verify", code) else null)
    }

    private fun Connection.verify(code: String): Reply {
        val pending =
            one(
                """DELETE FROM email_tokens WHERE token_hash=? AND purpose='verify' AND expires_at>now()
                RETURNING email, pending_hash""",
                digest(code),
            ) { it.getString(1) to it.getString(2) } ?: return Reply(400)
        val created =
            execute(
                "INSERT INTO accounts (email, password_hash, verified_at) VALUES (?, ?, now()) ON CONFLICT DO NOTHING",
                pending.first,
                pending.second,
            )
        execute("DELETE FROM email_tokens WHERE email=? AND purpose='verify'", pending.first)
        return Reply(if (created == 1) 200 else 400)
    }

    private fun Connection.login(
        email: String,
        password: String,
        key: String,
    ): Reply {
        val row =
            one(
                "SELECT id, password_hash FROM accounts WHERE email=? AND verified_at IS NOT NULL FOR UPDATE",
                email,
            ) { it.getObject(1, UUID::class.java) to it.getString(2) }
        val matches = encoder.matches(password, row?.second ?: dummyHash)
        if (!matches || row == null) return Reply(401)
        execute("DELETE FROM sessions WHERE token_hash=?", key)
        return createSession(row.first, email)
    }

    private fun Connection.forgot(email: String): Reply {
        val code = token()
        val issued =
            execute(
                """INSERT INTO email_tokens (token_hash, purpose, email, account_id, expires_at)
                SELECT ?, 'reset', email, id, now() + interval '20 minutes'
                FROM accounts WHERE email=? AND verified_at IS NOT NULL""",
                digest(code),
                email,
            )
        return Reply(202, message = if (issued == 1) Mail(email, "reset", code) else null)
    }

    private fun Connection.reset(
        code: String,
        password: String,
    ): Reply {
        val id =
            one(
                """DELETE FROM email_tokens WHERE token_hash=? AND purpose='reset' AND expires_at>now()
                RETURNING account_id""",
                digest(code),
            ) { it.getObject(1, UUID::class.java) } ?: return Reply(400)
        execute("UPDATE accounts SET password_hash=? WHERE id=?", encoder.encode(password), id)
        execute("DELETE FROM email_tokens WHERE account_id=?", id)
        execute("DELETE FROM sessions WHERE account_id=?", id)
        return Reply()
    }

    private fun Connection.remove(
        id: UUID?,
        password: String,
    ): Reply {
        if (id == null) return Reply(401)
        if (!allowed("delete:$id", 5)) return Reply(429)
        val row =
            one("SELECT password_hash, email FROM accounts WHERE id=? FOR UPDATE", id) {
                it.getString(1) to it.getString(2)
            } ?: return Reply(401)
        if (!encoder.matches(password, row.first)) return Reply(401)
        execute("DELETE FROM email_tokens WHERE email=?", row.second)
        execute("DELETE FROM accounts WHERE id=?", id)
        return Reply(cookie = "")
    }
}
