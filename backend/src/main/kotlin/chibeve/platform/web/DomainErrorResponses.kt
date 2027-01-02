package chibeve.platform.web

import chibeve.platform.logging.Log
import chibeve.shared.domain.DomainError
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.util.AttributeKey
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val StatusTable = AttributeKey<Map<String, Int>>("domainErrorStatuses")

/**
 * What a domain refusal means over HTTP. The domain must not know what a
 * status code is, and the routes must not invent one each: every context
 * declares its codes in a table of its own (e.g. LobbyErrorStatuses), and the
 * application installs them all here once.
 *
 * **A context that forgets a code gets a 500** — a refusal the player should
 * be able to read arrives as a server error. That is why the tables live next
 * to the errors they map.
 */
fun Application.installDomainErrorStatuses(vararg tables: Map<String, Int>) {
    attributes.put(StatusTable, tables.fold(emptyMap()) { all, table -> all + table })
}

/** the status a refusal is answered with */
fun ApplicationCall.statusOf(err: DomainError): HttpStatusCode =
    HttpStatusCode.fromValue(application.attributes.getOrNull(StatusTable)?.get(err.code) ?: 500)

/** the refusal as a response: `{"error": <the domain's own sentence>}`, never cached */
suspend fun ApplicationCall.refuse(err: DomainError) {
    val status = statusOf(err)
    Log.info("domain.refused", mapOf("path" to request.path(), "code" to err.code, "status" to status.value))
    response.header("Cache-Control", "no-store")
    respondText(JsonObject(mapOf("error" to JsonPrimitive(err.message))).toString(), ContentType.Application.Json, status)
}
