package chibeve.lobby.domain.model

import java.util.UUID

internal sealed interface LobbyCommand {
    data class Card(
        val text: String,
    ) : LobbyCommand

    data class Ready(
        val value: Boolean,
    ) : LobbyCommand

    data class Alcohol(
        val enabled: Boolean,
    ) : LobbyCommand

    data class Configure(
        val settings: LobbySettings,
    ) : LobbyCommand

    data class Transfer(
        val target: UUID,
    ) : LobbyCommand

    data class Remove(
        val target: UUID,
    ) : LobbyCommand

    data class Seats(
        val order: List<UUID>,
    ) : LobbyCommand

    /** wants to drop the round, or has thought better of it */
    data object Skip : LobbyCommand

    /** one's own face at the table; null takes it away */
    class Photo(
        val image: ByteArray?,
    ) : LobbyCommand

    data object Leave : LobbyCommand

    data object Start : LobbyCommand

    data object Again : LobbyCommand
}
