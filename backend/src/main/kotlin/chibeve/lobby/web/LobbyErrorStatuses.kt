package chibeve.lobby.web

/** what each refusal of the lobby means over HTTP (see platform/web/DomainErrorResponses.kt) */
internal object LobbyErrorStatuses {
    val TABLE =
        mapOf(
            "lobby.invalid" to 400,
            "lobby.sign-in-required" to 401,
            "lobby.forbidden" to 403,
            "lobby.not-found" to 404,
            "lobby.conflict" to 409,
            "lobby.body-too-large" to 413,
            "lobby.unsupported-body" to 415,
            "lobby.code-unavailable" to 503,
        )
}
