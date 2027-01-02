package it.chibeve.lobby.domain

import it.chibeve.shared.domain.Failure
import it.chibeve.shared.domain.RuleViolation
import java.util.UUID

internal enum class LobbyStatus { WAITING, PLAYING, FINISHED }

internal enum class Mode { COPIONE, ETA, CLASSICO, STIMA, BOMBA, IMPOSTORE, BUGIARDO, STORIA, BLUFF, PROPENSO, MUSICA }

internal enum class Intensity { SOFT, MEDIUM, INTENSE }

internal data class LobbySettings(
    val mode: Mode,
    val intensity: Intensity,
    val rotation: List<Mode> = listOf(mode),
)

internal data class Player(
    val id: UUID,
    val name: String,
    val ready: Boolean,
    val alcohol: Boolean,
    val online: Boolean,
    val points: Int,
)

internal sealed interface LobbyCommand {
    data class Card(
        val text: String,
    ) : LobbyCommand

    data class Ready(
        val value: Boolean,
    ) : LobbyCommand

    data class Alcohol(
        val enabled: Boolean,
    ) : LobbyCommand

    data class Configure(
        val settings: LobbySettings,
    ) : LobbyCommand

    data class Transfer(
        val target: UUID,
    ) : LobbyCommand

    data class RemoveOffline(
        val target: UUID,
    ) : LobbyCommand

    data object Leave : LobbyCommand

    data object Start : LobbyCommand

    data object Again : LobbyCommand
}

// Commands produce explicit changes; persistence applies them under the owning lobby lock.
internal sealed interface LobbyChange {
    data object Reveal : LobbyChange

    data class Card(
        val text: String,
    ) : LobbyChange

    data class Ready(
        val playerId: UUID,
        val value: Boolean,
    ) : LobbyChange

    data class Alcohol(
        val playerId: UUID,
        val enabled: Boolean,
    ) : LobbyChange

    data class Configure(
        val settings: LobbySettings,
    ) : LobbyChange

    data class Transfer(
        val target: UUID,
    ) : LobbyChange

    data class Remove(
        val playerId: UUID,
        val nextHost: UUID?,
    ) : LobbyChange

    data object Close : LobbyChange

    data object Start : LobbyChange

    data object Again : LobbyChange
}

