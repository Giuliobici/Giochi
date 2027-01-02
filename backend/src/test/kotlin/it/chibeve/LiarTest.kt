package it.chibeve

import it.chibeve.game.domain.Party
import it.chibeve.lobby.domain.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LiarTest {
    @Test fun questionsStayPrivate() {
        val r = Party(Mode.BUGIARDO, ids, listOf("Comune", "Diversa"))
        assertEquals("Comune", r.view(ids[1]).secret)
        assertEquals("Diversa", r.view(ids[0]).secret)
        val v = ids.indices.fold(r) { a, i -> a.play(i, "test") }
        val end = ids.indices.fold(v) { a, i -> a.play(i, ids[if (i == 0)1 else 0].toString()) }
        assertEquals(listOf(ids[0]), end.losers())
    }
}
