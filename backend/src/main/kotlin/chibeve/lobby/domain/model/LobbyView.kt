package chibeve.lobby.domain.model

import chibeve.game.domain.model.Projection
import java.util.UUID

/**
 * What one player is shown of a lobby: the lobby, who they are in it, and the
 * round as THEY may see it. `passTo` is whom a shared phone must be handed to
 * before the card is turned.
 */
internal data class LobbyView(
    val lobby: Lobby,
    val actor: Actor,
    val game: Projection?,
    val passTo: UUID? = null,
)
