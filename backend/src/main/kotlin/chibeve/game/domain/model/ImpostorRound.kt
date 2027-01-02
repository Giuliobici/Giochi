package chibeve.game.domain.model

import chibeve.game.domain.error.InvalidPlay
import chibeve.game.domain.error.NotYourPlay
import chibeve.game.domain.error.StalePlay
import java.util.UUID

/**
 * Impostore is played aloud: the clues, and the impostor's last guess, are
 * said and not written. The round deals the word, waits until everybody is
 * ready to vote, counts the votes, and is told whether the guess was right.
 */
internal data class ImpostorRound(
    /** round the table, from whoever speaks first */
    override val players: List<UUID>,
    val impostor: UUID,
    val word: String,
    val phase: RoundPhase = RoundPhase.TALK,
    val talked: Set<UUID> = emptySet(),
    val votes: Map<UUID, UUID> = emptyMap(),
    val outcome: RoundOutcome? = null,
) : Round {
    override val finished get() = phase == RoundPhase.RESULT

    override fun act(
        player: UUID,
        command: GameCommand,
    ): ImpostorRound {
        if (player !in players) throw NotYourPlay("Non partecipi a questa manche.")
        if (finished) throw StalePlay("La manche è conclusa.")

        return when (command) {
            GameCommand.Talked -> {
                if (phase != RoundPhase.TALK) throw StalePlay("Si sta già votando.")
                val next = talked + player
                copy(talked = next, phase = if (next.size == players.size) RoundPhase.VOTE else RoundPhase.TALK)
            }
            is GameCommand.Vote -> {
                if (phase != RoundPhase.VOTE || player in votes) throw StalePlay("Non puoi votare in questa fase.")
                val target = command.playerId
                if (target !in players || target == player) throw InvalidPlay("Scegli un altro giocatore.")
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
            is GameCommand.Judge -> {
                if (phase != RoundPhase.GUESS) throw StalePlay("Non c'è niente da giudicare ora.")
                // the others know the word; the impostor would be judging their own guess
                if (player == impostor) throw NotYourPlay("Lo dicono gli altri se hai indovinato.")
                copy(
                    phase = RoundPhase.RESULT,
                    outcome = if (command.correct) RoundOutcome.IMPOSTOR else RoundOutcome.GROUP,
                )
            }
            is GameCommand.Play -> throw InvalidPlay("Comando non valido.")
        }
    }

    override fun skipped() = if (finished) this else copy(phase = RoundPhase.RESULT, outcome = RoundOutcome.SKIPPED)

    override fun losers(): List<UUID> =
        when (outcome) {
            RoundOutcome.IMPOSTOR -> players.filterNot { it == impostor }
            RoundOutcome.GROUP -> listOf(impostor)
            else -> emptyList()
        }

    // The aggregate exposes an authorized read model, not its private state.
    override fun view(viewer: UUID): RoundView {
        val revealed = finished && outcome != RoundOutcome.SKIPPED
        return RoundView(
            phase = phase,
            role = if (viewer == impostor) Role.IMPOSTOR else Role.CIVILIAN,
            word = word.takeIf { viewer != impostor || revealed },
            starterId = players.first().takeIf { phase == RoundPhase.TALK },
            talkedCount = talked.size,
            hasTalked = viewer in talked,
            votesCast = votes.size,
            hasVoted = viewer in votes,
            outcome = outcome.takeIf { finished },
            impostorId = impostor.takeIf { revealed },
            penalties = losers(),
            winners = if (revealed) players - losers().toSet() else emptyList(),
        )
    }
}
