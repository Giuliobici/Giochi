package chibeve.lobby.application

import chibeve.game.domain.model.GameCommand
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbySettings
import chibeve.lobby.domain.model.LocalSeat

/** what a member may ask of a lobby: a command to the room, a move in the round, or the shared phone's own two */
internal sealed interface Action {
    /** the holder of a shared phone says who they are: the card turns */
    data object Reveal : Action

    /** one phone for everybody: who is at the table and what is played, all at once, and the first round */
    data class Begin(
        val seats: List<LocalSeat>,
        val settings: LobbySettings,
    ) : Action

    /** one phone: straight into the next round, with nobody to wait for */
    data object Next : Action

    data class Room(
        val command: LobbyCommand,
    ) : Action

    data class Game(
        val command: GameCommand,
    ) : Action
}
