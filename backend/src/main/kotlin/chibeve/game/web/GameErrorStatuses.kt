package chibeve.game.web

/** what each refusal of a round means over HTTP (see platform/web/DomainErrorResponses.kt) */
internal object GameErrorStatuses {
    val TABLE =
        mapOf(
            "game.invalid-play" to 400,
            "game.not-your-play" to 403,
            "game.stale-play" to 409,
        )
}
