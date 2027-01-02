package chibeve.identity.application

import chibeve.identity.domain.model.Permission
import chibeve.identity.domain.port.IdentityUnitOfWork
import chibeve.identity.domain.port.SessionTokens

/** Whether the browser whose cookie this is may have [Permission]: what the page and API guards ask. */
internal class CheckPermission(
    private val unit: IdentityUnitOfWork,
    private val tokens: SessionTokens,
) {
    fun execute(
        raw: String,
        permission: Permission,
    ): Boolean {
        if (raw.isEmpty()) return false
        return when (permission) {
            Permission.ACCOUNT -> unit.transaction { session(tokens.digest(raw))?.account != null }
        }
    }
}
