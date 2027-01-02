package chibeve.game.domain.model

import java.util.UUID

// Public fields only. An option is an opaque key and a human-readable label.
internal data class Panel(
    val prompt: String,
    val hint: String = "",
    val secret: String? = null,
    val input: String? = null,
    val options: Map<String, String> = emptyMap(),
    val lines: Map<UUID, String> = emptyMap(),
    val source: String? = null,
    val finished: Boolean = false,
    val penalties: List<UUID> = emptyList(),
    val token: String = "",
) : Projection
