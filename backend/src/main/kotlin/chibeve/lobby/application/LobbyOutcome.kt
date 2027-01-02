package chibeve.lobby.application

import chibeve.lobby.domain.model.LobbyView

/**
 * What a use case on a lobby comes to, when it is not refused: the caller's
 * view (none once they have `left`), whether they were just seated
 * (`created`), the cookie a new guest is to be given, and when the round
 * will move by itself (a deadline the socket wakes up for).
 */
internal data class LobbyOutcome(
    val view: LobbyView?,
    val created: Boolean = false,
    val left: Boolean = false,
    val guestToken: String? = null,
    val deadline: Long? = null,
)
