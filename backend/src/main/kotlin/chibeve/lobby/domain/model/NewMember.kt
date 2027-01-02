package chibeve.lobby.domain.model

import java.util.UUID

/**
 * A player about to be seated: either an account's (accountId) or a guest's,
 * who is known by the hash of a cookie of their own and carries a CSRF token
 * of their own. A `local` seat is a name on the host's phone (Un solo telefono).
 */
internal data class NewMember(
    val id: UUID,
    val name: String,
    val alcohol: Boolean,
    val accountId: UUID?,
    val guestHash: String?,
    val guestCsrf: String?,
    val local: Boolean = false,
)
