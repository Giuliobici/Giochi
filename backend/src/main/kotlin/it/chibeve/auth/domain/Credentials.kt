package it.chibeve.auth.domain

@JvmInline
internal value class Username private constructor(
    val value: String,
) {
    companion object {
        private val pattern = Regex("[a-z0-9][a-z0-9_.-]{2,23}")

        fun register(raw: String): Username? =
            raw
                .trim()
                .lowercase()
                .takeIf(pattern::matches)
                ?.let(::Username)

        // Existing accounts retain their original login identifier after V6.
        fun login(raw: String): Username? =
            raw
                .trim()
                .lowercase()
                .takeIf { pattern.matches(it) || (it.length in 3..254 && '@' in it && it.none(Char::isISOControl)) }
                ?.let(::Username)
    }
}

internal object PasswordPolicy {
    fun validNew(value: String): Boolean = value.codePointCount(0, value.length) in 15..128

    fun validAttempt(value: String): Boolean = value.codePointCount(0, value.length) in 1..128
}
