package chibeve.identity.infrastructure.security

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.MessageDigest
import java.util.Base64

/**
 * Verifies the hashes Spring Security's Argon2PasswordEncoder wrote until
 * 0.26 — the PHC string `$argon2id$v=19$m=19456,t=2,p=1$<salt>$<hash>`, base64
 * without padding — so that those accounts can still sign in, once, and be
 * moved to scrypt. It never makes a new one.
 */
internal object Argon2Verifier {
    private val types = mapOf("argon2d" to Argon2Parameters.ARGON2_d, "argon2i" to Argon2Parameters.ARGON2_i, "argon2id" to Argon2Parameters.ARGON2_id)

    fun verify(
        password: String,
        stored: String,
    ): Boolean {
        val parts = stored.split("$")
        // "", type, v=19, m=…,t=…,p=…, salt, hash
        if (parts.size != 6 || parts[0].isNotEmpty()) return false
        val type = types[parts[1]] ?: return false
        val version = parts[2].removePrefix("v=").toIntOrNull() ?: return false
        val cost = parts[3].split(",").associate { it.substringBefore("=") to it.substringAfter("=").toIntOrNull() }
        val memory = cost["m"] ?: return false
        val iterations = cost["t"] ?: return false
        val parallelism = cost["p"] ?: return false
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(parts[4]) }.getOrNull() ?: return false
        val expected = runCatching { decoder.decode(parts[5]) }.getOrNull() ?: return false

        val parameters =
            Argon2Parameters
                .Builder(type)
                .withVersion(version)
                .withMemoryAsKB(memory)
                .withIterations(iterations)
                .withParallelism(parallelism)
                .withSalt(salt)
                .build()
        val actual = ByteArray(expected.size)
        Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password.toByteArray(Charsets.UTF_8), actual)
        return MessageDigest.isEqual(actual, expected)
    }
}
