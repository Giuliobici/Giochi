package chibeve.identity.application

import chibeve.identity.domain.error.InvalidInput
import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.model.SessionGrant
import chibeve.identity.domain.port.PasswordHasher

/** A new password, for the current one: every other session of the account is signed out. */
internal class ChangePassword(
    private val attempts: Attempts,
    private val change: AccountChange,
    private val hasher: PasswordHasher,
) {
    fun execute(
        raw: String,
        csrf: String,
        ip: String,
        password: String,
        newPassword: String,
    ): SessionGrant =
        with(attempts) {
            inTransaction {
                val key = tokens.digest(raw)
                val account =
                    with(change) {
                        confirmed("change-password", key, csrf, ip, password) {
                            if (!PasswordPolicy.validNew(newPassword)) throw InvalidInput()
                        }
                    }
                updatePassword(account.id, hasher.hash(newPassword))
                deleteSessionsOf(account.id)
                issue(account.id, account.username)
            }
        }
}
