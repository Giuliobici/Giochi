package chibeve.lobby.application

import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyNotFound
import java.util.UUID

/** The photo of somebody at the table, for who is at the same table and nobody else. */
internal class ReadPhoto(
    private val snapshots: Snapshots,
) {
    fun execute(
        code: String,
        session: String,
        guest: String,
        photo: UUID,
    ): ByteArray =
        with(snapshots) {
            inLobby {
                val id = lobbies.lock(code) ?: throw LobbyNotFound("Lobby non trovata o scaduta.")
                identities.actor(id, session, guest) ?: throw LobbyForbidden("Non fai parte di questa lobby.")
                lobbies.photo(id, photo) ?: throw LobbyNotFound("Foto non trovata.")
            }
        }
}
