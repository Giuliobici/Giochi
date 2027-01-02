package chibeve.game.domain.rules

import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode

/**
 * What losing a round costs, in sips (of anything): one for a light game, two
 * for one with something at stake, three when a whole table is fooled, and
 * the intensity on top. From 1 to 5. The point is always one.
 */
internal fun sips(
    mode: Mode,
    intensity: Intensity,
): Int =
    intensity.ordinal +
        when (mode) {
            Mode.CLASSICO, Mode.STIMA, Mode.ETA, Mode.PROPENSO, Mode.COPIONE -> 1
            Mode.BOMBA, Mode.STORIA, Mode.BLUFF, Mode.MUSICA -> 2
            Mode.IMPOSTORE, Mode.BUGIARDO -> 3
        }
