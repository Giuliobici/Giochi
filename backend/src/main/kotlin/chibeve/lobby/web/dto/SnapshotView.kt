package chibeve.lobby.web.dto

import chibeve.game.domain.model.Panel
import chibeve.game.domain.model.RoundView
import chibeve.lobby.domain.model.LobbyView
import kotlinx.serialization.Serializable

/**
 * Protocol v1: one player's snapshot of a lobby, the body of every lobby
 * response and the `data` of every socket frame. Only the authorized read
 * model crosses: never an aggregate, never another player's credentials
 * (`csrfToken` is on the reader's own row only). Mirrors
 * frontend's LobbySnapshot field for field; an absent field is left out.
 */
@Serializable
internal class SnapshotView(
    val lobby: LobbyInfoView,
    val players: List<PlayerView>,
    val game: ImpostorView? = null,
    val panel: PanelView? = null,
) {
    companion object {
        fun of(view: LobbyView) =
            SnapshotView(
                LobbyInfoView.of(view),
                view.lobby.players.map { PlayerView.of(it, view) },
                (view.game as? RoundView)?.let(ImpostorView::of),
                (view.game as? Panel)?.let(PanelView::of),
            )
    }
}
