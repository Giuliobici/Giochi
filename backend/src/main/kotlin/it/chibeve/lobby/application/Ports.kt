package it.chibeve.lobby.application

import it.chibeve.game.application.RoundRepository
import it.chibeve.lobby.domain.Lobby
import it.chibeve.lobby.domain.LobbyChange
import java.util.UUID

internal data class Actor(
    val playerId: UUID,
    val csrf: String,
)

internal data class AccountIdentity(
    val accountId: UUID,
    val csrf: String,
)

internal data class NewMember(
    val id: UUID,
    val name: String,
    val alcohol: Boolean,
    val accountId: UUID?,
    val guestHash: String?,
    val guestCsrf: String?,
    val local: Boolean = false,
)

internal interface LobbyRepository {
    fun lock(code: String): UUID?

    fun load(id: UUID): Lobby

    fun create(
        id: UUID,
        code: String,
        host: UUID,
        accountId: UUID,
    ): Boolean

    fun join(
        id: UUID,
        player: NewMember,
    )

    fun touch(playerId: UUID)

    fun renew(id: UUID)

    fun replaceHost(
        id: UUID,
        host: UUID,
    )

    fun apply(
        id: UUID,
        change: LobbyChange,
    )

    fun completeRound(
        id: UUID,
        losers: List<UUID>,
    )

    fun changed(id: UUID)

    fun receiptExists(
        id: UUID,
        playerId: UUID,
        commandId: UUID,
    ): Boolean

    fun recordReceipt(
        id: UUID,
        playerId: UUID,
        commandId: UUID,
    )

    fun cleanup()
}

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

internal interface LobbyTransaction {
    val lobbies: LobbyRepository
    val identities: IdentityGateway
    val games: RoundRepository
}

internal interface LobbyUnitOfWork {
    fun <T> transaction(block: LobbyTransaction.() -> T): T
}
