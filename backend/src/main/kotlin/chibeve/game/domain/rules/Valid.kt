package chibeve.game.domain.rules

import chibeve.game.domain.error.InvalidPlay

// A move that does not fit the round as it stands: the player is told, nothing changes.
internal fun valid(
    ok: Boolean,
    message: String = "Questa scelta non è più disponibile. Controlla il turno.",
) {
    if (!ok) throw InvalidPlay(message)
}
