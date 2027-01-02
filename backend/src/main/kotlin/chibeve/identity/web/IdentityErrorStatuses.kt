package chibeve.identity.web

/**
 * What each refusal of identity means over HTTP. Its bodies are empty (`{}`,
 * or a field hint for a 400): an account refusal never says whether a
 * username exists.
 */
internal object IdentityErrorStatuses {
    val TABLE =
        mapOf(
            "identity.invalid-input" to 400,
            "identity.wrong-credentials" to 401,
            "identity.not-signed-in" to 401,
            "identity.session-refused" to 403,
            "identity.already-signed-in" to 409,
            "identity.username-taken" to 409,
            "identity.too-many-attempts" to 429,
        )
}
