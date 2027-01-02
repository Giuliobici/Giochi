package chibeve.platform.web

import kotlinx.serialization.json.Json

/**
 * The one JSON configuration. A null is LEFT OUT, not written: the pages were
 * written against a server that omits what it does not send (a civilian's
 * view has no `word`, not `"word": null`), and they test for absence.
 */
val WebJson =
    Json {
        encodeDefaults = true
        explicitNulls = false
    }
