package chibeve.identity.infrastructure.security

import chibeve.identity.domain.port.PasswordHasher
import org.bouncycastle.crypto.generators.SCrypt
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * The PasswordHasher port: scrypt, in chess's format — `scrypt$N$r$p$salt$hash`,
 * base64 both, the password as UTF-8. The stored string carries its own
 * parameters, so raising the cost later does not invalidate what is stored.
 *
 * Accounts made before 0.27 have a Spring Argon2 hash (`$argon2id$…`): it is
 * still verified (Argon2Verifier), is not [isCurrent], and LogIn writes it
 * again in scrypt once the password has matched.
 */
internal class ScryptPasswordHasher : PasswordHasher {
    private val random = SecureRandom()

    // A real hash of a value nobody can log in with, charged to an unknown username.
    private val decoy by lazy { derive(ByteArray(32).also(random::nextBytes)) }

    override fun hash(password: String): String = derive(password.toByteArray(Charsets.UTF_8))

    override fun verify(
        password: String,
        stored: String,
    ): Boolean {
        if (stored.startsWith("\$argon2")) return Argon2Verifier.verify(password, stored)
        val parsed = parse(stored) ?: return false
        val key = SCrypt.generate(password.toByteArray(Charsets.UTF_8), parsed.salt, parsed.n, parsed.r, parsed.p, parsed.key.size)
        // constant-time: comparing with == leaks how much matched through how long it took
        return MessageDigest.isEqual(key, parsed.key)
    }

    override fun isCurrent(stored: String) = stored.startsWith("scrypt$")

    override fun decoy() = decoy

    private fun derive(secret: ByteArray): String {
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val key = SCrypt.generate(secret, salt, N, R, P, KEY_LEN)
        val b64 = Base64.getEncoder()
        return "scrypt$$N$$R$$P$${b64.encodeToString(salt)}$${b64.encodeToString(key)}"
    }

    private class Stored(
        val n: Int,
        val r: Int,
        val p: Int,
        val salt: ByteArray,
        val key: ByteArray,
    )

    private fun parse(value: String): Stored? {
        val parts = value.split("$")
        if (parts.size != 6 || parts[0] != "scrypt") return null
        val (n, r, p) = parts.subList(1, 4).map { it.toIntOrNull() ?: return null }
        val b64 = Base64.getDecoder()
        return runCatching { Stored(n, r, p, b64.decode(parts[4]), b64.decode(parts[5])) }.getOrNull()
    }

    companion object {
        // ~16 MiB and a few tens of milliseconds per hash: chess's choice for a small machine
        const val N = 16384
        const val R = 8
        const val P = 1
        const val KEY_LEN = 64
        const val SALT_LEN = 16
    }
}
