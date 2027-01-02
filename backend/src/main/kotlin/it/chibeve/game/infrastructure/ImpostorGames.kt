package it.chibeve.game.infrastructure

import it.chibeve.game.application.RoundRepository
import it.chibeve.game.domain.ImpostorRound
import it.chibeve.persistence.execute
import it.chibeve.persistence.one
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.sql.Connection
import java.util.UUID

// The unit of work owns the JDBC connection and the lobby row lock.
internal class ImpostorGames(
    private val connection: Connection,
) : RoundRepository {
    override fun load(lobbyId: UUID): ImpostorRound? =
        connection.one("SELECT state::text FROM impostor_rounds WHERE lobby_id=?", lobbyId) {
            roundFromStorage(Json.parseToJsonElement(it.getString(1)).jsonObject)
        }

    override fun create(
        lobbyId: UUID,
        round: ImpostorRound,
    ) {
        connection.execute("INSERT INTO impostor_rounds(lobby_id, state) VALUES (?, ?::jsonb)", lobbyId, round.stored().toString())
    }

    override fun save(
        lobbyId: UUID,
        round: ImpostorRound,
    ) {
        connection.execute("UPDATE impostor_rounds SET state=?::jsonb WHERE lobby_id=?", round.stored().toString(), lobbyId)
    }

    override fun delete(lobbyId: UUID) {
        connection.execute("DELETE FROM impostor_rounds WHERE lobby_id=?", lobbyId)
    }
}
