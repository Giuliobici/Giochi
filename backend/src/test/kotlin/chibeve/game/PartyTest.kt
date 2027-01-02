package chibeve.game

import chibeve.game.domain.model.GameCommand
import chibeve.game.domain.model.Party
import chibeve.game.infrastructure.DeckFile.decks
import chibeve.game.infrastructure.persistence.encode
import chibeve.game.infrastructure.persistence.restore
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

internal val ids = List(5) { UUID.randomUUID() }

internal fun Party.play(
    index: Int,
    value: String,
) = act(players[index], GameCommand.Play(value, token))

class PartyTest {
    @Test fun privateUntilLastGuess() {
        val r = Party(Mode.STIMA, ids, decks.getValue(Mode.STIMA).first()).play(0, "1")
        assertNull(r.view(ids.last()).source)
        assertEquals(r, restore(r.encode()))
        val end = (1..4).fold(r) { state, i -> state.play(i, "384400") }
        assertEquals(listOf(ids.first()), end.losers())
        assertEquals(ids.drop(1), end.view(ids.first()).winners)
        assertEquals(5, end.view(ids.first()).lines.size)
    }
}
