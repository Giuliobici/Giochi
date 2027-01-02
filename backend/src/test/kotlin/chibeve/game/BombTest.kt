package chibeve.game

import chibeve.game.domain.modes.Bomb
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BombTest {
    @Test fun timerSurvivesPass() {
        val r = Bomb.start(Party(Mode.BOMBA, ids, listOf("Capitali")))
        assertTrue(r.view(ids[1]).options.isEmpty())
        val after = r.play(0, "pass")
        assertEquals(r.deadline, after.deadline)
        assertEquals(listOf(ids[1]), after.tick(r.deadline).losers())
    }
}
