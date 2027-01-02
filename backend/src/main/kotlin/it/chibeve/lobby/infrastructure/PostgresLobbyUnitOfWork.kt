package it.chibeve.lobby.infrastructure

import it.chibeve.game.infrastructure.ImpostorGames
import it.chibeve.lobby.application.LobbyTransaction
import it.chibeve.lobby.application.LobbyUnitOfWork
import it.chibeve.persistence.transaction
import javax.sql.DataSource

internal class PostgresLobbyUnitOfWork(
    private val db: DataSource,
) : LobbyUnitOfWork {
    override fun <T> transaction(block: LobbyTransaction.() -> T): T =
        db.transaction {
            val connection = this
            val tx =
                object : LobbyTransaction {
                    override val lobbies = PostgresLobbyRepository(connection)
                    override val identities = PostgresIdentityGateway(connection)
                    override val games = ImpostorGames(connection)
                }
            tx.block()
        }
}
