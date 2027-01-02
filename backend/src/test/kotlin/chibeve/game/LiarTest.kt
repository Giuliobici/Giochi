package chibeve.game

import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class LiarTest {
    @Test fun questionsStayPrivate() {
        val r = Party(Mode.BUGIARDO, ids, listOf("Comune", "Diversa"))
        assertEquals("Comune", r.view(ids[1]).secret)
        assertEquals("Diversa", r.view(ids[0]).secret)
        val read = ids.indices.fold(r) { a, i -> a.play(i, "read") }
        // while they speak, each one still has their own question and nobody the common one
        assertEquals("speak", read.stage)
        for (id in ids) assertFalse("Comune" in read.view(id).prompt)
        val voting = read.play(2, "open")
        assertEquals("Comune", voting.view(ids[0]).prompt)
        val end = ids.indices.fold(voting) { a, i -> a.play(i, ids[if (i == 0) 1 else 0].toString()) }
        assertEquals(listOf(ids[0]), end.losers())
    }
}
