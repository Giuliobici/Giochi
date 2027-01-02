package chibeve.lobby.web.dto

import chibeve.lobby.domain.model.LobbyView
import chibeve.lobby.domain.model.Player
import kotlinx.serialization.Serializable

/** a member as the reader sees them; `csrfToken` only on the reader's own row */
@Serializable
internal class PlayerView(
    val id: String,
    val name: String,
    val ready: Boolean,
    val alcohol: Boolean,
    val online: Boolean,
    val points: Int,
    val host: Boolean,
    val self: Boolean,
    /** where their photo is, for who is at this table */
    val photo: String? = null,
    val csrfToken: String? = null,
) {
    companion object {
        fun of(
            player: Player,
            view: LobbyView,
        ): PlayerView {
            val self = player.id == view.actor.playerId
            return PlayerView(
                id = player.id.toString(),
                name = player.name,
                // the host is ready by starting
                ready = player.ready || player.id == view.lobby.hostId,
                alcohol = player.alcohol,
                online = player.online,
                points = player.points,
                host = player.id == view.lobby.hostId,
                self = self,
                photo = player.photo?.takeUnless { view.lobby.shared }?.let { "/api/v1/lobbies/${view.lobby.code}/photos/$it" },
                csrfToken = view.actor.csrf.takeIf { self },
            )
        }
    }
}
