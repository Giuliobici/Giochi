package chibeve.lobby.domain.model

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode
import chibeve.game.domain.rules.dice

/** What is played, and how hard. `rotation` is the queue: its first is `mode`, the game on the table. */
internal data class LobbySettings(
    val mode: Mode,
    val intensity: Intensity,
    val rotation: List<Mode> = listOf(mode),
    val random: Boolean = false,
) {
    /** as it starts: at random, whatever was picked first has no privilege */
    fun opening(): LobbySettings = if (random) queue(rotation.shuffled(dice)) else this

    /**
     * The game just played goes to the back of the queue. At random, the next
     * one is drawn from the half that has waited longest: a surprise, but never
     * the same one twice in a row, nor one forgotten for the whole evening.
     */
    fun next(): LobbySettings {
        val rest = rotation.drop(1)
        if (!random || rest.isEmpty()) return queue(rest + rotation.first())
        val drawn = rest[dice.nextInt((rest.size + 1) / 2)]
        return queue(listOf(drawn) + (rest - drawn) + rotation.first())
    }

    private fun queue(modes: List<Mode>) = copy(mode = modes.first(), rotation = modes)
}
