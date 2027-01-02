package chibeve.lobby.domain.model

import java.util.UUID

/** a signed-in session, as the lobby sees it: which account, and its CSRF token */
internal data class AccountIdentity(
    val accountId: UUID,
    val csrf: String,
)
