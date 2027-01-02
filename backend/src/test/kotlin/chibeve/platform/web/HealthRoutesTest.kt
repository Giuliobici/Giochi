package chibeve.platform.web

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HealthRoutesTest {
    @Test
    fun healthReflectsDatabaseAndDoesNotExposeDetails() =
        testApplication {
            var ready = true
            application { routing { healthRoutes { ready } } }
            val ok = client.get("/health")
            assertEquals(HttpStatusCode.OK, ok.status)
            assertEquals("no-store", ok.headers["Cache-Control"])
            assertEquals("""{"status":"ok"}""", ok.bodyAsText())
            ready = false
            val down = client.get("/health")
            assertEquals(HttpStatusCode.ServiceUnavailable, down.status)
            assertEquals("""{"status":"unavailable"}""", down.bodyAsText())
        }
}
