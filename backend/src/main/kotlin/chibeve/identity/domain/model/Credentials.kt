package chibeve.identity.domain.model

import java.util.UUID

/** an account as a password is checked against it */
internal data class Credentials(
    val id: UUID,
    val username: String,
    val passwordHash: String,
)
