package it.chibeve

import it.chibeve.game.domain.MostLikely
import it.chibeve.game.domain.Party
import it.chibeve.game.infrastructure.decks
import it.chibeve.game.infrastructure.encode
import it.chibeve.game.infrastructure.restore
import it.chibeve.lobby.domain.Mode
import it.chibeve.shared.domain.RuleViolation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MostLikelyTest {
    private val cards = decks.getValue(Mode.PROPENSO)
    private val round = MostLikely.start(Party(Mode.PROPENSO, ids, cards.first()))

    private fun Party.vote(vararg targets: Int) = targets.indices.fold(this) { r, i -> r.play(i, ids[targets[i]].toString()) }

    @Test fun runoff() {
        val first = round.vote(0)
        assertTrue(first.view(ids[1]).lines.isEmpty())
        assertThrows<RuleViolation> { first.vote(1) }
        val tied = round.vote(0, 0, 1, 1, 2)
        assertEquals(tied, restore(tied.encode()))
        assertEquals(2, tied.view(ids[0]).options.size)
        assertThrows<RuleViolation> { tied.vote(2) }
        assertThrows<RuleViolation> {
            tied.act(
                ids[0],
                it.chibeve.game.domain.GameCommand
                    .Play(ids[0].toString(), round.token),
            )
        }
        assertEquals(listOf(ids[1]), tied.vote(1, 1, 1, 0, 0).losers())
        val last = tied.vote(0, 1).tick(Long.MAX_VALUE)
        assertTrue(last.view(ids[1]).prompt.contains(cards.first().last()))
        val end = last.vote(0, 1).tick(Long.MAX_VALUE)
        assertTrue(end.finished)
        assertEquals(ids.take(2), end.losers())
        assertEquals("skip", round.tick(Long.MAX_VALUE).stage)
    }

    @Test fun privateUnanimity() {
        assertTrue(cards.all { it.size == 3 && it.none(String::isBlank) })
        assertEquals(cards.size * 3, cards.flatten().distinct().size)
        val choice = MostLikely.start(round.copy(intensity = 2))
        val adult = cards.first()[1]
        val partial = (0..3).fold(choice) { r, i -> r.play(i, "adult") }
        assertFalse(partial.view(ids.last()).toString().contains(adult))
        assertTrue(
            partial
                .play(4, "adult")
                .view(ids.first())
                .prompt
                .contains(adult),
        )
        for (r in listOf(partial.play(4, "soft"), partial.tick(Long.MAX_VALUE))) {
            assertTrue(r.votes.isEmpty())
            assertFalse(r.view(ids.first()).toString().contains(adult))
        }
    }
}
