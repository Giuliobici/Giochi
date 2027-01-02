package chibeve.lobby.web

import chibeve.game.domain.model.GameCommand
import chibeve.game.domain.model.Intensity
import chibeve.game.domain.model.Mode
import chibeve.game.domain.rules.modules
import chibeve.lobby.application.Action
import chibeve.lobby.domain.error.LobbyInvalid
import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.domain.model.LobbyCommand
import chibeve.lobby.domain.model.LobbySettings
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

/**
 * Protocol v1, inbound: `POST /api/v1/lobbies/{code}/{action}` and its JSON
 * fields, turned into a typed Action. Strings must be strings and flags
 * booleans (`"true"` is not a flag); anything else is refused here, before a
 * use case sees it.
 */
internal object CommandParser {
    fun parse(
        action: String,
        fields: JsonObject,
    ): Action {
        fun invalid(message: String): Nothing = throw LobbyInvalid(message)

        fun text(key: String): String =
            (fields[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                ?: invalid("Dato non valido.")

        fun flag(key: String): Boolean =
            (fields[key] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
                ?: invalid("Preferenza non valida.")

        fun target(): UUID =
            runCatching { UUID.fromString(text("playerId")) }.getOrNull()
                ?: invalid("Giocatore non valido.")
        return when (action) {
            "seat" -> Action.Seat(text("name"), flag("alcohol"))
            "reveal" -> Action.Reveal
            "card" -> Action.Room(LobbyCommand.Card(text("text")))
            "ready" -> Action.Room(LobbyCommand.Ready(flag("ready")))
            "alcohol" -> Action.Room(LobbyCommand.Alcohol(flag("enabled")))
            "configure" -> {
                val mode = Mode.entries.find { it.name.lowercase() == text("mode") } ?: invalid("Modalità non valida.")
                val intensity = Intensity.entries.find { it.name.lowercase() == text("intensity") } ?: invalid("Intensità non valida.")
                val rotation =
                    if ("rotation" in fields) {
                        text("rotation").split(",").map { name ->
                            Mode.entries.find { it.name.lowercase() == name }
                                ?: invalid("Modalità sconosciuta.")
                        }
                    } else {
                        listOf(mode)
                    }
                if (rotation.first() != mode || rotation.distinct() != rotation ||
                    rotation.any { it != Mode.IMPOSTORE && it !in modules }
                ) {
                    invalid("Selezione non valida.")
                }
                Action.Room(LobbyCommand.Configure(LobbySettings(mode, intensity, rotation)))
            }
            "transfer" -> Action.Room(LobbyCommand.Transfer(target()))
            "remove" -> Action.Room(LobbyCommand.RemoveOffline(target()))
            "leave" -> Action.Room(LobbyCommand.Leave)
            "start" -> Action.Room(LobbyCommand.Start)
            "again" -> Action.Room(LobbyCommand.Again)
            "seats" ->
                Action.Room(
                    LobbyCommand.Seats(
                        runCatching { text("order").split(",").map(UUID::fromString) }.getOrNull() ?: invalid("Posti non validi."),
                    ),
                )
            "skip" -> Action.Room(LobbyCommand.Skip)
            "talked" -> Action.Game(GameCommand.Talked)
            "vote" -> Action.Game(GameCommand.Vote(target()))
            "judge" -> Action.Game(GameCommand.Judge(flag("correct")))
            "play" -> Action.Game(GameCommand.Play(text("value"), text("token")))
            else -> throw LobbyNotFound("Comando non riconosciuto.")
        }
    }
}
