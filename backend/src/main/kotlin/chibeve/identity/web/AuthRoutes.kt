package chibeve.identity.web

import chibeve.identity.domain.model.SessionGrant
import chibeve.identity.infrastructure.IdentityModule
import chibeve.identity.web.dto.FieldHintView
import chibeve.identity.web.dto.SessionView
import chibeve.platform.web.RequestBytes
import chibeve.platform.web.WebJson
import chibeve.platform.web.boundedJson
import chibeve.platform.web.statusOf
import chibeve.shared.domain.DomainError
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.header
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private suspend fun ApplicationCall.answer(
    status: HttpStatusCode,
    body: String = "{}",
    cookie: String? = null,
) {
    response.header("Cache-Control", "no-store")
    cookie?.let { SessionCookie.set(this, it) }
    respondText(body, ContentType.Application.Json, status)
}

private suspend fun ApplicationCall.answer(grant: SessionGrant) =
    answer(
        if (grant.created) HttpStatusCode.Created else HttpStatusCode.OK,
        grant.csrf?.let { WebJson.encodeToString(SessionView.serializer(), SessionView(it, grant.username.orEmpty())) } ?: "{}",
        grant.cookie,
    )

/**
 * The account API. These routes guard themselves (the API guard lets them
 * through): a guest must be able to get a session and register.
 *
 * Every call but the session needs the exact Origin, the session cookie and
 * its CSRF token. Refusals have an empty body, or for a 400 the field to fix.
 */
internal fun Route.authRoutes(
    identity: IdentityModule,
    origin: String,
    workers: CoroutineDispatcher,
) {
    suspend fun ApplicationCall.handle(action: String) {
        val raw = SessionCookie.read(this)
        val ip = request.local.remoteHost
        val csrf = request.header("X-CSRF-Token")
        if (request.header("Origin") != origin || csrf.isNullOrEmpty() || raw.isEmpty()) return answer(HttpStatusCode.Forbidden)
        val fields =
            when (val bytes = boundedJson()) {
                RequestBytes.NotJson -> return answer(HttpStatusCode.UnsupportedMediaType)
                RequestBytes.TooLarge -> return answer(HttpStatusCode.PayloadTooLarge)
                is RequestBytes.Text ->
                    try {
                        Json.decodeFromString<Map<String, String>>(bytes.value)
                    } catch (_: IllegalArgumentException) {
                        return answer(HttpStatusCode.BadRequest)
                    }
            }
        val password = fields["password"].orEmpty()
        try {
            val grant =
                withContext(workers) {
                    when (action) {
                        "register" -> identity.register.execute(raw, csrf, ip, fields["username"].orEmpty(), password)
                        "login" -> identity.logIn.execute(raw, csrf, ip, fields["username"].orEmpty(), password)
                        "logout" -> identity.logOut.execute(raw, csrf)
                        "change-password" -> identity.changePassword.execute(raw, csrf, ip, password, fields["newPassword"].orEmpty())
                        else -> identity.deleteAccount.execute(raw, csrf, ip, password)
                    }
                }
            answer(grant)
        } catch (refusal: DomainError) {
            val status = statusOf(refusal)
            if (status == HttpStatusCode.BadRequest) {
                answer(status, WebJson.encodeToString(FieldHintView.serializer(), FieldHint.of(action, fields)))
            } else {
                answer(status)
            }
        }
    }

    route("/api/v1") {
        get("/session") {
            try {
                call.answer(withContext(workers) { identity.openSession.execute(SessionCookie.read(call), call.request.local.remoteHost) })
            } catch (refusal: DomainError) {
                call.answer(call.statusOf(refusal))
            }
        }
        for (action in listOf("register", "login", "logout", "change-password")) {
            post("/auth/$action") { call.handle(action) }
        }
        delete("/account") { call.handle("delete") }
    }
}
