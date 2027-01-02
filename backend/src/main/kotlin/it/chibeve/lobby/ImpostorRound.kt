package it.chibeve.lobby

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.util.UUID

internal class GameRule(
    val status: Int,
    message: String,
) : IllegalArgumentException(message)

internal data class ImpostorRound(
    val players: List<String>,
    val impostor: String,
    val word: String,
    val phase: String = "clues",
    val clues: List<String> = emptyList(),
    val votes: Map<String, String> = emptyMap(),
    val outcome: String? = null,
    val guess: String? = null,
) {
    val finished get() = phase == "result"
    private val currentPlayer get() = players[clues.size % players.size]

    fun act(
        player: String,
        action: String,
        fields: JsonObject,
    ): ImpostorRound {
        if (player !in players) throw GameRule(403, "Non partecipi a questa manche.")
        if (finished) throw GameRule(409, "La manche è conclusa.")

        fun field(name: String): String =
            (fields[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
                ?: throw GameRule(400, "Dato non valido.")

        fun singleWord(name: String): String =
            field(name).takeIf { Regex("[\\p{L}\\p{M}'’-]{1,30}").matches(it) }
                ?: throw GameRule(400, "Scrivi una sola parola (massimo 30 caratteri).")
        return when (action) {
            "clue" -> {
                if (phase != "clues" || currentPlayer != player) throw GameRule(409, "Non è il tuo turno.")
                val clue = singleWord("clue")
                if (player != impostor && clue.equals(word, ignoreCase = true)) throw GameRule(400, "Non rivelare la parola segreta.")
                val next = clues + clue
                copy(clues = next, phase = if (next.size == players.size * 2) "vote" else "clues")
            }
            "vote" -> {
                if (phase != "vote" || player in votes) throw GameRule(409, "Non puoi votare in questa fase.")
                val target = field("playerId")
                if (target !in players || target == player) throw GameRule(400, "Scegli un altro giocatore.")
                val next = votes + (player to target)
                if (next.size < players.size) {
                    copy(votes = next)
                } else {
                    val counts = next.values.groupingBy { it }.eachCount()
                    val leaders = counts.filterValues { it == counts.values.max() }.keys
                    if (leaders.singleOrNull() == impostor) {
                        copy(votes = next, phase = "guess")
                    } else {
                        copy(votes = next, phase = "result", outcome = "impostor")
                    }
                }
            }
            "guess" -> {
                if (phase != "guess" || player != impostor) throw GameRule(403, "Solo l'impostore può indovinare ora.")
                val attempt = singleWord("guess")
                copy(guess = attempt, phase = "result", outcome = if (attempt.equals(word, ignoreCase = true)) "impostor" else "group")
            }
            "skip" -> skipped()
            else -> throw GameRule(404, "Comando non riconosciuto.")
        }
    }

    fun skipped() = if (finished) this else copy(phase = "result", outcome = "skipped")

    fun losers(): List<String> =
        when (outcome) {
            "impostor" -> players.filterNot { it == impostor }
            "group" -> listOf(impostor)
            else -> emptyList()
        }

    // Only the intended viewer receives their role and (if applicable) the secret word.
    fun view(viewer: UUID): JsonObject =
        buildJsonObject {
            val own = viewer.toString()
            put("phase", phase)
            put("role", if (own == impostor) "impostor" else "civilian")
            if (own != impostor || (finished && outcome != "skipped")) put("word", word)
            if (phase == "clues") {
                put("turnPlayerId", currentPlayer)
                put("turn", clues.size / players.size + 1)
            }
            put(
                "clues",
                buildJsonArray {
                    clues.forEachIndexed { index, clue ->
                        add(
                            buildJsonObject {
                                put("playerId", players[index % players.size])
                                put("clue", clue)
                            },
                        )
                    }
                },
            )
            put("votesCast", votes.size)
            put("hasVoted", own in votes)
            if (finished) {
                put("outcome", outcome)
                if (outcome != "skipped") {
                    put("impostorId", impostor)
                    guess?.let { put("guess", it) }
                }
            }
        }

    fun stored(): JsonObject =
        buildJsonObject {
            put("players", JsonArray(players.map(::JsonPrimitive)))
            put("impostor", impostor)
            put("word", word)
            put("phase", phase)
            put("clues", JsonArray(clues.map(::JsonPrimitive)))
            put("votes", JsonObject(votes.mapValues { JsonPrimitive(it.value) }))
            put("outcome", outcome)
            put("guess", guess)
        }

    companion object {
        private val random = SecureRandom()
        private val words =
            listOf(
                "gelato",
                "cinema",
                "montagna",
                "bicicletta",
                "pinguino",
                "pizza",
                "biblioteca",
                "arcobaleno",
                "aeroporto",
                "deserto",
                "vulcano",
                "orchestra",
                "fragola",
                "aquilone",
                "ascensore",
                "cactus",
                "tartaruga",
                "caffè",
                "mercato",
                "ombrello",
                "castello",
                "spiaggia",
            )

        fun create(players: List<String>): ImpostorRound {
            require(players.size in 3..10)
            val order = players.shuffled(random)
            return ImpostorRound(order, order[random.nextInt(order.size)], words[random.nextInt(words.size)])
        }

        fun fromStored(state: JsonObject): ImpostorRound =
            ImpostorRound(
                players = state.getValue("players").jsonArray.map { it.jsonPrimitive.content },
                impostor = state.getValue("impostor").jsonPrimitive.content,
                word = state.getValue("word").jsonPrimitive.content,
                phase = state.getValue("phase").jsonPrimitive.content,
                clues = state.getValue("clues").jsonArray.map { it.jsonPrimitive.content },
                votes = state.getValue("votes").jsonObject.mapValues { it.value.jsonPrimitive.content },
                outcome = state["outcome"]?.jsonPrimitive?.contentOrNull,
                guess = state["guess"]?.jsonPrimitive?.contentOrNull,
            )
    }
}
