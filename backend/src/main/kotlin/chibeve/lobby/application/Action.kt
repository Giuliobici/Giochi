package chibeve.lobby.application

import chibeve.game.domain.model.GameCommand
import chibeve.lobby.domain.model.LobbyCommand

/** what a member may ask of a lobby: a command to the room, a move in the round, or the shared phone's own two */
internal sealed interface Action {
    /** the holder of a shared phone says who they are: the card turns */
    data object Reveal : Action

    /** the host of a shared phone adds a name to it */
    data class Seat(
        val name: String,
        val alcohol: Boolean,
    ) : Action

    data class Room(
        val command: LobbyCommand,
    ) : Action

    data class Game(
        val command: GameCommand,
    ) : Action
}
