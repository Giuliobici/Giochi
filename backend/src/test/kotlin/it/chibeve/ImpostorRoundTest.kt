package it.chibeve

import it.chibeve.game.domain.GameCommand
import it.chibeve.game.domain.ImpostorRound
import it.chibeve.game.domain.RoundOutcome
import it.chibeve.game.domain.RoundPhase
import it.chibeve.game.infrastructure.roundFromStorage
import it.chibeve.game.infrastructure.stored
import it.chibeve.shared.domain.RuleViolation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class ImpostorRoundTest {
    private val players = List(5) { UUID.randomUUID() }
    private val spy = players.last()
    private val initial = ImpostorRound(players, spy, "cinema")

    private fun clues(): ImpostorRound =
        (players + players).fold(initial) { state, player ->
            state.act(player, GameCommand.Clue("luce"))
        }

    @Test
    fun onlyAuthorizedViewerGetsWordAndNoVoteIsLeaked() {
        assertEquals(null, initial.view(spy).word)
        for (player in players.dropLast(1)) {
            val view = initial.view(player)
            assertEquals("cinema", view.word)
            assertEquals(null, view.impostorId)
        }
        val voted = clues().act(players.first(), GameCommand.Vote(spy))
        for (player in players) {
            assertEquals(1, voted.view(player).votesCast)
            assertEquals(player == players.first(), voted.view(player).hasVoted)
        }
        assertEquals(voted, roundFromStorage(voted.stored()))
    }

    @Test
    fun enforcesTurnsAndGuessPrivilegesAndScoresOnce() {
        assertThrows(RuleViolation::class.java) { initial.act(spy, GameCommand.Clue("luce")) }
        assertThrows(RuleViolation::class.java) { initial.act(players.first(), GameCommand.Clue("cinema")) }
        var state = clues()
        assertEquals(RoundPhase.VOTE, state.phase)
        for (player in players) {
            state = state.act(player, GameCommand.Vote(if (player == spy) players.first() else spy))
        }
        assertEquals(RoundPhase.GUESS, state.phase)
        assertThrows(RuleViolation::class.java) { state.act(players.first(), GameCommand.Guess("cinema")) }
        val saved = state.act(spy, GameCommand.Guess("CINEMA"))
        assertTrue(saved.finished)
        assertEquals(RoundOutcome.IMPOSTOR, saved.outcome)
        assertEquals(players.dropLast(1), saved.losers())
        assertThrows(RuleViolation::class.java) { saved.act(spy, GameCommand.Guess("cinema")) }
        assertEquals(listOf(spy), state.act(spy, GameCommand.Guess("piscina")).losers())
        assertTrue(state.skipped().losers().isEmpty())
    }

    @Test
    fun rejectsSelfVoteAndSecondVoteAndHandlesTie() {
        val voting = clues()
        assertThrows(RuleViolation::class.java) { voting.act(players.first(), GameCommand.Vote(players.first())) }
        val first = voting.act(players.first(), GameCommand.Vote(spy))
        assertThrows(RuleViolation::class.java) { first.act(players.first(), GameCommand.Vote(spy)) }
        val targets = listOf(spy, spy, players.first(), players.first(), players[1])
        val result =
            players.zip(targets).fold(voting) { state, (player, target) ->
                state.act(player, GameCommand.Vote(target))
            }
        assertEquals(RoundOutcome.IMPOSTOR, result.outcome)
    }
}
