package chibeve.game.domain.rules

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode

/**
 * What losing a round costs, in sips (of anything): one for a light game, two
 * for one with something at stake, three when a whole table is fooled, and
 * the intensity on top. From 1 to 5. Where one only guesses a number everybody
 * but the nearest pays, so it is always one — two when somebody is exact
 * (`doubled`). The point is always one.
 */
internal fun sips(
    mode: Mode,
    intensity: Intensity,
    doubled: Boolean = false,
): Int {
    val once =
        when (mode) {
            Mode.STIMA, Mode.ETA -> 1
            Mode.CLASSICO, Mode.PROPENSO, Mode.COPIONE -> 1 + intensity.ordinal
            Mode.BOMBA, Mode.STORIA, Mode.BLUFF, Mode.MUSICA -> 2 + intensity.ordinal
            Mode.IMPOSTORE, Mode.BUGIARDO -> 3 + intensity.ordinal
        }
    return if (doubled) once * 2 else once
}
