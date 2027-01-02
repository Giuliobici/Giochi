package chibeve.platform.logging

import chibeve.platform.config.Env
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/**
 * Structured logging: one JSON line per event on stdout, which is what Render
 * and `docker compose logs` keep. Event names are dotted and namespaced by
 * source: http.*, db.*, auth.*, lobby.*, sys.*.
 *
 * Never a password, a token, a cookie or a DATABASE_URL in a field.
 */
object Log {
    private val LEVELS = mapOf("debug" to 10, "info" to 20, "warn" to 30, "error" to 40)

    val level = Env.get("LOG_LEVEL", "info")
    private val threshold = LEVELS[level] ?: 20

    fun debug(
        evt: String,
        fields: Map<String, Any?> = emptyMap(),
    ) = emit("debug", evt, fields)

    fun info(
        evt: String,
        fields: Map<String, Any?> = emptyMap(),
    ) = emit("info", evt, fields)

    fun warn(
        evt: String,
        fields: Map<String, Any?> = emptyMap(),
    ) = emit("warn", evt, fields)

    fun error(
        evt: String,
        fields: Map<String, Any?> = emptyMap(),
    ) = emit("error", evt, fields)

    /** an error with the Throwable summarised under `err` (name, message, the top of the stack) */
    fun exception(
        evt: String,
        err: Throwable,
        fields: Map<String, Any?> = emptyMap(),
    ) = emit(
        "error",
        evt,
        fields + ("err" to mapOf("name" to err.javaClass.simpleName, "message" to err.message, "stack" to err.stackTrace.take(6).map { it.toString() })),
    )

    private fun emit(
        lvl: String,
        evt: String,
        fields: Map<String, Any?>,
    ) {
        if ((LEVELS[lvl] ?: 0) < threshold) return
        val line = JsonObject(mapOf("t" to JsonPrimitive(Instant.now().toString()), "lvl" to JsonPrimitive(lvl), "evt" to JsonPrimitive(evt)) + fields.mapValues { json(it.value) })
        println(line)
    }

    private fun json(value: Any?): JsonElement =
        when (value) {
            null -> JsonNull
            is JsonElement -> value
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to json(it.value) })
            is Iterable<*> -> JsonArray(value.map(::json))
            else -> JsonPrimitive(value.toString())
        }
}
