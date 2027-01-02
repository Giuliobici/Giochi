package chibeve.lobby.infrastructure

import chibeve.lobby.domain.port.Secrets
import chibeve.platform.security.Tokens

/** the Secrets port on the platform's SecureRandom and SHA-256 */
internal object CryptoSecrets : Secrets {
    private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    override fun secret() = Tokens.secret()

    override fun hash(value: String) = Tokens.digest(value)

    override fun same(
        a: String,
        b: String,
    ) = Tokens.same(a, b)

    override fun code() = (1..6).map { ALPHABET[Tokens.randomIndex(ALPHABET.length)] }.joinToString("")
}
