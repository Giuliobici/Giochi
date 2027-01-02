package chibeve.lobby.domain.port

import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.NewMember
import java.util.UUID

/**
 * The lobbies, on the connection of the unit of work. `lock` takes the
 * lobby's row lock: every read and write of a lobby after it is serialized
 * against every other command on the same lobby.
 */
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

    /** the bytes of a photo of somebody in this lobby */
    fun photo(
        id: UUID,
        photo: UUID,
    ): ByteArray?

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
