package chibeve.lobby.domain.port

/** a transaction over a lobby: committed as a whole, or rolled back as a whole */
internal interface LobbyUnitOfWork {
    fun <T> transaction(block: LobbyTransaction.() -> T): T
}
