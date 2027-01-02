package chibeve.identity.domain.port

/** Turning a password into what is stored, and checking one against it. */
internal interface PasswordHasher {
    fun hash(password: String): String

    fun verify(
        password: String,
        stored: String,
    ): Boolean

    /** whether a stored hash is in today's format, or is to be written again at the next correct login */
    fun isCurrent(stored: String): Boolean

    /** a real hash of nothing, to equalise the timing of an unknown username */
    fun decoy(): String
}
