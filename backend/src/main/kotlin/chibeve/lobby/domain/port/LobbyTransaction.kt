package chibeve.lobby.domain.port

import chibeve.game.domain.port.RoundRepository

/** everything one command may touch, on one connection and one transaction */
internal interface LobbyTransaction {
    val lobbies: LobbyRepository
    val identities: IdentityGateway
    val games: RoundRepository
}
