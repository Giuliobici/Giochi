package chibeve.platform.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * The secrets the server hands out (session cookies, guest cookies, CSRF
 * tokens) and how they are stored: only a SHA-256 of a cookie reaches the
 * database, base64url without padding. Identity and the lobby both look a
 * session up by it, so there is exactly one definition of the digest.
 */
object Tokens {
    private val random = SecureRandom()
    private val base64 = Base64.getUrlEncoder().withoutPadding()

    /** 32 random bytes, base64url */
    fun secret(): String = base64.encodeToString(ByteArray(32).also(random::nextBytes))

    fun digest(value: String): String = base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

    /** constant-time: `==` leaks through its timing how much of a secret matched */
    fun same(
        a: String,
        b: String,
    ): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun randomIndex(bound: Int): Int = random.nextInt(bound)
}
