package chibeve.lobby.domain.port

/** the random things a lobby hands out, and how a guest's cookie is stored (its hash) */
internal interface Secrets {
    fun secret(): String

    fun hash(value: String): String

    /** constant-time comparison of two secrets */
    fun same(
        a: String,
        b: String,
    ): Boolean

    /** a fresh lobby code: six characters without the ones people confuse (0/O, 1/I) */
    fun code(): String
}
