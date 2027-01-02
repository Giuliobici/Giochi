package chibeve.lobby.application

import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyNotFound

/** A member's view of the lobby; reading it is also what keeps them "online" and the lobby alive. */
internal class ReadLobby(
    private val snapshots: Snapshots,
) {
    fun execute(
        code: String,
        session: String,
        guest: String,
    ): LobbyOutcome =
        with(snapshots) {
            inLobby {
                val id = lobbies.lock(code) ?: throw LobbyNotFound("Lobby non trovata o scaduta.")
                val actor = identities.actor(id, session, guest) ?: throw LobbyForbidden("Non fai parte di questa lobby.")
                lobbies.touch(actor.playerId)
                lobbies.renew(id)
                view(id, actor, state = repair(id))
            }
        }
}
