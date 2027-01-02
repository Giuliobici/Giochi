package chibeve.identity.web.guard

import chibeve.identity.domain.model.Permission

/**
 * Which API needs which permission — DEFAULT-DENY: everything under /api
 * needs an account unless it is named here, so an endpoint added tomorrow is
 * protected without anybody remembering to protect it.
 *
 * SELF_GUARDED are prefixes whose routes decide for themselves: the account
 * API (a guest must be able to register) and the lobbies (a guest plays in
 * one: membership, CSRF and Origin are checked by the lobby on every call).
 */
internal object ApiPermissions {
    val PUBLIC = setOf("/api/version", "/api/v1/session")

    val SELF_GUARDED = listOf("/api/v1/auth/", "/api/v1/account", "/api/v1/lobbies")

    val DEFAULT = Permission.ACCOUNT
}
