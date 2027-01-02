package chibeve.platform.web

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/** GET /health: whether the database answers, and nothing about why not (Render's health check) */
fun Route.healthRoutes(ready: suspend () -> Boolean) {
    get("/health") {
        val healthy = ready()
        call.response.header("Cache-Control", "no-store")
        call.respondText(
            if (healthy) """{"status":"ok"}""" else """{"status":"unavailable"}""",
            ContentType.Application.Json,
            if (healthy) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
        )
    }
}
