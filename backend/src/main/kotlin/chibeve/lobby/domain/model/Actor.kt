package chibeve.lobby.domain.model

import java.util.UUID

/** who is acting in a lobby: the player (never the account), and the CSRF token their commands must carry */
internal data class Actor(
    val playerId: UUID,
    val csrf: String,
)
