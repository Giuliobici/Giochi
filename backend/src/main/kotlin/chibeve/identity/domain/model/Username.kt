package chibeve.identity.domain.model

/**
 * A username, lower-cased: 3–24 letters, digits, dots, dashes and
 * underscores, starting with a letter or a digit. Accounts made before 0.6
 * signed in with an email address, and still do: `login` accepts one.
 */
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

        // Existing accounts retain their original login identifier after migration 006.
        fun login(raw: String): Username? =
            raw
                .trim()
                .lowercase()
                .takeIf { pattern.matches(it) || (it.length in 3..254 && '@' in it && it.none(Char::isISOControl)) }
                ?.let(::Username)
    }
}
