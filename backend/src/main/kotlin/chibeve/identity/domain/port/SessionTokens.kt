package chibeve.identity.domain.port

/** the secrets of a session: the cookie (of which only the digest is stored) and the CSRF token */
internal interface SessionTokens {
    fun secret(): String

    fun digest(value: String): String

    fun same(
        a: String,
        b: String,
    ): Boolean
}
