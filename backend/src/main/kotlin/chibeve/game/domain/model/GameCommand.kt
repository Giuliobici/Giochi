package chibeve.game.domain.model

import java.util.UUID

internal sealed interface GameCommand {
    /** Impostore: this player has seen their card, and is ready to vote */
    data object Talked : GameCommand

    data class Vote(
        val playerId: UUID,
    ) : GameCommand

    /** Impostore: whether the word the impostor said aloud was the right one */
    data class Judge(
        val correct: Boolean,
    ) : GameCommand

    data class Play(
        val value: String,
        val token: String,
    ) : GameCommand
}
