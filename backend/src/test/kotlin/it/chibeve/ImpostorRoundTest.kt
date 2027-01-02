package it.chibeve

import it.chibeve.lobby.GameRule
import it.chibeve.lobby.ImpostorRound
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ImpostorRoundTest {
    private val players = List(5) { UUID.randomUUID().toString() }
    private val spy = players.last()
    private val initial = ImpostorRound(players, spy, "cinema")

    private fun field(
        key: String,
        value: String,
    ) = buildJsonObject { put(key, value) }

    private fun clues(): ImpostorRound =
        (players + players).fold(initial) { state, player ->
            state.act(player, "clue", field("clue", "luce"))
        }

    @Test
    fun onlyAuthorizedViewerGetsWordAndNoVoteIsLeaked() {
        assertFalse("word" in initial.view(UUID.fromString(spy)))
        for (player in players.dropLast(1)) {
            val view = initial.view(UUID.fromString(player))
            assertEquals("cinema", view.getValue("word").jsonPrimitive.content)
            assertFalse("impostorId" in view)
        }
        val voted = clues().act(players.first(), "vote", field("playerId", spy))
        for (player in players) {
            assertFalse("votes" in voted.view(UUID.fromString(player)))
        }
        assertEquals(voted, ImpostorRound.fromStored(voted.stored()))
    }

    @Test
    fun enforcesTurnsAndGuessPrivilegesAndScoresOnce() {
        assertThrows(GameRule::class.java) { initial.act(spy, "clue", field("clue", "luce")) }
        assertThrows(GameRule::class.java) { initial.act(players.first(), "clue", field("clue", "cinema")) }
        var state = clues()
        assertEquals("vote", state.phase)
        for (player in players) {
            state = state.act(player, "vote", field("playerId", if (player == spy) players.first() else spy))
        }
        assertEquals("guess", state.phase)
        assertThrows(GameRule::class.java) { state.act(players.first(), "guess", field("guess", "cinema")) }
        val saved = state.act(spy, "guess", field("guess", "CINEMA"))
        assertTrue(saved.finished)
        assertEquals("impostor", saved.outcome)
        assertEquals(players.dropLast(1), saved.losers())
        assertThrows(GameRule::class.java) { saved.act(spy, "guess", field("guess", "cinema")) }
        assertEquals(listOf(spy), state.act(spy, "guess", field("guess", "piscina")).losers())
        assertTrue(state.skipped().losers().isEmpty())
    }

    @Test
    fun rejectsSelfVoteAndSecondVoteAndHandlesTie() {
        val voting = clues()
        assertThrows(GameRule::class.java) { voting.act(players.first(), "vote", field("playerId", players.first())) }
        val first = voting.act(players.first(), "vote", field("playerId", spy))
        assertThrows(GameRule::class.java) { first.act(players.first(), "vote", field("playerId", spy)) }
        val targets = listOf(spy, spy, players.first(), players.first(), players[1])
        val result =
            players.zip(targets).fold(voting) { state, (player, target) ->
                state.act(player, "vote", field("playerId", target))
            }
        assertEquals("impostor", result.outcome)
    }
}