// Aggregate root. Membership order is oldest first (stable on ties).
internal data class Lobby(
    val id: UUID,
    val code: String,
    val hostId: UUID?,
    val status: LobbyStatus,
    val settings: LobbySettings,
    val version: Long,
    val roundNumber: Int,
    val players: List<Player>,
    val cards: List<String> = emptyList(),
    val rules: List<String> = emptyList(),
    val shared: Boolean = false,
    val revealed: Boolean = false,
) {
    fun requireOpenForJoin() {
        if (shared) throw RuleViolation(Failure.CONFLICT, "Questa lobby usa un solo telefono.")
        waiting()
        if (players.size >= MAX_PLAYERS) throw RuleViolation(Failure.CONFLICT, "La lobby è al completo.")
    }

    private fun waiting() {
        if (status != LobbyStatus.WAITING) throw RuleViolation(Failure.CONFLICT, "La partita è già iniziata.")
    }

    private fun hostWaiting(
        actor: UUID,
        message: String,
    ) {
        if (actor != hostId || status != LobbyStatus.WAITING) throw RuleViolation(Failure.FORBIDDEN, message)
    }

    fun requireMember(actor: UUID) {
        if (players.none { it.id == actor }) throw RuleViolation(Failure.FORBIDDEN, "Non fai parte di questa lobby.")
    }

    fun requirePlaying(actor: UUID) {
        requireMember(actor)
        if (status != LobbyStatus.PLAYING) throw RuleViolation(Failure.CONFLICT, "Non c'è una manche in corso.")
    }

    fun hostReplacement(): UUID? {
        if (shared)return null
        val current = players.find { it.id == hostId }
        if (current?.online == true) return null
        return players.firstOrNull { it.online }?.id ?: if (current == null) players.firstOrNull()?.id else null
    }

    fun decide(
        actor: UUID,
        command: LobbyCommand,
    ): LobbyChange {
        requireMember(actor)
        return when (command) {
            is LobbyCommand.Card -> {
                hostWaiting(actor, "Solo l’host può aggiungere carte.")
                val text = command.text.trim()

                fun reject(message: String): Nothing = throw RuleViolation(Failure.INVALID, message)
                if (cards.size >= 30) reject("Hai già aggiunto il massimo di 30 carte.")
                if (text.length !in 3..120 || text.any { it.isISOControl() }) reject("Scrivi la carta su una riga di 3–120 caratteri.")
                if (text in cards) reject("Questa carta è già nel mazzo.")
                val alcohol = Regex("bev|alcol|alcool|sors|shot|birr|vino|vodka|drink|liquor|ubriac", RegexOption.IGNORE_CASE)
                if (alcohol.containsMatchIn(text)) reject("La carta deve essere adatta anche a chi gioca senza alcol.")
                LobbyChange.Card(text)
            }
            is LobbyCommand.Ready -> {
                waiting()
                LobbyChange.Ready(actor, command.value)
            }
            is LobbyCommand.Alcohol -> {
                waiting()
                LobbyChange.Alcohol(actor, command.enabled)
            }
            is LobbyCommand.Configure -> {
                hostWaiting(actor, "Solo l'host può configurare la lobby.")
                LobbyChange.Configure(command.settings)
            }
            is LobbyCommand.Transfer -> {
                if (shared) throw RuleViolation(Failure.CONFLICT, "Il telefono è condiviso.")
                hostWaiting(actor, "Solo l'host può trasferire il ruolo.")
                if (players.none { it.id == command.target }) throw RuleViolation(Failure.NOT_FOUND, "Giocatore non trovato.")
                LobbyChange.Transfer(command.target)
            }
            is LobbyCommand.RemoveOffline -> {
                hostWaiting(actor, "Solo l'host può rimuovere un giocatore offline.")
                val target = players.find { it.id == command.target }
                if (target == null || (target.online && !shared) || target.id == actor) {
                    throw RuleViolation(Failure.CONFLICT, "Il giocatore è online o non è più nella lobby.")
                }
                LobbyChange.Remove(target.id, hostId)
            }
            LobbyCommand.Leave -> {
                val remaining = players.filterNot { it.id == actor }
                if (shared || remaining.isEmpty()) {
                    LobbyChange.Close
                } else {
                    LobbyChange.Remove(
                        actor,
                        if (actor ==
                            hostId
                        ) {
                            (remaining.firstOrNull { it.online } ?: remaining.first()).id
                        } else {
                            hostId
                        },
                    )
                }
            }
            LobbyCommand.Start -> {
                if (actor != hostId) throw RuleViolation(Failure.FORBIDDEN, "Solo l'host può avviare la partita.")
                waiting()
                if (players.size < MIN_PLAYERS) throw RuleViolation(Failure.CONFLICT, "Servono almeno 3 giocatori per iniziare.")
                val offline = players.filterNot { it.online }
                if (offline.isNotEmpty()) {
                    throw RuleViolation(
                        Failure.CONFLICT,
                        "In attesa di riconnessione per " + offline.joinToString { it.name },
                    )
                }
                val waiting = players.filterNot { it.ready }
                if (waiting.isNotEmpty()) throw RuleViolation(Failure.CONFLICT, "Manca la conferma di " + waiting.joinToString { it.name })
                if (settings.mode != Mode.IMPOSTORE &&
                    settings.mode !in it.chibeve.game.domain.modules
                ) {
                    throw RuleViolation(Failure.CONFLICT, "Questa modalità non è ancora giocabile.")
                }
                LobbyChange.Start
            }
            LobbyCommand.Again -> {
                if (actor != hostId || status != LobbyStatus.FINISHED) {
                    throw RuleViolation(Failure.FORBIDDEN, "Solo l'host può preparare una nuova manche.")
                }
                LobbyChange.Again
            }
        }
    }

    companion object {
        const val MIN_PLAYERS = 3
        const val MAX_PLAYERS = 10

        fun playerName(name: String): String {
            val cleaned = name.trim()
            if (cleaned.length !in 2..20 || cleaned.any { it.isISOControl() }) {
                throw RuleViolation(Failure.INVALID, "Inserisci un nome da 2 a 20 caratteri.")
            }
            return cleaned
        }
    }
}
