// The rules of "Un solo telefono": one device, handed round the table.
package chibeve.lobby.domain.rules

import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.Role
import chibeve.game.domain.model.Round
import chibeve.game.domain.model.RoundPhase
import chibeve.game.domain.model.RoundView
import chibeve.game.domain.model.Mode
import chibeve.lobby.domain.model.Lobby
import java.util.UUID

// Seat order must not depend on the randomly assigned private role.
internal fun Lobby.nextSeat(round: Round): UUID =
    players
        .first { member ->
            when (val personal = round.view(member.id)) {
                is Panel -> personal.input != null || personal.options.isNotEmpty()
                is RoundView ->
                    when (personal.phase) {
                        RoundPhase.TALK -> !personal.hasTalked
                        RoundPhase.VOTE -> !personal.hasVoted
                        // the impostor, found out, has just guessed aloud: another one judges
                        RoundPhase.GUESS -> personal.role != Role.IMPOSTOR
                        RoundPhase.RESULT -> false
                    }
            }
        }.id

/** the card is face down until whoever holds the phone says who they are (Bomba is played face up) */
internal val Lobby.covered get() = shared && settings.mode != Mode.BOMBA && !revealed
