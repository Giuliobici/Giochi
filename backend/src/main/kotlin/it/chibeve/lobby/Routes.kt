@file:Suppress(
    "ktlint:standard:no-wildcard-imports",
    "ktlint:standard:import-ordering",
    "ktlint:standard:class-signature",
    "ktlint:standard:blank-line-before-declaration",
    "ktlint:standard:multiline-expression-wrapping",
    "ktlint:standard:function-signature",
    "ktlint:standard:argument-list-wrapping",
    "ktlint:standard:statement-wrapping",
    "ktlint:standard:chain-method-continuation",
    "ktlint:standard:wrapping",
    "ktlint:standard:max-line-length",
    "ktlint:standard:binary-expression-wrapping",
    "ktlint:standard:parameter-list-wrapping",
    "ktlint:standard:function-literal",
    "ktlint:standard:try-catch-finally-spacing",
    "ktlint:standard:if-else-wrapping",
    "ktlint:standard:multiline-if-else",
    "ktlint:standard:multiline-loop",
)

package it.chibeve.lobby

import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.send
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val ACCOUNT_COOKIE = "__Host-chibeve"
private const val GUEST_COOKIE = "__Host-chibeve-guest"

internal fun Application.lobbyRoutes(service: LobbyService, origin: String) {
    routing {
        route("/api/v1/lobbies") {
            post {
                val session = call.request.cookies[ACCOUNT_COOKIE].orEmpty()
                val csrf = call.request.headers["X-CSRF-Token"].orEmpty()
                if (call.request.headers["Origin"] != origin || session.isBlank() || csrf.isBlank()) {
                    call.respondText("""{"error":"Accesso richiesto."}""", ContentType.Application.Json, HttpStatusCode.Forbidden)
                } else {
                    val result = service.create(session, csrf)
                    call.response.header("Cache-Control", "no-store")
                    call.respondText(result.body, ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
                }
            }
            post("/{code}/join") {
                if (call.request.headers["Origin"] != origin) {
                    call.respondText("""{"error":"Origine non autorizzata."}""", ContentType.Application.Json, HttpStatusCode.Forbidden)
                    return@post
                }
                val data = runCatching { Json.parseToJsonElement(call.receiveText()).jsonObject }.getOrNull()
                if (data == null) {
                    call.respondText("""{"error":"Richiesta non valida."}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                    return@post
                }
                val name = data["name"]?.jsonPrimitive?.contentOrNull ?: ""
                val alcohol = data["alcohol"]?.toString()?.toBooleanStrictOrNull() ?: false
                val result = service.join(call.parameters["code"].orEmpty(), name, alcohol, call.request.cookies[ACCOUNT_COOKIE].orEmpty())
                if (result.guestToken != null) {
                    call.response.cookies.append(Cookie(GUEST_COOKIE, result.guestToken, path = "/", httpOnly = true, secure = true, maxAge = 43200, extensions = mapOf("SameSite" to "Lax")))
                }
                call.response.header("Cache-Control", "no-store")
                call.respondText(result.body, ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
            }
            get("/{code}") {
                val result = service.read(call.parameters["code"].orEmpty(), call.request.cookies[ACCOUNT_COOKIE].orEmpty(), call.request.cookies[GUEST_COOKIE].orEmpty())
                call.response.header("Cache-Control", "no-store")
                call.respondText(result.body, ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
            }
            webSocket("/{code}/events") {
                if (call.request.headers["Origin"] != origin) {
                    close(CloseReason(1008, "Origin not allowed"))
                    return@webSocket
                }
                val code = call.parameters["code"].orEmpty()
                val account = call.request.cookies[ACCOUNT_COOKIE].orEmpty()
                val guest = call.request.cookies[GUEST_COOKIE].orEmpty()
                var lastVersion = -1L
                try {
                    while (true) {
                        val result = service.read(code, account, guest)
                        if (result.status != 200) {
                            close(CloseReason(1008, "Lobby access expired"))
                            break
                        }
                        val data = Json.parseToJsonElement(result.body).jsonObject
                        val version = data["lobby"]?.jsonObject?.get("version")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                        if (version != lastVersion) {
                            send(Frame.Text("""{"protocolVersion":1,"type":"snapshot","version":$version,"data":${result.body}}"""))
                            lastVersion = version
                        } else {
                            send(Frame.Text("""{"protocolVersion":1,"type":"heartbeat","version":$version}"""))
                        }
                        delay(2000)
                    }
                } catch (_: Exception) {
                    // Client disconnects are expected; its next connection receives a fresh snapshot.
                }
            }
            post("/{code}/{action}") {
                if (call.request.headers["Origin"] != origin) {
                    call.respondText("""{"error":"Origine non autorizzata."}""", ContentType.Application.Json, HttpStatusCode.Forbidden)
                    return@post
                }
                val data = runCatching { Json.parseToJsonElement(call.receiveText()).jsonObject }.getOrNull()
                if (data == null) {
                    call.respondText("""{"error":"Richiesta non valida."}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                    return@post
                }
                val result = service.command(
                    call.parameters["action"].orEmpty(),
                    call.parameters["code"].orEmpty(),
                    call.request.cookies[ACCOUNT_COOKIE].orEmpty(),
                    call.request.cookies[GUEST_COOKIE].orEmpty(),
                    call.request.headers["X-CSRF-Token"].orEmpty(),
                    data,
                    call.request.headers["Idempotency-Key"].orEmpty().ifBlank { java.util.UUID.randomUUID().toString() },
                )
                call.response.header("Cache-Control", "no-store")
                call.respondText(result.body, ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
            }
        }
    }
}
