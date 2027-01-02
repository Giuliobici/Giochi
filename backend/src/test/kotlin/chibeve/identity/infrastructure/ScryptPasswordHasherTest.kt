package chibeve.identity.infrastructure

import chibeve.identity.infrastructure.security.ScryptPasswordHasher
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScryptPasswordHasherTest {
    private val hasher = ScryptPasswordHasher()

    @Test
    fun hashesInChessFormatAndVerifies() {
        val hash = hasher.hash("fifteen digits and more")
        assertTrue(hash.startsWith("scrypt\$16384\$8\$1\$"))
        assertTrue(hasher.isCurrent(hash))
        assertTrue(hasher.verify("fifteen digits and more", hash))
        assertFalse(hasher.verify("fifteen digits and less", hash))
        assertFalse(hasher.verify("anything", hasher.decoy()))
        assertFalse(hasher.verify("anything", "scrypt\$garbage"))
    }

    @Test
    fun verifiesTheArgon2HashesSpringWroteBefore027() {
        // Made once by Spring Security 7.2.1's Argon2PasswordEncoder(16, 32, 1, 19456, 2),
        // the encoder the server used until 0.26.
        val legacy = "\$argon2id\$v=19\$m=19456,t=2,p=1\$P37gGEZMEUGzXBG3/9/dnA\$a6A7dYibUaq5cWKMEajJ+0bt/M1EQTBaez3+vXYCjdg"
        assertTrue(hasher.verify("legacy password unchanged", legacy))
        assertFalse(hasher.verify("legacy password changed", legacy))
        assertFalse(hasher.isCurrent(legacy))
    }
}
