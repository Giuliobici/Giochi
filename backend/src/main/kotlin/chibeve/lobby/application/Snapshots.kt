package chibeve.lobby.application

import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Round
import chibeve.lobby.domain.model.Actor
import chibeve.lobby.domain.model.Lobby
import chibeve.lobby.domain.model.LobbyStatus
import chibeve.lobby.domain.model.LobbyView
import chibeve.lobby.domain.port.LobbyTransaction
import chibeve.lobby.domain.port.LobbyUnitOfWork
import chibeve.lobby.domain.rules.covered
import chibeve.lobby.domain.rules.nextSeat
import chibeve.shared.domain.Clock
import chibeve.shared.domain.DomainError
import java.util.UUID

/**
 * What every use case on a lobby shares: bringing the lobby up to date before
 * anybody looks at it (`repair`: a host who went away, a round whose time ran
 * out), ending a round, and the view one player is given.
 */
internal class Snapshots(
    private val unit: LobbyUnitOfWork,
    private val clock: Clock,
) {
    class State(
        val lobby: Lobby,
        val round: Round?,
    )

    /**
     * A transaction in which a refusal still COMMITS what was done before it
     * (the repairs, a presence touched), and is thrown once it has.
     */
    fun <T> inLobby(block: LobbyTransaction.() -> T): T {
        val result: Any? =
            unit.transaction {
                try {
                    block()
                } catch (refusal: DomainError) {
                    Refused(refusal)
                }
            }
        if (result is Refused) throw result.error
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private class Refused(
        val error: DomainError,
    )

    fun LobbyTransaction.view(
        id: UUID,
        actor: Actor,
        guest: String? = null,
        state: State = State(lobbies.load(id), games.load(id)),
    ): LobbyOutcome {
        val lobby = state.lobby
        val round = state.round
        val deadline = (round as? Party)?.takeUnless { it.finished }?.deadline
        if (lobby.shared && round != null && !round.finished) {
            val seat = lobby.nextSeat(round)
            val privateView =
                if (lobby.covered) {
                    LobbyView(lobby, actor, null, seat)
                } else {
                    LobbyView(lobby, actor.copy(playerId = seat), round.view(seat))
                }
            return LobbyOutcome(privateView, deadline = deadline)
        }
        return LobbyOutcome(LobbyView(lobby, actor, round?.view(actor.playerId)), guestToken = guest, deadline = deadline)
    }

    fun LobbyTransaction.repair(id: UUID): State {
        var lobby = lobbies.load(id)
        lobby.hostReplacement()?.let {
            lobbies.replaceHost(id, it)
            lobby = lobbies.load(id)
        }
        val round = if (lobby.status == LobbyStatus.WAITING) null else games.load(id)
        if (round == null || round.finished) return State(lobby, round)
        val samePlayers = lobby.players.map { it.id }.toSet() == round.players.toSet()
        val next = if (samePlayers) round.tick(clock.now().toEpochMilli()) else round.skipped()
        if (next == round) return State(lobby, round)
        finish(id, next)
        lobbies.changed(id)
        return State(lobbies.load(id), next)
    }

    fun LobbyTransaction.finish(
        id: UUID,
        round: Round,
    ) {
        games.save(id, round)
        if (round.finished) lobbies.completeRound(id, round.losers())
    }
}
