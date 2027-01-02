package it.chibeve

import it.chibeve.game.domain.Birthdays
import it.chibeve.game.domain.Party
import it.chibeve.game.infrastructure.decks
import it.chibeve.lobby.domain.Mode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class BirthdaysTest {
    @Test fun birthdaysArePrivateAndComputedAtDealTime() {
        val people = decks.getValue(Mode.ETA)
        assertTrue(people.size >= 500)
        assertEquals(people.size, people.distinctBy { it[2] }.size)
        people.forEach { row ->
            val dob = LocalDate.parse(row[1])
            val r = Party(Mode.ETA, ids, row)
            val birthday = dob.plusYears(40)
            val before = Birthdays.onDate(r, birthday.minusDays(1))
            assertEquals("39", before.card[1])
            val today = Birthdays.onDate(r, birthday)
            assertFalse(today.view(ids.first()).toString().contains(today.card.last()))
            assertEquals("40", today.card[1])
        }
    }
}
