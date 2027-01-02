// The JSONB a round is stored as (game_rounds.state). It holds the secrets —
// the impostor, the word, the answers — and never crosses the API: the pages
// get Round.view(player). Changing a key breaks the rounds in progress.
package chibeve.game.infrastructure.persistence

import chibeve.game.domain.model.ImpostorRound
import chibeve.game.domain.model.Party
import chibeve.game.domain.model.Round
import chibeve.game.domain.model.RoundOutcome
import chibeve.game.domain.model.RoundPhase
import chibeve.game.domain.model.Mode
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

internal fun ImpostorRound.stored(): JsonObject =
    buildJsonObject {
        put("players", JsonArray(players.map { JsonPrimitive(it.toString()) }))
        put("impostor", impostor.toString())
        put("word", word)
        put("phase", phase.name.lowercase())
        put("talked", JsonArray(talked.map { JsonPrimitive(it.toString()) }))
        put("votes", JsonObject(votes.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value.toString()) }))
        put("outcome", outcome?.name?.lowercase())
    }

internal fun roundFromStorage(state: JsonObject): ImpostorRound =
    ImpostorRound(
        players = state.getValue("players").jsonArray.map { UUID.fromString(it.jsonPrimitive.content) },
        impostor = UUID.fromString(state.getValue("impostor").jsonPrimitive.content),
        word = state.getValue("word").jsonPrimitive.content,
        phase =
            // until 0.26 the clues were written, in a phase of that name
            state.getValue("phase").jsonPrimitive.content.let {
                if (it == "clues") RoundPhase.TALK else RoundPhase.valueOf(it.uppercase())
            },
        talked = state["talked"]?.jsonArray.orEmpty().map { UUID.fromString(it.jsonPrimitive.content) }.toSet(),
        votes =
            state
                .getValue("votes")
                .jsonObject
                .mapKeys {
                    UUID.fromString(it.key)
                }.mapValues { UUID.fromString(it.value.jsonPrimitive.content) },
        outcome = state["outcome"]?.jsonPrimitive?.contentOrNull?.let { RoundOutcome.valueOf(it.uppercase()) },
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
