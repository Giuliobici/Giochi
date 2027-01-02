package chibeve.app

import chibeve.platform.config.PublicOrigin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ServerConfigTest {
    @Test
    fun readsPortWithADefault() {
        assertEquals(10000, ServerConfig.port(mapOf("PORT" to "10000")))
        assertEquals(8080, ServerConfig.port(emptyMap()))
        for (invalid in listOf("0", "-1", "65536", "abc")) {
            assertThrows(IllegalArgumentException::class.java) { ServerConfig.port(mapOf("PORT" to invalid)) }
        }
    }

    @Test
    fun publicOriginIsLocalhostOrHttpsWithoutAPath() {
        assertEquals("http://localhost:8080", PublicOrigin.read(mapOf("PUBLIC_ORIGIN" to "http://localhost:8080")))
        assertEquals("https://chibeve.onrender.com", PublicOrigin.read(mapOf("RENDER_EXTERNAL_URL" to "https://chibeve.onrender.com")))
        for (invalid in listOf("http://example.org", "https://example.org/", "https://example.org/path")) {
            assertThrows(IllegalArgumentException::class.java) { PublicOrigin.read(mapOf("PUBLIC_ORIGIN" to invalid)) }
        }
        assertThrows(IllegalArgumentException::class.java) { PublicOrigin.read(emptyMap()) }
    }
}
