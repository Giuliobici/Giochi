package chibeve.game

import chibeve.game.domain.modes.Classic
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ClassicTest {
    @Test fun replaceNamesAndCountOnce() {
        val r = Classic.start(Party(Mode.CLASSICO, ids, listOf("Vostra", "@ sfida @")))
        assertEquals("{${ids[0]}} sfida {${ids[1]}}", r.view(ids.last()).prompt)
        val vote = Party(Mode.CLASSICO, ids, listOf("Voto", "Chi?"))
        assertEquals(listOf(ids[3]), ids.indices.fold(vote) { a, i -> a.play(i, ids[3].toString()) }.losers())
    }
}
