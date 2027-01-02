package chibeve.game

import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class StoryTest {
    @Test fun onlyNarratorKnows() {
        val r = Party(Mode.STORIA, ids, listOf("un viaggio", "false"))
        assertNull(r.view(ids[1]).secret)
        val vote = r.play(0, "open")
        assertEquals(listOf(ids[0]), (1..4).fold(vote) { a, i -> a.play(i, "false") }.losers())
    }
}
