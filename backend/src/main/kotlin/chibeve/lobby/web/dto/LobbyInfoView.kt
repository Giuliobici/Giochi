package chibeve.lobby.web.dto

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.Panel
import chibeve.game.domain.rules.modules
import chibeve.game.domain.rules.sips
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.lobby.domain.model.LobbyView
import kotlinx.serialization.Serializable

/** the lobby itself in a snapshot: codes and modes are lower-case names, lists are comma-separated */
@Serializable
internal class LobbyInfoView(
    val code: String,
    val status: String,
    val mode: String,
    val intensity: String,
    val rotation: String,
    val random: Boolean,
    val available: String,
    val version: Long,
    val hostPlayerId: String,
    val roundNumber: Int,
    val shared: Boolean,
    val passTo: String? = null,
    val cardCount: Int,
    val rules: List<String>,
    val sips: Int,
    val skip: SkipView? = null,
) {
    companion object {
        fun of(view: LobbyView): LobbyInfoView {
            val lobby = view.lobby
            return LobbyInfoView(
                code = lobby.code,
                status = lobby.status.name.lowercase(),
                mode = lobby.settings.mode.name.lowercase(),
                intensity = lobby.settings.intensity.name.lowercase(),
                rotation = lobby.settings.rotation.joinToString(",") { it.name.lowercase() },
                random = lobby.settings.random,
                available = (listOf(Mode.IMPOSTORE) + modules.keys).joinToString(",") { it.name.lowercase() },
                version = lobby.version,
                hostPlayerId = lobby.hostId.toString(),
                roundNumber = lobby.roundNumber,
                shared = lobby.shared,
                passTo = view.passTo?.toString(),
                cardCount = lobby.cards.size,
                rules = lobby.rules,
                sips = sips(lobby.settings.mode, lobby.settings.intensity, doubled = (view.game as? Panel)?.doubled == true),
                skip = SkipView.of(view).takeIf { lobby.status == LobbyStatus.PLAYING },
            )
        }
    }
}
