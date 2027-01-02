package chibeve.lobby.web

import chibeve.identity.web.SessionCookie
import chibeve.lobby.application.LobbyOutcome
import chibeve.lobby.domain.error.LobbyForbidden
import chibeve.lobby.domain.error.LobbyInvalid
import chibeve.lobby.domain.error.LobbyNotFound
import chibeve.lobby.infrastructure.LobbyModule
import chibeve.lobby.web.dto.LeftView
import chibeve.lobby.web.dto.SnapshotView
import chibeve.lobby.web.socket.LobbySignals
import chibeve.lobby.web.socket.lobbyEvents
import chibeve.platform.web.RequestBytes
import chibeve.platform.web.WebJson
import chibeve.platform.web.boundedJson
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.util.UUID

private val codePattern = Regex("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}")
private const val BAD_CODE = "Il codice deve avere 6 caratteri. Controlla di averlo copiato per intero."

internal fun ApplicationCall.lobbyCode() = parameters["code"].orEmpty().uppercase().takeIf(codePattern::matches)

/** the snapshot as the body of a response: what every lobby route answers */
internal fun LobbyOutcome.body(): String =
    view?.let { WebJson.encodeToString(SnapshotView.serializer(), SnapshotView.of(it)) }
        ?: WebJson.encodeToString(LeftView.serializer(), LeftView())

private suspend fun ApplicationCall.reply(outcome: LobbyOutcome) {
    response.header("Cache-Control", "no-store")
    respondText(outcome.body(), ContentType.Application.Json, if (outcome.created) HttpStatusCode.Created else HttpStatusCode.OK)
}

/** a photo of 40 kB in base64, and the rest of the command */
private const val PHOTO_BODY = 56_000L

/** the JSON object of a command, or the refusal of a body that is not one */
private suspend fun ApplicationCall.fields(limit: Long = 8192): JsonObject =
    when (val bytes = boundedJson(limit)) {
        RequestBytes.NotJson -> throw UnsupportedBody()
        RequestBytes.TooLarge -> throw TooLargeBody()
        is RequestBytes.Text ->
            runCatching { Json.parseToJsonElement(bytes.value).jsonObject }.getOrNull()
                ?: throw LobbyInvalid("Richiesta non valida.")
    }

/**
 * Protocol v1 (see README): REST commands and a socket that only speaks.
 *
 * Every state-changing request carries the exact public Origin; commands also
 * carry the member's CSRF token and an Idempotency-Key. Who is asking comes
 * from the cookies (an account's session, or the guest's own cookie for this
 * lobby), never from the body. After every committed change the sockets of
 * the lobby are told to read it again.
 */
internal fun Route.lobbyRoutes(
    lobby: LobbyModule,
    origin: String,
    workers: CoroutineDispatcher,
) {
    val signals = LobbySignals()
    route("/api/v1/lobbies") {
        post {
            val session = SessionCookie.read(call)
            val csrf = call.request.headers["X-CSRF-Token"].orEmpty()
            if (call.request.headers["Origin"] != origin || session.isBlank() || csrf.isBlank()) throw LobbyForbidden("Accesso richiesto.")
            call.reply(withContext(workers) { lobby.create.execute(session, csrf) })
        }
        post("/{code}/join") {
            if (call.request.headers["Origin"] != origin) throw LobbyForbidden("Origine non autorizzata.")
            val code = call.lobbyCode() ?: throw LobbyNotFound(BAD_CODE)
            val data = call.fields()
            val name = (data["name"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val alcohol = (data["alcohol"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
            if (name == null || alcohol == null) throw LobbyInvalid("Nome o preferenza non validi.")
            val outcome = withContext(workers) { lobby.join.execute(code, name, alcohol, SessionCookie.read(call), GuestCookie.read(call, code)) }
            outcome.guestToken?.let { GuestCookie.give(call, code, it) }
            signals.changed(code)
            call.reply(outcome)
        }
        get("/{code}") {
            val code = call.lobbyCode() ?: throw LobbyNotFound(BAD_CODE)
            call.reply(withContext(workers) { lobby.read.execute(code, SessionCookie.read(call), GuestCookie.read(call, code)) })
        }
        get("/{code}/photos/{photo}") {
            val code = call.lobbyCode() ?: throw LobbyNotFound(BAD_CODE)
            val photo = runCatching { UUID.fromString(call.parameters["photo"]) }.getOrNull() ?: throw LobbyNotFound("Foto non trovata.")
            val image = withContext(workers) { lobby.photo.execute(code, SessionCookie.read(call), GuestCookie.read(call, code), photo) }
            // another photo has another address; a lobby lasts 12 hours
            call.response.header("Cache-Control", "private, max-age=43200, immutable")
            call.response.header("X-Content-Type-Options", "nosniff")
            call.respondBytes(image, ContentType.Image.JPEG)
        }
        lobbyEvents(lobby, origin, workers, signals)
        post("/{code}/{action}") {
            if (call.request.headers["Origin"] != origin) throw LobbyForbidden("Origine non autorizzata.")
            val code = call.lobbyCode() ?: throw LobbyNotFound(BAD_CODE)
            val data = if (call.parameters["action"] == "photo") call.fields(PHOTO_BODY) else call.fields()
            val key = call.request.headers["Idempotency-Key"] ?: throw LobbyInvalid("ID comando mancante.")
            val commandId = runCatching { UUID.fromString(key) }.getOrNull() ?: throw LobbyInvalid("ID comando non valido.")
            val action = CommandParser.parse(call.parameters["action"].orEmpty(), data)
            val version = (data["version"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
            val outcome =
                withContext(workers) {
                    lobby.command.execute(
                        action,
                        code,
                        SessionCookie.read(call),
                        GuestCookie.read(call, code),
                        call.request.headers["X-CSRF-Token"].orEmpty(),
                        commandId,
                        version,
                    )
                }
            signals.changed(code)
            call.reply(outcome)
        }
    }
}
