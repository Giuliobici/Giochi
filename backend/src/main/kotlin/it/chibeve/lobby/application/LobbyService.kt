package it.chibeve.lobby.application

import it.chibeve.game.domain.GameCommand
import it.chibeve.game.domain.Party
import it.chibeve.game.domain.Projection
import it.chibeve.game.domain.Round
import it.chibeve.lobby.domain.Lobby
import it.chibeve.lobby.domain.LobbyChange
import it.chibeve.lobby.domain.LobbyCommand
import it.chibeve.lobby.domain.LobbyStatus
import it.chibeve.shared.domain.Failure
import it.chibeve.shared.domain.RuleViolation
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

internal data class LobbyView(
    val lobby: Lobby,
    val actor: Actor,
    val game: Projection?,
    val passTo: UUID? = null,
)

internal data class LobbyResult(
    val status: Int,
    val view: LobbyView? = null,
    val error: String? = null,
    val left: Boolean = false,
    val guestToken: String? = null,
    val deadline: Long? = null,
)

internal sealed interface Action {
    data object Reveal : Action

    data class Seat(
        val name: String,
        val alcohol: Boolean,
    ) : Action

    data class Room(
        val command: LobbyCommand,
    ) : Action

    data class Game(
        val command: GameCommand,
    ) : Action
}

private val random = SecureRandom()
private val base64 = Base64.getUrlEncoder().withoutPadding()
private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

private fun secret() = base64.encodeToString(ByteArray(32).also(random::nextBytes))

internal fun tokenHash(value: String) = base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

private fun sameSecret(
    a: String,
    b: String,
) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

internal fun failure(
    status: Int,
    message: String,
) = LobbyResult(status, error = message)

internal fun failure(rule: RuleViolation) =
    failure(
        when (rule.failure) {
            Failure.INVALID -> 400
            Failure.FORBIDDEN -> 403
            Failure.NOT_FOUND -> 404
            Failure.CONFLICT -> 409
        },
        rule.message.orEmpty(),
    )

