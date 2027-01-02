package chibeve.identity.infrastructure.security

import chibeve.identity.domain.port.SessionTokens
import chibeve.platform.security.Tokens

/** the SessionTokens port on the platform's tokens (the lobby looks sessions up by the same digest) */
internal object CryptoSessionTokens : SessionTokens {
    override fun secret() = Tokens.secret()

    override fun digest(value: String) = Tokens.digest(value)

    override fun same(
        a: String,
        b: String,
    ) = Tokens.same(a, b)
}
