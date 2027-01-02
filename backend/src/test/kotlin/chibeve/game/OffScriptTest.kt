package chibeve.game

import chibeve.game.domain.model.Party
import chibeve.game.infrastructure.DeckFile.decks
import chibeve.game.domain.model.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OffScriptTest {
    @Test fun choiceBelongsToLead() {
        for (card in decks.getValue(Mode.COPIONE)) {
            val r = Party(Mode.COPIONE, ids, card)
            assertTrue(r.view(ids[1]).options.isEmpty())
            val dare = r.play(0, "dare")
            assertEquals(card[1], dare.view(ids[0]).prompt)
            assertEquals(listOf(ids[0]), dare.play(0, "point").losers())
        }
    }
}
