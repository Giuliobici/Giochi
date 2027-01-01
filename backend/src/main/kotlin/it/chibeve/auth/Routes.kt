package it.chibeve.auth

import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.header
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.readString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.sql.SQLException

private const val COOKIE = "__Host-chibeve"
private val log = LoggerFactory.getLogger("accounts")
private val operations = setOf("register", "resend", "verify", "login", "logout", "forgot", "reset")

private suspend fun ApplicationCall.reply(result: Reply) {
    response.header("Cache-Control", "no-store")
    result.cookie?.let { secret ->
        response.cookies.append(
            Cookie(
                name = COOKIE,
                value = secret,
                path = "/",
                httpOnly = true,
                secure = true,
                maxAge = if (secret.isEmpty()) 0 else 604800,
                extensions = mapOf("SameSite" to "Lax"),
            ),
        )
    }
    respondText(Json.encodeToString(result.body), ContentType.Application.Json, HttpStatusCode.fromValue(result.status))
}

internal fun Application.accountRoutes(
    auth: Auth,
    origin: String,
    delivery: Delivery,
) {
    val workers = Dispatchers.IO.limitedParallelism(3)
    val mailers = Dispatchers.IO.limitedParallelism(2)
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                auth.cleanup()
            } catch (_: SQLException) {
                log.warn("Session cleanup unavailable")
            }
            delay(600_000)
        }
    }

    suspend fun handle(
        call: ApplicationCall,
        action: String,
    ) {
        val raw = call.request.cookies[COOKIE].orEmpty()
        val ip = call.request.local.remoteHost
        if (action == "session") {
            call.reply(withContext(workers) { auth.session(raw, ip) })
            return
        }
        val csrf = call.request.header("X-CSRF-Token")
        if (call.request.header("Origin") != origin || csrf.isNullOrEmpty() || raw.isEmpty()) {
            return call.reply(Reply(403))
        }
        if (!call.request.contentType().match(ContentType.Application.Json)) return call.reply(Reply(415))
        val data = call.receiveChannel().readBuffer(8193L).readString()
        if (data.toByteArray().size > 8192) return call.reply(Reply(413))
        val fields =
            try {
                Json.decodeFromString<Map<String, String>>(data)
            } catch (_: IllegalArgumentException) {
                return call.reply(Reply(400))
            }
        val result = withContext(workers) { auth.action(action, raw, csrf, ip, fields) }
        result.message?.let { mail ->
            launch(mailers) {
                try {
                    delivery.send(mail)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    log.error("Email delivery failed. Check mail settings and request a new link.")
                }
            }
        }
        call.reply(result)
    }

    routing {
        route("/api/v1") {
            get("/session") { handle(call, "session") }
            operations.forEach { action -> post("/auth/$action") { handle(call, action) } }
            delete("/account") { handle(call, "delete") }
        }
    }
}
