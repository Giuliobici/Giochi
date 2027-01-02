package chibeve.identity.application

import chibeve.identity.domain.error.AlreadySignedIn
import chibeve.identity.domain.error.InvalidInput
import chibeve.identity.domain.error.UsernameTaken
import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.model.SessionGrant
import chibeve.identity.domain.model.Username
import chibeve.identity.domain.port.PasswordHasher

/**
 * An account, made on the spot: no email, no confirmation. The guest session
 * it is made from is replaced by a new one (a session id never survives a
 * change of who it belongs to).
 */
internal class Register(
    private val attempts: Attempts,
    private val hasher: PasswordHasher,
) {
    fun execute(
        raw: String,
        csrf: String,
        ip: String,
        rawUsername: String,
        password: String,
    ): SessionGrant =
        with(attempts) {
            inTransaction {
                val key = tokens.digest(raw)
                val actor = caller(key, csrf)
                limit("auth:$ip", 60)
                if (actor.account != null) throw AlreadySignedIn()
                val username = Username.register(rawUsername) ?: throw InvalidInput()
                if (!PasswordPolicy.validNew(password)) throw InvalidInput()
                limit("register:${username.value}", 4)
                if (caller(key, csrf, lock = true).account != null) throw AlreadySignedIn()
                val id = insertAccount(username.value, hasher.hash(password)) ?: throw UsernameTaken()
                deleteSession(key)
                issue(id, username.value, created = true)
            }
        }
}
