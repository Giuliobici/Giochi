package chibeve.lobby.application

import chibeve.lobby.domain.error.CodeUnavailable
import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.SignInRequired
import chibeve.lobby.domain.model.Actor
import chibeve.lobby.domain.port.Secrets
import java.util.UUID

/** An account opens a lobby and is its first member and host. */
internal class CreateLobby(
    private val snapshots: Snapshots,
    private val secrets: Secrets,
) {
    fun execute(
        session: String,
        csrf: String,
    ): LobbyOutcome =
        with(snapshots) {
            inLobby {
                val account = identities.account(session, lock = true) ?: throw SignInRequired("Devi accedere per creare una lobby.")
                if (!secrets.same(account.csrf, csrf)) throw LobbyForbidden("Sessione non valida.")
                val id = UUID.randomUUID()
                val host = UUID.randomUUID()
                repeat(8) {
                    if (lobbies.create(id, secrets.code(), host, account.accountId)) {
                        return@inLobby view(id, Actor(host, account.csrf)).copy(created = true)
                    }
                }
                throw CodeUnavailable("Non è stato possibile generare il codice. Riprova.")
            }
        }
}
