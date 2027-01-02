package chibeve.identity.application

import chibeve.identity.domain.model.SessionGrant

/** The account and its sessions go, for its current password; its lobby seats go with it (ON DELETE CASCADE). */
internal class DeleteAccount(
    private val attempts: Attempts,
    private val change: AccountChange,
) {
    fun execute(
        raw: String,
        csrf: String,
        ip: String,
        password: String,
    ): SessionGrant =
        with(attempts) {
            inTransaction {
                val account = with(change) { confirmed("delete", tokens.digest(raw), csrf, ip, password) }
                deleteSessionsOf(account.id)
                deleteAccount(account.id)
                SessionGrant.ENDED
            }
        }
}
