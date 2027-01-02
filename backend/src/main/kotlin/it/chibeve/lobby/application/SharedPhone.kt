package it.chibeve.lobby.application

import it.chibeve.game.domain.Panel
import it.chibeve.game.domain.Role
import it.chibeve.game.domain.Round
import it.chibeve.game.domain.RoundPhase
import it.chibeve.game.domain.RoundView
import it.chibeve.lobby.domain.Lobby
import it.chibeve.lobby.domain.Mode
import java.util.UUID

// Seat order must not depend on the randomly assigned private role.
internal fun Lobby.nextSeat(round: Round): UUID =
    players
        .first { member ->
            when (val personal = round.view(member.id)) {
                is Panel -> personal.input != null || personal.options.isNotEmpty()
                is RoundView ->
                    when (personal.phase) {
                        RoundPhase.CLUES -> personal.turnPlayerId == member.id
                        RoundPhase.VOTE -> !personal.hasVoted
                        RoundPhase.GUESS -> personal.role == Role.IMPOSTOR
                        RoundPhase.RESULT -> false
                    }
            }
        }.id

internal val Lobby.covered get() = shared && settings.mode != Mode.BOMBA && !revealed
