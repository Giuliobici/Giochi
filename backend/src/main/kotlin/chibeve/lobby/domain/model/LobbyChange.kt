package chibeve.lobby.domain.model

import java.util.UUID

// Commands produce explicit changes; persistence applies them under the owning lobby lock.
internal sealed interface LobbyChange {
    data object Reveal : LobbyChange

    data class Card(
        val text: String,
    ) : LobbyChange

    data class Ready(
        val playerId: UUID,
        val value: Boolean,
    ) : LobbyChange

    data class Alcohol(
        val playerId: UUID,
        val enabled: Boolean,
    ) : LobbyChange

    data class Configure(
        val settings: LobbySettings,
    ) : LobbyChange

    data class Transfer(
        val target: UUID,
    ) : LobbyChange

    data class Remove(
        val playerId: UUID,
        val nextHost: UUID?,
    ) : LobbyChange

    data class Seats(
        val order: List<UUID>,
    ) : LobbyChange

    /** who wants to drop the round now; `passed` once they are enough */
    data class Skip(
        val votes: Set<UUID>,
        val passed: Boolean,
    ) : LobbyChange

    data object Close : LobbyChange

    data object Start : LobbyChange

    data object Again : LobbyChange
}
