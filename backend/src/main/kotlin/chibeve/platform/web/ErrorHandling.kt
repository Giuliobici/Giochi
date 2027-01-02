package chibeve.platform.web

import chibeve.platform.logging.Log
import chibeve.shared.domain.DomainError
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import kotlinx.coroutines.CancellationException

/**
 * What a route did not catch: a domain refusal is answered with its own
 * sentence (refuse), anything else is a 500, logged with its stack.
 */
fun Application.installErrorHandling() {
    install(StatusPages) {
        exception<DomainError> { call, err -> call.refuse(err) }
        exception<Throwable> { call, err ->
            // a socket cut short by a restart or a closed tab: nobody is left to answer
            if (err is CancellationException) throw err
            Log.exception("http.unhandled", err, mapOf("method" to call.request.httpMethod.value, "path" to call.request.path()))
            call.respondText("""{"error":"Errore interno"}""", ContentType.Application.Json, HttpStatusCode.InternalServerError)
        }
    }
}
