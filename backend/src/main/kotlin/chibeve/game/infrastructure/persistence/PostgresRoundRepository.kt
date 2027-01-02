package chibeve.game.infrastructure.persistence

import chibeve.game.domain.model.ImpostorRound
import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Round
import chibeve.game.domain.port.RoundRepository
import chibeve.game.domain.rules.dice
import chibeve.game.domain.rules.modules
import chibeve.game.infrastructure.DeckFile
import chibeve.lobby.domain.model.Lobby
import chibeve.platform.db.execute
import chibeve.platform.db.one
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.sql.Connection
import java.util.UUID

/** The rounds, on the connection of the lobby's unit of work (which holds the lobby's row lock). */
internal class PostgresRoundRepository(
    private val connection: Connection,
) : RoundRepository {
    override fun deal(lobby: Lobby): Round {
        val mode = lobby.settings.mode
        val key = mode.name.lowercase()
        val extra = if (mode == Mode.CLASSICO) lobby.cards.map { listOf("Vostra", it) } else emptyList()
        val cards = DeckFile.decks.getValue(mode) + extra
        val used =
            connection
                .one("SELECT used FROM game_decks WHERE lobby_id=? AND mode=?", lobby.id, key) {
                    it
                        .getString(1)
                        .split(",")
                        .map(String::toInt)
                        .toSet()
                }.orEmpty()
        val remaining = cards.indices.filterNot { it in used }
        val index = (remaining.ifEmpty { cards.indices.toList() }).let { it[dice.nextInt(it.size)] }
        val history = if (remaining.isEmpty()) setOf(index) else used + index
        connection.execute(
            """INSERT INTO game_decks(lobby_id,mode,used) VALUES(?,?,?)
         ON CONFLICT(lobby_id,mode) DO UPDATE SET used=excluded.used""",
            lobby.id,
            key,
            history.joinToString(","),
        )
        // round the table as they sit, from anybody: the turn then goes to one's neighbour
        val seats = lobby.players.map { it.id }
        val first = dice.nextInt(seats.size)
        val players = seats.drop(first) + seats.take(first)
        if (mode == Mode.IMPOSTORE) return ImpostorRound(players, players[dice.nextInt(players.size)], cards[index].first())
        val module = modules.getValue(mode)
        val order = if (module.hostLeads) players.sortedByDescending { it == lobby.hostId } else players
        return module.start(Party(mode, order, cards[index], intensity = lobby.settings.intensity.ordinal))
    }

    override fun load(lobbyId: UUID): Round? =
        connection.one("SELECT state::text FROM game_rounds WHERE lobby_id=?", lobbyId) {
            restore(Json.parseToJsonElement(it.getString(1)).jsonObject)
        }

    override fun create(
        lobbyId: UUID,
        round: Round,
    ) {
        connection.execute("INSERT INTO game_rounds(lobby_id, state) VALUES (?, ?::jsonb)", lobbyId, round.encode().toString())
    }

    override fun save(
        lobbyId: UUID,
        round: Round,
    ) {
        // A rule of Classico outlives its round: it is written next to the lobby for the rounds it lasts.
        if (round is Party && round.mode == Mode.CLASSICO && round.stage == "done" && round.card.first() == "Regola") {
            connection.execute(
                """INSERT INTO lobby_rules(lobby_id,started,ends,instruction)
SELECT id,round_number,round_number+?,? FROM lobbies WHERE id=?""",
                round.card[2].toInt(),
                round.card[1],
                lobbyId,
            )
        }
        connection.execute("UPDATE game_rounds SET state=?::jsonb WHERE lobby_id=?", round.encode().toString(), lobbyId)
    }

    override fun delete(lobbyId: UUID) {
        connection.execute("DELETE FROM game_rounds WHERE lobby_id=?", lobbyId)
    }
}
