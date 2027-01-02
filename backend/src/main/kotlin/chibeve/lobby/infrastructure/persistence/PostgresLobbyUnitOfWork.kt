package chibeve.lobby.infrastructure.persistence

import chibeve.game.domain.port.RoundRepository
import chibeve.game.infrastructure.persistence.PostgresRoundRepository
import chibeve.lobby.domain.port.IdentityGateway
import chibeve.lobby.domain.port.LobbyRepository
import chibeve.lobby.domain.port.LobbyTransaction
import chibeve.lobby.domain.port.LobbyUnitOfWork
import chibeve.platform.db.Database

/**
 * One connection, one transaction, shared by the lobby, the identities and the
 * round: the lobby's row lock (LobbyRepository.lock) covers all three.
 */
internal class PostgresLobbyUnitOfWork(
    private val database: Database,
) : LobbyUnitOfWork {
    override fun <T> transaction(block: LobbyTransaction.() -> T): T =
        database.transaction { connection ->
            val tx =
                object : LobbyTransaction {
                    override val lobbies: LobbyRepository = PostgresLobbyRepository(connection)
                    override val identities: IdentityGateway = PostgresIdentityGateway(connection)
                    override val games: RoundRepository = PostgresRoundRepository(connection)
                }
            tx.block()
        }
}
