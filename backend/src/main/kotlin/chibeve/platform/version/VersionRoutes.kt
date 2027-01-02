package chibeve.platform.version

import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * GET /api/version — public: a page compares it with the version it was built
 * as, and offers a reload when they differ. It says a number and nothing else.
 */
fun Route.versionRoutes() {
    get("/api/version") {
        call.response.header("Cache-Control", "no-store")
        call.respond(VersionView(AppVersion.current))
    }
}