internal class LobbyService(
    private val unit: LobbyUnitOfWork,
) {
    private class State(
        val lobby: Lobby,
        val round: Round?,
    )

    private fun LobbyTransaction.view(
        id: UUID,
        actor: Actor,
        status: Int = 200,
        guest: String? = null,
        state: State = State(lobbies.load(id), games.load(id)),
    ): LobbyResult {
        val lobby = state.lobby
        val round = state.round
        val deadline = (round as? Party)?.takeUnless { it.finished }?.deadline
        if (lobby.shared && round != null && !round.finished) {
            val seat = lobby.nextSeat(round)
            val privateView =
                if (lobby.covered) {
                    LobbyView(
                        lobby,
                        actor,
                        null,
                        seat,
                    )
                } else {
                    LobbyView(lobby, actor.copy(playerId = seat), round.view(seat))
                }
            return LobbyResult(status, privateView, deadline = deadline)
        }
        return LobbyResult(status, LobbyView(lobby, actor, round?.view(actor.playerId)), guestToken = guest, deadline = deadline)
    }

    private fun LobbyTransaction.repair(id: UUID): State {
        var lobby = lobbies.load(id)
        lobby.hostReplacement()?.let {
            lobbies.replaceHost(id, it)
            lobby = lobbies.load(id)
        }
        val round = if (lobby.status == LobbyStatus.WAITING) null else games.load(id)
        if (round == null || round.finished) return State(lobby, round)
        val samePlayers = lobby.players.map { it.id }.toSet() == round.players.toSet()
        val next = if (samePlayers) round.tick(System.currentTimeMillis()) else round.skipped()
        if (next == round) return State(lobby, round)
        finish(id, next)
        lobbies.changed(id)
        return State(lobbies.load(id), next)
    }

    private fun LobbyTransaction.finish(
        id: UUID,
        round: Round,
    ) {
        games.save(id, round)
        if (round.finished) lobbies.completeRound(id, round.losers())
    }

    fun create(
        session: String,
        csrf: String,
    ): LobbyResult =
        unit.transaction {
            val account = identities.account(session, lock = true) ?: return@transaction failure(401, "Devi accedere per creare una lobby.")
            if (!sameSecret(account.csrf, csrf)) return@transaction failure(403, "Sessione non valida.")
            val id = UUID.randomUUID()
            val host = UUID.randomUUID()
            repeat(8) {
                val code = (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
                if (lobbies.create(id, code, host, account.accountId)) return@transaction view(id, Actor(host, account.csrf), 201)
            }
            failure(503, "Non è stato possibile generare il codice. Riprova.")
        }

    fun join(
        code: String,
        name: String,
        alcohol: Boolean,
        session: String,
        guest: String = "",
    ): LobbyResult {
        val cleaned =
            try {
                Lobby.playerName(name)
            } catch (rule: RuleViolation) {
                return failure(rule)
            }
        return unit.transaction {
            val id = lobbies.lock(code) ?: return@transaction failure(404, "Lobby non trovata o scaduta.")
            val current = identities.actor(id, session, guest)
            if (current != null) {
                lobbies.touch(current.playerId)
                return@transaction view(id, current, state = repair(id))
            }
            try {
                lobbies.load(id).requireOpenForJoin()
            } catch (rule: RuleViolation) {
                return@transaction failure(rule)
            }
            val account = identities.account(session)
            val token = if (account == null) secret() else null
            val csrf = account?.csrf ?: secret()
            val player =
                NewMember(
                    UUID.randomUUID(),
                    cleaned,
                    alcohol,
                    account?.accountId,
                    token?.let(::tokenHash),
                    csrf.takeIf {
                        account ==
                            null
                    },
                )
            lobbies.join(id, player)
            lobbies.changed(id)
            view(id, Actor(player.id, csrf), 201, token, repair(id))
        }
    }

    fun read(
        code: String,
        session: String,
        guest: String,
    ): LobbyResult =
        unit.transaction {
            val id = lobbies.lock(code) ?: return@transaction failure(404, "Lobby non trovata o scaduta.")
            val actor = identities.actor(id, session, guest) ?: return@transaction failure(403, "Non fai parte di questa lobby.")
            lobbies.touch(actor.playerId)
            lobbies.renew(id)
            view(id, actor, state = repair(id))
        }

    fun execute(
        action: Action,
        code: String,
        session: String,
        guest: String,
        csrf: String,
        commandId: UUID,
        expectedVersion: Long? = null,
    ): LobbyResult =
        unit.transaction {
            val id = lobbies.lock(code) ?: return@transaction failure(404, "Lobby non trovata o scaduta.")
            val actor = identities.actor(id, session, guest) ?: return@transaction failure(403, "Non fai parte di questa lobby.")
            if (!sameSecret(actor.csrf, csrf)) return@transaction failure(403, "Token di sicurezza non valido.")
            val state = repair(id)
            val lobby = state.lobby
            if (lobbies.receiptExists(id, actor.playerId, commandId)) return@transaction view(id, actor)
            try {
                if (lobby.shared && actor.playerId != lobby.hostId) return@transaction failure(403, "Telefono non autorizzato.")
                if (lobby.shared && lobby.status == LobbyStatus.PLAYING && lobby.version != expectedVersion) {
                    return@transaction failure(409, "Il telefono è già passato al turno successivo.")
                }
                when (action) {
                    Action.Reveal -> {
                        lobby.requirePlaying(actor.playerId)
                        if (!lobby.covered) return@transaction failure(409, "Carta già scoperta.")
                        lobbies.apply(id, LobbyChange.Reveal)
                    }
                    is Action.Seat -> {
                        if (lobby.hostId != actor.playerId || lobby.status != LobbyStatus.WAITING ||
                            (!lobby.shared && lobby.players.size > 1)
                        ) {
                            return@transaction failure(403, "Aggiungi i partecipanti prima di condividere il codice.")
                        }
                        val name = Lobby.playerName(action.name)
                        if (lobby.players.size >= Lobby.MAX_PLAYERS || lobby.players.any { it.name.equals(name, true) }) {
                            return@transaction failure(409, "Nome già usato o lobby piena.")
                        }
                        lobbies.join(
                            id,
                            NewMember(UUID.randomUUID(), name, action.alcohol, null, tokenHash(secret()), secret(), local = true),
                        )
                    }
                    is Action.Room -> {
                        val change = lobby.decide(actor.playerId, action.command)
                        when (change) {
                            LobbyChange.Start -> games.create(id, games.deal(lobby))
                            LobbyChange.Again -> games.delete(id)
                            else -> Unit
                        }
                        lobbies.apply(id, change)
                        if (change == LobbyChange.Close) return@transaction LobbyResult(200, left = true)
                        if (change is LobbyChange.Remove) repair(id)
                        if (action.command == LobbyCommand.Leave) {
                            lobbies.changed(id)
                            return@transaction LobbyResult(200, left = true)
                        }
                    }
                    is Action.Game -> {
                        lobby.requirePlaying(actor.playerId)
                        val round = state.round ?: return@transaction failure(409, "Manche non trovata.")
                        if (lobby.covered && action.command != GameCommand.Skip) return@transaction failure(409, "Prima passa il telefono.")
                        val active = if (lobby.shared) lobby.nextSeat(round) else actor.playerId
                        finish(id, round.act(active, action.command))
                    }
                }
            } catch (rule: RuleViolation) {
                return@transaction failure(rule)
            }
            lobbies.changed(id)
            lobbies.recordReceipt(id, actor.playerId, commandId)
            view(id, actor)
        }

    fun cleanupExpired() = unit.transaction { lobbies.cleanup() }
}
