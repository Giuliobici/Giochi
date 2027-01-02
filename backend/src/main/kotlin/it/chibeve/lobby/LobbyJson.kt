package it.chibeve.lobby

import it.chibeve.game.domain.GameCommand
import it.chibeve.game.domain.Panel
import it.chibeve.game.domain.RoundView
import it.chibeve.game.domain.modules
import it.chibeve.lobby.application.Action
import it.chibeve.lobby.application.LobbyResult
import it.chibeve.lobby.application.LobbyService
import it.chibeve.lobby.application.failure
import it.chibeve.lobby.domain.Intensity
import it.chibeve.lobby.domain.LobbyCommand
import it.chibeve.lobby.domain.LobbySettings
import it.chibeve.lobby.domain.Mode
import it.chibeve.shared.domain.Failure
import it.chibeve.shared.domain.RuleViolation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID

// The wire adapter translates version 1 JSON into typed use-case commands.
internal fun parseCommand(
    action: String,
    fields: JsonObject,
): Action {
    fun invalid(message: String): Nothing = throw RuleViolation(Failure.INVALID, message)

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
                if ("rotation" in
                    fields
                ) {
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
        "clue" -> Action.Game(GameCommand.Clue(text("clue")))
        "vote" -> Action.Game(GameCommand.Vote(target()))
        "guess" -> Action.Game(GameCommand.Guess(text("guess")))
        "play" -> Action.Game(GameCommand.Play(text("value"), text("token")))
        "skip" -> Action.Game(GameCommand.Skip)
        else -> throw RuleViolation(Failure.NOT_FOUND, "Comando non riconosciuto.")
    }
}

internal fun LobbyService.command(
    action: String,
    code: String,
    session: String,
    guest: String,
    csrf: String,
    fields: JsonObject,
    commandId: String = UUID.randomUUID().toString(),
): LobbyResult {
    val id = runCatching { UUID.fromString(commandId) }.getOrNull() ?: return failure(400, "ID comando non valido.")
    val parsed =
        try {
            parseCommand(action, fields)
        } catch (rule: RuleViolation) {
            return failure(rule)
        }
    val version = (fields["version"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
    return execute(parsed, code, session, guest, csrf, id, version)
}

private fun RoundView.json(): JsonObject =
    buildJsonObject {
        put("phase", phase.name.lowercase())
        put("role", role.name.lowercase())
        word?.let { put("word", it) }
        turnPlayerId?.let { put("turnPlayerId", it.toString()) }
        turn?.let { put("turn", it) }
        put(
            "clues",
            buildJsonArray {
                clues.forEach { clue ->
                    add(
                        buildJsonObject {
                            put("playerId", clue.playerId.toString())
                            put("clue", clue.clue)
                        },
                    )
                }
            },
        )
        put("votesCast", votesCast)
        put("hasVoted", hasVoted)
        outcome?.let { put("outcome", it.name.lowercase()) }
        impostorId?.let { put("impostorId", it.toString()) }
        guess?.let { put("guess", it) }
    }

// Never serialize the aggregates or credentials directly. Only the authenticated read model crosses the API.
internal val LobbyResult.body: String
    get() {
        val result = this
        return buildJsonObject {
            val view = result.view
            when {
                result.error != null -> put("error", result.error)
                result.left -> put("left", true)
                view != null -> {
                    val lobby = view.lobby
                    put(
                        "lobby",
                        buildJsonObject {
                            put("code", lobby.code)
                            put("status", lobby.status.name.lowercase())
                            put(
                                "mode",
                                lobby.settings.mode.name
                                    .lowercase(),
                            )
                            put(
                                "intensity",
                                lobby.settings.intensity.name
                                    .lowercase(),
                            )
                            put("rotation", lobby.settings.rotation.joinToString(",") { it.name.lowercase() })
                            put("available", (listOf(Mode.IMPOSTORE) + modules.keys).joinToString(",") { it.name.lowercase() })
                            put("version", lobby.version)
                            put("hostPlayerId", lobby.hostId.toString())
                            put("roundNumber", lobby.roundNumber)
                            put("shared", lobby.shared)
                            view.passTo?.let { put("passTo", it.toString()) }
                            put("cardCount", lobby.cards.size)
                            put("rules", buildJsonArray { lobby.rules.forEach { add(JsonPrimitive(it)) } })
                        },
                    )
                    put(
                        "players",
                        buildJsonArray {
                            lobby.players.forEach { player ->
                                add(
                                    buildJsonObject {
                                        put("id", player.id.toString())
                                        put("name", player.name)
                                        put("ready", player.ready)
                                        put("alcohol", player.alcohol)
                                        put("online", player.online)
                                        put("points", player.points)
                                        put("host", player.id == lobby.hostId)
                                        put("self", player.id == view.actor.playerId)
                                        if (player.id == view.actor.playerId) put("csrfToken", view.actor.csrf)
                                    },
                                )
                            }
                        },
                    )
                    view.game?.let {
                        when (it) {
                            is RoundView -> put("game", it.json())
                            is Panel -> put("panel", it.json())
                        }
                    }
                }
            }
        }.toString()
    }

private fun Panel.json() =
    buildJsonObject {
        put("prompt", prompt)
        put("hint", hint)
        put("token", token)
        put("finished", finished)
        secret?.let { put("secret", it) }
        source?.let { put("source", it) }
        input?.let { put("input", it) }
        put("options", buildJsonObject { options.forEach { (key, value) -> put(key, value) } })
        put("lines", buildJsonObject { lines.forEach { (id, value) -> put(id.toString(), value) } })
        put("penalties", buildJsonArray { penalties.forEach { add(JsonPrimitive(it.toString())) } })
    }
