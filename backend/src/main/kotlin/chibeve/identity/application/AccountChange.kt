package chibeve.identity.application

import chibeve.identity.domain.error.InvalidInput
import chibeve.identity.domain.error.NotSignedIn
import chibeve.identity.domain.error.SessionRefused
import chibeve.identity.domain.error.WrongCredentials
import chibeve.identity.domain.model.Credentials
import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.port.IdentityStore
import chibeve.identity.domain.port.PasswordHasher

/**
 * What changing the password and deleting the account share: the current
 * password, asked again and checked, five tries per account a quarter of an hour.
 *
 * Locks are taken account first, then the session: two password changes at
 * once cannot each hold the other's sessions while revoking them.
 */
internal class AccountChange(
    private val attempts: Attempts,
    private val hasher: PasswordHasher,
) {
    fun IdentityStore.confirmed(
        action: String,
        key: String,
        csrf: String,
        ip: String,
        password: String,
        checkFirst: () -> Unit = {},
    ): Credentials =
        with(attempts) {
            val actor = caller(key, csrf)
            limit("auth:$ip", 60)
            val accountId = actor.account ?: throw NotSignedIn()
            if (!PasswordPolicy.validAttempt(password)) throw InvalidInput()
            checkFirst()
            limit("$action:$accountId", 5)
            val account = account(accountId) ?: throw NotSignedIn()
            if (session(key, lock = true)?.let { tokens.same(it.csrf, csrf) && it.account == account.id } != true) throw SessionRefused()
            if (!hasher.verify(password, account.passwordHash)) throw WrongCredentials()
            account
        }
}
