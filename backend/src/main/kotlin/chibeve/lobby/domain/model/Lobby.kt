package chibeve.lobby.domain.model

import chibeve.game.domain.model.Mode
import chibeve.game.domain.rules.modules
import chibeve.lobby.domain.error.LobbyConflict
import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyInvalid
import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.domain.rules.checkedPhoto
import java.util.UUID

// Aggregate root. Players are in the order they sit; until the host arranges them, oldest first.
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
    val skips: Set<UUID> = emptySet(),
) {
    /**
     * How many it takes to drop a round: more than half of who is there. Who
     * is offline does not count, or a few dead phones would trap the others.
     */
    val skipsNeeded get() = players.count { it.online } / 2 + 1

    fun requireOpenForJoin() {
        if (shared) throw LobbyConflict("Questa lobby usa un solo telefono.")
        waiting()
        if (players.size >= MAX_PLAYERS) throw LobbyConflict("La lobby è al completo.")
    }

    private fun waiting() {
        if (status != LobbyStatus.WAITING) throw LobbyConflict("La partita è già iniziata.")
    }

    private fun hostWaiting(
        actor: UUID,
        message: String,
    ) {
        if (actor != hostId || status != LobbyStatus.WAITING) throw LobbyForbidden( message)
    }

    fun requireMember(actor: UUID) {
        if (players.none { it.id == actor }) throw LobbyForbidden("Non fai parte di questa lobby.")
    }

    fun requirePlaying(actor: UUID) {
        requireMember(actor)
        if (status != LobbyStatus.PLAYING) throw LobbyConflict("Non c'è una manche in corso.")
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

                fun reject(message: String): Nothing = throw LobbyInvalid( message)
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
                LobbyChange.Configure(command.settings.opening())
            }
            is LobbyCommand.Transfer -> {
                if (shared) throw LobbyConflict("Il telefono è condiviso.")
                hostWaiting(actor, "Solo l'host può trasferire il ruolo.")
                if (players.none { it.id == command.target }) throw LobbyNotFound("Giocatore non trovato.")
                LobbyChange.Transfer(command.target)
            }
            is LobbyCommand.Remove -> {
                if (actor != hostId) throw LobbyForbidden("Solo l'host può togliere qualcuno dal tavolo.")
                if (players.none { it.id == command.target }) throw LobbyConflict("Questo giocatore non è più al tavolo.")
                when {
                    command.target != actor -> LobbyChange.Remove(command.target, hostId)
                    !shared -> throw LobbyConflict("Per uscire tu, lascia la stanza.")
                    else -> {
                        val heir = players.firstOrNull { it.id != actor } ?: throw LobbyConflict("Sei l'ultimo al tavolo.")
                        LobbyChange.TakeOver(actor, heir.id)
                    }
                }
            }
            is LobbyCommand.Seats -> {
                hostWaiting(actor, "Solo l'host può spostare i posti.")
                if (command.order.size != players.size || command.order.toSet() != players.map { it.id }.toSet()) {
                    throw LobbyConflict("Nel frattempo è cambiato chi è al tavolo. Riprova.")
                }
                LobbyChange.Seats(command.order)
            }
            LobbyCommand.Skip -> {
                requirePlaying(actor)
                val votes = if (actor in skips) skips - actor else skips + actor
                val present = players.filter { it.online || it.id == actor }.map { it.id }
                // one phone is one finger: the table has agreed aloud
                LobbyChange.Skip(votes, passed = shared || votes.count { it in present } >= skipsNeeded)
            }
            is LobbyCommand.Photo -> {
                // there the photos stay on the phone, with the names
                if (shared) throw LobbyConflict("Con un solo telefono le foto restano sul telefono.")
                LobbyChange.Photo(actor, command.image?.let(::checkedPhoto))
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
                if (actor != hostId) throw LobbyForbidden("Solo l'host può avviare la partita.")
                waiting()
                if (players.size < MIN_PLAYERS) throw LobbyConflict("Servono almeno 3 giocatori per iniziare.")
                val offline = players.filterNot { it.online }
                if (offline.isNotEmpty()) {
                    throw LobbyConflict(
                        "In attesa di riconnessione per " + offline.joinToString { it.name },
                    )
                }
                // the host is ready by starting
                val waiting = players.filterNot { it.ready || it.id == hostId }
                if (waiting.isNotEmpty()) throw LobbyConflict("Manca la conferma di " + waiting.joinToString { it.name })
                if (settings.mode != Mode.IMPOSTORE &&
                    settings.mode !in modules
                ) {
                    throw LobbyConflict("Questa modalità non è ancora giocabile.")
                }
                LobbyChange.Start
            }
            LobbyCommand.Again -> {
                if (actor != hostId || status != LobbyStatus.FINISHED) {
                    throw LobbyForbidden("Solo l'host può preparare una nuova manche.")
                }
                LobbyChange.Again(settings.next())
            }
        }
    }

    /**
     * What it takes to have exactly these names round one phone, in this order.
     * The host's own row is one of them like any other: it takes the first name
     * nobody had yet, unless it is claimed.
     */
    fun checkTable(
        actor: UUID,
        seats: List<LocalSeat>,
    ): List<LocalSeat> {
        hostWaiting(actor, "Solo l'host può cambiare i giocatori.")
        if (!shared && players.size > 1) throw LobbyConflict("Qualcuno è già entrato dal suo telefono.")
        if (seats.size !in MIN_PLAYERS..MAX_PLAYERS) throw LobbyInvalid("Si gioca da $MIN_PLAYERS a $MAX_PLAYERS persone.")
        val known = players.map { it.id }
        val claimed = mutableSetOf<UUID>()
        // somebody who is not at this table any more is simply a new name
        val cleaned = seats.map { LocalSeat(it.id?.takeIf { id -> id in known && claimed.add(id) }, playerName(it.name)) }
        if (cleaned.distinctBy { it.name.lowercase() }.size != cleaned.size) throw LobbyInvalid("Due giocatori hanno lo stesso nome.")
        if (actor in claimed) return cleaned
        val first = cleaned.indexOfFirst { it.id == null }
        return if (first < 0) cleaned else cleaned.mapIndexed { i, seat -> if (i == first) seat.copy(id = actor) else seat }
    }

    companion object {
        const val MIN_PLAYERS = 3
        const val MAX_PLAYERS = 10

        fun playerName(name: String): String {
            val cleaned = name.trim()
            if (cleaned.length !in 2..20 || cleaned.any { it.isISOControl() }) {
                throw LobbyInvalid("Inserisci un nome da 2 a 20 caratteri.")
            }
            return cleaned
        }
    }
}
