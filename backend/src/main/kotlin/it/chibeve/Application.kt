package it.chibeve

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.websocket.WebSockets
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import it.chibeve.auth.Auth
import it.chibeve.auth.accountRoutes
import it.chibeve.auth.mailDelivery
import it.chibeve.lobby.LobbyService
import it.chibeve.lobby.lobbyRoutes

fun main() {
    val config = Config.read()
    val origin = requireNotNull(System.getenv("PUBLIC_ORIGIN") ?: System.getenv("RENDER_EXTERNAL_URL")) { "Missing PUBLIC_ORIGIN" }
    val delivery = mailDelivery(origin)
    openDatabase(config).use { pool ->
        migrate(pool)
        embeddedServer(CIO, host = "0.0.0.0", port = config.port) {
            install(WebSockets)
            accountRoutes(Auth(pool), origin, delivery)
            lobbyRoutes(LobbyService(pool), origin)
            applicationRoutes { databaseReady(pool) }
        }.start(wait = true)
    }
}

internal fun Application.applicationRoutes(ready: suspend () -> Boolean) {
    routing {
        get("/health") {
            val healthy = ready()
            call.response.header("Cache-Control", "no-store")
            call.respondText(
                if (healthy) """{"status":"ok"}""" else """{"status":"unavailable"}""",
                ContentType.Application.Json,
                if (healthy) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
            )
        }
        // Only the Vite output belongs on the public classpath.
        staticResources("/", "public", index = "index.html")
    }
}
