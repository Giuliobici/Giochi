package chibeve.identity

import chibeve.identity.domain.model.PasswordPolicy
import chibeve.identity.domain.model.Username
import chibeve.platform.config.PublicOrigin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccountDomainTest {
    @Test
    fun normalizesUniqueUsernamesWithoutEmail() {
        assertEquals("marco_01", Username.register("  Marco_01 ")?.value)
        for (invalid in listOf("ab", "a".repeat(25), "@marco", "marco@example.invalid", "marco con spazio", "-marco")) {
            assertNull(Username.register(invalid))
        }
        assertEquals("legacy@example.invalid", Username.login("Legacy@Example.Invalid")?.value)
        assertNull(Username.login("a".repeat(255)))
    }

    @Test
    fun enforcesPasswordPolicy() {
        assertFalse(PasswordPolicy.validNew("a".repeat(14)))
        assertTrue(PasswordPolicy.validNew("a".repeat(15)))
        assertTrue(PasswordPolicy.validNew("a".repeat(128)))
        assertFalse(PasswordPolicy.validNew("a".repeat(129)))
        assertTrue(PasswordPolicy.validAttempt("wrong"))
        assertFalse(PasswordPolicy.validAttempt(""))
    }

    @Test
    fun renderOriginDoesNotRequireMailConfiguration() {
        assertEquals("https://game.example.invalid", PublicOrigin.read(mapOf("RENDER_EXTERNAL_URL" to "https://game.example.invalid")))
        assertEquals("http://localhost:8080", PublicOrigin.read(mapOf("PUBLIC_ORIGIN" to "http://localhost:8080")))
    }
}
