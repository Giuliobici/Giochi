package chibeve.game

import chibeve.game.domain.model.GameCommand
import chibeve.game.domain.model.ImpostorRound
import chibeve.game.domain.model.RoundOutcome
import chibeve.game.domain.model.RoundPhase
import chibeve.game.infrastructure.persistence.roundFromStorage
import chibeve.game.infrastructure.persistence.stored
import chibeve.shared.domain.DomainError
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ImpostorRoundTest {
    private val players = List(5) { UUID.randomUUID() }
    private val spy = players.last()
    private val initial = ImpostorRound(players, spy, "cinema")

    private fun talked(): ImpostorRound = players.fold(initial) { state, player -> state.act(player, GameCommand.Talked) }

    @Test
    fun onlyAuthorizedViewerGetsWordAndNoVoteIsLeaked() {
        assertEquals(null, initial.view(spy).word)
        for (player in players.dropLast(1)) {
            val view = initial.view(player)
            assertEquals("cinema", view.word)
            assertEquals(null, view.impostorId)
        }
        val voted = talked().act(players.first(), GameCommand.Vote(spy))
        for (player in players) {
            assertEquals(1, voted.view(player).votesCast)
            assertEquals(player == players.first(), voted.view(player).hasVoted)
        }
        assertEquals(voted, roundFromStorage(voted.stored()))
    }

    @Test
    fun votesOnlyWhenEverybodyIsDoneTalking() {
        val waiting = players.drop(1).fold(initial) { state, player -> state.act(player, GameCommand.Talked) }
        assertEquals(RoundPhase.TALK, waiting.phase)
        // twice is once
        assertEquals(waiting, waiting.act(players[1], GameCommand.Talked))
        assertThrows(DomainError::class.java) { waiting.act(players.first(), GameCommand.Vote(spy)) }
        assertEquals(RoundPhase.VOTE, waiting.act(players.first(), GameCommand.Talked).phase)
    }

    @Test
    fun theOthersJudgeTheGuessOnce() {
        val guess =
            players.fold(talked()) { state, player -> state.act(player, GameCommand.Vote(if (player == spy) players.first() else spy)) }
        assertEquals(RoundPhase.GUESS, guess.phase)
        assertThrows(DomainError::class.java) { guess.act(spy, GameCommand.Judge(true)) }
        val escaped = guess.act(players.first(), GameCommand.Judge(true))
        assertTrue(escaped.finished)
        assertEquals(RoundOutcome.IMPOSTOR, escaped.outcome)
        assertEquals(players.dropLast(1), escaped.losers())
        assertThrows(DomainError::class.java) { escaped.act(players[1], GameCommand.Judge(false)) }
        assertEquals(listOf(spy), guess.act(players.first(), GameCommand.Judge(false)).losers())
        assertTrue(guess.skipped().losers().isEmpty())
    }

    @Test
    fun aRoundStoredWhenCluesWereWrittenGoesOn() {
        val old = JsonObject(initial.stored() - "talked" + mapOf("phase" to JsonPrimitive("clues"), "clues" to JsonArray(listOf(JsonPrimitive("luce")))))
        assertEquals(initial, roundFromStorage(old))
    }

    @Test
    fun rejectsSelfVoteAndSecondVoteAndHandlesTie() {
        val voting = talked()
        assertThrows(DomainError::class.java) { voting.act(players.first(), GameCommand.Vote(players.first())) }
        val first = voting.act(players.first(), GameCommand.Vote(spy))
        assertThrows(DomainError::class.java) { first.act(players.first(), GameCommand.Vote(spy)) }
        val targets = listOf(spy, spy, players.first(), players.first(), players[1])
        val result =
            players.zip(targets).fold(voting) { state, (player, target) ->
                state.act(player, GameCommand.Vote(target))
            }
        assertEquals(RoundOutcome.IMPOSTOR, result.outcome)
    }
}
