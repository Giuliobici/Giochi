package chibeve.game

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode
import chibeve.game.domain.rules.sips
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SipsTest {
    @Test
    fun everyGameCostsFromOneToFiveAndMoreWhenItIsIntense() {
        for (mode in Mode.entries) {
            val costs = Intensity.entries.map { sips(mode, it) }
            assertTrue(costs.all { it in 1..5 })
            if (mode in setOf(Mode.STIMA, Mode.ETA)) {
                assertEquals(listOf(1, 1, 1), costs)
            } else {
                assertEquals(costs.sorted().distinct(), costs)
            }
        }
        assertEquals(2, sips(Mode.ETA, Intensity.INTENSE, doubled = true))
    }
}
