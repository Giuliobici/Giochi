package chibeve.lobby.infrastructure

import chibeve.lobby.application.CreateLobby
import chibeve.lobby.application.JoinLobby
import chibeve.lobby.application.ReadLobby
import chibeve.lobby.application.ReadPhoto
import chibeve.lobby.application.RunCommand
import chibeve.lobby.application.Snapshots
import chibeve.lobby.application.SweepLobbies
import chibeve.lobby.infrastructure.persistence.PostgresLobbyUnitOfWork
import chibeve.platform.db.Database
import chibeve.shared.domain.Clock

/** The composition root of the lobby (and of the rounds played in it): its use cases, wired to Postgres. */
internal class LobbyModule(
    val create: CreateLobby,
    val join: JoinLobby,
    val read: ReadLobby,
    val photo: ReadPhoto,
    val command: RunCommand,
    val sweep: SweepLobbies,
) {
    companion object {
        fun on(
            database: Database,
            clock: Clock,
        ): LobbyModule {
            val unit = PostgresLobbyUnitOfWork(database)
            val snapshots = Snapshots(unit, clock)
            return LobbyModule(
                CreateLobby(snapshots, CryptoSecrets),
                JoinLobby(snapshots, CryptoSecrets),
                ReadLobby(snapshots),
                ReadPhoto(snapshots),
                RunCommand(snapshots, CryptoSecrets),
                SweepLobbies(unit),
            )
        }
    }
}
