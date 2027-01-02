package chibeve.game

import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BluffTest {
    @Test fun anonymousChoices() {
        val r = Party(Mode.BLUFF, ids, listOf("Domanda", "Vera"))
        val v = ids.indices.fold(r) { a, i -> a.play(i, "Finta $i") }
        assertTrue("Finta 0" !in v.view(ids[0]).options.values)
        val end = ids.indices.fold(v) { a, i -> a.play(i, v.choices.indexOf("Vera").toString()) }
        assertTrue(end.finished)
        assertEquals(0, end.losers().size)
    }
}
