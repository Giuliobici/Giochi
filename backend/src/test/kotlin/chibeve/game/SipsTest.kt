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
            assertEquals(costs.sorted().distinct(), costs)
        }
    }
}
