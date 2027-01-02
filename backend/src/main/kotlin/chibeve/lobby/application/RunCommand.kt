package chibeve.lobby.application

import chibeve.lobby.domain.error.LobbyConflict
import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.lobby.domain.model.NewMember
import chibeve.lobby.domain.port.Secrets
import chibeve.lobby.domain.rules.covered
import chibeve.lobby.domain.rules.nextSeat
import java.util.UUID

/**
 * Every command a member sends, once: a command id already receipted is
 * answered with the lobby as it is now and NOT applied again, so a retry
 * after a dropped connection never plays a move twice.
 */
internal class RunCommand(
    private val snapshots: Snapshots,
    private val secrets: Secrets,
) {
    fun execute(
        action: Action,
        code: String,
        session: String,
        guest: String,
        csrf: String,
        commandId: UUID,
        expectedVersion: Long? = null,
    ): LobbyOutcome =
        with(snapshots) {
            inLobby {
                val id = lobbies.lock(code) ?: throw LobbyNotFound("Lobby non trovata o scaduta.")
                val actor = identities.actor(id, session, guest) ?: throw LobbyForbidden("Non fai parte di questa lobby.")
                if (!secrets.same(actor.csrf, csrf)) throw LobbyForbidden("Token di sicurezza non valido.")
                val state = repair(id)
                val lobby = state.lobby
                if (lobbies.receiptExists(id, actor.playerId, commandId)) return@inLobby view(id, actor)
                if (lobby.shared && actor.playerId != lobby.hostId) throw LobbyForbidden("Telefono non autorizzato.")
                if (lobby.shared && lobby.status == LobbyStatus.PLAYING && lobby.version != expectedVersion) {
                    throw LobbyConflict("Il telefono è già passato al turno successivo.")
                }
                when (action) {
                    Action.Reveal -> {
                        lobby.requirePlaying(actor.playerId)
                        if (!lobby.covered) throw LobbyConflict("Carta già scoperta.")
                        lobbies.apply(id, LobbyChange.Reveal)
                    }
                    is Action.Seat -> {
                        if (lobby.hostId != actor.playerId || lobby.status != LobbyStatus.WAITING ||
                            (!lobby.shared && lobby.players.size > 1)
                        ) {
                            throw LobbyForbidden("Aggiungi i partecipanti prima di condividere il codice.")
                        }
                        val name = Lobby.playerName(action.name)
                        if (lobby.players.size >= Lobby.MAX_PLAYERS || lobby.players.any { it.name.equals(name, true) }) {
                            throw LobbyConflict("Nome già usato o lobby piena.")
                        }
                        lobbies.join(
                            id,
                            NewMember(UUID.randomUUID(), name, action.alcohol, null, secrets.hash(secrets.secret()), secrets.secret(), local = true),
                        )
                    }
                    is Action.Room -> {
                        val change = lobby.decide(actor.playerId, action.command)
                        when (change) {
                            LobbyChange.Start -> games.create(id, games.deal(lobby))
                            LobbyChange.Again -> games.delete(id)
                            is LobbyChange.Skip ->
                                if (change.passed) {
                                    finish(id, (state.round ?: throw LobbyConflict("Manche non trovata.")).skipped())
                                }
                            else -> Unit
                        }
                        lobbies.apply(id, change)
                        if (change == LobbyChange.Close) return@inLobby LobbyOutcome(null, left = true)
                        if (change is LobbyChange.Remove) repair(id)
                        if (action.command == LobbyCommand.Leave) {
                            lobbies.changed(id)
                            return@inLobby LobbyOutcome(null, left = true)
                        }
                    }
                    is Action.Game -> {
                        lobby.requirePlaying(actor.playerId)
                        val round = state.round ?: throw LobbyConflict("Manche non trovata.")
                        if (lobby.covered) throw LobbyConflict("Prima passa il telefono.")
                        val active = if (lobby.shared) lobby.nextSeat(round) else actor.playerId
                        finish(id, round.act(active, action.command))
                    }
                }
                lobbies.changed(id)
                lobbies.recordReceipt(id, actor.playerId, commandId)
                view(id, actor)
            }
        }
}
