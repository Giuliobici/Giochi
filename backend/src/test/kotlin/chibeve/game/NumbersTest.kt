package chibeve.game

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Party
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NumbersTest {
    private fun guesses(vararg values: String) =
        values.foldIndexed(Party(Mode.STIMA, ids, listOf("Quanto?", "100", "km", "https://example.org"))) { i, round, value -> round.play(i, value) }

    @Test
    fun theNearestWinsAndEverybodyElsePays() {
        val end = guesses("90", "99", "50", "200", "103").view(ids.first())
        assertEquals(listOf(ids[1]), end.winners)
        assertEquals(ids - ids[1], end.penalties)
        assertFalse(end.doubled)
        assertEquals(listOf(1, 4, 0, 2, 3).map { ids[it] }, end.lines.keys.toList())
    }

    @Test
    fun theExactAnswerDoublesAndTiesWinTogether() {
        val exact = guesses("100", "99", "50", "100", "103").view(ids.first())
        assertTrue(exact.doubled)
        assertEquals(listOf(ids[0], ids[3]), exact.winners)
        val tied = guesses("99", "101", "50", "200", "103").view(ids.first())
        assertEquals(listOf(ids[0], ids[1]), tied.winners)
        assertFalse(tied.doubled)
    }

    @Test
    fun whoNeverAnswersPaysAndNothingShowsBeforeTheEnd() {
        val open = guesses("100", "99")
        val view = open.view(ids.first())
        assertTrue(view.winners.isEmpty() && view.lines.isEmpty() && !view.doubled)
        assertEquals(ids.drop(1), open.tick(open.deadline).losers())
        assertTrue(guesses("100").let { it.tick(it.deadline) }.losers().isEmpty())
    }
}
