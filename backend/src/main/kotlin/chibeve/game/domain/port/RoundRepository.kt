package chibeve.game.domain.port

import chibeve.game.domain.model.Round
import chibeve.lobby.domain.model.Lobby
import java.util.UUID

/**
 * The round of a lobby, on the lobby's own transaction and lock (see
 * LobbyUnitOfWork): a round is only ever read or written by whoever holds the
 * lobby, so two commands never interleave their moves.
 */
internal interface RoundRepository {
    /** the next card of the lobby's current mode, never one it already had until the deck runs out */
    fun deal(lobby: Lobby): Round

    fun load(lobbyId: UUID): Round?

    fun create(
        lobbyId: UUID,
        round: Round,
    )

    fun save(
        lobbyId: UUID,
        round: Round,
    )

    fun delete(lobbyId: UUID)
}
