package it.chibeve.lobby

import it.chibeve.auth.execute
import it.chibeve.auth.one
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.sql.Connection
import java.util.UUID

// The caller holds the lobby row lock and owns the transaction.
internal object ImpostorGames {
    fun load(
        connection: Connection,
        lobbyId: UUID,
    ): ImpostorRound? =
        connection.one("SELECT state::text FROM impostor_rounds WHERE lobby_id=?", lobbyId) {
            ImpostorRound.fromStored(Json.parseToJsonElement(it.getString(1)).jsonObject)
        }

    fun participants(
        connection: Connection,
        lobbyId: UUID,
    ): List<String> =
        connection.prepareStatement("SELECT id FROM lobby_players WHERE lobby_id=? ORDER BY joined_at, id").use {
            it.setObject(1, lobbyId)
            it.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(rows.getObject(1, UUID::class.java).toString())
                }
            }
        }

    fun start(
        connection: Connection,
        lobbyId: UUID,
    ) {
        val round = ImpostorRound.create(participants(connection, lobbyId))
        connection.execute("INSERT INTO impostor_rounds(lobby_id, state) VALUES (?, ?::jsonb)", lobbyId, round.stored().toString())
        connection.execute("UPDATE lobbies SET status='playing', round_number=round_number+1 WHERE id=?", lobbyId)
    }

    fun save(
        connection: Connection,
        lobbyId: UUID,
        round: ImpostorRound,
    ) {
        connection.execute("UPDATE impostor_rounds SET state=?::jsonb WHERE lobby_id=?", round.stored().toString(), lobbyId)
        if (round.finished) {
            for (loser in round.losers()) {
                connection.execute("UPDATE lobby_players SET points=points+1 WHERE id=? AND lobby_id=?", UUID.fromString(loser), lobbyId)
            }
            connection.execute("UPDATE lobbies SET status='finished' WHERE id=?", lobbyId)
        }
    }

    fun repairDepartures(
        connection: Connection,
        lobbyId: UUID,
    ) {
        val round = load(connection, lobbyId) ?: return
        if (!round.finished && participants(connection, lobbyId).toSet() != round.players.toSet()) {
            save(connection, lobbyId, round.skipped())
            connection.execute("UPDATE lobbies SET version=version+1 WHERE id=?", lobbyId)
        }
    }

    fun reset(
        connection: Connection,
        lobbyId: UUID,
    ) {
        connection.execute("DELETE FROM impostor_rounds WHERE lobby_id=?", lobbyId)
        connection.execute("UPDATE lobbies SET status='waiting' WHERE id=?", lobbyId)
        connection.execute("UPDATE lobby_players SET is_ready=false WHERE lobby_id=?", lobbyId)
    }
}
