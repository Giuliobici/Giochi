package chibeve.lobby.domain.error

import chibeve.shared.domain.DomainError

/** creating a lobby takes an account: its host is somebody the server knows */
internal class SignInRequired(
    message: String,
) : DomainError("lobby.sign-in-required", message)
