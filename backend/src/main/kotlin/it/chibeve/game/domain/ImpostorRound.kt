package it.chibeve.game.domain

import it.chibeve.shared.domain.Failure
import it.chibeve.shared.domain.RuleViolation
import java.security.SecureRandom
import java.util.UUID

internal enum class RoundPhase { CLUES, VOTE, GUESS, RESULT }

internal enum class RoundOutcome { IMPOSTOR, GROUP, SKIPPED }

internal enum class Role { IMPOSTOR, CIVILIAN }

internal sealed interface GameCommand {
    data class Clue(
        val word: String,
    ) : GameCommand

    data class Vote(
        val playerId: UUID,
    ) : GameCommand

    data class Guess(
        val word: String,
    ) : GameCommand

    data object Skip : GameCommand
}

internal data class ClueView(
    val playerId: UUID,
    val clue: String,
)

internal data class RoundView(
    val phase: RoundPhase,
    val role: Role,
    val word: String?,
    val turnPlayerId: UUID?,
    val turn: Int?,
    val clues: List<ClueView>,
    val votesCast: Int,
    val hasVoted: Boolean,
    val outcome: RoundOutcome?,
    val impostorId: UUID?,
    val guess: String?,
)

internal data class ImpostorRound(
    val players: List<UUID>,
    val impostor: UUID,
    val word: String,
    val phase: RoundPhase = RoundPhase.CLUES,
    val clues: List<String> = emptyList(),
    val votes: Map<UUID, UUID> = emptyMap(),
    val outcome: RoundOutcome? = null,
    val guess: String? = null,
) {
    val finished get() = phase == RoundPhase.RESULT
    private val currentPlayer get() = players[clues.size % players.size]

    fun act(
        player: UUID,
        command: GameCommand,
    ): ImpostorRound {
        if (player !in players) throw RuleViolation(Failure.FORBIDDEN, "Non partecipi a questa manche.")
        if (finished) throw RuleViolation(Failure.CONFLICT, "La manche è conclusa.")

        fun singleWord(raw: String): String =
            raw.trim().takeIf { Regex("[\\p{L}\\p{M}'’-]{1,30}").matches(it) }
                ?: throw RuleViolation(Failure.INVALID, "Scrivi una sola parola (massimo 30 caratteri).")

        return when (command) {
            is GameCommand.Clue -> {
                if (phase != RoundPhase.CLUES || currentPlayer != player) throw RuleViolation(Failure.CONFLICT, "Non è il tuo turno.")
                val clue = singleWord(command.word)
                if (player != impostor &&
                    clue.equals(word, ignoreCase = true)
                ) {
                    throw RuleViolation(Failure.INVALID, "Non rivelare la parola segreta.")
                }
                val next = clues + clue
                copy(clues = next, phase = if (next.size == players.size * 2) RoundPhase.VOTE else RoundPhase.CLUES)
            }
            is GameCommand.Vote -> {
                if (phase != RoundPhase.VOTE || player in votes) throw RuleViolation(Failure.CONFLICT, "Non puoi votare in questa fase.")
                val target = command.playerId
                if (target !in players || target == player) throw RuleViolation(Failure.INVALID, "Scegli un altro giocatore.")
                val next = votes + (player to target)
                if (next.size < players.size) {
                    copy(votes = next)
                } else {
                    val counts = next.values.groupingBy { it }.eachCount()
                    val leaders = counts.filterValues { it == counts.values.max() }.keys
                    if (leaders.singleOrNull() == impostor) {
                        copy(votes = next, phase = RoundPhase.GUESS)
                    } else {
                        copy(votes = next, phase = RoundPhase.RESULT, outcome = RoundOutcome.IMPOSTOR)
                    }
                }
            }
            is GameCommand.Guess -> {
                if (phase != RoundPhase.GUESS ||
                    player != impostor
                ) {
                    throw RuleViolation(Failure.FORBIDDEN, "Solo l'impostore può indovinare ora.")
                }
                val attempt = singleWord(command.word)
                copy(
                    guess = attempt,
                    phase = RoundPhase.RESULT,
                    outcome = if (attempt.equals(word, ignoreCase = true)) RoundOutcome.IMPOSTOR else RoundOutcome.GROUP,
                )
            }
            GameCommand.Skip -> skipped()
        }
    }

    fun skipped() = if (finished) this else copy(phase = RoundPhase.RESULT, outcome = RoundOutcome.SKIPPED)

    fun losers(): List<UUID> =
        when (outcome) {
            RoundOutcome.IMPOSTOR -> players.filterNot { it == impostor }
            RoundOutcome.GROUP -> listOf(impostor)
            else -> emptyList()
        }

    // The aggregate exposes an authorized read model, not its private state.
    fun view(viewer: UUID): RoundView {
        val own = viewer
        return RoundView(
            phase = phase,
            role = if (own == impostor) Role.IMPOSTOR else Role.CIVILIAN,
            word = word.takeIf { own != impostor || (finished && outcome != RoundOutcome.SKIPPED) },
            turnPlayerId = currentPlayer.takeIf { phase == RoundPhase.CLUES },
            turn = (clues.size / players.size + 1).takeIf { phase == RoundPhase.CLUES },
            clues = clues.mapIndexed { index, clue -> ClueView(players[index % players.size], clue) },
            votesCast = votes.size,
            hasVoted = own in votes,
            outcome = outcome.takeIf { finished },
            impostorId = impostor.takeIf { finished && outcome != RoundOutcome.SKIPPED },
            guess = guess.takeIf { finished && outcome != RoundOutcome.SKIPPED },
        )
    }

    companion object {
        private val random = SecureRandom()
        private val words =
            listOf(
                "gelato",
                "cinema",
                "montagna",
                "bicicletta",
                "pinguino",
                "pizza",
                "biblioteca",
                "arcobaleno",
                "aeroporto",
                "deserto",
                "vulcano",
                "orchestra",
                "fragola",
                "aquilone",
                "ascensore",
                "cactus",
                "tartaruga",
                "caffè",
                "mercato",
                "ombrello",
                "castello",
                "spiaggia",
            )

        fun create(players: List<UUID>): ImpostorRound {
            require(players.size in 3..10)
            val order = players.shuffled(random)
            return ImpostorRound(order, order[random.nextInt(order.size)], words[random.nextInt(words.size)])
        }
    }
}
