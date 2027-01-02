package chibeve.lobby.domain.port

import chibeve.lobby.domain.model.AccountIdentity
import chibeve.lobby.domain.model.Actor
import java.util.UUID

/**
 * Who is asking, as the lobby needs to know it: the member a cookie belongs
 * to (an account's session or a guest's own cookie), or the signed-in account.
 * The lobby never reads the account tables itself.
 */
internal interface IdentityGateway {
    fun actor(
        lobbyId: UUID,
        accountCookie: String,
        guestCookie: String,
    ): Actor?

    fun account(
        cookie: String,
        lock: Boolean = false,
    ): AccountIdentity?
}
