package it.chibeve.lobby

import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.readBuffer
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.send
import it.chibeve.lobby.application.LobbyResult
import it.chibeve.lobby.application.LobbyService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val ACCOUNT_COOKIE = "__Host-chibeve"
private const val GUEST_PREFIX = "__Host-chibeve-guest"
private val codePattern = Regex("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}")

private fun ApplicationCall.code() = parameters["code"].orEmpty().uppercase().takeIf(codePattern::matches)

private fun ApplicationCall.account() = request.cookies[ACCOUNT_COOKIE].orEmpty()

private fun ApplicationCall.guest(code: String) = (request.cookies["$GUEST_PREFIX-$code"] ?: request.cookies[GUEST_PREFIX]).orEmpty()

private suspend fun ApplicationCall.reply(result: LobbyResult) {
    response.header("Cache-Control", "no-store")
    respondText(result.body, ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
}

private suspend fun ApplicationCall.failure(
    status: Int,
    message: String,
) = reply(LobbyResult(status, error = message))

private suspend fun ApplicationCall.fields(): JsonObject? {
    if (!request.contentType().match(ContentType.Application.Json)) {
        failure(415, "Formato richiesta non valido.")
        return null
    }
    val raw = receiveChannel().readBuffer(8193L).readString()
    if (raw.toByteArray().size > 8192) {
        failure(413, "Richiesta troppo grande.")
        return null
    }
    return runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
        ?: run {
            failure(400, "Richiesta non valida.")
            null
        }
}

internal fun Application.lobbyRoutes(
    service: LobbyService,
    origin: String,
) {
    val signals = LobbySignals()
    val workers = Dispatchers.IO.limitedParallelism(4)
    routing {
        route("/api/v1/lobbies") {
            post {
                val session = call.account()
                val csrf = call.request.headers["X-CSRF-Token"].orEmpty()
                if (call.request.headers["Origin"] != origin || session.isBlank() || csrf.isBlank()) {
                    call.failure(403, "Accesso richiesto.")
                    return@post
                }
                call.reply(withContext(workers) { service.create(session, csrf) })
            }
            post("/{code}/join") {
                if (call.request.headers["Origin"] != origin) {
                    call.failure(403, "Origine non autorizzata.")
                    return@post
                }
                val code =
                    call.code()
                        ?: return@post call.failure(404, "Il codice deve avere 6 caratteri. Controlla di averlo copiato per intero.")
                val data = call.fields() ?: return@post
                val name = (data["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                val alcohol = (data["alcohol"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
                if (name == null || alcohol == null) {
                    call.failure(400, "Nome o preferenza non validi.")
                    return@post
                }
                val result = withContext(workers) { service.join(code, name, alcohol, call.account(), call.guest(code)) }
                result.guestToken?.let {
                    call.response.cookies.append(
                        Cookie(
                            "$GUEST_PREFIX-$code",
                            it,
                            path = "/",
                            httpOnly = true,
                            secure = true,
                            maxAge = 604800,
                            extensions =
                                mapOf("SameSite" to "Lax"),
                        ),
                    )
                }
                if (result.status in 200..299) signals.changed(code)
                call.reply(result)
            }
            get("/{code}") {
                val code =
                    call.code() ?: return@get call.failure(404, "Il codice deve avere 6 caratteri. Controlla di averlo copiato per intero.")
                call.reply(withContext(workers) { service.read(code, call.account(), call.guest(code)) })
            }
            webSocket("/{code}/events") {
                val code = call.code()
                if (call.request.headers["Origin"] != origin || code == null) {
                    close(CloseReason(1008, "Lobby access denied"))
                    return@webSocket
                }
                val account = call.account()
                val guest = call.guest(code)
                // Commands always use the authenticated REST API; incoming application frames are not supported.
                val receiver =
                    launch {
                        for (frame in incoming) {
                            close(CloseReason(1008, "Unexpected client message"))
                            break
                        }
                    }
                val updates = signals.subscribe(code)
                try {
                    while (isActive) {
                        val result = withContext(workers) { service.read(code, account, guest) }
                        if (result.status != 200) {
                            close(CloseReason(1008, "Lobby access expired"))
                            break
                        }
                        val version = requireNotNull(result.view).lobby.version
                        send(Frame.Text("""{"protocolVersion":1,"type":"snapshot","version":$version,"data":${result.body}}"""))
                        // Recheck identity and presence when idle, or wake at a private game deadline.
                        val waitMs = result.deadline?.let { (it - System.currentTimeMillis()).coerceIn(1L, 8000L) } ?: 8000L
                        withTimeoutOrNull(waitMs) { updates.receive() }
                    }
                } finally {
                    signals.unsubscribe(code, updates)
                    receiver.cancel()
                }
            }
            post("/{code}/{action}") {
                if (call.request.headers["Origin"] != origin) {
                    call.failure(403, "Origine non autorizzata.")
                    return@post
                }
                val code =
                    call.code()
                        ?: return@post call.failure(404, "Il codice deve avere 6 caratteri. Controlla di averlo copiato per intero.")
                val data = call.fields() ?: return@post
                val commandId =
                    call.request.headers["Idempotency-Key"]
                        ?: return@post call.failure(400, "ID comando mancante.")
                val result =
                    withContext(workers) {
                        service.command(
                            call.parameters["action"].orEmpty(),
                            code,
                            call.account(),
                            call.guest(code),
                            call.request.headers["X-CSRF-Token"].orEmpty(),
                            data,
                            commandId,
                        )
                    }
                if (result.status in 200..299) signals.changed(code)
                call.reply(result)
            }
        }
    }
}
