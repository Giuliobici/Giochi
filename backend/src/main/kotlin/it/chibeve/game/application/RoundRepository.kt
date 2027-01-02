package it.chibeve.game.application

import it.chibeve.game.domain.Round
import java.util.UUID

internal interface RoundRepository {
    fun deal(lobby: it.chibeve.lobby.domain.Lobby): Round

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
