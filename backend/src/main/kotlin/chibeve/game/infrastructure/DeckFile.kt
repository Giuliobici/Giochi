package chibeve.game.infrastructure

import chibeve.game.domain.model.Mode
import chibeve.game.domain.rules.modules

/**
 * The decks, one file per mode in resources/decks (`<mode>.txt`, a card per
 * line, fields split by `|`), read once. The position of a card in its file
 * is what `game_decks.used` remembers: new cards go at the END of a file.
 */
internal object DeckFile {
    val decks: Map<Mode, List<List<String>>> by lazy {
        (modules.keys + Mode.IMPOSTORE).associateWith { mode ->
            requireNotNull(DeckFile::class.java.getResourceAsStream("/decks/${mode.name.lowercase()}.txt")).bufferedReader().useLines { lines ->
                lines.filter(String::isNotBlank).map { it.split('|') }.toList()
            }
        }
    }
}
