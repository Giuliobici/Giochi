package it.chibeve.game.application

import it.chibeve.game.domain.ImpostorRound
import java.util.UUID

internal interface RoundRepository {
    fun load(lobbyId: UUID): ImpostorRound?

    fun create(
        lobbyId: UUID,
        round: ImpostorRound,
    )

    fun save(
        lobbyId: UUID,
        round: ImpostorRound,
    )

    fun delete(lobbyId: UUID)
}
