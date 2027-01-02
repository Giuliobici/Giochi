package chibeve.lobby.application

import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.domain.model.Actor
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.NewMember
import chibeve.lobby.domain.port.Secrets
import java.util.UUID

/**
 * Somebody with the code sits down, with an account or without. Who is
 * already a member (their session or their guest cookie says so) is simply
 * given the lobby again: a reload never seats a player twice.
 */
internal class JoinLobby(
    private val snapshots: Snapshots,
    private val secrets: Secrets,
) {
    fun execute(
        code: String,
        name: String,
        alcohol: Boolean,
        session: String,
        guest: String = "",
    ): LobbyOutcome {
        val cleaned = Lobby.playerName(name)
        return with(snapshots) {
            inLobby {
                val id = lobbies.lock(code) ?: throw LobbyNotFound("Lobby non trovata o scaduta.")
                val current = identities.actor(id, session, guest)
                if (current != null) {
                    lobbies.touch(current.playerId)
                    return@inLobby view(id, current, state = repair(id))
                }
                lobbies.load(id).requireOpenForJoin()
                val account = identities.account(session)
                val token = if (account == null) secrets.secret() else null
                val csrf = account?.csrf ?: secrets.secret()
                val player =
                    NewMember(
                        UUID.randomUUID(),
                        cleaned,
                        alcohol,
                        account?.accountId,
                        token?.let(secrets::hash),
                        csrf.takeIf { account == null },
                    )
                lobbies.join(id, player)
                lobbies.changed(id)
                view(id, Actor(player.id, csrf), token, repair(id)).copy(created = true)
            }
        }
    }
}
