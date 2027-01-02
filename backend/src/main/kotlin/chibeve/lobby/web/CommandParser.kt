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
import chibeve.lobby.domain.model.LocalSeat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.Base64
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

        fun settings(): LobbySettings {
            val modes =
                text("rotation").split(",").map { name ->
                    Mode.entries.find { it.name.lowercase() == name } ?: invalid("Modalità sconosciuta.")
                }
            val intensity = Intensity.entries.find { it.name.lowercase() == text("intensity") } ?: invalid("Intensità non valida.")
            if (modes.distinct() != modes || modes.any { it != Mode.IMPOSTORE && it !in modules }) invalid("Selezione non valida.")
            return LobbySettings(modes.first(), intensity, modes, random = "random" in fields && flag("random"))
        }

        fun seats(): List<LocalSeat> =
            (fields["seats"] as? JsonArray ?: invalid("Giocatori non validi.")).map { seat ->
                val name = ((seat as? JsonObject)?.get("name") as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalid("Giocatori non validi.")
                LocalSeat((seat["id"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { UUID.fromString(it) }.getOrNull() }, name)
            }
        return when (action) {
            "begin" -> Action.Begin(seats(), settings())
            "next" -> Action.Next
            "reveal" -> Action.Reveal
            "card" -> Action.Room(LobbyCommand.Card(text("text")))
            "ready" -> Action.Room(LobbyCommand.Ready(flag("ready")))
            "alcohol" -> Action.Room(LobbyCommand.Alcohol(flag("enabled")))
            "configure" -> Action.Room(LobbyCommand.Configure(settings()))
            "transfer" -> Action.Room(LobbyCommand.Transfer(target()))
            "remove" -> Action.Room(LobbyCommand.Remove(target()))
            "leave" -> Action.Room(LobbyCommand.Leave)
            "start" -> Action.Room(LobbyCommand.Start)
            "again" -> Action.Room(LobbyCommand.Again)
            "seats" ->
                Action.Room(
                    LobbyCommand.Seats(
                        runCatching { text("order").split(",").map(UUID::fromString) }.getOrNull() ?: invalid("Posti non validi."),
                    ),
                )
            "photo" ->
                Action.Room(
                    LobbyCommand.Photo(
                        if ("image" !in fields) null else runCatching { Base64.getDecoder().decode(text("image")) }.getOrNull() ?: invalid("Foto non valida."),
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
