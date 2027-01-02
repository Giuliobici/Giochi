package chibeve.game

import chibeve.game.domain.model.Party
import chibeve.game.infrastructure.persistence.encode
import chibeve.game.infrastructure.persistence.restore
import chibeve.game.domain.model.Mode
import chibeve.shared.domain.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MusicQuizTest {
    private val round = Party(Mode.MUSICA, ids, listOf("Tema"))
    private val title = "Città di carta!"

    @Test fun secretUntilReveal() {
        assertThrows<DomainError> { round.play(1, title) }
        assertThrows<DomainError> { round.play(0, "...") }
        val guess = round.play(0, title)
        assertNull(guess.view(ids.first()).input)
        assertThrows<DomainError> { guess.play(0, title) }
        val first = guess.play(1, "CITTA DI CARTA").play(2, "Sbagliato")
        assertThrows<DomainError> { first.play(1, title) }
        assertEquals(first, restore(first.encode()))
        for (p in ids) {
            val view = first.view(p).toString()
            assertFalse(title in view || "Sbagliato" in view)
        }
        val end = first.play(3, title).play(4, "altro")
        assertEquals(listOf(ids[2], ids[4]), end.loss)
        assertEquals(title, end.view(ids[2]).lines[ids[0]])
        assertEquals(listOf(ids[2], ids[3], ids[4]), first.tick(Long.MAX_VALUE).loss)
        assertEquals("skip", guess.tick(Long.MAX_VALUE).stage)
        assertEquals("skip", round.tick(Long.MAX_VALUE).stage)
    }
}
