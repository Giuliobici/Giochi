package chibeve.game.domain.model

import java.util.UUID

internal interface PartyMode {
    val id: Mode
    val hostLeads: Boolean get() = false

    fun start(round: Party): Party = round

    fun panel(
        round: Party,
        player: UUID,
    ): Panel

    fun play(
        round: Party,
        player: UUID,
        value: String,
    ): Party

    fun timeout(round: Party): Party = round.skipped()
}
