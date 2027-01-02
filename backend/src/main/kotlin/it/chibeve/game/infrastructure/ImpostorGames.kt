package it.chibeve.game.infrastructure

import it.chibeve.game.application.RoundRepository
import it.chibeve.game.domain.ImpostorRound
import it.chibeve.game.domain.Party
import it.chibeve.game.domain.Round
import it.chibeve.game.domain.dice
import it.chibeve.game.domain.modules
import it.chibeve.lobby.domain.Lobby
import it.chibeve.lobby.domain.Mode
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
    override fun deal(lobby: Lobby): Round {
        val mode = lobby.settings.mode
        val key = mode.name.lowercase()
        val extra = if (mode == Mode.CLASSICO) lobby.cards.map { listOf("Vostra", it) } else emptyList()
        val cards = decks.getValue(mode) + extra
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
        val players = lobby.players.map { it.id }
        if (mode == Mode.IMPOSTORE)return ImpostorRound.create(players, cards[index].first())
        val module = modules.getValue(mode)
        val order = if (module.hostLeads) players.sortedByDescending { it == lobby.hostId } else players.shuffled(dice)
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

internal val decks by lazy {
    (modules.keys + Mode.IMPOSTORE).associateWith { mode ->
        requireNotNull(Party::class.java.getResourceAsStream("/decks/${mode.name.lowercase()}.txt")).bufferedReader().useLines { lines ->
            lines.filter(String::isNotBlank).map { it.split('|') }.toList()
        }
    }
}
