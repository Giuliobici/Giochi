package chibeve.app

import chibeve.game.web.GameErrorStatuses
import chibeve.identity.infrastructure.IdentityModule
import chibeve.identity.web.IdentityErrorStatuses
import chibeve.identity.web.authRoutes
import chibeve.identity.web.guard.guardApi
import chibeve.identity.web.guard.guardPage
import chibeve.lobby.infrastructure.LobbyModule
import chibeve.lobby.web.LobbyErrorStatuses
import chibeve.lobby.web.lobbyRoutes
import chibeve.platform.version.versionRoutes
import chibeve.platform.web.WebJson
import chibeve.platform.web.healthRoutes
import chibeve.platform.web.installDomainErrorStatuses
import chibeve.platform.web.installErrorHandling
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respondText
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import kotlinx.coroutines.Dispatchers
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * The application, assembled: every context plugged in, in an order that IS
 * the security.
 *
 * 1. the page guard, BEFORE static serving (after it the file has gone out);
 * 2. the API guard, default-deny;
 * 3. the routes, then a JSON 404 for any other /api path, then the pages.
 */
internal fun Application.chibeve(
    identity: IdentityModule,
    lobby: LobbyModule,
    ready: suspend () -> Boolean,
    origin: String,
    staticDir: File,
) {
    // JDBC blocks: each context's calls run on a few IO threads of its own,
    // so a burst on one cannot starve the pool for the other
    val identityWorkers = Dispatchers.IO.limitedParallelism(3)
    val lobbyWorkers = Dispatchers.IO.limitedParallelism(4)

    install(ContentNegotiation) { json(WebJson) }
    install(WebSockets) {
        pingPeriod = 15.seconds
        timeout = 15.seconds
        maxFrameSize = 32_768
    }
    installErrorHandling()
    installDomainErrorStatuses(IdentityErrorStatuses.TABLE, LobbyErrorStatuses.TABLE, GameErrorStatuses.TABLE)

    intercept(ApplicationCallPipeline.Plugins) {
        if (call.guardPage(identity, identityWorkers) || call.guardApi(identity, identityWorkers)) finish()
    }

    routing {
        healthRoutes(ready)
        versionRoutes()
        authRoutes(identity, origin, identityWorkers)
        lobbyRoutes(lobby, origin, lobbyWorkers)

        // an /api path nobody answers is a JSON 404, not the static handler's
        route("/api/{...}") {
            handle {
                call.respondText("""{"error":"Non trovato"}""", ContentType.Application.Json, HttpStatusCode.NotFound)
            }
        }

        staticFiles("/", staticDir)
    }
}
