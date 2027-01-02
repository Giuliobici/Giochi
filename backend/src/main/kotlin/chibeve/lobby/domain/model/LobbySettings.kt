package chibeve.lobby.domain.model

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode

internal data class LobbySettings(
    val mode: Mode,
    val intensity: Intensity,
    val rotation: List<Mode> = listOf(mode),
)
