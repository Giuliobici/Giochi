package chibeve.lobby.web.dto

import chibeve.lobby.domain.model.LobbyView
import kotlinx.serialization.Serializable

/** how near the table is to dropping the round; whose votes they are is nobody's business */
@Serializable
internal class SkipView(
    val votes: Int,
    val needed: Int,
    val mine: Boolean,
) {
    companion object {
        fun of(view: LobbyView) = SkipView(view.lobby.skips.size, view.lobby.skipsNeeded, view.actor.playerId in view.lobby.skips)
    }
}
