package chibeve.identity.application

import chibeve.identity.domain.error.AlreadySignedIn
import chibeve.identity.domain.error.InvalidInput
import chibeve.identity.domain.error.WrongCredentials
import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.model.SessionGrant
import chibeve.identity.domain.model.Username
import chibeve.identity.domain.port.PasswordHasher

/**
 * Username and password, for a new signed-in session. An unknown username
 * costs the same hash as a known one, and says the same thing. A hash from
 * before the move to scrypt is written again in scrypt once it has matched.
 */
internal class LogIn(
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
                val username = Username.login(rawUsername) ?: throw InvalidInput()
                if (!PasswordPolicy.validAttempt(password)) throw InvalidInput()
                limit("login:${username.value}", 8)
                if (caller(key, csrf, lock = true).account != null) throw AlreadySignedIn()
                val account = account(username.value)
                val matches = hasher.verify(password, account?.passwordHash ?: hasher.decoy())
                if (!matches || account == null) throw WrongCredentials()
                if (!hasher.isCurrent(account.passwordHash)) updatePassword(account.id, hasher.hash(password))
                deleteSession(key)
                issue(account.id, account.username)
            }
        }
}
