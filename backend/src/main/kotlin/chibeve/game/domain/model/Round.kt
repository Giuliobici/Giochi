package chibeve.game.domain.model

import java.util.UUID

internal interface Round {
    val players: List<UUID>
    val finished: Boolean

    fun act(
        player: UUID,
        command: GameCommand,
    ): Round

    fun skipped(): Round

    fun losers(): List<UUID>

    fun view(viewer: UUID): Projection

    fun tick(now: Long): Round = this
}
