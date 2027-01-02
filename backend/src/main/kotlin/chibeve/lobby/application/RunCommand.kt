package chibeve.lobby.application

import chibeve.lobby.domain.error.LobbyConflict
import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyChange
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.lobby.domain.model.LocalSeat
import chibeve.lobby.domain.model.NewMember
import chibeve.lobby.domain.port.LobbyTransaction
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
                    is Action.Begin -> {
                        seat(id, lobby, actor.playerId, lobby.checkTable(actor.playerId, action.seats))
                        lobbies.apply(id, lobbies.load(id).decide(actor.playerId, LobbyCommand.Configure(action.settings)))
                        start(id, actor.playerId)
                    }
                    Action.Next -> {
                        if (!lobby.shared) throw LobbyConflict("Ognuno deve prima dirsi pronto.")
                        val again = lobby.decide(actor.playerId, LobbyCommand.Again)
                        games.delete(id)
                        lobbies.apply(id, again)
                        // too few left: the lobby waits for more names
                        if (lobby.players.size >= Lobby.MIN_PLAYERS) start(id, actor.playerId)
                    }
                    is Action.Room -> {
                        val change = lobby.decide(actor.playerId, action.command)
                        when (change) {
                            LobbyChange.Start -> games.create(id, games.deal(lobby))
                            is LobbyChange.Again -> games.delete(id)
                            is LobbyChange.Skip ->
                                if (change.passed) {
                                    finish(id, (state.round ?: throw LobbyConflict("Manche non trovata.")).skipped())
                                }
                            else -> Unit
                        }
                        lobbies.apply(id, change)
                        if (change == LobbyChange.Close) return@inLobby LobbyOutcome(null, left = true)
                        if (change is LobbyChange.Remove || change is LobbyChange.TakeOver) repair(id)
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

    private fun LobbyTransaction.start(
        id: UUID,
        host: UUID,
    ) {
        val lobby = lobbies.load(id)
        val change = lobby.decide(host, LobbyCommand.Start)
        games.create(id, games.deal(lobby))
        lobbies.apply(id, change)
    }

    /** brings the rows to the names of a table that has been checked */
    private fun LobbyTransaction.seat(
        id: UUID,
        lobby: Lobby,
        host: UUID,
        wanted: List<LocalSeat>,
    ) {
        val heir = wanted.first().id.takeIf { wanted.none { seat -> seat.id == host } }
        if (heir != null) lobbies.apply(id, LobbyChange.TakeOver(host, heir))
        val seats = wanted.map { if (heir != null && it.id == heir) it.copy(id = host) else it }
        val kept = seats.mapNotNull { it.id }.toSet()
        for (player in lobby.players) {
            if (player.id !in kept && player.id != heir) lobbies.apply(id, LobbyChange.Remove(player.id, host))
        }
        val order =
            seats.map { seat ->
                seat.id?.also { lobbies.apply(id, LobbyChange.Rename(it, seat.name)) }
                    ?: UUID.randomUUID().also {
                        lobbies.join(id, NewMember(it, seat.name, false, null, secrets.hash(secrets.secret()), secrets.secret(), local = true))
                    }
            }
        lobbies.apply(id, LobbyChange.Seats(order))
    }
}
