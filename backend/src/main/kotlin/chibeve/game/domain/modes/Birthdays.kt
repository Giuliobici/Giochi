package chibeve.game.domain.modes

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Party
import chibeve.game.domain.rules.valid
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

internal object Birthdays : Numbers(Mode.ETA) {
    override fun start(round: Party) = onDate(round, LocalDate.now(ZoneId.of("Europe/Rome")))

    fun onDate(
        round: Party,
        today: LocalDate,
    ): Party {
        val (name, iso, source) = round.card
        val birth = LocalDate.parse(iso)
        val years = Period.between(birth, today).years
        val date = birth.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        return round.copy(card = listOf("Quanti anni ha $name?", years.toString(), "anni", "https://www.wikidata.org/wiki/$source", date))
    }

    override fun panel(
        round: Party,
        player: UUID,
    ): Panel {
        val base = super.panel(round, player)
        return if (round.stage == "done") base.copy(hint = base.hint + " · " + round.card.last()) else base
    }

    override fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party {
        valid(value.toIntOrNull() in 0..120, "Inserisci gli anni compiuti, da 0 a 120, senza decimali.")
        return super.play(round, player, value)
    }
}
