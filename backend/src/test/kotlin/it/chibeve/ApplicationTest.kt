package it.chibeve

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ApplicationTest {
    private val env =
        mapOf(
            "DB_HOST" to "localhost",
            "DB_NAME" to "game",
            "DB_USER" to "tester",
            "DB_PASSWORD" to "test-only",
        )

    @Test
    fun readsPortAndRequiresDatabaseCredentials() {
        val config = Config.read(env + ("PORT" to "10000"))
        assertEquals(10000, config.port)
        assertEquals(5432, config.databasePort)
        assertFalse(config.toString().contains(env.getValue("DB_PASSWORD")))
        assertThrows(IllegalArgumentException::class.java) { Config.read(env - "DB_PASSWORD") }
        for (invalid in listOf("0", "-1", "65536", "abc")) {
            assertThrows(IllegalArgumentException::class.java) { Config.read(env + ("PORT" to invalid)) }
        }
    }

    @Test
    fun healthReflectsDatabaseAndDoesNotExposeDetails() =
        testApplication {
            var ready = true
            application { applicationRoutes { ready } }
            val ok = client.get("/health")
            assertEquals(HttpStatusCode.OK, ok.status)
            assertEquals("no-store", ok.headers["Cache-Control"])
            assertEquals("""{"status":"ok"}""", ok.bodyAsText())
            ready = false
            val down = client.get("/health")
            assertEquals(HttpStatusCode.ServiceUnavailable, down.status)
            assertEquals("""{"status":"unavailable"}""", down.bodyAsText())
        }

    @Test
    fun doesNotExposePrivateFilesOrMaskUnknownRoutes() =
        testApplication {
            application { applicationRoutes { true } }
            for (url in listOf("/api/v1/missing", "/db/migration/V1__accounts.sql", "/.env")) {
                assertEquals(HttpStatusCode.NotFound, client.get(url).status, url)
            }
        }
}
