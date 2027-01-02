package it.chibeve

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import it.chibeve.auth.Auth
import it.chibeve.auth.accountRoutes
import it.chibeve.auth.mailDelivery
import it.chibeve.lobby.application.LobbyService
import it.chibeve.lobby.infrastructure.PostgresLobbyUnitOfWork
import it.chibeve.lobby.lobbyRoutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.sql.SQLException

fun main() {
    val config = Config.read()
    val origin = requireNotNull(System.getenv("PUBLIC_ORIGIN") ?: System.getenv("RENDER_EXTERNAL_URL")) { "Missing PUBLIC_ORIGIN" }
    val delivery = mailDelivery(origin)
    openDatabase(config).use { pool ->
        migrate(pool)
        val lobbyService = LobbyService(PostgresLobbyUnitOfWork(pool))
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        cleanupScope.launch {
            while (isActive) {
                delay(60_000)
                try {
                    lobbyService.cleanupExpired()
                } catch (_: SQLException) {
                    LoggerFactory.getLogger("lobbies").warn("Lobby cleanup unavailable")
                }
            }
        }
        try {
            embeddedServer(CIO, host = "0.0.0.0", port = config.port) {
                install(WebSockets) {
                    pingPeriodMillis = 15_000
                    timeoutMillis = 15_000
                    maxFrameSize = 32_768
                }
                accountRoutes(Auth(pool), origin, delivery)
                lobbyRoutes(lobbyService, origin)
                applicationRoutes { databaseReady(pool) }
            }.start(wait = true)
        } finally {
            cleanupScope.cancel()
        }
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
