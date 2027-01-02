package it.chibeve.game.infrastructure

import it.chibeve.game.domain.ImpostorRound
import it.chibeve.game.domain.RoundOutcome
import it.chibeve.game.domain.RoundPhase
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
