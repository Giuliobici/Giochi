package chibeve.game.domain.rules

import chibeve.game.domain.model.Mode
import chibeve.game.domain.model.PartyMode
import chibeve.game.domain.modes.Birthdays
import chibeve.game.domain.modes.Bluff
import chibeve.game.domain.modes.Bomb
import chibeve.game.domain.modes.Classic
import chibeve.game.domain.modes.Estimates
import chibeve.game.domain.modes.Liar
import chibeve.game.domain.modes.MostLikely
import chibeve.game.domain.modes.MusicQuiz
import chibeve.game.domain.modes.OffScript
import chibeve.game.domain.modes.Story

// Every party mode the server can deal, by the mode it plays. Impostore is not
// one: it is a round of its own (ImpostorRound).
internal val modules: Map<Mode, PartyMode> =
    listOf<PartyMode>(MusicQuiz, MostLikely, Classic, OffScript, Bluff, Liar, Story, Bomb, Birthdays, Estimates).associateBy {
        it.id
    }
