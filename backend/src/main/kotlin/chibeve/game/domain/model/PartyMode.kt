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

    /** who won a round that is over; nobody, in the games one can only lose */
    fun winners(round: Party): List<UUID> = emptyList()

    /** whether a round that is over costs twice */
    fun doubled(round: Party): Boolean = false

    /** whose move it is, when it is one person's. Everybody is shown this: never a secret role */
    fun turn(round: Party): UUID? = null

    fun timeout(round: Party): Party = round.skipped()
}
