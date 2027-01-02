package it.chibeve.game.infrastructure

import it.chibeve.game.domain.ImpostorRound
import it.chibeve.game.domain.Party
import it.chibeve.game.domain.Round
import it.chibeve.game.domain.RoundOutcome
import it.chibeve.game.domain.RoundPhase
import it.chibeve.lobby.domain.Mode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

// Persistence representation contains secrets; never expose it at the transport boundary.
internal fun ImpostorRound.stored(): JsonObject =
    buildJsonObject {
        put("players", JsonArray(players.map { JsonPrimitive(it.toString()) }))
        put("impostor", impostor.toString())
        put("word", word)
        put("phase", phase.name.lowercase())
        put("clues", JsonArray(clues.map(::JsonPrimitive)))
        put("votes", JsonObject(votes.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value.toString()) }))
        put("outcome", outcome?.name?.lowercase())
        put("guess", guess)
    }

internal fun roundFromStorage(state: JsonObject): ImpostorRound =
    ImpostorRound(
        players = state.getValue("players").jsonArray.map { UUID.fromString(it.jsonPrimitive.content) },
        impostor = UUID.fromString(state.getValue("impostor").jsonPrimitive.content),
        word = state.getValue("word").jsonPrimitive.content,
        phase =
            RoundPhase.valueOf(
                state
                    .getValue("phase")
                    .jsonPrimitive.content
                    .uppercase(),
            ),
        clues = state.getValue("clues").jsonArray.map { it.jsonPrimitive.content },
        votes =
            state
                .getValue("votes")
                .jsonObject
                .mapKeys {
                    UUID.fromString(it.key)
                }.mapValues { UUID.fromString(it.value.jsonPrimitive.content) },
        outcome = state["outcome"]?.jsonPrimitive?.contentOrNull?.let { RoundOutcome.valueOf(it.uppercase()) },
        guess = state["guess"]?.jsonPrimitive?.contentOrNull,
    )

private fun strings(values: List<String>) = JsonArray(values.map(::JsonPrimitive))

private fun entries(values: Map<UUID, String>) = JsonObject(values.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value) })

internal fun Party.stored() =
    buildJsonObject {
        put("mode", mode.name)
        put("players", strings(players.map(UUID::toString)))
        put("card", strings(card))
        put("stage", stage)
        put("answers", entries(answers))
        put("votes", entries(votes))
        put("choices", strings(choices))
        put("loss", strings(loss.map(UUID::toString)))
        put("deadline", deadline)
        put("token", token)
        put("intensity", intensity)
    }

internal fun restore(state: JsonObject): Round {
    if ("mode" !in state)return roundFromStorage(state)

    fun list(key: String) = state.getValue(key).jsonArray.map { it.jsonPrimitive.content }

    fun map(key: String) =
        state
            .getValue(key)
            .jsonObject
            .mapKeys { UUID.fromString(it.key) }
            .mapValues { it.value.jsonPrimitive.content }

    fun field(key: String) = state.getValue(key).jsonPrimitive.content
    return Party(
        Mode.valueOf(field("mode")),
        list("players").map(UUID::fromString),
        list("card"),
        field("stage"),
        map("answers"),
        map("votes"),
        list("choices"),
        list("loss").map(UUID::fromString),
        field("deadline").toLong(),
        field("token"),
        field("intensity").toInt(),
    )
}

internal fun Round.encode() =
    when (this) {
        is Party -> stored()
        is ImpostorRound -> stored()
        else -> error("Unsupported round")
    }
