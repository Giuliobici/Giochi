package chibeve.lobby.application

import chibeve.lobby.domain.port.LobbyUnitOfWork

/** Housekeeping: lobbies idle for 12 hours go, and receipts older than a day with them. */
internal class SweepLobbies(
    private val unit: LobbyUnitOfWork,
) {
    fun execute() = unit.transaction { lobbies.cleanup() }
}
